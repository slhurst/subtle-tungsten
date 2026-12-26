//! The ball calculator as a C library, for the Java engine to call in place of its own
//! (`NativeBallCalculator`, through `java.lang.foreign`). `fixtures` has whole fixtures, and `positions` a
//! match's win chances from where it stands.
//!
//! A delivery crosses as a row of doubles, read here in the order the Java writes them, so the two must be
//! changed together: `st_delivery_fields` says how many this side expects, and the Java checks it when it loads the
//! library. A panic never crosses: it comes back as `FAILED`.

use crate::ball::{calculate_full, Ball, BatterState, Farming, FullDelivery, KeeperStance, Pressure, Unorthodox, WideCall};
use crate::innings::{Mood, Tiredness, Tuning};
use crate::java_random::L32X64MixRandom;
use crate::landing::{Feature, FeatureKind, Wear, Wind, MOST_FEATURES};
use crate::model::*;
use crate::playout::{self, chances, PastBall, PitchType, Position, Side};
use std::panic::{catch_unwind, AssertUnwindSafe};
use std::sync::Mutex;

pub mod fixtures;
pub mod positions;

/// What `st_calculate_ball` returns when it couldn't decide the ball.
const FAILED: i64 = -1;

/// How many doubles a delivery is.
const DELIVERY_FIELDS: usize = 92;

/// The threads to play on when the caller asks for this many: no more than there are cores, as more would only wait for
/// each other. What's found doesn't depend on how many there are.
fn threads_for(asked: usize) -> usize {
    asked.clamp(1, std::thread::available_parallelism().map_or(1, |cores| cores.get()))
}

/// A ball calculator and the generator it draws from, which is Java's default one, so a seed gives the balls it
/// gives the Java calculator. The app's calculator is shared by every request, hence the lock.
pub struct Calculator {
    random: Mutex<L32X64MixRandom>,
}

/// Reads a delivery's doubles in order.
struct Fields<'a> {
    fields: &'a [f64],
    next: usize,
}

impl Fields<'_> {
    fn double(&mut self) -> f64 {
        let value = self.fields[self.next];
        self.next += 1;
        value
    }

    fn int(&mut self) -> i32 {
        self.double() as i32
    }

    fn flag(&mut self) -> bool {
        self.double() != 0.0
    }

    fn doubles<const N: usize>(&mut self) -> [f64; N] {
        std::array::from_fn(|_| self.double())
    }

    /// One of `choices`, by its place among them.
    fn one_of<T: Copy>(&mut self, choices: &[T]) -> T {
        choices[self.int() as usize]
    }

    fn hand(&mut self) -> Hand {
        self.one_of(&[Hand::Right, Hand::Left])
    }

    fn batting(&mut self) -> Batting {
        Batting {
            overall: self.int(),
            seam: self.int(),
            spin: self.int(),
            aggressive: self.int(),
            defensive: self.int(),
            hand: self.hand(),
            running: self.int(),
            power: self.int(),
            short_ball: self.int(),
            composure: self.int(),
        }
    }

    fn bowling(&mut self) -> Bowling {
        Bowling {
            overall: self.int(),
            arm: self.hand(),
            style: self.one_of(&[
                Style::Fast,
                Style::FastMedium,
                Style::MediumFast,
                Style::Medium,
                Style::FingerSpin,
                Style::WristSpin,
            ]),
            speed: self.int(),
            accuracy: self.int(),
            movement: self.int(),
            stamina: self.int(),
            death: self.int(),
            swing: self.int(),
            seam: self.int(),
            bounce: self.int(),
            flight: self.int(),
            composure: self.int(),
        }
    }

    fn pitch(&mut self) -> Pitch {
        Pitch { seam_movement: self.int(), uneven_bounce: self.int(), spin: self.int() }
    }

    fn sky(&mut self) -> Sky {
        self.one_of(&[Sky::Clear, Sky::Cloudy, Sky::Overcast])
    }

    /// A number that's nobody or nothing when it's below 0.
    fn maybe(&mut self) -> Option<i32> {
        Some(self.int()).filter(|&value| value >= 0)
    }

    /// Whether the shot is an unorthodox one, then its odds, which are there to be read whichever it is.
    fn unorthodox(&mut self) -> Option<Unorthodox> {
        let played = self.flag();
        let shot = Unorthodox {
            scoring: self.doubles(),
            wickets: self.double(),
            bowled: self.double(),
            lbw: self.double(),
            stumped: self.double(),
        };
        played.then_some(shot)
    }
}

fn delivery(fields: &[f64]) -> FullDelivery {
    let mut f = Fields { fields, next: 0 };
    let tempo = f.one_of(&[Tempo::Long, Tempo::OneDay, Tempo::Twenty20]);
    let category = f.one_of(&[Category::Men, Category::Women]);
    let aggression = f.one_of(&[Aggression::Attack, Aggression::Neutral, Aggression::Defend]);
    let phase = f.one_of(&[Phase::Powerplay, Phase::MiddleOvers, Phase::DeathOvers, Phase::None]);
    let batting = f.batting();
    let batter_form = f.int();
    let bowling = f.bowling();
    let delivery = FullDelivery {
        tempo,
        category,
        aggression,
        phase,
        batting,
        batter_form,
        bowling,
        bowler_form: f.int(),
        partner_running: f.int(),
        partner_overall: f.int(),
        surface: f.pitch(),
        batter_state: BatterState { balls_faced: f.int(), balls_since_break: f.int(), runs: f.int() },
        pressure: Pressure { dot_balls: f.int(), partnership_balls: f.int(), quick_wickets: f.int() },
        nerves: f.double(),
        ball_age: f.int(),
        fatigue: f.double(),
        keeping: f.int(),
        weather: Weather { sky: f.sky(), dew: f.flag() },
        arm: f.double(),
        farming: f.one_of(&[Farming::None, Farming::RefuseSingles, Farming::LookForOne]),
        pitched: f.flag(),
        landing_survival_edge: f.double(),
        landing_scoring_edge: f.double(),
        landing_boundary_factor: f.double(),
        wide: f.one_of(&[WideCall::Drawn, WideCall::Called, WideCall::NotCalled]),
        bowled_factor: f.double(),
        lbw_factor: f.double(),
        stumped_factor: f.double(),
        no_ball_called: f.flag(),
        set_up_survival_edge: f.double(),
        set_up_scoring_edge: f.double(),
        reading: f.doubles(),
        free_hit: f.flag(),
        confidence: f.doubles(),
        leadership: f.doubles(),
        field: f.doubles(),
        ground: f.doubles(),
        caught_in_the_deep: f.double(),
        keeper_stance: f.one_of(&[KeeperStance::Usual, KeeperStance::Up, KeeperStance::Back]),
        conditions_ratings: f.doubles(),
        wear_boundary_factor: f.double(),
        role_fit: f.double(),
        variation: f.doubles(),
        unorthodox: f.unorthodox(),
    };
    assert_eq!(f.next, DELIVERY_FIELDS, "a delivery's fields were all read");
    delivery
}

/// A ball as one number: its runs, then a byte each for how the batter was out (0 for not out, else the
/// dismissal's place in `WicketType` and one), the extra (likewise) and whether the non-striker was the one out.
fn packed(ball: &Ball) -> i64 {
    let wicket = ball.wicket.map_or(0, |wicket| wicket as i64 + 1);
    let extra = ball.extra.map_or(0, |extra| extra as i64 + 1);
    ball.runs as i64 | wicket << 8 | extra << 16 | (ball.non_striker_out as i64) << 24
}

/// How many doubles `st_calculate_ball` reads, for the caller to check it's writing the same.
#[no_mangle]
pub extern "C" fn st_delivery_fields() -> usize {
    DELIVERY_FIELDS
}

/// A calculator that draws what Java's default generator draws from this seed. It's the caller's until it's given
/// to `st_calculator_free`.
#[no_mangle]
pub extern "C" fn st_calculator_new(seed: i64) -> *mut Calculator {
    Box::into_raw(Box::new(Calculator { random: Mutex::new(L32X64MixRandom::new(seed)) }))
}

/// # Safety
/// `calculator` must have come from `st_calculator_new` and not have been freed, and mustn't be used again.
#[no_mangle]
pub unsafe extern "C" fn st_calculator_free(calculator: *mut Calculator) {
    if !calculator.is_null() {
        drop(Box::from_raw(calculator));
    }
}

/// Decides one ball: `AttributeBasedBallCalculator.calculateBall`.
///
/// # Safety
/// `calculator` must be a live one from `st_calculator_new`, and `fields` must point at `count` doubles.
#[no_mangle]
pub unsafe extern "C" fn st_calculate_ball(calculator: *const Calculator, fields: *const f64, count: usize) -> i64 {
    if calculator.is_null() || fields.is_null() || count != DELIVERY_FIELDS {
        return FAILED;
    }
    let calculator = &*calculator;
    let fields = std::slice::from_raw_parts(fields, count);
    catch_unwind(AssertUnwindSafe(|| {
        let delivery = delivery(fields);
        // A panic while drawing leaves the generator usable, so a poisoned lock is no reason to stop
        let mut random = calculator.random.lock().unwrap_or_else(|poisoned| poisoned.into_inner());
        packed(&calculate_full(&delivery, &mut *random))
    }))
    .unwrap_or(FAILED)
}

/// How many doubles come before the balls of a match's position, for the caller to check it's writing the same.
const POSITION_FIELDS: usize = 36 + 5 + 7 * MOST_FEATURES + 2 * TEAM_SIZE * PLAYER_FIELDS;

/// Ten for the batting, thirteen for the bowling, five for the fielding, and the form, whether they keep, their role in
/// the order and its strength, their tiredness from the spell and the match, and the four parts of their mood.
const PLAYER_FIELDS: usize = 39;

#[no_mangle]
pub extern "C" fn st_position_fields() -> usize {
    POSITION_FIELDS
}

fn side(f: &mut Fields) -> Side {
    let mut form = [0; TEAM_SIZE];
    let mut tiredness = [Tiredness::default(); TEAM_SIZE];
    let mut moods = [Mood::default(); TEAM_SIZE];
    let mut variation = [0; TEAM_SIZE];
    let players = (0..TEAM_SIZE)
        .map(|i| {
            let batting = f.batting();
            let bowling = f.bowling();
            let fielding = Fielding {
                fielding: f.int(),
                keeping: f.int(),
                speed: f.int(),
                close_catching: f.int(),
                throwing: f.int(),
            };
            form[i] = f.int();
            let keeper = f.flag();
            let role = f.maybe();
            let strength = f.int();
            tiredness[i] = Tiredness { spell: f.double(), workload: f.double() };
            moods[i] =
                Mood { batting: f.double(), bowling: f.double(), nerves: f.double(), confidence: f.double() };
            variation[i] = f.int();
            let preference = role.map(|role| Preference { role, strength });
            Player { name: String::new(), batting, bowling, keeper, fielding, preference }
        })
        .collect();
    Side { team: Team::new("", players), form, tiredness, moods, variation }
}

/// The rough by end and side, how many features there are, then each with how many balls have shown it, and nothing
/// after the last of them.
fn pitch_as_it_is(f: &mut Fields) -> (Vec<Feature>, Wear) {
    let mut wear = Wear { rough: [f.doubles(), f.doubles()], ..Wear::default() };
    let count = f.int() as usize;
    let mut features: Vec<Feature> = Vec::with_capacity(MOST_FEATURES);
    for shown in wear.shown.iter_mut() {
        features.push(Feature {
            kind: f.one_of(&[FeatureKind::Crack, FeatureKind::LowPatch, FeatureKind::HighSpot]),
            end: f.int() as usize,
            from_stumps_m: f.double(),
            line_cm: f.double(),
            length_m: f.double(),
            width_cm: f.double(),
        });
        *shown = f.int() as u8;
    }
    features.truncate(count);
    (features, wear)
}

/// A ball already bowled, from a number with a few bits for each part of it.
fn past_ball(packed: f64) -> PastBall {
    let mut left = packed as u64;
    let mut take = |bits: u32| {
        let value = left & ((1 << bits) - 1);
        left >>= bits;
        value as usize
    };
    const WICKETS: [WicketType; 10] = [
        WicketType::Bowled,
        WicketType::Caught,
        WicketType::Lbw,
        WicketType::RunOut,
        WicketType::Stumped,
        WicketType::RetiredOut,
        WicketType::HitTheBallTwice,
        WicketType::HitWicket,
        WicketType::ObstructingTheField,
        WicketType::TimedOut,
    ];
    const EXTRAS: [Extra; 4] = [Extra::Wide, Extra::NoBall, Extra::Bye, Extra::LegBye];
    let runs = take(6) as i32;
    let wicket = take(4).checked_sub(1).map(|i| WICKETS[i]);
    let extra = take(3).checked_sub(1).map(|i| EXTRAS[i]);
    let non_striker_out = take(1) == 1;
    PastBall {
        striker: take(4),
        non_striker: take(4),
        bowler: take(4),
        over: take(12) as i32,
        ball: Ball { runs, wicket, extra, non_striker_out, missed: false },
    }
}

fn position(fields: &[f64]) -> Position {
    let mut f = Fields { fields, next: 0 };
    let match_type = f.one_of(&MatchType::ALL);
    let category = f.one_of(&[Category::Men, Category::Women]);
    let follow_on_lead = f.int();
    let (fresh, worn) = (f.pitch(), f.pitch());
    let pitch_type = f.one_of(&[PitchType::Balanced, PitchType::GreenSeamer, PitchType::Dustbowl, PitchType::Road]);
    let (features, wear) = pitch_as_it_is(&mut f);
    let wind = Wind { mph: f.double(), towards: f.int() };
    let sky = f.sky();
    let weather = Weather { sky, dew: f.flag() };
    let later_weather = Weather { sky, dew: f.flag() };
    let mut position = Position {
        match_type,
        category,
        follow_on_lead,
        fresh,
        worn,
        pitch_type,
        features,
        wear,
        wind,
        weather,
        later_weather,
        rain_a_day: f.double(),
        home: f.maybe().map(|side| side as usize),
        ground: f.doubles(),
        elapsed: f.int(),
        inningses: f.int(),
        runs: [f.int(), f.int()],
        batting: f.int() as usize,
        complete: f.flag(),
        current_runs: f.int(),
        overs: f.int(),
        max_overs: f.int(),
        target: f.maybe(),
        next_max_overs: f.int(),
        next_target: f.maybe(),
        reviews_lost: [f.int(), f.int()],
        striker: f.maybe().map(|batter| batter as usize),
        non_striker: f.maybe().map(|batter| batter as usize),
        sides: [side(&mut f), side(&mut f)],
        balls: Vec::new(),
    };
    assert_eq!(f.next, POSITION_FIELDS, "a position's fields were all read");
    position.balls = fields[POSITION_FIELDS..].iter().map(|&ball| past_ball(ball)).collect();
    position
}

/// Plays a match out `runs` times from where it stands (`playout::chances`), and puts what came of them in `tally`: the
/// matches side 0 won, that nobody did and that it lost, then the runs, wickets and balls played to find out.
///
/// `factors` are the wicket, scoring, boundary and six factors to play with, or null for the format's own.
///
/// # Safety
/// `fields` must point at `count` doubles, `factors` at 4 unless it's null, and `tally` at room for 6 longs.
#[no_mangle]
pub unsafe extern "C" fn st_chances(
    fields: *const f64,
    count: usize,
    factors: *const f64,
    seed: i64,
    runs: usize,
    threads: usize,
    tally: *mut i64,
) -> i64 {
    // The balls of the innings follow the position's own fields, so there may be more of them but never fewer
    if fields.is_null() || tally.is_null() || count < POSITION_FIELDS || runs == 0 {
        return FAILED;
    }
    let fields = std::slice::from_raw_parts(fields, count);
    let factors = (!factors.is_null()).then(|| std::slice::from_raw_parts(factors, 4));
    let tally = std::slice::from_raw_parts_mut(tally, 6);
    catch_unwind(AssertUnwindSafe(|| {
        let position = position(fields);
        let tuning = factors.map_or_else(
            || playout::tuning(&position.match_type),
            |f| Tuning { wicket: f[0], scoring: f[1], boundary: f[2], six: f[3] },
        );
        let found = chances(&position, tuning, seed, runs, threads_for(threads));
        tally.copy_from_slice(&[found.won, found.drawn, found.lost, found.runs, found.wickets, found.balls]);
        0
    }))
    .unwrap_or(FAILED)
}

#[cfg(test)]
mod tests {
    use super::*;

    /// A ball at an average batter from an average seamer with nothing else going on, as the Java writes one.
    fn plain_delivery() -> [f64; DELIVERY_FIELDS] {
        let mut fields = [0.0; DELIVERY_FIELDS];
        let mut next = 0;
        let mut put = |values: &[f64]| {
            fields[next..next + values.len()].copy_from_slice(values);
            next += values.len();
        };
        // The format, category, approach and phase
        put(&[0.0, 0.0, 1.0, 3.0]);
        // The batter and their form, the bowler and theirs, and the partner
        put(&[70.0, 70.0, 70.0, 70.0, 70.0, 0.0, 70.0, 70.0, 70.0, 70.0, 0.0]);
        put(&[70.0, 0.0, 1.0, 82.0, 70.0, 70.0, 70.0, 70.0, 70.0, 70.0, 70.0, 70.0, 70.0, 0.0]);
        put(&[70.0, 70.0]);
        // A midway pitch, a new batter and no pressure or nerves
        put(&[40.0, 45.0, 35.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0]);
        // The ball, the bowler's tiredness, the keeper, a cloudy sky without dew, the arms and no farming
        put(&[15.0, 0.0, 70.0, 1.0, 0.0, 0.0, 0.0]);
        // A landing that isn't modelled, and no set-up
        put(&[0.0, 0.0, 0.0, 1.0, 0.0, 1.0, 1.0, 1.0, 0.0, 0.0, 0.0]);
        // The reading, no free hit, no confidence or captains, the standard field at the reference ground
        put(&[1.0, 1.0, 1.0, 0.0, 0.0, 0.0, 0.0, 0.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 0.0, 0.0]);
        // No wind, wear or pink ball, a batter who doesn't mind where they bat, a stock ball and an orthodox shot
        put(&[0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0]);
        assert_eq!(next, DELIVERY_FIELDS);
        fields
    }

    #[test]
    fn decides_balls_and_refuses_what_it_cannot_read() {
        let fields = plain_delivery();
        let calculator = st_calculator_new(1);
        let again = st_calculator_new(1);
        unsafe {
            let mut wickets = 0;
            let mut runs = 0;
            for _ in 0..20_000 {
                let ball = st_calculate_ball(calculator, fields.as_ptr(), fields.len());
                assert_ne!(ball, FAILED);
                // The same seed decides the same balls
                assert_eq!(ball, st_calculate_ball(again, fields.as_ptr(), fields.len()));
                wickets += (ball >> 8 & 0xff != 0) as i32;
                runs += ball & 0xff;
            }
            // A batter who has just come in, every ball, gets out about twice as often as a Test's one in 60 or so
            assert!((400..800).contains(&wickets), "{wickets} wickets");
            assert!((6_000..14_000).contains(&runs), "{runs} runs");

            assert_eq!(st_calculate_ball(calculator, fields.as_ptr(), fields.len() - 1), FAILED);
            assert_eq!(st_calculate_ball(std::ptr::null(), fields.as_ptr(), fields.len()), FAILED);
            // A style there isn't panics inside, which comes back as a refusal and leaves the calculator working
            let mut wrong = fields;
            wrong[17] = 9.0;
            assert_eq!(st_calculate_ball(calculator, wrong.as_ptr(), wrong.len()), FAILED);
            assert_ne!(st_calculate_ball(calculator, fields.as_ptr(), fields.len()), FAILED);
            st_calculator_free(calculator);
            st_calculator_free(again);
        }
    }

    #[test]
    fn refuses_a_position_it_cannot_read() {
        let mut fields = vec![0.0; POSITION_FIELDS];
        let mut tally = [0i64; 6];
        let mut found = |fields: *const f64, count: usize, runs: usize| unsafe {
            st_chances(fields, count, std::ptr::null(), 1, runs, 1, tally.as_mut_ptr())
        };
        assert_eq!(found(std::ptr::null(), POSITION_FIELDS, 1), FAILED);
        assert_eq!(found(fields.as_ptr(), POSITION_FIELDS - 1, 1), FAILED);
        assert_eq!(found(fields.as_ptr(), POSITION_FIELDS, 0), FAILED);
        // A format there isn't panics inside, which comes back as a refusal
        fields[0] = 99.0;
        assert_eq!(found(fields.as_ptr(), POSITION_FIELDS, 1), FAILED);
        assert_eq!(tally, [0; 6]);
    }

    #[test]
    fn never_plays_on_more_threads_than_there_are_cores() {
        let cores = std::thread::available_parallelism().map_or(1, |cores| cores.get());
        assert_eq!(threads_for(0), 1);
        assert_eq!(threads_for(1), 1);
        assert_eq!(threads_for(usize::MAX), cores);
    }
}
