//! One ball: the Java engine's `AttributeBasedBallCalculator` and the odds tables it reads (`BallOdds`, `RunOdds`,
//! `ExtraOdds`, `Temperament`, `PressureOdds`, `Approach`, `DismissalMix`, `Running`), for a ball whose landing
//! isn't modelled, bowled to the standard field at the reference ground with no captains and nothing carried from
//! earlier matches.
//!
//! Every sum and product is written in the order the Java evaluates it, and every constant as the Java writes it
//! (`1.9 - 1.0`, not `0.9`), since a seeded innings only matches the Java's if each double does to the last bit.

use crate::innings::{Mood, Tuning};
use crate::landing::Landed;
use crate::java_random::JavaRandom;
use crate::model::*;

/// `BallOdds.NEUTRAL_EDGE`.
const NEUTRAL_EDGE: f64 = -3.0;

pub const NEW_BALL_OVERS: i32 = 15;
const NEW_BALL_RATING: f64 = 10.0;
const SOFT_BALL_RATING: f64 = 4.0;
const SOFT_BALL_OVERS: i32 = 10;
pub const REVERSE_SWING_FROM: i32 = 40;
const REVERSE_SWING_RATING: f64 = 6.0;
const REVERSE_SWING_BUILDS_OVER: i32 = 20;
const LOOKING_FOR_ONE: f64 = 1.25;

/// `Math.clamp(double, double, double)`.
#[inline]
pub fn clamp(value: f64, min: f64, max: f64) -> f64 {
    if value < min {
        min
    } else if value > max {
        max
    } else {
        value
    }
}

/// The factors a batter's approach multiplies the odds by (`Approach`).
#[derive(Clone, Copy, Debug)]
struct Approach {
    wicket: f64,
    scoring: f64,
    boundary: f64,
    six: f64,
}

impl Approach {
    const fn of(wicket: f64, scoring: f64, boundary: f64) -> Approach {
        Approach { wicket, scoring, boundary, six: 1.0 }
    }

    const NEUTRAL: Approach = Approach::of(1.0, 1.0, 1.0);

    #[inline]
    fn with_field(self, field: Approach) -> Approach {
        Approach {
            wicket: self.wicket,
            scoring: self.scoring * field.scoring,
            boundary: self.boundary * field.boundary,
            six: self.six * field.six,
        }
    }

    fn told(aggression: Aggression, batting: &Batting) -> Approach {
        let ability = if aggression == Aggression::Defend { batting.defensive } else { batting.aggressive };
        let skill = clamp(ability as f64 / 100.0, 0.0, 1.0);
        match aggression {
            Aggression::Attack => Approach::of(1.8 - 0.6 * skill, 1.1 + 0.15 * skill, 1.3 + 0.5 * skill),
            Aggression::Neutral => Approach::NEUTRAL,
            Aggression::Defend => Approach::of(0.8 - 0.3 * skill, 0.6 + 0.2 * skill, 0.5 + 0.3 * skill),
        }
    }

    fn in_phase(phase: Phase) -> Approach {
        match phase {
            Phase::Powerplay => Approach::of(0.85, 1.05, 1.3),
            Phase::MiddleOvers => Approach::of(1.0, 0.98, 0.9),
            Phase::DeathOvers => Approach::of(1.65, 1.0, 1.0),
            Phase::None => Approach::NEUTRAL,
        }
    }

    fn power(batting: &Batting) -> Approach {
        let gap = (batting.power - batting.overall).clamp(-40, 40) as f64;
        Approach::of(1.0, 1.0 - gap * 0.003, 1.0 + gap * 0.01)
    }
}

/// `RunOdds`.
#[derive(Clone, Copy, Debug)]
struct RunOdds {
    scoring_one_in: f64,
    out_of: i32,
    six_below: i32,
    four_below: i32,
    three_below: i32,
    two_below: i32,
}

const MOST_SIX_SHARE: f64 = 0.75;

impl RunOdds {
    #[inline]
    /// `skill` is how many times as many balls the batter scores off for their edge over the bowler:
    /// `clamp(1 + edge / 200, 0.7, 1.3)`.
    fn runs<R: JavaRandom>(&self, random: &mut R, skill: f64, approach: Approach, running: f64) -> i32 {
        if random.next_double() >= skill * approach.scoring / self.scoring_one_in {
            return 0;
        }
        let decider = if approach.boundary == 1.0 {
            random.next_below(self.out_of) as f64
        } else {
            self.boundary_weighted(random, approach.boundary)
        };
        let four_below = self.four_below as f64;
        if decider < self.six_below(approach.six) {
            6
        } else if decider < four_below {
            4
        } else if decider < four_below + (self.three_below - self.four_below) as f64 * running {
            3
        } else if decider < four_below + (self.two_below - self.four_below) as f64 * running {
            2
        } else {
            1
        }
    }

    #[inline]
    fn six_below(&self, six_factor: f64) -> f64 {
        let six_below = self.six_below as f64;
        if six_factor == 1.0 {
            six_below
        } else if six_factor < 1.0 {
            six_below * six_factor
        } else {
            six_below.max((six_below * six_factor).min(self.four_below as f64 * MOST_SIX_SHARE))
        }
    }

    #[inline]
    fn boundary_weighted<R: JavaRandom>(&self, random: &mut R, factor: f64) -> f64 {
        let boundaries = self.four_below as f64;
        let decider = random.next_double() * (boundaries * factor + self.out_of as f64 - boundaries);
        if decider < boundaries * factor {
            decider / factor
        } else {
            decider - boundaries * (factor - 1.0)
        }
    }
}

/// `DismissalMix`: how many rolls out of the 99 common ones give each dismissal, the rest being caught.
#[derive(Clone, Copy, Debug)]
struct DismissalMix {
    bowled: f64,
    lbw: f64,
    stumped: f64,
    run_out: f64,
}

const COMMON_ROLLS: f64 = 99.0;
const LEAST_CAUGHT_ROLLS: f64 = 5.0;

/// `AttributeBasedBallCalculator.aggression(MatchType)`.
#[inline]
fn shot_making(tempo: Tempo) -> f64 {
    match tempo {
        Tempo::Long => 0.2,
        Tempo::OneDay => 0.5,
        Tempo::Twenty20 => 0.8,
    }
}

impl DismissalMix {
    #[inline]
    fn scaled(self, bowled: f64, lbw: f64, stumped: f64, run_out: f64) -> DismissalMix {
        DismissalMix {
            bowled: self.bowled * bowled,
            lbw: self.lbw * lbw,
            stumped: self.stumped * stumped,
            run_out: self.run_out * run_out,
        }
    }

    fn of(
        style: Style,
        aggression: Aggression,
        pitch: &Pitch,
        tempo: Tempo,
        ball_age: i32,
        stance: KeeperStance,
    ) -> DismissalMix {
        let mut mix = match style {
            Style::Fast | Style::FastMedium => DismissalMix { bowled: 21.0, lbw: 16.0, stumped: 0.0, run_out: 3.0 },
            Style::MediumFast => DismissalMix { bowled: 19.0, lbw: 16.0, stumped: 0.0, run_out: 3.0 },
            Style::Medium => DismissalMix { bowled: 17.0, lbw: 16.0, stumped: 1.0, run_out: 3.0 },
            Style::FingerSpin => DismissalMix { bowled: 12.0, lbw: 18.0, stumped: 6.0, run_out: 3.0 },
            Style::WristSpin => DismissalMix { bowled: 11.0, lbw: 17.0, stumped: 8.0, run_out: 3.0 },
        };
        if !style.is_spin() && stance != KeeperStance::Usual {
            // Standing up to a seamer brings the stumping in, and standing back takes away a medium pacer's
            mix.stumped = if stance == KeeperStance::Up { 3.0 } else { 0.0 };
        }
        let mix = match aggression {
            Aggression::Attack => mix.scaled(0.85, 0.75, 1.5, 1.5),
            Aggression::Neutral => mix,
            Aggression::Defend => mix.scaled(1.2, 1.3, 0.5, 0.75),
        };
        let shots = shot_making(tempo) - shot_making(Tempo::Long);
        let mix = mix.scaled(1.0, 1.0 - shots * 0.8, 1.0, 1.0);
        let mut beaten = 1.0 + (pitch.uneven_bounce - Pitch::MIDWAY.uneven_bounce) as f64 * 0.006;
        if style.is_spin() {
            beaten *= 1.0 + (pitch.spin - Pitch::MIDWAY.spin) as f64 * 0.004;
        } else {
            beaten *= 1.0 - (pitch.seam_movement - Pitch::MIDWAY.seam_movement) as f64 * 0.004;
            beaten *= 1.0 - 0.25 * clamp(1.0 - ball_age as f64 / NEW_BALL_OVERS as f64, 0.0, 1.0);
            if style == Style::Fast || style == Style::FastMedium {
                beaten *= 1.0
                    + 0.15 * clamp((ball_age - REVERSE_SWING_FROM) as f64 / REVERSE_SWING_BUILDS_OVER as f64, 0.0, 1.0);
            }
        }
        mix.scaled(beaten, beaten, 1.0, 1.0)
    }

    /// `shifted`, for the women's game.
    fn shifted(self, shift: &[f64; 4]) -> DismissalMix {
        let moved = self.scaled(shift[0], shift[1], shift[2], shift[3]);
        let claimed = moved.bowled + moved.lbw + moved.stumped + moved.run_out;
        let most = COMMON_ROLLS - LEAST_CAUGHT_ROLLS;
        if claimed <= most {
            return moved;
        }
        let share = most / claimed;
        moved.scaled(share, share, share, share)
    }

    /// `landed`: the mix once where the ball landed has had its say, which leaves room for the catches.
    fn landed(self, bowled: f64, lbw: f64, stumped: f64) -> DismissalMix {
        let landed = self.scaled(bowled, lbw, stumped, 1.0);
        let claimed = landed.bowled + landed.lbw + landed.stumped;
        let most = COMMON_ROLLS - self.run_out - LEAST_CAUGHT_ROLLS;
        if claimed <= most {
            return landed;
        }
        let share = most / claimed;
        landed.scaled(share, share, share, 1.0)
    }

    /// `landed(1, 1, 1)`, which a neutral landing still passes the mix through.
    fn landed_neutrally(self) -> DismissalMix {
        self.landed(1.0, 1.0, 1.0)
    }

    #[inline]
    fn wickets_with_run_outs(&self, run_out_by: f64) -> f64 {
        1.0 + self.run_out * (run_out_by - 1.0) / COMMON_ROLLS
    }

    fn with_run_outs(self, run_out_by: f64) -> DismissalMix {
        if run_out_by == 1.0 {
            return self;
        }
        let share = 1.0 / self.wickets_with_run_outs(run_out_by);
        self.scaled(share, share, share, run_out_by * share)
    }

    fn with_fewer_catches(self, wickets: f64) -> DismissalMix {
        if wickets >= 1.0 {
            return self;
        }
        let others = self.bowled + self.lbw + self.stumped + self.run_out;
        let share = (1.0 / wickets).min(1.0_f64.max((COMMON_ROLLS - LEAST_CAUGHT_ROLLS) / others));
        self.scaled(share, share, share, share)
    }

    fn caught(&self) -> f64 {
        COMMON_ROLLS - self.bowled - self.lbw - self.stumped - self.run_out
    }

    fn pick(&self, roll: i32) -> WicketType {
        let roll = roll as f64;
        let mut bound = self.bowled;
        if roll < bound {
            return WicketType::Bowled;
        }
        bound += self.lbw;
        if roll < bound {
            return WicketType::Lbw;
        }
        bound += self.caught();
        if roll < bound {
            return WicketType::Caught;
        }
        bound += self.stumped;
        if roll < bound {
            return WicketType::Stumped;
        }
        WicketType::RunOut
    }
}

/// A format's tables (`BallOdds`), with its `Temperament`, `ExtraOdds` and `PressureOdds` laid flat.
#[derive(Clone, Copy, Debug)]
pub struct BallOdds {
    balls_per_wicket: f64,
    run_odds: RunOdds,
    set_wicket_factor: f64,
    set_scoring_factor: f64,
    wide: f64,
    no_ball: f64,
    bye: f64,
    leg_bye: f64,
    pub usual_dot_balls: i32,
    pub settled_balls: i32,
    dismissal_shift: Option<[f64; 4]>,
}

#[allow(clippy::too_many_arguments)]
const fn odds(
    balls_per_wicket: f64,
    run_odds: (f64, i32, i32, i32, i32, i32),
    temperament: (f64, f64),
    extras: (f64, f64, f64, f64),
    pressure: (i32, i32),
    dismissal_shift: Option<[f64; 4]>,
) -> BallOdds {
    BallOdds {
        balls_per_wicket,
        run_odds: RunOdds {
            scoring_one_in: run_odds.0,
            out_of: run_odds.1,
            six_below: run_odds.2,
            four_below: run_odds.3,
            three_below: run_odds.4,
            two_below: run_odds.5,
        },
        set_wicket_factor: temperament.0,
        set_scoring_factor: temperament.1,
        wide: extras.0,
        no_ball: extras.1,
        bye: extras.2,
        leg_bye: extras.3,
        usual_dot_balls: pressure.0,
        settled_balls: pressure.1,
        dismissal_shift,
    }
}

const LONG_EXTRAS: (f64, f64, f64, f64) = (0.004, 0.006, 0.003, 0.006);
const ONE_DAY_EXTRAS: (f64, f64, f64, f64) = (0.025, 0.004, 0.002, 0.012);
const TWENTY20_EXTRAS: (f64, f64, f64, f64) = (0.035, 0.005, 0.002, 0.012);

static TEST: BallOdds = odds(57.0, (4.0, 118, 2, 32, 34, 54), (0.855, 1.05), LONG_EXTRAS, (8, 60), None);
static FIFTY_OVER: BallOdds = odds(34.0, (2.0, 150, 5, 30, 33, 55), (0.77, 1.05), ONE_DAY_EXTRAS, (4, 36), None);
static TWENTY_OVER: BallOdds = odds(18.0, (2.0, 80, 8, 25, 27, 38), (0.66, 1.11), TWENTY20_EXTRAS, (3, 18), None);
static WOMEN_FOUR_DAY: BallOdds =
    odds(54.0, (4.2, 236, 2, 64, 68, 108), (0.855, 1.05), LONG_EXTRAS, (8, 60), Some([1.3, 1.2, 0.5, 1.0]));
static WOMEN_FIFTY_OVER: BallOdds =
    odds(32.0, (2.3, 300, 3, 57, 64, 114), (0.77, 1.05), ONE_DAY_EXTRAS, (4, 36), Some([1.3, 1.1, 2.0, 2.5]));
static WOMEN_TWENTY_OVER: BallOdds =
    odds(17.0, (1.93, 160, 4, 38, 42, 66), (0.66, 1.11), TWENTY20_EXTRAS, (3, 18), Some([1.45, 1.1, 2.0, 2.5]));

impl BallOdds {
    pub fn of(tempo: Tempo, category: Category) -> &'static BallOdds {
        match (category, tempo) {
            (Category::Men, Tempo::Long) => &TEST,
            (Category::Men, Tempo::OneDay) => &FIFTY_OVER,
            (Category::Men, Tempo::Twenty20) => &TWENTY_OVER,
            (Category::Women, Tempo::Long) => &WOMEN_FOUR_DAY,
            (Category::Women, Tempo::OneDay) => &WOMEN_FIFTY_OVER,
            (Category::Women, Tempo::Twenty20) => &WOMEN_TWENTY_OVER,
        }
    }
}

/// Where the batter's innings has got to (`BatterState`).
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
pub struct BatterState {
    pub balls_faced: i32,
    pub balls_since_break: i32,
    pub runs: i32,
}

/// The dot balls in a row, the partnership's length and the wickets that have just fallen (`Pressure`).
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
pub struct Pressure {
    pub dot_balls: i32,
    pub partnership_balls: i32,
    pub quick_wickets: i32,
}

/// Faced balls without a wicket after which the last ones no longer count as having fallen quickly.
const QUICK_BALLS: i32 = 18;

impl Pressure {
    #[inline]
    pub fn after(self, ball: &Ball) -> Pressure {
        let dot_balls = if ball.runs > 0 { 0 } else { self.dot_balls + 1 };
        if ball.wicket.is_some() {
            return Pressure {
                dot_balls,
                partnership_balls: 0,
                quick_wickets: if self.quick_wickets > 0 { self.quick_wickets + 1 } else { 1 },
            };
        }
        let partnership_balls = self.partnership_balls + ball.faced() as i32;
        Pressure {
            dot_balls,
            partnership_balls,
            quick_wickets: if partnership_balls >= QUICK_BALLS { 0 } else { self.quick_wickets },
        }
    }
}

/// How a batter runs to keep the strike from a tailender (`Farming`).
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Farming {
    None,
    RefuseSingles,
    LookForOne,
}

/// `StrikeFarming.decide`, for a side that isn't chasing.
#[inline]
pub fn farming(striker: &Batting, balls_faced: i32, partner: &Batting, legal_balls: i32) -> Farming {
    if !striker.rated() || balls_faced < 30 || partner.overall > 45 || striker.overall - partner.overall < 25 {
        return Farming::None;
    }
    if legal_balls < 4 {
        Farming::RefuseSingles
    } else {
        Farming::LookForOne
    }
}

/// What came of a ball (`BallResult`), before the fielders and the umpire have had their say.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Ball {
    pub runs: i32,
    pub wicket: Option<WicketType>,
    pub extra: Option<Extra>,
    pub non_striker_out: bool,
    /// Whether a fielder put down a catch or missed a stumping off it.
    pub missed: bool,
}

impl Ball {
    #[inline]
    const fn runs(runs: i32) -> Ball {
        Ball { runs, wicket: None, extra: None, non_striker_out: false, missed: false }
    }

    #[inline]
    pub const fn out(wicket: WicketType) -> Ball {
        Ball { runs: 0, wicket: Some(wicket), extra: None, non_striker_out: false, missed: false }
    }

    pub const DOT: Ball = Ball::runs(0);

    #[inline]
    pub fn is_legal(&self) -> bool {
        !matches!(self.extra, Some(Extra::Wide | Extra::NoBall))
    }

    #[inline]
    pub fn faced(&self) -> bool {
        self.extra != Some(Extra::Wide)
    }

    #[inline]
    pub fn batter_runs(&self) -> i32 {
        match self.extra {
            None => self.runs,
            Some(Extra::NoBall) => self.runs - 1,
            Some(_) => 0,
        }
    }

    /// The runs the batters ran, which decide who is on strike next.
    #[inline]
    pub fn runs_run(&self) -> i32 {
        if self.is_legal() {
            self.runs
        } else {
            self.runs - 1
        }
    }
}

/// What every ball of an over is told (`OverCalculator.Conditions`, and the bowler), less what the neutral
/// simulation never varies.
#[derive(Clone, Copy)]
pub struct OverConditions<'a> {
    pub bowler: &'a Player,
    /// The rating points the bowler is up or down for the match.
    pub bowler_form: i32,
    pub tempo: Tempo,
    pub category: Category,
    pub aggression: Aggression,
    pub pitch: Pitch,
    pub ball_age: i32,
    pub fatigue: f64,
    pub keeping: i32,
    pub weather: Weather,
    pub phase: Phase,
    pub arm: f64,
}

/// `movementFactor`.
#[inline]
pub fn movement_factor(bowling: &Bowling) -> f64 {
    craft_factor(bowling.movement, bowling)
}

#[inline]
fn craft_factor(movement: i32, bowling: &Bowling) -> f64 {
    clamp(1.0 + (movement - bowling.overall) as f64 / 50.0, 0.0, 2.0)
}

/// `BowlerCraft.swingFactor`.
#[inline]
pub fn swing_factor(bowling: &Bowling) -> f64 {
    craft_factor(bowling.swing, bowling)
}

/// `BowlerCraft.seamFactor`.
#[inline]
pub fn seam_factor(bowling: &Bowling) -> f64 {
    craft_factor(bowling.seam, bowling)
}

/// `BowlerCraft.bounceEdge`.
#[inline]
fn bounce_edge(bowling: &Bowling, category: Category) -> f64 {
    let gap = bowling.bounce - bowling.overall;
    if gap == 0 {
        0.0
    } else {
        gap as f64 * 0.25 * short_ball_threat(bowling, category)
    }
}

/// `BowlerCraft.flightEdge`.
#[inline]
fn flight_edge(bowling: &Bowling) -> f64 {
    (bowling.flight - bowling.overall) as f64 * 0.5
}

/// `BowlerCraft.squeeze`: how many times their usual pressure the bowler's dot balls build.
#[inline]
fn squeeze(bowling: &Bowling) -> f64 {
    clamp(1.0 + (bowling.composure - bowling.overall) as f64 / 20.0, 0.0, 2.0)
}

/// `ballAgeRating`.
#[inline]
pub fn ball_age_rating(style: Style, ball_age: i32) -> f64 {
    let new_ball = NEW_BALL_RATING * clamp(1.0 - ball_age as f64 / NEW_BALL_OVERS as f64, 0.0, 1.0);
    let soft = SOFT_BALL_RATING * clamp((ball_age - NEW_BALL_OVERS) as f64 / SOFT_BALL_OVERS as f64, 0.0, 1.0);
    if style != Style::Fast && style != Style::FastMedium {
        return new_ball - soft;
    }
    new_ball - soft
        + REVERSE_SWING_RATING
            * clamp((ball_age - REVERSE_SWING_FROM) as f64 / REVERSE_SWING_BUILDS_OVER as f64, 0.0, 1.0)
}

/// `BallWear.of`: the rating points a multi-day ball gives a spinner, and what it multiplies boundaries by.
pub fn ball_wear(ball_age: i32) -> (f64, f64) {
    let newness = clamp(1.0 - ball_age as f64 / NEW_BALL_OVERS as f64, 0.0, 1.0);
    let softness = clamp((ball_age - NEW_BALL_OVERS) as f64 / SOFT_BALL_OVERS as f64, 0.0, 1.0);
    let roughness = clamp((ball_age - REVERSE_SWING_FROM) as f64 / REVERSE_SWING_BUILDS_OVER as f64, 0.0, 1.0);
    (-8.0 * newness + 3.0 * roughness, 1.0 + 0.12 * newness - 0.015 * softness)
}

/// `weatherRating(BowlingAttributes, Weather)`.
#[inline]
pub fn weather_rating(bowling: &Bowling, weather: Weather) -> f64 {
    if bowling.style.is_spin() {
        return if weather.dew { -8.0 } else { 0.0 };
    }
    let sky = match weather.sky {
        Sky::Clear => -3.0,
        Sky::Cloudy => 0.0,
        Sky::Overcast => 6.0,
    };
    sky * swing_factor(bowling) + if weather.dew { -4.0 } else { 0.0 }
}

/// `shortBallEdge`.
#[inline]
pub fn short_ball_edge(batting: &Batting, bowling: &Bowling, category: Category) -> f64 {
    if bowling.style.is_spin() {
        return 0.0;
    }
    (batting.short_ball - batting.overall) as f64 * 0.5 * short_ball_threat(bowling, category)
}

/// `shortBallThreat`.
#[inline]
pub fn short_ball_threat(bowling: &Bowling, category: Category) -> f64 {
    clamp((bowling.speed_as_mens(category) - 75) as f64 / (90 - 75) as f64, 0.0, 1.0)
}

#[inline]
fn bowling_rating(bowling: &Bowling, pitch: &Pitch, hand: Hand, ball_age: i32, category: Category) -> f64 {
    let spin = bowling.style.is_spin();
    let rating = bowling.overall as f64
        + (bowling.speed - bowling.style.typical_speed(category)) as f64 * 0.5
        + (pitch.uneven_bounce - Pitch::MIDWAY.uneven_bounce) as f64 * if spin { 0.2 } else { 0.8 };
    if spin {
        let movement = movement_factor(bowling);
        return rating
            + movement * (pitch.spin - Pitch::MIDWAY.spin) as f64 * 0.4
            + movement * if bowling.turns_away_from(hand) { 5.0 } else { 0.0 };
    }
    rating
        + seam_factor(bowling) * (pitch.seam_movement - Pitch::MIDWAY.seam_movement) as f64 * 0.4
        + swing_factor(bowling) * ball_age_rating(bowling.style, ball_age)
}

/// `Temperament.calm`.
#[inline]
fn calm(batting: &Batting) -> f64 {
    clamp(1.0 - (batting.composure - batting.overall) as f64 / 20.0, 0.0, 2.0)
}

/// `Temperament.nerves`.
#[inline]
fn nerves(runs: i32) -> f64 {
    let past_hundreds = runs % 100;
    if past_hundreds >= 90 {
        1.0
    } else if (45..50).contains(&past_hundreds) {
        0.5
    } else {
        0.0
    }
}

/// `Running.runningGap`.
#[inline]
fn running_gap(striker: &Batting, non_striker: &Batting) -> f64 {
    (striker.running - striker.overall + non_striker.running - non_striker.overall) as f64 / 2.0
}

/// `AttributeBasedBallCalculator.calculateBall`, in three steps: what's the same for every ball of an over
/// (`OverOdds::of`), what's the same for every ball a batter faces in it with the same partner (`matchup`), and
/// the ball itself (`ball`). The Java works all three out for each ball, and gets the same numbers.
pub struct OverOdds<'a> {
    odds: &'static BallOdds,
    conditions: OverConditions<'a>,
    wide_below: f64,
    no_ball_below: f64,
    bye_below: f64,
    leg_bye_below: f64,
    mix: DismissalMix,
    field: Approach,
}

/// A batter against the over's bowler, with the partner whose running counts with theirs.
pub struct Matchup {
    survival_edge: f64,
    /// Without what the bowler's accuracy is worth, which a ball that lands somewhere has had already.
    scoring_edge: f64,
    survival_skill: f64,
    scoring_skill: f64,
    calm: f64,
    /// How much of their usual pressure the bowler's dot balls build.
    squeeze: f64,
    told: Approach,
    /// Whether a collapse unsettles the batter, which it only does one whose abilities are rated.
    collapses: bool,
    power_scoring: f64,
    boundary: f64,
    running: f64,
    /// What the pair's run outs multiply the chance of a wicket by.
    wickets_with_run_outs: f64,
    /// How a wicket falls once it has.
    mix: DismissalMix,
    six: f64,
    /// The batter's, which tells while they settle.
    confidence: f64,
}

impl Matchup {
    /// The same match-up at a ground and in a match that move the odds, to a batter in that mood.
    pub fn tuned(mut self, tuning: &Tuning, mood: &Mood) -> Matchup {
        self.confidence = mood.confidence;
        self.told.wicket *= tuning.wicket * (1.0 + mood.nerves * self.calm);
        self.told.scoring *= tuning.scoring;
        self.boundary *= tuning.boundary;
        self.six = tuning.six;
        self
    }
}

impl<'a> OverOdds<'a> {
    pub fn of(odds: &'static BallOdds, conditions: OverConditions<'a>) -> OverOdds<'a> {
        let c = &conditions;
        let bowling = &c.bowler.bowling;

        let mut mix = DismissalMix::of(bowling.style, c.aggression, &c.pitch, c.tempo, c.ball_age, KeeperStance::Usual);
        if let Some(shift) = &odds.dismissal_shift {
            mix = mix.shifted(shift);
        }
        let mix = mix.landed_neutrally();

        // ExtraOdds.extra
        let wayward = match bowling.style {
            Style::Fast => 1.3,
            Style::FastMedium => 1.15,
            _ => 1.0,
        } * clamp(1.0 - (bowling.accuracy - bowling.overall) as f64 / 50.0, 0.25, 2.0);
        let wide_below = odds.wide * wayward;
        let no_ball_below = wide_below + odds.no_ball * wayward;
        let bye_below = no_ball_below
            + odds.bye * ((100.0 - c.keeping.clamp(0, 100) as f64) / (100 - AVERAGE_FIELDING) as f64);
        let leg_bye_below = bye_below + odds.leg_bye;

        OverOdds {
            odds,
            conditions,
            wide_below,
            no_ball_below,
            bye_below,
            leg_bye_below,
            mix,
            field: Approach::in_phase(c.phase),
        }
    }

    /// What's the same for every ball `batter` faces in the over while `non_striker` is at the other end.
    ///
    /// `role_fit` is the rating points the batter is up or down for where they bat in the order (`PlayerMind.roleFit`).
    pub fn matchup(&self, batter: &Player, batter_form: i32, role_fit: f64, non_striker: &Player) -> Matchup {
        let c = &self.conditions;
        let batting = &batter.batting;
        let bowling = &c.bowler.bowling;
        let spin = bowling.style.is_spin();

        let death = if c.phase == Phase::DeathOvers { (bowling.death - bowling.overall) as f64 * 0.5 } else { 0.0 };
        let bowling_rating = bowling_rating(bowling, &c.pitch, batting.hand, c.ball_age, c.category)
            + weather_rating(bowling, c.weather)
            + c.bowler_form as f64
            - c.fatigue
            + death;
        let against_style = if spin { batting.spin } else { batting.seam } as f64;
        let approach =
            batting.defensive as f64 + (batting.aggressive - batting.defensive) as f64 * shot_making(c.tempo);

        let short_ball = short_ball_edge(batting, bowling, c.category);
        let form = batter_form as f64;
        let flight = flight_edge(bowling);
        let survival_edge = (against_style + approach) / 2.0 + form + role_fit
            - bowling_rating
            - (bowling.movement - bowling.overall) as f64 * 0.5
            - NEUTRAL_EDGE
            + short_ball
            - bounce_edge(bowling, c.category)
            - flight;
        let scoring_edge = (against_style + batting.aggressive as f64) / 2.0 + form + role_fit
            - bowling_rating
            - (bowling.accuracy - bowling.overall) as f64 * 0.5
            - NEUTRAL_EDGE
            + short_ball
            + flight * 0.5;

        let told = Approach::told(c.aggression, batting);
        let power = Approach::power(batting);

        let gap = running_gap(batting, &non_striker.batting);
        let running = clamp(1.0 + (gap - c.arm) / 50.0, 0.25, 2.0);
        let run_out_risk = clamp(1.0 - (gap - c.arm) / 50.0, 0.25, 2.0);

        Matchup {
            survival_edge,
            scoring_edge: scoring_edge + (bowling.accuracy - bowling.overall) as f64 * 0.5,
            survival_skill: clamp(1.0 - survival_edge / 100.0, 0.4, 2.0),
            scoring_skill: clamp(1.0 + scoring_edge / 200.0, 0.7, 1.3),
            calm: calm(batting),
            squeeze: squeeze(bowling),
            told,
            collapses: batting.rated(),
            power_scoring: power.scoring,
            boundary: told.boundary * self.field.boundary * power.boundary,
            running,
            wickets_with_run_outs: self.mix.wickets_with_run_outs(run_out_risk),
            mix: self.mix.with_run_outs(run_out_risk).with_fewer_catches(self.field.wicket),
            six: 1.0,
            confidence: 0.0,
        }
    }

    /// One ball of the over, to a batter whose innings and partnership have got to `state` and `pressure`.
    #[inline]
    pub fn ball<R: JavaRandom>(
        &self,
        m: &Matchup,
        state: &BatterState,
        pressure: &Pressure,
        farming: Farming,
        random: &mut R,
    ) -> Ball {
        self.landed_ball(m, state, pressure, farming, None, random)
    }

    /// The same for a ball that has landed somewhere, if it has.
    #[inline]
    pub fn landed_ball<R: JavaRandom>(
        &self,
        m: &Matchup,
        state: &BatterState,
        pressure: &Pressure,
        farming: Farming,
        landed: Option<&Landed>,
        random: &mut R,
    ) -> Ball {
        let odds = self.odds;
        let (survival_skill, scoring_skill, boundary) = match landed {
            None => (m.survival_skill, m.scoring_skill, m.boundary),
            Some(landed) => (
                clamp(1.0 - (m.survival_edge + landed.survival) / 100.0, 0.4, 2.0),
                clamp(1.0 + (m.scoring_edge + landed.scoring) / 200.0, 0.7, 1.3),
                m.boundary * landed.boundary,
            ),
        };

        // Temperament.whenFaced: getting set, then concentration and the nerves of a milestone
        let settled_balls = state.balls_faced.min(state.balls_since_break + 20);
        let unsettled = clamp(1.0 - settled_balls as f64 / 30.0, 0.0, 1.0);
        let unsettled = unsettled * unsettled;
        let set_wicket = odds.set_wicket_factor * (1.0 + (1.9 - 1.0) * unsettled);
        let set_scoring = odds.set_scoring_factor * (1.0 - (1.0 - 0.8) * unsettled);
        let nervous = nerves(state.runs) * m.calm;
        let beyond = (state.balls_faced - 150).max(0) as f64 / 100.0;
        let concentration = 1.0 + 0.3_f64.min(beyond * 0.1);
        let mut wicket = m.told.wicket * set_wicket * (concentration * (1.0 + (1.15 - 1.0) * nervous));
        let scoring = m.told.scoring * set_scoring * (1.0 - (1.0 - 0.9) * nervous);

        // PressureOdds.underPressure
        let pressing = (pressure.dot_balls - odds.usual_dot_balls).clamp(0, 5);
        let relief = 0.1 * (pressure.partnership_balls as f64 / odds.settled_balls as f64).min(1.0);
        wicket *= 1.06 * (1.0 + 0.04 * pressing as f64 * m.calm * m.squeeze) * (1.0 - relief);

        // PressureOdds.inACollapse
        let beyond_first = (pressure.quick_wickets - 1).min(2);
        if beyond_first > 0 && m.collapses {
            wicket *= 1.0 + 0.1 * beyond_first as f64 * m.calm;
        }

        // Confidence.apply, which without any multiplies by exactly 1
        let start = m.confidence * unsettled;
        wicket *= 1.0 - 0.25 * start;
        let scoring = scoring * (1.0 + 0.1 * start);

        // The field's and the batter's power's share of the scoring, in the order the Java applies them
        let scoring =
            Approach { wicket, scoring: scoring * self.field.scoring * m.power_scoring, boundary, six: m.six };

        let mut draw = random.next_double();
        if let Some(landed) = landed {
            // The umpire has called it or hasn't, and none of the others is any likelier for that
            draw = if landed.wide {
                0.0
            } else if landed.no_ball {
                self.wide_below
            } else {
                draw + self.wide_below
            };
        }
        if draw < self.leg_bye_below {
            let (extra, runs) = if draw < self.wide_below {
                (Extra::Wide, runs_or_boundary(random, 90, 95, 5))
            } else if draw < self.no_ball_below {
                (Extra::NoBall, 1 + odds.run_odds.runs(random, scoring_skill, scoring, m.running))
            } else if draw < self.bye_below {
                (Extra::Bye, runs_or_boundary(random, 55, 70, 4))
            } else {
                (Extra::LegBye, runs_or_boundary(random, 75, 85, 4))
            };
            return Ball { runs, wicket: None, extra: Some(extra), non_striker_out: false, missed: false };
        }

        // BallOdds.wicket
        let catches = self.field.wicket;
        let usual = survival_skill * (wicket * m.wickets_with_run_outs) / odds.balls_per_wicket;
        let draw = random.next_double();
        if draw < usual * catches.min(1.0) {
            let indicator = random.next_below(100);
            if indicator >= COMMON_ROLLS as i32 {
                let rare = random.next_below(100);
                return Ball::out(if rare < 87 {
                    WicketType::HitWicket
                } else if rare < 97 {
                    WicketType::ObstructingTheField
                } else if rare < 98 {
                    WicketType::RetiredOut
                } else if rare < 99 {
                    WicketType::HitTheBallTwice
                } else {
                    WicketType::TimedOut
                });
            }
            let wicket = m.mix.pick(indicator);
            if wicket != WicketType::RunOut {
                return Ball::out(wicket);
            }
            let roll = random.next_below(20);
            let runs = if roll < 11 {
                0
            } else if roll < 18 {
                1
            } else {
                2
            };
            let non_striker_out = random.next_below(3) == 0;
            return Ball { runs, wicket: Some(WicketType::RunOut), extra: None, non_striker_out, missed: false };
        }
        if draw < usual * catches {
            return Ball::out(WicketType::Caught);
        }

        let looking = if farming == Farming::LookForOne {
            scoring.with_field(Approach::of(1.0, LOOKING_FOR_ONE, 1.0 / LOOKING_FOR_ONE))
        } else {
            scoring
        };
        let runs = odds.run_odds.runs(random, scoring_skill, looking, m.running);
        Ball::runs(if farming == Farming::RefuseSingles && runs == 1 { 0 } else { runs })
    }
}

#[inline]
fn runs_or_boundary<R: JavaRandom>(random: &mut R, one_below: i32, two_below: i32, boundary: i32) -> i32 {
    let draw = random.next_below(100);
    if draw < one_below {
        1
    } else if draw < two_below {
        2
    } else {
        boundary
    }
}

/// How a wide is decided (`ExtraOdds.Wide`): drawn with the other extras, or called by where the ball went.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum WideCall {
    Drawn,
    Called,
    NotCalled,
}

/// Where the wicketkeeper stands (`KeeperStance`).
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum KeeperStance {
    Usual,
    Up,
    Back,
}

/// Everything `AttributeBasedBallCalculator.calculateBall` is told about a ball (`Delivery`), with what the Java
/// engine's models of the pitch, the field and the ground make of it already worked out: those models (where a
/// ball lands, where fielders stand, how far the rope is) aren't written here, so the Java engine passes on what
/// they come to (`LandingEffect`, `FieldOdds`, `GroundOdds`) and the ball is decided from that.
#[derive(Clone, Copy, Debug)]
pub struct FullDelivery {
    pub tempo: Tempo,
    pub category: Category,
    pub aggression: Aggression,
    pub phase: Phase,
    pub batting: Batting,
    pub batter_form: i32,
    pub bowling: Bowling,
    pub bowler_form: i32,
    /// The non-striker's running ability and overall rating, or the striker's when there's nobody to go by.
    pub partner_running: i32,
    pub partner_overall: i32,
    /// The pitch where the ball landed (`LandingEffect.surface`).
    pub surface: Pitch,
    pub batter_state: BatterState,
    pub pressure: Pressure,
    /// `Pressure.nerves`: how much likelier the occasion makes the batter to get out.
    pub nerves: f64,
    pub ball_age: i32,
    pub fatigue: f64,
    /// `Delivery.keepingForByes`.
    pub keeping: i32,
    pub weather: Weather,
    pub arm: f64,
    pub farming: Farming,
    /// Whether the landing was modelled, which is when the bowler's accuracy has already had its say.
    pub pitched: bool,
    pub landing_survival_edge: f64,
    pub landing_scoring_edge: f64,
    pub landing_boundary_factor: f64,
    pub wide: WideCall,
    pub bowled_factor: f64,
    pub lbw_factor: f64,
    pub stumped_factor: f64,
    pub no_ball_called: bool,
    pub set_up_survival_edge: f64,
    pub set_up_scoring_edge: f64,
    /// `Approach.of(reading, batting)`: the wicket, scoring and boundary factors of how the batter reads the field.
    pub reading: [f64; 3],
    pub free_hit: bool,
    /// `Confidence`: the batter's and the bowler's, from -1 to 1.
    pub confidence: [f64; 2],
    /// `Leadership`: the rating points the batter's and the bowler's captains are worth.
    pub leadership: [f64; 2],
    /// `FieldOdds.of`: the wicket, scoring, boundary and six factors of the field.
    pub field: [f64; 4],
    /// `GroundOdds.of`: the boundary, six and deep catch factors of the ground.
    pub ground: [f64; 3],
    /// `FieldOdds.caughtInTheDeep`, which only counts away from the reference ground.
    pub caught_in_the_deep: f64,
    pub keeper_stance: KeeperStance,
    /// The rating points the bowler is up or down for the wind (`Breeze.rating`), for a spinner's grip on the ball
    /// (`BallWear.spinRating`, scaled by their movement) and for a pink ball (`PinkBall.rating`), in the order the
    /// Java adds them.
    pub conditions_ratings: [f64; 3],
    /// `BallWear.boundaryFactor`.
    pub wear_boundary_factor: f64,
    /// `Delivery.roleFit`.
    pub role_fit: f64,
    /// `VariationOdds`: what the kind of ball it is adds to the survival and scoring edges.
    pub variation: [f64; 2],
    /// What the batter's shot does to the odds, unless it's an orthodox one.
    pub unorthodox: Option<Unorthodox>,
}

/// `UnorthodoxOdds`.
#[derive(Clone, Copy, Debug)]
pub struct Unorthodox {
    /// The wicket, scoring, boundary and six factors, of which the wicket's is never used.
    pub scoring: [f64; 4],
    pub wickets: f64,
    pub bowled: f64,
    pub lbw: f64,
    pub stumped: f64,
}

/// `AttributeBasedBallCalculator.calculateBall`, in full and as the Java writes it, for a ball of the app's: one
/// that lands somewhere, to a set field, at a ground, in the weather.
pub fn calculate_full<R: JavaRandom>(d: &FullDelivery, random: &mut R) -> Ball {
    let odds = BallOdds::of(d.tempo, d.category);
    let batting = &d.batting;
    let bowling = &d.bowling;
    let spin = bowling.style.is_spin();

    let death = if d.phase == Phase::DeathOvers { (bowling.death - bowling.overall) as f64 * 0.5 } else { 0.0 };
    let mut bowling_rating = bowling_rating(bowling, &d.surface, batting.hand, d.ball_age, d.category)
        + weather_rating(bowling, d.weather)
        + d.bowler_form as f64
        - d.fatigue
        + death;
    // Each is 0 where the Java adds nothing, and adding that changes no sum
    for rating in d.conditions_ratings {
        bowling_rating += rating;
    }
    bowling_rating += d.leadership[1];
    let batter_lift = d.leadership[0] + d.role_fit;
    let against_style = if spin { batting.spin } else { batting.seam } as f64;
    let approach = batting.defensive as f64 + (batting.aggressive - batting.defensive) as f64 * shot_making(d.tempo);
    let short_ball = short_ball_edge(batting, bowling, d.category);
    let form = d.batter_form as f64;
    let flight = flight_edge(bowling);
    let survival_edge = (against_style + approach) / 2.0 + form + batter_lift
        - bowling_rating
        - (bowling.movement - bowling.overall) as f64 * 0.5
        - NEUTRAL_EDGE
        + short_ball
        + d.landing_survival_edge
        + d.set_up_survival_edge
        - bounce_edge(bowling, d.category)
        - flight;
    let survival_edge = survival_edge + d.variation[0];
    let accuracy_edge = if d.pitched { 0.0 } else { (bowling.accuracy - bowling.overall) as f64 * 0.5 };
    let scoring_edge = (against_style + batting.aggressive as f64) / 2.0 + form + batter_lift
        - bowling_rating
        - accuracy_edge
        - NEUTRAL_EDGE
        + short_ball
        + d.landing_scoring_edge
        + d.set_up_scoring_edge
        + flight * 0.5;
    let scoring_edge = scoring_edge + d.variation[1];
    let survival_skill = clamp(1.0 - survival_edge / 100.0, 0.4, 2.0);
    let scoring_skill = clamp(1.0 + scoring_edge / 200.0, 0.7, 1.3);

    let calm = calm(batting);
    // Approach.times, which leaves the sixes as they were
    let times = |a: Approach, b: [f64; 3]| Approach::of(a.wicket * b[0], a.scoring * b[1], a.boundary * b[2]);
    let mut told = times(Approach::told(d.aggression, batting), d.reading);
    if d.free_hit {
        told = times(told, [1.0, 1.15, 1.5]);
    }

    // Temperament.whenFaced
    let state = &d.batter_state;
    let settled_balls = state.balls_faced.min(state.balls_since_break + 20);
    let unsettled = clamp(1.0 - settled_balls as f64 / 30.0, 0.0, 1.0);
    let unsettled = unsettled * unsettled;
    let set_wicket = odds.set_wicket_factor * (1.0 + (1.9 - 1.0) * unsettled);
    let set_scoring = odds.set_scoring_factor * (1.0 - (1.0 - 0.8) * unsettled);
    let nervous = nerves(state.runs) * calm;
    let beyond = (state.balls_faced - 150).max(0) as f64 / 100.0;
    let concentration = 1.0 + 0.3_f64.min(beyond * 0.1);
    let mut wicket = told.wicket * set_wicket * (concentration * (1.0 + (1.15 - 1.0) * nervous));
    let mut scoring = told.scoring * set_scoring * (1.0 - (1.0 - 0.9) * nervous);

    // PressureOdds.underPressure and inACollapse
    let pressing = (d.pressure.dot_balls - odds.usual_dot_balls).clamp(0, 5);
    let relief = 0.1 * (d.pressure.partnership_balls as f64 / odds.settled_balls as f64).min(1.0);
    let mut pressure_factor = 1.06 * (1.0 + 0.04 * pressing as f64 * calm * squeeze(bowling)) * (1.0 - relief);
    if d.nerves > 0.0 {
        pressure_factor *= 1.0 + d.nerves * calm;
    }
    wicket *= pressure_factor;
    let beyond_first = (d.pressure.quick_wickets - 1).min(2);
    if beyond_first > 0 && batting.rated() {
        wicket *= 1.0 + 0.1 * beyond_first as f64 * calm;
    }

    // Confidence.apply
    if d.confidence != [0.0, 0.0] {
        let start = d.confidence[0] * unsettled;
        wicket *= (1.0 - 0.25 * start) * (1.0 + 0.05 * d.confidence[1]);
        scoring *= 1.0 + 0.1 * start;
    }
    let chosen = Approach { wicket, scoring, boundary: told.boundary, six: told.six };

    let field = Approach { wicket: d.field[0], scoring: d.field[1], boundary: d.field[2], six: d.field[3] };
    let ground = Approach { wicket: 1.0, scoring: 1.0, boundary: d.ground[0], six: d.ground[1] };
    let deep_catch_factor = d.ground[2];
    let mut scoring = chosen
        .with_field(field)
        .with_field(Approach::power(batting))
        .with_field(Approach::of(1.0, 1.0, d.landing_boundary_factor))
        .with_field(ground)
        .with_field(Approach::of(1.0, 1.0, d.wear_boundary_factor));

    let gap = (batting.running - batting.overall + d.partner_running - d.partner_overall) as f64 / 2.0;
    let running = clamp(1.0 + (gap - d.arm) / 50.0, 0.25, 2.0);
    let run_out_risk = clamp(1.0 - (gap - d.arm) / 50.0, 0.25, 2.0);

    let mut mix = DismissalMix::of(bowling.style, d.aggression, &d.surface, d.tempo, d.ball_age, d.keeper_stance);
    if let Some(shift) = &odds.dismissal_shift {
        mix = mix.shifted(shift);
    }
    let mut mix = mix.landed(d.bowled_factor, d.lbw_factor, d.stumped_factor);
    let mut survival_wicket = chosen.wicket * mix.wickets_with_run_outs(run_out_risk);
    if let Some(shot) = &d.unorthodox {
        mix = mix.landed(shot.bowled, shot.lbw, shot.stumped);
        survival_wicket *= shot.wickets;
        let [wicket, scored, boundary, six] = shot.scoring;
        scoring = scoring.with_field(Approach { wicket, scoring: scored, boundary, six });
    }
    // The ground's catches in the deep come and go as the field's catches do
    let ground_wickets = if deep_catch_factor == 1.0 {
        1.0
    } else {
        let caught_in_the_deep = mix.caught() / COMMON_ROLLS * d.caught_in_the_deep;
        if caught_in_the_deep == 0.0 {
            1.0
        } else {
            1.0 + caught_in_the_deep * (deep_catch_factor - 1.0)
        }
    };
    let catches = field.wicket * ground_wickets;

    // ExtraOdds.extra, which draws whether or not the umpire has already called the ball
    let draw = random.next_double();
    let extra = if d.wide == WideCall::Called {
        Some(Extra::Wide)
    } else if d.no_ball_called {
        Some(Extra::NoBall)
    } else {
        let wayward = match bowling.style {
            Style::Fast => 1.3,
            Style::FastMedium => 1.15,
            _ => 1.0,
        } * clamp(1.0 - (bowling.accuracy - bowling.overall) as f64 / 50.0, 0.25, 2.0);
        let wide_below = if d.wide == WideCall::Drawn { odds.wide * wayward } else { 0.0 };
        let no_ball_below = wide_below + odds.no_ball * wayward;
        let bye_below =
            no_ball_below + odds.bye * ((100.0 - d.keeping.clamp(0, 100) as f64) / (100 - AVERAGE_FIELDING) as f64);
        let leg_bye_below = bye_below + odds.leg_bye;
        if draw < wide_below {
            Some(Extra::Wide)
        } else if draw < no_ball_below {
            Some(Extra::NoBall)
        } else if draw < bye_below {
            Some(Extra::Bye)
        } else if draw < leg_bye_below {
            Some(Extra::LegBye)
        } else {
            None
        }
    };
    if let Some(extra) = extra {
        let runs = match extra {
            Extra::Wide => runs_or_boundary(random, 90, 95, 5),
            Extra::NoBall => 1 + odds.run_odds.runs(random, scoring_skill, scoring, running),
            Extra::Bye => runs_or_boundary(random, 55, 70, 4),
            Extra::LegBye => runs_or_boundary(random, 75, 85, 4),
        };
        return Ball { runs, wicket: None, extra: Some(extra), non_striker_out: false, missed: false };
    }

    // BallOdds.wicket
    let usual = survival_skill * survival_wicket / odds.balls_per_wicket;
    let draw = random.next_double();
    if draw < usual * catches.min(1.0) {
        let mix = mix.with_run_outs(run_out_risk).with_fewer_catches(catches);
        let indicator = random.next_below(100);
        if indicator >= COMMON_ROLLS as i32 {
            let rare = random.next_below(100);
            return Ball::out(if rare < 87 {
                WicketType::HitWicket
            } else if rare < 97 {
                WicketType::ObstructingTheField
            } else if rare < 98 {
                WicketType::RetiredOut
            } else if rare < 99 {
                WicketType::HitTheBallTwice
            } else {
                WicketType::TimedOut
            });
        }
        let wicket = mix.pick(indicator);
        if wicket != WicketType::RunOut {
            return Ball::out(wicket);
        }
        let roll = random.next_below(20);
        let runs = if roll < 11 {
            0
        } else if roll < 18 {
            1
        } else {
            2
        };
        let non_striker_out = random.next_below(3) == 0;
        return Ball { runs, wicket: Some(WicketType::RunOut), extra: None, non_striker_out, missed: false };
    }
    if draw < usual * catches {
        return Ball::out(WicketType::Caught);
    }

    let looking = if d.farming == Farming::LookForOne {
        scoring.with_field(Approach::of(1.0, LOOKING_FOR_ONE, 1.0 / LOOKING_FOR_ONE))
    } else {
        scoring
    };
    let runs = odds.run_odds.runs(random, scoring_skill, looking, running);
    Ball::runs(if d.farming == Farming::RefuseSingles && runs == 1 { 0 } else { runs })
}
