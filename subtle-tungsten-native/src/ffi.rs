//! The ball calculator as a C library, for the Java engine to call in place of its own
//! (`NativeBallCalculator`, through `java.lang.foreign`).
//!
//! A delivery crosses as a row of doubles, read here in the order the Java writes them, so the two must be
//! changed together: `st_delivery_fields` says how many this side expects, and the Java checks it when it loads the
//! library. A panic never crosses: it comes back as `FAILED`.

use crate::ball::{calculate_full, Ball, BatterState, Farming, FullDelivery, KeeperStance, Pressure, Unorthodox, WideCall};
use crate::java_random::L32X64MixRandom;
use crate::model::*;
use std::panic::{catch_unwind, AssertUnwindSafe};
use std::sync::Mutex;

/// What `st_calculate_ball` returns when it couldn't decide the ball.
const FAILED: i64 = -1;

/// How many doubles a delivery is.
const DELIVERY_FIELDS: usize = 92;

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
    let batting = Batting {
        overall: f.int(),
        seam: f.int(),
        spin: f.int(),
        aggressive: f.int(),
        defensive: f.int(),
        hand: f.hand(),
        running: f.int(),
        power: f.int(),
        short_ball: f.int(),
        composure: f.int(),
    };
    let batter_form = f.int();
    let bowling = Bowling {
        overall: f.int(),
        arm: f.hand(),
        style: f.one_of(&[
            Style::Fast,
            Style::FastMedium,
            Style::MediumFast,
            Style::Medium,
            Style::FingerSpin,
            Style::WristSpin,
        ]),
        speed: f.int(),
        accuracy: f.int(),
        movement: f.int(),
        stamina: f.int(),
        death: f.int(),
        swing: f.int(),
        seam: f.int(),
        bounce: f.int(),
        flight: f.int(),
        composure: f.int(),
    };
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
        surface: Pitch { seam_movement: f.int(), uneven_bounce: f.int(), spin: f.int() },
        batter_state: BatterState { balls_faced: f.int(), balls_since_break: f.int(), runs: f.int() },
        pressure: Pressure { dot_balls: f.int(), partnership_balls: f.int(), quick_wickets: f.int() },
        nerves: f.double(),
        ball_age: f.int(),
        fatigue: f.double(),
        keeping: f.int(),
        weather: Weather { sky: f.one_of(&[Sky::Clear, Sky::Cloudy, Sky::Overcast]), dew: f.flag() },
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
}
