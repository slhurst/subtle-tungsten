//! Where a match's balls land and what the pitch does with them there: `Delivering`, `TargetChooser`, `PitchInPlay`,
//! `Footmarks` and `LandingEffect`, for `playout`.
//!
//! Bowlers set batters up and vary the ball as the Java's do, since both change how far a spinner turns it, and so how
//! many wides a dustbowl costs them. Set fields and what the wind does to a hit are left out, as they come to little on
//! average, and so is what a landing does to how a wicket falls, which no result depends on.

use crate::ball::{clamp, movement_factor, seam_factor, short_ball_threat, swing_factor, NEW_BALL_OVERS, REVERSE_SWING_FROM};
use crate::java_random::{JavaRandom, SplittableRandom};
use crate::model::*;
use std::sync::OnceLock;

pub const HALF_STUMPS_CM: f64 = 11.43;
const CHANNEL_CM: f64 = 30.0;

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum FeatureKind {
    Crack,
    LowPatch,
    HighSpot,
}

/// A place on the pitch that plays differently (`PitchFeature`). Ends are 0 and 1.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Feature {
    pub kind: FeatureKind,
    pub end: usize,
    pub from_stumps_m: f64,
    pub line_cm: f64,
    pub length_m: f64,
    pub width_cm: f64,
}

pub const MOST_FEATURES: usize = 12;

/// What a match's balls have done to its pitch and shown of it.
#[derive(Clone, Copy, Debug, Default, PartialEq)]
pub struct Wear {
    /// The follow-throughs' wear by the end they're at, then the side of the stumps: negative lines first.
    pub rough: [[f64; 2]; 2],
    /// How many balls have shown each hidden feature for what it is.
    pub shown: [u8; MOST_FEATURES],
}

const ROUGH_FROM_STUMPS_M: f64 = 3.5;
const ROUGH_LINE_CM: f64 = 40.0;

impl Wear {
    /// `TargetChooser.worthAimingAt`: which side's rough at this end is worth a spinner's while to this batter.
    fn worth_aiming_at(&self, end: usize, hand: Hand, tempo: Tempo) -> Option<usize> {
        (0..2).find(|&side| {
            let line_cm = if side == 0 { -ROUGH_LINE_CM } else { ROUGH_LINE_CM };
            depth(self.rough[end][side]) >= 0.15
                && line_cm * off_side(hand) > 0.0
                && ROUGH_LINE_CM <= wide_lines(tempo).0 - 25.0
        })
    }

    /// `BasedOnPreviousSpellBowlerChooser.roughPreference`.
    pub fn rough_preference<'b>(&self, end: usize, batters: impl Iterator<Item = &'b Batting>, tempo: Tempo) -> f64 {
        batters.filter(|b| self.worth_aiming_at(end, b.hand, tempo).is_some()).count() as f64 * 5.0
    }
}

/// The end the balls of an over land at.
pub fn end_of(over: i32) -> usize {
    1 - over as usize % 2
}

/// A match's wind (`Wind`).
#[derive(Clone, Copy, Debug, Default, PartialEq)]
pub struct Wind {
    pub mph: f64,
    pub towards: i32,
}

/// What the wind is to a bowler (`Breeze`): how much is behind them, and how much across.
#[derive(Clone, Copy, Debug)]
pub struct Breeze {
    behind: f64,
    across: f64,
}

impl Breeze {
    pub fn of(wind: Wind, end: usize) -> Breeze {
        let ball = if end == 0 { 0 } else { 180 };
        let along = |bearing: i32| wind.mph * ((wind.towards - bearing) as f64).to_radians().cos();
        Breeze { behind: along(ball), across: along(ball - 90) }
    }

    pub fn rating(&self, bowling: &Bowling, ball_age: i32) -> f64 {
        if bowling.style.is_spin() {
            return -self.behind * 0.15 * movement_factor(bowling);
        }
        let reverses = matches!(bowling.style, Style::Fast | Style::FastMedium) && ball_age > REVERSE_SWING_FROM;
        let in_the_ball =
            if reverses { 0.5 } else { (1.0 - ball_age as f64 / (2 * NEW_BALL_OVERS) as f64).max(0.0) };
        let direction = if (bowling.arm == Hand::Right) == reverses { 1.0 } else { -1.0 };
        self.behind * 0.05 + self.across * direction * 0.2 * in_the_ball * swing_factor(bowling)
    }

    pub fn end_preference(&self, bowling: &Bowling, ball_age: i32) -> f64 {
        let spell = if bowling.style.is_spin() { 0.0 } else { self.behind * 0.1 };
        2.0 * (self.rating(bowling, ball_age) + spell)
    }

    pub fn effort(&self, style: Style) -> f64 {
        if style.is_spin() {
            1.0
        } else {
            clamp(1.0 - 0.012 * self.behind, 0.6, 1.4)
        }
    }
}

/// What a bowler has aimed at this batter in this over, which is what sets them up (`SetUps`).
#[derive(Clone, Copy, Debug, Default)]
pub struct Aimed {
    balls: i32,
    short: bool,
    elsewhere: bool,
    done: bool,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
enum SetUp {
    None,
    TheOtherWay,
    FullAfterShort,
    StraightOn,
}

/// `Variation.Kind`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
enum Variation {
    Stock,
    Googly,
    TopSpinner,
    ArmBall,
    SlowerBall,
    Cutter,
}

fn depth(wear: f64) -> f64 {
    wear / (wear + 900.0)
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
enum Length {
    FullToss,
    Yorker,
    Full,
    Good,
    Back,
    Short,
}

/// Where each length but the short one ends for a bowler of this speed, in metres from the stumps.
fn lengths(speed: i32) -> [f64; 5] {
    let pace = (speed.clamp(50, 85) - 50) as f64 / 35.0;
    [(0.0, 0.0), (1.0, 2.0), (3.0, 6.0), (5.0, 8.0), (6.5, 10.0)].map(|(spin, fast)| spin + (fast - spin) * pace)
}

/// What a landing does to the odds of a ball.
#[derive(Clone, Copy, Debug)]
pub struct Landed {
    pub survival: f64,
    pub scoring: f64,
    pub boundary: f64,
    pub wide: bool,
    /// A bouncer too many.
    pub no_ball: bool,
    pub bouncer: bool,
}

/// An over's bowling on a match's pitch: everything about where its balls land but the batter and the luck.
pub struct Aim<'a> {
    bowling: &'a Bowling,
    category: Category,
    tempo: Tempo,
    phase: Phase,
    features: &'a [Feature],
    home: bool,
    /// The end the balls land at.
    end: usize,
    progress: f64,
    whole: Pitch,
    lengths: [f64; 5],
    /// How many spreads wide the target is.
    deviations: f64,
    movement: f64,
    seam: f64,
    full_with_the_new_ball: bool,
    swings: bool,
    variation: i32,
    /// The bowler's variations and how often each is bowled, before what the batter makes of it.
    repertoire: [(Variation, f64); 2],
}

/// Where the bowler means the ball to land, and whether from wide of the crease.
#[derive(Clone, Copy)]
struct Plan {
    from_stumps_m: f64,
    line_cm: f64,
    half_width_cm: f64,
    over: bool,
    wide: bool,
}

/// 1 where a positive line is outside this batter's off stump, and -1 where a negative one is.
fn off_side(hand: Hand) -> f64 {
    if hand == Hand::Left {
        1.0
    } else {
        -1.0
    }
}

impl<'a> Aim<'a> {
    #[allow(clippy::too_many_arguments)]
    pub fn new(
        bowling: &'a Bowling,
        variation: i32,
        on_the_day: f64,
        category: Category,
        tempo: Tempo,
        phase: Phase,
        weather: Weather,
        ball_age: i32,
        features: &'a [Feature],
        home: bool,
        over: i32,
        progress: f64,
        whole: Pitch,
    ) -> Aim<'a> {
        let rating = |rating: i32| clamp(rating as f64 + on_the_day, 0.0, 100.0) / 100.0;
        Aim {
            bowling,
            category,
            tempo,
            phase,
            features,
            home,
            end: end_of(over),
            progress: progress.clamp(0.0, 1.0),
            whole,
            lengths: lengths(bowling.speed),
            deviations: deviations(rating(bowling.accuracy)),
            movement: rating(bowling.movement),
            seam: rating(bowling.seam),
            full_with_the_new_ball: ball_age < NEW_BALL_OVERS && weather.sky == Sky::Overcast,
            swings: ball_age < NEW_BALL_OVERS
                || matches!(bowling.style, Style::Fast | Style::FastMedium) && ball_age > REVERSE_SWING_FROM,
            variation,
            repertoire: repertoire(bowling, variation, tempo, phase, ball_age),
        }
    }

    fn length(&self, from_stumps_m: f64) -> Length {
        const LENGTHS: [Length; 5] =
            [Length::FullToss, Length::Yorker, Length::Full, Length::Good, Length::Back];
        LENGTHS.into_iter().zip(self.lengths).find(|&(_, up_to)| from_stumps_m <= up_to).map_or(Length::Short, |(l, _)| l)
    }

    /// `TargetChooser.stock`.
    fn plan(&self, batting: &Batting, wear: &Wear, bouncers: i32) -> Plan {
        let bowling = self.bowling;
        let spin = bowling.style.is_spin();
        let off = off_side(batting.hand);
        let right_arm = bowling.arm == Hand::Right;
        if spin {
            if let Some(side) = wear.worth_aiming_at(self.end, batting.hand, self.tempo) {
                let line_cm = if side == 0 { -ROUGH_LINE_CM } else { ROUGH_LINE_CM };
                return Plan {
                    from_stumps_m: ROUGH_FROM_STUMPS_M,
                    line_cm,
                    half_width_cm: self.half_width(line_cm * off),
                    over: right_arm == (line_cm < 0.0),
                    wide: true,
                };
            }
        }
        let round = right_arm && batting.hand == Hand::Left && bowling.style != Style::WristSpin;
        let quick = !spin && bowling.speed_as_mens(self.category) >= 80;
        let tail = batting.overall < 40;
        let most_bouncers = if self.tempo == Tempo::Twenty20 { 1 } else { 2 };
        const OFF_CHANNEL: f64 = HALF_STUMPS_CM + CHANNEL_CM / 2.0;
        let (length, line) = if spin {
            (Length::Good, if bowling.turns_away_from(batting.hand) { 0.0 } else { OFF_CHANNEL })
        } else if quick && bouncers < most_bouncers && tail {
            (Length::Short, 0.0)
        } else if self.phase == Phase::DeathOvers {
            (Length::Yorker, 0.0)
        } else if quick && tail {
            (Length::Full, 0.0)
        } else if self.full_with_the_new_ball {
            (Length::Full, OFF_CHANNEL)
        } else {
            (Length::Good, OFF_CHANNEL)
        };
        let at = |from_stumps_m: f64, offside_cm: f64| Plan {
            from_stumps_m,
            line_cm: offside_cm * off,
            half_width_cm: self.half_width(offside_cm),
            over: !round,
            wide: false,
        };
        if !matches!(length, Length::Yorker | Length::Short) {
            // The cracks show, once they've opened, before the patches that have to be learnt
            for cracks in [true, false] {
                let blemish = self.features.iter().zip(wear.shown).find(|(feature, shown)| {
                    let known = if feature.kind == FeatureKind::Crack {
                        self.progress >= 0.25
                    } else {
                        self.home || *shown >= 2
                    };
                    let offside = feature.line_cm * off;
                    (feature.kind == FeatureKind::Crack) == cracks
                        && known
                        && feature.end == self.end
                        && matches!(self.length(feature.from_stumps_m), Length::Full | Length::Good | Length::Back)
                        && (-HALF_STUMPS_CM..=HALF_STUMPS_CM + CHANNEL_CM).contains(&offside)
                });
                if let Some((feature, _)) = blemish {
                    return at(feature.from_stumps_m, feature.line_cm * off);
                }
            }
        }
        let [_, yorker, full, good, back] = self.lengths;
        let middle = match length {
            Length::Yorker => yorker / 2.0,
            Length::Full => (yorker + full) / 2.0,
            Length::Short => back + (back - good) / 2.0,
            _ => (full + good) / 2.0,
        };
        at(middle, line)
    }

    /// `Line.halfWidthCm` of the line this far outside off stump.
    fn half_width(&self, offside_cm: f64) -> f64 {
        if offside_cm.abs() <= HALF_STUMPS_CM {
            HALF_STUMPS_CM
        } else {
            CHANNEL_CM / 2.0
        }
    }

    /// How the pitch plays at a spot, and which feature is there first.
    fn surface(&self, from_stumps_m: f64, line_cm: f64, wear: &Wear) -> ([f64; 3], Option<usize>) {
        let mut surface =
            [self.whole.seam_movement as f64, self.whole.uneven_bounce as f64, self.whole.spin as f64];
        let mut there = None;
        for (i, feature) in self.features.iter().enumerate() {
            if feature.end != self.end
                || (from_stumps_m - feature.from_stumps_m).abs() > feature.length_m / 2.0
                || (line_cm - feature.line_cm).abs() > feature.width_cm / 2.0
            {
                continue;
            }
            if feature.kind == FeatureKind::Crack {
                surface[0] += 30.0 * self.progress;
                surface[1] += 20.0 * self.progress;
                surface[2] += 15.0 * self.progress;
            } else {
                surface[1] += 15.0 + 15.0 * self.progress;
                there = there.or(Some(i));
            }
        }
        if (from_stumps_m - ROUGH_FROM_STUMPS_M).abs() <= 1.5 {
            for (worn, centre) in wear.rough[self.end].into_iter().zip([-ROUGH_LINE_CM, ROUGH_LINE_CM]) {
                if worn > 0.0 && (line_cm - centre).abs() <= 25.0 {
                    let effect = depth(worn) * (0.4 + 0.6 * self.progress);
                    surface[1] += effect * 55.0;
                    surface[2] += effect * 40.0;
                    break;
                }
            }
        }
        (surface.map(|rating| rating.min(100.0)), there)
    }

    /// `SetUps.next`, which a batter is only the victim of once an over.
    fn set_up(&self, aimed: &Aimed) -> SetUp {
        if aimed.done || aimed.balls == 0 {
            SetUp::None
        } else if self.bowling.style.is_spin() {
            if aimed.balls == 2 { SetUp::StraightOn } else { SetUp::None }
        } else if aimed.short {
            SetUp::FullAfterShort
        } else if aimed.balls == 2 && self.swings && !aimed.elsewhere {
            SetUp::TheOtherWay
        } else {
            SetUp::None
        }
    }

    /// `SetUp.survivalEdge` and `scoringEdge`, by `SetUpReader`.
    fn set_up_worth(&self, set_up: SetUp, batting: &Batting, set: f64) -> (f64, f64) {
        let ability = match set_up {
            SetUp::None => return (0.0, 0.0),
            SetUp::TheOtherWay => batting.seam,
            SetUp::FullAfterShort => batting.short_ball,
            SetUp::StraightOn => batting.spin,
        };
        let read = clamp(
            0.45 + (batting.composure - 50 + ability - 50 - self.variation + self.bowling.overall) as f64 * 0.004
                + 0.1 * set,
            0.1,
            0.9,
        );
        (read * 6.0 - (1.0 - read) * 8.0, read * 6.0)
    }

    /// `VariationChooser.choose`.
    fn vary(&self, batting: &Batting, mut whim: f64) -> (Variation, f64) {
        for (kind, usual) in self.repertoire {
            let mut share = usual;
            if kind == Variation::Googly {
                share *= if self.bowling.turns_away_from(batting.hand) { 0.8 } else { 1.4 };
            }
            if batting.overall < 40 {
                share *= 0.4;
            }
            // How many of the last twelve were this kind, which hold it back, are the twelve's share of them
            share /= 1.0 + 0.12 * 12.0 * share;
            whim -= share;
            if whim < 0.0 {
                return (kind, share);
            }
        }
        (Variation::Stock, 0.0)
    }

    /// `VariationOdds.of`, to a batter who picks it or doesn't (`VariationReader`).
    fn variation_worth(&self, kind: Variation, share: f64, batting: &Batting, set: f64, draw: f64) -> (f64, f64) {
        if kind == Variation::Stock {
            return (0.0, 0.0);
        }
        let ability = if self.bowling.style.is_spin() { batting.spin } else { batting.seam };
        let chance = 0.45 + (ability - skill(kind, self.bowling, self.variation)) as f64 * 0.01
            + 0.12 * set
            + 0.05 * 12.0 * share;
        let picked = draw < clamp(chance, 0.1, 0.9);
        let (missed, seen) = match kind {
            Variation::Stock => ((0.0, 0.0), (0.0, 0.0)),
            Variation::Googly => ((-14.0, -8.0), (8.0, 6.0)),
            Variation::TopSpinner => ((-12.0, -6.0), (3.0, 4.0)),
            Variation::ArmBall => ((-14.0, -4.0), (2.0, 2.0)),
            Variation::SlowerBall => ((-8.0, -16.0), (6.0, 11.0)),
            Variation::Cutter => ((-10.0, -8.0), (6.0, 5.0)),
        };
        let worth = if picked { seen } else { missed };
        if kind != Variation::Googly {
            return worth;
        }
        // It turns the other way, so the bowler's rating has the wrong turn in it
        let turn = 5.0 * movement_factor(self.bowling);
        let edge = if self.bowling.turns_away_from(batting.hand) { turn } else { -turn };
        (worth.0 + edge, worth.1 + edge)
    }

    /// Bowls a ball: `Delivering.bowl`, then `LandingEffect.of` what becomes of it.
    pub fn bowl(
        &self,
        batting: &Batting,
        balls_faced: i32,
        aimed: &mut Aimed,
        wear: &mut Wear,
        bouncers: i32,
        random: &mut SplittableRandom,
    ) -> Landed {
        let bowling = self.bowling;
        let spin = bowling.style.is_spin();
        let off = off_side(batting.hand);
        let [_, yorker, full, good, back] = self.lengths;
        let mut plan = self.plan(batting, wear, bouncers);
        let set_up = self.set_up(aimed);
        if set_up == SetUp::FullAfterShort {
            plan = Plan { from_stumps_m: yorker / 2.0, line_cm: 0.0, half_width_cm: HALF_STUMPS_CM, ..plan };
        }
        let short = !spin && plan.from_stumps_m > back;
        let suits = if spin { !plan.wide } else { !short };
        let whim = random.next_double();
        let (variation, share) =
            if set_up == SetUp::None && suits { self.vary(batting, whim) } else { (Variation::Stock, 0.0) };
        let offside = plan.line_cm * off;
        aimed.balls += 1;
        aimed.short |= short;
        aimed.elsewhere |= !(offside > HALF_STUMPS_CM && offside <= HALF_STUMPS_CM + CHANNEL_CM);
        aimed.done |= set_up != SetUp::None;
        let set = (balls_faced as f64 / 30.0).min(1.0);
        let set_up_worth = self.set_up_worth(set_up, batting, set);
        let variation_worth = self.variation_worth(variation, share, batting, set, random.next_double());

        let length_spread = (good - full) / 2.0 / self.deviations;
        let line_spread = plan.half_width_cm / self.deviations * if plan.wide { 1.1 } else { 1.0 };
        let from_stumps_m = plan.from_stumps_m + random.next_gaussian() * length_spread;
        // Some of the miss is swing the bowler didn't expect, but it's as far either way
        let line_cm = plan.line_cm + random.next_gaussian() * line_spread;
        let deviation_draw = random.next_gaussian();
        let bounce_draw = random.next_double();

        let (surface, patch) = self.surface(from_stumps_m, line_cm, wear);
        let deviation = if spin {
            let direction = if bowling.turns_away_from(batting.hand) { off } else { -off };
            let turn = match variation {
                Variation::Googly => -0.85,
                Variation::TopSpinner | Variation::ArmBall => 0.2,
                _ if set_up == SetUp::StraightOn => 0.2,
                _ => 1.0,
            };
            direction * turn * 40.0 * self.movement * surface[2] / 100.0 * (1.0 + deviation_draw / 2.0)
        } else {
            let seamed = match variation {
                Variation::SlowerBall => 0.6 * deviation_draw,
                Variation::Cutter => {
                    1.5 * if bowling.arm == Hand::Right { 1.0 } else { -1.0 } * (1.0 + deviation_draw / 2.0)
                }
                _ => deviation_draw,
            };
            15.0 * self.seam * surface[0] / 100.0 * seamed
        };
        let uneven = 0.3 * surface[1] / 100.0;
        #[derive(PartialEq)]
        enum Bounce {
            Low,
            True,
            Steep,
        }
        let bounce = if bounce_draw < uneven / 2.0 {
            Bounce::Low
        } else if bounce_draw < uneven {
            Bounce::Steep
        } else if bounce_draw < uneven + 0.3 {
            match patch.map(|i| self.features[i].kind) {
                Some(FeatureKind::LowPatch) => Bounce::Low,
                Some(FeatureKind::HighSpot) => Bounce::Steep,
                _ => Bounce::True,
            }
        } else {
            Bounce::True
        };
        if let Some(i) = patch {
            let shows = if self.features[i].kind == FeatureKind::LowPatch { Bounce::Low } else { Bounce::Steep };
            if bounce == shows {
                wear.shown[i] = wear.shown[i].saturating_add(1);
            }
        }
        // The follow-through scuffs the end the ball was bowled from
        let side = (bowling.arm == Hand::Right) == plan.over;
        let pace = clamp((bowling.speed - 50) as f64 / 35.0, 0.0, 1.0);
        wear.rough[1 - self.end][side as usize] += 1.0 + 2.0 * pace;

        let length = if from_stumps_m <= 0.0 {
            Length::FullToss
        } else if from_stumps_m <= yorker {
            Length::Yorker
        } else if from_stumps_m <= full {
            Length::Full
        } else if from_stumps_m <= good {
            Length::Good
        } else if from_stumps_m <= back {
            Length::Back
        } else {
            Length::Short
        };
        let bounced = length != Length::FullToss;
        let bouncer = !spin && length == Length::Short;
        let (mut survival, mut scoring, mut boundary) = match length {
            Length::FullToss => (10.0, 25.0, 1.6),
            Length::Yorker => (-8.0, -20.0, 0.6),
            Length::Full => (-3.0, 10.0, 1.2),
            Length::Good => (-0.5, -1.5, 0.98),
            Length::Back => (10.0, 4.0, 0.98),
            Length::Short => (8.0, 12.0, 1.3),
        };
        let offside = line_cm * off;
        let by_line = if offside < -HALF_STUMPS_CM - CHANNEL_CM {
            (20.0, 10.0, 1.2)
        } else if offside < -HALF_STUMPS_CM {
            (4.0, 12.0, 1.15)
        } else if offside <= HALF_STUMPS_CM {
            (-5.0, 6.0, 1.0)
        } else if offside <= HALF_STUMPS_CM + CHANNEL_CM {
            (-0.5, -1.5, 0.99)
        } else {
            (12.0, 8.0, 1.14)
        };
        survival += by_line.0;
        scoring += by_line.1;
        boundary *= by_line.2;
        if bounced {
            match bounce {
                Bounce::Low => {
                    survival -= 8.0;
                    boundary *= 0.8;
                }
                Bounce::True => {}
                Bounce::Steep => {
                    survival -= 5.0;
                    scoring -= 5.0;
                }
            }
            let typical = if spin { 12.0 } else { 4.0 };
            survival -= 3.0 * clamp(deviation.abs() / typical - 1.0, -1.0, 2.0);
        }
        if bouncer {
            let fear = (50 - batting.short_ball).max(0) as f64 * 0.5 * short_ball_threat(bowling, self.category);
            survival -= fear;
            scoring -= fear;
        }
        // The spot plays harder than the pitch as a whole does, which the bowler's rating has already
        let harder = surface[1] - self.whole.uneven_bounce as f64;
        let rating = if spin {
            harder * 0.2 + movement_factor(bowling) * (surface[2] - self.whole.spin as f64) * 0.4
        } else {
            harder * 0.8 + seam_factor(bowling) * (surface[0] - self.whole.seam_movement as f64) * 0.4
        };
        let passing = offside + if bounced { deviation * off } else { 0.0 };
        let (wide_off, wide_leg) = wide_lines(self.tempo);
        let most_bouncers = if self.tempo == Tempo::Twenty20 { 1 } else { 2 };
        Landed {
            survival: survival - rating + set_up_worth.0 + variation_worth.0,
            scoring: scoring - rating + set_up_worth.1 + variation_worth.1,
            boundary,
            wide: passing > wide_off || passing < -wide_leg,
            no_ball: bouncer && bouncers >= most_bouncers,
            bouncer,
        }
    }
}

/// `VariationChooser.skill`.
fn skill(kind: Variation, bowling: &Bowling, variation: i32) -> i32 {
    match kind {
        Variation::SlowerBall => bowling.death,
        Variation::Cutter => bowling.seam,
        _ => variation,
    }
}

/// `Variation.repertoire`, with `VariationChooser.share` as far as the over settles it.
fn repertoire(bowling: &Bowling, variation: i32, tempo: Tempo, phase: Phase, ball_age: i32) -> [(Variation, f64); 2] {
    let by_tempo = |long: f64, one_day: f64, twenty20: f64| match tempo {
        Tempo::Long => long,
        Tempo::OneDay => one_day,
        Tempo::Twenty20 => twenty20,
    };
    if bowling.accuracy == bowling.overall && bowling.movement == bowling.overall {
        return [(Variation::Stock, 0.0); 2];
    }
    let usual = match bowling.style {
        Style::WristSpin => {
            [(Variation::Googly, by_tempo(0.12, 0.18, 0.25)), (Variation::TopSpinner, by_tempo(0.08, 0.08, 0.1))]
        }
        Style::FingerSpin => [(Variation::ArmBall, by_tempo(0.1, 0.12, 0.16)), (Variation::Stock, 0.0)],
        _ => {
            let slower = match phase {
                Phase::None => 0.01,
                Phase::Powerplay => by_tempo(0.01, 0.03, 0.08),
                Phase::MiddleOvers => by_tempo(0.01, 0.08, 0.2),
                Phase::DeathOvers => by_tempo(0.01, 0.28, 0.36),
            };
            let cutter = match phase {
                Phase::None => 0.04 * if ball_age >= 25 { 2.0 } else { 1.0 },
                Phase::Powerplay => 0.03,
                _ => 0.1,
            };
            [(Variation::SlowerBall, slower), (Variation::Cutter, cutter)]
        }
    };
    usual.map(|(kind, share)| (kind, share * clamp(skill(kind, bowling, variation) as f64 / 75.0, 0.3, 1.3)))
}

/// `WideLines.of`: outside off stump, then down leg.
fn wide_lines(tempo: Tempo) -> (f64, f64) {
    match tempo {
        Tempo::Long => (76.0, 48.0),
        Tempo::OneDay => (47.0, 30.0),
        Tempo::Twenty20 => (44.0, 27.0),
    }
}

/// How many spreads wide a target is that a bowler this accurate, from 0 to 1, hits as often as they do
/// (`Delivering.quantile`), from a table, as working one out takes longer than a ball.
fn deviations(accuracy: f64) -> f64 {
    static TABLE: OnceLock<Vec<f64>> = OnceLock::new();
    let table = TABLE.get_or_init(|| (0..=200).map(|i| quantile((0.35 + 0.5 * i as f64 / 200.0).sqrt())).collect());
    let at = accuracy * 200.0;
    let below = (at as usize).min(199);
    table[below] + (table[below + 1] - table[below]) * (at - below as f64)
}

fn quantile(probability: f64) -> f64 {
    let (mut low, mut high) = (0.0, 6.0);
    for _ in 0..40 {
        let middle: f64 = (low + high) / 2.0;
        if erf(middle / 2.0_f64.sqrt()) < probability {
            low = middle;
        } else {
            high = middle;
        }
    }
    (low + high) / 2.0
}

fn erf(x: f64) -> f64 {
    let t = 1.0 / (1.0 + 0.3275911 * x);
    let sum = t
        * (0.254829592 + t * (-0.284496736 + t * (1.421413741 + t * (-1.453152027 + t * 1.061405429))));
    1.0 - sum * (-x * x).exp()
}
