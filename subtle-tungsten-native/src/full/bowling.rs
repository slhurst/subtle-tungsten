//! `BowlingSituation`, `BowlingPlan`, `Variety`, `RecentBalls`, `TargetChooser`, `SetUps`, `SetUpReader`,
//! `VariationChooser`, `VariationReader`, `Variations`, `Delivering`, `Breeze`, `Bouncer`, `Swing`, `Length`, `Line`
//! and `WideLines`.

use super::fields::Depth;
use super::surface::PitchInPlay;
use super::types::*;
use crate::ball::{movement_factor, swing_factor, NEW_BALL_OVERS, REVERSE_SWING_FROM};
use crate::java_random::{JavaRandom, SplittableRandom};
use crate::model::{Batting, Bowling, Hand, Sky, Style};

/// `Length`, in the Java's order, from the fullest.
#[derive(Clone, Copy, Debug, PartialEq, Eq, PartialOrd, Ord)]
pub enum Length {
    FullToss,
    Yorker,
    Full,
    Good,
    BackOfLength,
    Short,
}

const SPIN_MPH: i32 = 50;
const PACE_MPH: i32 = 85;
const PACES: usize = (PACE_MPH - SPIN_MPH + 1) as usize;

/// Where each length but the short ball, which has no end, ends at each speed, in metres from the stumps.
const UP_TO_M: [[f64; 5]; PACES] = {
    const ENDS: [(f64, f64); 5] = [(0.0, 0.0), (1.0, 2.0), (3.0, 6.0), (5.0, 8.0), (6.5, 10.0)];
    let mut up_to = [[0.0; 5]; PACES];
    let mut i = 0;
    while i < PACES {
        let pace = i as f64 / (PACE_MPH - SPIN_MPH) as f64;
        let mut length = 0;
        while length < 5 {
            let (spin, fast) = ENDS[length];
            up_to[i][length] = spin + (fast - spin) * pace;
            length += 1;
        }
        i += 1;
    }
    up_to
};

impl Length {
    pub const ALL: [Length; 6] =
        [Length::FullToss, Length::Yorker, Length::Full, Length::Good, Length::BackOfLength, Length::Short];

    #[inline]
    pub fn of(spot: PitchSpot, speed_in_mph: i32) -> Length {
        let up_to = &UP_TO_M[Self::pace_index(speed_in_mph)];
        let place = up_to.iter().position(|&end| spot.from_stumps_m <= end).unwrap_or(5);
        Self::ALL[place]
    }

    pub fn middle_m(self, speed_in_mph: i32) -> f64 {
        match self {
            Length::FullToss => -self.half_width_m(speed_in_mph),
            Length::Short => Length::BackOfLength.up_to_m(speed_in_mph) + self.half_width_m(speed_in_mph),
            _ => self.up_to_m(speed_in_mph) - self.half_width_m(speed_in_mph),
        }
    }

    pub fn half_width_m(self, speed_in_mph: i32) -> f64 {
        let measured = match self {
            Length::FullToss => Length::Yorker,
            Length::Short => Length::BackOfLength,
            _ => self,
        };
        let up_to = &UP_TO_M[Self::pace_index(speed_in_mph)];
        (up_to[measured as usize] - up_to[measured as usize - 1]) / 2.0
    }

    pub fn up_to_m(self, speed_in_mph: i32) -> f64 {
        UP_TO_M[Self::pace_index(speed_in_mph)].get(self as usize).copied().unwrap_or(f64::INFINITY)
    }

    fn pace_index(speed_in_mph: i32) -> usize {
        (speed_in_mph.clamp(SPIN_MPH, PACE_MPH) - SPIN_MPH) as usize
    }
}

/// `Line`, in the Java's order, from the leg side.
#[derive(Clone, Copy, Debug, PartialEq, Eq, PartialOrd, Ord)]
pub enum Line {
    WideDownLeg,
    Leg,
    Stumps,
    OffChannel,
    WideOutsideOff,
}

impl Line {
    pub const ALL: [Line; 5] =
        [Line::WideDownLeg, Line::Leg, Line::Stumps, Line::OffChannel, Line::WideOutsideOff];
    const CHANNEL_CM: f64 = 30.0;

    #[inline]
    pub fn of(spot: PitchSpot, hand: Hand) -> Line {
        let offside = spot.offside_cm(hand);
        if offside < -PitchSpot::HALF_STUMPS_CM - Self::CHANNEL_CM {
            Line::WideDownLeg
        } else if offside < -PitchSpot::HALF_STUMPS_CM {
            Line::Leg
        } else if offside <= PitchSpot::HALF_STUMPS_CM {
            Line::Stumps
        } else if offside <= PitchSpot::HALF_STUMPS_CM + Self::CHANNEL_CM {
            Line::OffChannel
        } else {
            Line::WideOutsideOff
        }
    }

    pub fn middle_offside_cm(self) -> f64 {
        let beside_stumps = PitchSpot::HALF_STUMPS_CM + Self::CHANNEL_CM / 2.0;
        match self {
            Line::WideDownLeg => -beside_stumps - Self::CHANNEL_CM,
            Line::Leg => -beside_stumps,
            Line::Stumps => 0.0,
            Line::OffChannel => beside_stumps,
            Line::WideOutsideOff => beside_stumps + Self::CHANNEL_CM,
        }
    }

    pub fn half_width_cm(self) -> f64 {
        if self == Line::Stumps {
            PitchSpot::HALF_STUMPS_CM
        } else {
            Self::CHANNEL_CM / 2.0
        }
    }
}

/// `WideLines`.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct WideLines {
    pub offside_cm: f64,
    pub legside_cm: f64,
}

impl WideLines {
    pub const TEST: WideLines = WideLines { offside_cm: 76.0, legside_cm: 48.0 };
    pub const FIFTY_OVER: WideLines = WideLines { offside_cm: 47.0, legside_cm: 30.0 };
    pub const TWENTY_OVER: WideLines = WideLines { offside_cm: 44.0, legside_cm: 27.0 };

    pub fn of(match_type: &MatchType) -> WideLines {
        match match_type.tempo {
            Tempo::Long => Self::TEST,
            Tempo::OneDay => Self::FIFTY_OVER,
            Tempo::Twenty20 => Self::TWENTY_OVER,
        }
    }

    pub fn is_wide(&self, passing: PitchSpot, hand: Hand) -> bool {
        let offside = passing.offside_cm(hand);
        offside > self.offside_cm || offside < -self.legside_cm
    }
}

/// `Bouncer`.
pub struct Bouncer;

impl Bouncer {
    pub fn is(trajectory: Option<&Trajectory>, bowling: &Bowling) -> bool {
        !bowling.style.is_spin()
            && trajectory.is_some_and(|t| Length::of(t.landed, bowling.speed) == Length::Short)
    }

    /// `Bouncer.in`.
    pub fn in_over(balls: &[BallResult], bowling: &Bowling) -> i32 {
        balls.iter().filter(|b| Self::is(b.trajectory.as_ref(), bowling)).count() as i32
    }

    /// `MatchType.getBouncersPerOver`.
    pub fn per_over(match_type: &MatchType) -> i32 {
        if match_type.tempo == Tempo::Twenty20 {
            1
        } else {
            2
        }
    }
}

/// `Swing`.
pub struct Swing;

impl Swing {
    const REVERSE: f64 = 0.5;

    fn reverses(bowling: &Bowling, ball_age: i32, light: PlayingLight) -> bool {
        !light.pink_ball()
            && matches!(bowling.style, Style::Fast | Style::FastMedium)
            && ball_age > REVERSE_SWING_FROM
    }

    /// 1 for a ball that swings to the bowler's right, and -1 for one that swings to their left.
    pub fn direction(bowling: &Bowling, ball_age: i32, light: PlayingLight) -> i32 {
        if (bowling.arm == Hand::Right) == Self::reverses(bowling, ball_age, light) {
            1
        } else {
            -1
        }
    }

    pub fn in_the_ball(bowling: &Bowling, ball_age: i32, light: PlayingLight) -> f64 {
        if Self::reverses(bowling, ball_age, light) {
            Self::REVERSE
        } else {
            (1.0 - ball_age as f64 / (2 * NEW_BALL_OVERS) as f64).max(0.0)
        }
    }
}

/// `Breeze`.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Breeze {
    pub behind: f64,
    pub across: f64,
}

impl Breeze {
    pub const NONE: Breeze = Breeze { behind: 0.0, across: 0.0 };

    const PACE_RATING_PER_MPH: f64 = 0.05;
    const DRIFT_RATING_PER_MPH: f64 = 0.15;
    const SWING_RATING_PER_MPH: f64 = 0.2;
    const SWING_PER_MPH: f64 = 0.03;
    const EFFORT_PER_MPH: f64 = 0.012;
    const SPELL_RATING_PER_MPH: f64 = 0.1;

    /// `towards` is the end the over is bowled towards.
    pub fn of(wind: Wind, towards: End) -> Breeze {
        if wind.calm() {
            return Self::NONE;
        }
        let ball = if towards == End::A { 0.0 } else { 180.0 };
        Breeze { behind: wind.along(ball), across: wind.along(ball - 90.0) }
    }

    pub fn none(&self) -> bool {
        self.behind == 0.0 && self.across == 0.0
    }

    pub fn rating(&self, bowling: &Bowling, ball_age: i32, light: PlayingLight) -> f64 {
        if self.none() {
            return 0.0;
        }
        if bowling.style.is_spin() {
            return -self.behind * Self::DRIFT_RATING_PER_MPH * movement_factor(bowling);
        }
        self.behind * Self::PACE_RATING_PER_MPH
            + self.with_the_swing(bowling, ball_age, light)
                * Self::SWING_RATING_PER_MPH
                * Swing::in_the_ball(bowling, ball_age, light)
                * swing_factor(bowling)
    }

    pub fn end_preference(&self, bowling: &Bowling, ball_age: i32, light: PlayingLight) -> f64 {
        if self.none() {
            return 0.0;
        }
        let spell = if bowling.style.is_spin() { 0.0 } else { self.behind * Self::SPELL_RATING_PER_MPH };
        2.0 * (self.rating(bowling, ball_age, light) + spell)
    }

    pub fn swing(&self, bowling: &Bowling, ball_age: i32, light: PlayingLight) -> f64 {
        if self.none() {
            1.0
        } else {
            (1.0 + Self::SWING_PER_MPH * self.with_the_swing(bowling, ball_age, light)).clamp(0.4, 1.6)
        }
    }

    pub fn effort(&self, style: Style) -> f64 {
        if self.none() || style.is_spin() {
            1.0
        } else {
            (1.0 - Self::EFFORT_PER_MPH * self.behind).clamp(0.6, 1.4)
        }
    }

    fn with_the_swing(&self, bowling: &Bowling, ball_age: i32, light: PlayingLight) -> f64 {
        self.across * Swing::direction(bowling, ball_age, light) as f64
    }
}

impl Dismissals {
    pub const NONE: Dismissals = Dismissals { times: 0, at_stumps: 0 };

    pub fn at_the_stumps(&self) -> bool {
        self.times > 1 && self.at_stumps * 2 >= self.times
    }
}

/// `SetUp.Kind`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum SetUpKind {
    None,
    TheOtherWay,
    FullAfterShort,
    StraightOn,
}

/// `SetUp`, whose edges are the ball calculator's.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct SetUp {
    pub kind: SetUpKind,
    pub read_chance: f64,
}

impl SetUp {
    pub const NONE: SetUp = SetUp { kind: SetUpKind::None, read_chance: 0.0 };
}

impl VariationKind {
    /// How fast it is, as a share of the bowler's usual speed.
    pub fn pace(self) -> f64 {
        match self {
            VariationKind::Stock => 1.0,
            VariationKind::Googly => 0.98,
            VariationKind::TopSpinner => 1.02,
            VariationKind::ArmBall => 1.08,
            VariationKind::SlowerBall => 0.8,
            VariationKind::Cutter => 0.93,
        }
    }
}

impl Variation {
    pub fn repertoire(bowling: &Bowling) -> &'static [VariationKind] {
        if bowling.accuracy == bowling.overall && bowling.movement == bowling.overall {
            return &[];
        }
        match bowling.style {
            Style::WristSpin => &[VariationKind::Googly, VariationKind::TopSpinner],
            Style::FingerSpin => &[VariationKind::ArmBall],
            _ => &[VariationKind::SlowerBall, VariationKind::Cutter],
        }
    }
}

/// `RecentBalls`: the kinds of a bowler's last twelve balls, four bits each, the latest lowest.
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
pub struct RecentBalls {
    pub packed: u64,
}

impl RecentBalls {
    pub const NONE: RecentBalls = RecentBalls { packed: 0 };
    const BITS: u32 = 4;
    const ALL: u64 = (1 << (Self::BITS * 12)) - 1;

    /// A ball that wasn't landed counts as a stock ball.
    pub fn after(self, ball: &BallResult) -> RecentBalls {
        self.after_kind(ball.trajectory.map_or(VariationKind::Stock, |t| t.variation.kind))
    }

    pub fn after_kind(self, kind: VariationKind) -> RecentBalls {
        RecentBalls { packed: (self.packed << Self::BITS | kind as u64) & Self::ALL }
    }

    /// How many of them were this variation, which is never asked about stock balls.
    pub fn count(self, kind: VariationKind) -> i32 {
        let mut count = 0;
        let mut left = self.packed;
        while left != 0 {
            count += (left & 0xf == kind as u64) as i32;
            left >>= Self::BITS;
        }
        count
    }
}

/// `Variety`.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Variety {
    pub tempo: Tempo,
    pub recent: RecentBalls,
    pub whim: f64,
}

impl Variety {
    pub const NONE: Variety = Variety { tempo: Tempo::Long, recent: RecentBalls::NONE, whim: 1.0 };
}

/// `BowlingSituation`, borrowing what the match already holds, as one is made for every ball.
#[derive(Clone, Copy, Debug)]
pub struct BowlingSituation<'a> {
    pub bowler: &'a Player,
    pub batter: &'a Player,
    pub phase: Phase,
    pub ball_age: i32,
    pub fatigue: f64,
    pub weather: Weather,
    pub rough: &'a [Rough],
    pub cracks: &'a [PitchArea],
    pub patches: &'a [PitchArea],
    /// `FieldEffect.Placed`, or nothing for `FieldEffect.STANDARD`.
    pub field: Option<&'a Field>,
    pub wide_lines: WideLines,
    pub category: Category,
    pub aimed_at: &'a [PitchSpot],
    pub bouncers_left: i32,
    pub history: Dismissals,
    pub variety: Variety,
    pub breeze: Breeze,
}

impl<'a> BowlingSituation<'a> {
    /// `BowlingSituation.of`: a situation that calls for nothing special, to be changed with struct update syntax.
    pub fn of(bowler: &'a Player, batter: &'a Player) -> BowlingSituation<'a> {
        BowlingSituation {
            bowler,
            batter,
            phase: Phase::None,
            ball_age: NEW_BALL_OVERS,
            fatigue: 0.0,
            weather: Weather::NEUTRAL,
            rough: &[],
            cracks: &[],
            patches: &[],
            field: None,
            wide_lines: WideLines::TEST,
            category: Category::Men,
            aimed_at: &[],
            bouncers_left: 2,
            history: Dismissals::NONE,
            variety: Variety::NONE,
            breeze: Breeze::NONE,
        }
    }

    fn hand(&self) -> Hand {
        self.batter.ratings.batting.hand
    }

    fn bowling(&self) -> &'a Bowling {
        &self.bowler.ratings.bowling
    }
}

/// `BowlingPlan`.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct BowlingPlan {
    pub angle: Angle,
    pub target: PitchSpot,
    pub set_up: SetUpKind,
    pub variation: VariationKind,
}

impl BowlingPlan {
    pub fn new(angle: Angle, target: PitchSpot) -> BowlingPlan {
        BowlingPlan { angle, target, set_up: SetUpKind::None, variation: VariationKind::Stock }
    }
}

/// `TargetChooser.Packed`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Packed {
    Off,
    Leg,
    Neither,
}

/// `TargetChooser`.
pub struct TargetChooser;

impl TargetChooser {
    pub const SHORT_BALL_MPH: i32 = 80;
    const TAIL_RATING: i32 = 40;
    const SQUARE_LEG_ANGLE: i32 = -90;
    const LEG_SIDE_FIELD: usize = 6;
    const OFF_SIDE_FIELD: usize = 7;
    const ROUGH_WORTH_AIMING_AT: f64 = 0.15;
    const ROUGH_CLEAR_OF_WIDE_LINE_CM: f64 = 25.0;

    pub fn choose(situation: &BowlingSituation) -> BowlingPlan {
        let stock = Self::stock(situation);
        match SetUps::next(situation) {
            SetUpKind::None => {
                BowlingPlan { variation: VariationChooser::choose(situation, &stock), ..stock }
            }
            set_up => SetUps::plan(set_up, &stock, situation),
        }
    }

    fn stock(situation: &BowlingSituation) -> BowlingPlan {
        let bowling = situation.bowling();
        let hand = situation.hand();
        let spin = bowling.style.is_spin();
        let round = bowling.arm == Hand::Right
            && hand == Hand::Left
            && (!spin || bowling.style == Style::FingerSpin);
        let angle = if round { Angle::RoundTheWicket } else { Angle::OverTheWicket };
        if spin {
            let worth = situation.rough.iter().find(|r| Self::worth_aiming_at(r, hand, &situation.wide_lines));
            if let Some(rough) = worth {
                return BowlingPlan::new(Self::angle_from(bowling.arm, rough.centre.line_cm), rough.centre);
            }
        }
        let field = situation.field.unwrap_or_else(|| FieldPreset::Standard.field(situation.phase, bowling.style));
        let mut length = Length::Good;
        let mut line = Line::OffChannel;
        let quick = bowling.speed_as_mens(situation.category) >= Self::SHORT_BALL_MPH;
        if spin {
            if bowling.turns_away_from(hand) || situation.history.at_the_stumps() {
                line = Line::Stumps;
            }
        } else if quick
            && situation.bouncers_left > 0
            && (Self::is_tail_ender(situation) || Self::is_set_for_the_short_ball(field))
        {
            length = Length::Short;
            line = Line::Stumps;
        } else if situation.phase == Phase::DeathOvers {
            length = Length::Yorker;
            line = Line::Stumps;
        } else if quick && Self::is_tail_ender(situation) {
            length = Length::Full;
            line = Line::Stumps;
        } else if situation.ball_age < NEW_BALL_OVERS
            && (situation.weather.sky == Sky::Overcast || situation.weather.light.under_lights())
        {
            length = Length::Full;
        }
        if length != Length::Short && situation.history.at_the_stumps() {
            line = Line::Stumps;
        }
        if length != Length::Yorker && length != Length::Short {
            let mut blemishes = situation.cracks.iter().chain(situation.patches);
            if let Some(blemish) = blemishes.find(|area| Self::worth_hitting(area.centre, bowling, hand)) {
                return BowlingPlan::new(angle, blemish.centre);
            }
            line = Self::towards(field, line);
        }
        BowlingPlan::new(
            angle,
            PitchSpot::for_batter(length.middle_m(bowling.speed), line.middle_offside_cm(), hand),
        )
    }

    pub fn is_tail_ender(situation: &BowlingSituation) -> bool {
        situation.batter.ratings.batting.overall < Self::TAIL_RATING
    }

    pub fn is_set_for_the_short_ball(field: &Field) -> bool {
        field.count(|p| p.is_leg_side() && p.depth() == Depth::Close) >= 1
            && field.count(|p| p.is_leg_side() && p.depth() == Depth::Deep && p.angle() <= Self::SQUARE_LEG_ANGLE)
                >= 2
    }

    pub fn towards(field: &Field, stock: Line) -> Line {
        match Self::packed_side(field) {
            Packed::Leg if stock == Line::OffChannel => Line::Stumps,
            Packed::Leg => Line::Leg,
            Packed::Off if stock == Line::Stumps => Line::OffChannel,
            Packed::Off | Packed::Neither => stock,
        }
    }

    pub fn packed_side(field: &Field) -> Packed {
        let leg_side = field.count(Position::is_leg_side);
        if leg_side >= Self::LEG_SIDE_FIELD {
            Packed::Leg
        } else if field.positions.len() - leg_side >= Self::OFF_SIDE_FIELD {
            Packed::Off
        } else {
            Packed::Neither
        }
    }

    pub fn worth_aiming_at(rough: &Rough, hand: Hand, wide_lines: &WideLines) -> bool {
        let offside = rough.centre.offside_cm(hand);
        rough.depth >= Self::ROUGH_WORTH_AIMING_AT
            && offside > PitchSpot::HALF_STUMPS_CM
            && offside <= wide_lines.offside_cm - Self::ROUGH_CLEAR_OF_WIDE_LINE_CM
    }

    fn worth_hitting(spot: PitchSpot, bowling: &Bowling, hand: Hand) -> bool {
        matches!(Length::of(spot, bowling.speed), Length::Full | Length::Good | Length::BackOfLength)
            && matches!(Line::of(spot, hand), Line::Stumps | Line::OffChannel)
    }

    fn angle_from(arm: Hand, line_cm: f64) -> Angle {
        Angle::of((arm == Hand::Right) == (line_cm < 0.0), true)
    }
}

/// `SetUps`.
pub struct SetUps;

impl SetUps {
    const SET_UP_BALLS: usize = 2;

    pub fn next(situation: &BowlingSituation) -> SetUpKind {
        let aimed_at = situation.aimed_at;
        if (0..aimed_at.len()).any(|i| Self::set_up_after(&aimed_at[..i], situation) != SetUpKind::None) {
            return SetUpKind::None;
        }
        Self::set_up_after(aimed_at, situation)
    }

    fn set_up_after(aimed_at: &[PitchSpot], situation: &BowlingSituation) -> SetUpKind {
        let Some(&last) = aimed_at.last() else {
            return SetUpKind::None;
        };
        let bowling = situation.bowling();
        let enough = aimed_at.len() == Self::SET_UP_BALLS;
        if bowling.style.is_spin() {
            return if enough { SetUpKind::StraightOn } else { SetUpKind::None };
        }
        if Length::of(last, bowling.speed) == Length::Short {
            return SetUpKind::FullAfterShort;
        }
        let hand = situation.hand();
        if enough
            && Self::swings(bowling, situation.ball_age)
            && aimed_at.iter().all(|&spot| Line::of(spot, hand) == Line::OffChannel)
        {
            SetUpKind::TheOtherWay
        } else {
            SetUpKind::None
        }
    }

    fn plan(kind: SetUpKind, stock: &BowlingPlan, situation: &BowlingSituation) -> BowlingPlan {
        let target = if kind == SetUpKind::FullAfterShort {
            let from_stumps_m = Length::Yorker.middle_m(situation.bowling().speed);
            PitchSpot::for_batter(from_stumps_m, Line::Stumps.middle_offside_cm(), situation.hand())
        } else {
            stock.target
        };
        BowlingPlan { angle: stock.angle, target, set_up: kind, variation: VariationKind::Stock }
    }

    fn swings(bowling: &Bowling, ball_age: i32) -> bool {
        let quick = matches!(bowling.style, Style::Fast | Style::FastMedium);
        ball_age < NEW_BALL_OVERS || (quick && ball_age > REVERSE_SWING_FROM)
    }
}

/// `SetUpReader`.
pub struct SetUpReader;

impl SetUpReader {
    const BASE_CHANCE: f64 = 0.45;
    const PER_COMPOSURE_POINT: f64 = 0.004;
    const PER_ABILITY_POINT: f64 = 0.004;
    const PER_VARIATION_POINT: f64 = 0.004;
    const SET: f64 = 0.1;
    const SET_BALLS: i32 = 30;
    const LEAST_CHANCE: f64 = 0.1;

    pub fn read(kind: SetUpKind, batting: &Batting, balls_faced: i32, bowler: &Player) -> SetUp {
        let ability = match kind {
            SetUpKind::None => return SetUp::NONE,
            SetUpKind::TheOtherWay => batting.seam,
            SetUpKind::FullAfterShort => batting.short_ball,
            SetUpKind::StraightOn => batting.spin,
        };
        let mut chance = Self::BASE_CHANCE
            + (batting.composure - 50) as f64 * Self::PER_COMPOSURE_POINT
            + (ability - 50) as f64 * Self::PER_ABILITY_POINT
            + Self::SET * (balls_faced as f64 / Self::SET_BALLS as f64).min(1.0);
        let variation = bowler.variation - bowler.ratings.bowling.overall;
        if variation != 0 {
            chance -= variation as f64 * Self::PER_VARIATION_POINT;
        }
        SetUp { kind, read_chance: chance.clamp(Self::LEAST_CHANCE, 1.0 - Self::LEAST_CHANCE) }
    }
}

/// `VariationChooser`.
pub struct VariationChooser;

impl VariationChooser {
    const USUAL_SKILL: f64 = 75.0;
    const LEAST_SKILL: f64 = 0.3;
    const MOST_SKILL: f64 = 1.3;
    const HELD_BACK: f64 = 0.12;
    const LEAST_HELD_BACK: f64 = 0.2;
    const GOOGLY_TURNING_AWAY: f64 = 1.4;
    const GOOGLY_TURNING_IN: f64 = 0.8;
    const TO_THE_TAIL: f64 = 0.4;
    const OLD_BALL_CUTTERS: f64 = 2.0;
    const SOFT_FROM: i32 = 25;

    pub fn choose(situation: &BowlingSituation, stock: &BowlingPlan) -> VariationKind {
        let mut whim = situation.variety.whim;
        if whim >= 1.0 || !Self::suits(stock, situation.bowling()) {
            return VariationKind::Stock;
        }
        for &kind in Variation::repertoire(situation.bowling()) {
            whim -= Self::share(kind, situation);
            if whim < 0.0 {
                return kind;
            }
        }
        VariationKind::Stock
    }

    fn suits(stock: &BowlingPlan, bowling: &Bowling) -> bool {
        if bowling.style.is_spin() {
            !stock.angle.wide()
        } else {
            Length::of(stock.target, bowling.speed) != Length::Short
        }
    }

    fn share(kind: VariationKind, situation: &BowlingSituation) -> f64 {
        let skill = Self::skill(kind, situation.bowler) as f64 / Self::USUAL_SKILL;
        let recent = situation.variety.recent.count(kind) as f64;
        let mut share = Self::usual_share(kind, situation)
            * skill.clamp(Self::LEAST_SKILL, Self::MOST_SKILL)
            * (1.0 - Self::HELD_BACK * recent).max(Self::LEAST_HELD_BACK);
        if kind == VariationKind::Googly {
            share *= if situation.bowling().turns_away_from(situation.hand()) {
                Self::GOOGLY_TURNING_IN
            } else {
                Self::GOOGLY_TURNING_AWAY
            };
        }
        if TargetChooser::is_tail_ender(situation) {
            share * Self::TO_THE_TAIL
        } else {
            share
        }
    }

    fn usual_share(kind: VariationKind, situation: &BowlingSituation) -> f64 {
        let by_tempo = |long, one_day, twenty20| match situation.variety.tempo {
            Tempo::Long => long,
            Tempo::OneDay => one_day,
            Tempo::Twenty20 => twenty20,
        };
        match kind {
            VariationKind::Stock => 0.0,
            VariationKind::Googly => by_tempo(0.12, 0.18, 0.25),
            VariationKind::TopSpinner => by_tempo(0.08, 0.08, 0.1),
            VariationKind::ArmBall => by_tempo(0.1, 0.12, 0.16),
            VariationKind::SlowerBall => match situation.phase {
                Phase::None => 0.01,
                Phase::Powerplay => by_tempo(0.01, 0.03, 0.08),
                Phase::MiddleOvers => by_tempo(0.01, 0.08, 0.2),
                Phase::DeathOvers => by_tempo(0.01, 0.28, 0.36),
            },
            VariationKind::Cutter => match situation.phase {
                Phase::None if situation.ball_age >= Self::SOFT_FROM => 0.04 * Self::OLD_BALL_CUTTERS,
                Phase::None => 0.04,
                Phase::Powerplay => 0.03,
                Phase::MiddleOvers | Phase::DeathOvers => 0.1,
            },
        }
    }

    /// How well a bowler bowls a variation. A stock ball, which is none, is never asked about.
    pub fn skill(kind: VariationKind, bowler: &Player) -> i32 {
        match kind {
            VariationKind::Stock => bowler.ratings.bowling.overall,
            VariationKind::Googly | VariationKind::TopSpinner | VariationKind::ArmBall => bowler.variation,
            VariationKind::SlowerBall => bowler.ratings.bowling.death,
            VariationKind::Cutter => bowler.ratings.bowling.seam,
        }
    }
}

/// `VariationReader`.
pub struct VariationReader;

impl VariationReader {
    const BASE_CHANCE: f64 = 0.45;
    const PER_POINT: f64 = 0.01;
    const SET: f64 = 0.12;
    const SET_BALLS: i32 = 30;
    const PER_RECENT: f64 = 0.05;
    const LEAST_CHANCE: f64 = 0.1;

    pub fn chance(
        kind: VariationKind,
        batting: &Batting,
        balls_faced: i32,
        bowler: &Player,
        recent: RecentBalls,
    ) -> f64 {
        let ability = if bowler.style().is_spin() { batting.spin } else { batting.seam };
        let chance = Self::BASE_CHANCE
            + (ability - VariationChooser::skill(kind, bowler)) as f64 * Self::PER_POINT
            + Self::SET * (balls_faced as f64 / Self::SET_BALLS as f64).min(1.0)
            + Self::PER_RECENT * recent.count(kind) as f64;
        chance.clamp(Self::LEAST_CHANCE, 1.0 - Self::LEAST_CHANCE)
    }
}

/// `Variations`.
#[derive(Clone, Debug)]
pub struct Variations {
    random: SplittableRandom,
}

impl Variations {
    const SALT: i64 = 0x474F4F474C59;

    pub fn seeded(random: SplittableRandom) -> Variations {
        Variations { random }
    }

    pub fn for_match(seed: i64) -> Variations {
        Self::seeded(SplittableRandom::new(seed ^ Self::SALT))
    }

    pub fn whim(&mut self, bowler: &Player) -> f64 {
        if Variation::repertoire(&bowler.ratings.bowling).is_empty() {
            1.0
        } else {
            self.random.next_double()
        }
    }

    /// `chance` is only asked for when the ball isn't a stock ball, though the Java works it out before it calls.
    pub fn faced(&mut self, kind: VariationKind, chance: impl FnOnce() -> f64) -> Variation {
        if kind == VariationKind::Stock {
            Variation::STOCK
        } else {
            Variation { kind, picked: self.random.next_double() < chance() }
        }
    }
}

/// `Delivering`, which is the only `TrajectoryModel`.
#[derive(Clone, Debug)]
pub struct Delivering {
    random: SplittableRandom,
    /// The last probability asked about and its quantile, as a bowler's is the same all over.
    last_quantile: (f64, f64),
}

impl Delivering {
    const HIT_AT_LEAST_ACCURATE: f64 = 0.35;
    const HIT_RANGE: f64 = 0.5;
    const SWING_CM: f64 = 20.0;
    const LIGHTS_SWING: f64 = 1.4;
    const SEAM_CM: f64 = 15.0;
    const TURN_CM: f64 = 40.0;
    const UNEVEN_CHANCE: f64 = 0.3;
    const PATCH_CHANCE: f64 = 0.3;
    const WIDE_LINE_SPREAD: f64 = 1.1;
    const STRAIGHT_ON_TURN: f64 = 0.2;
    const GOOGLY_TURN: f64 = -0.85;
    const SLOWER_BALL_SWING: f64 = 0.4;
    const CUTTER_SWING: f64 = 0.5;
    const SLOWER_BALL_SEAM: f64 = 0.6;
    const CUTTER_SEAM: f64 = 1.5;

    pub fn seeded(random: SplittableRandom) -> Delivering {
        Delivering { random, last_quantile: (f64::NAN, f64::NAN) }
    }

    /// The generator as the balls bowled so far have left it.
    pub fn into_random(self) -> SplittableRandom {
        self.random
    }

    fn hit_chance(accuracy: f64) -> f64 {
        Self::HIT_AT_LEAST_ACCURATE + Self::HIT_RANGE * accuracy.clamp(0.0, 100.0) / 100.0
    }

    /// Bowls a ball at the end it's bowled `towards`. Its variation is left a stock ball, as whether the batter picks
    /// it isn't up to its path.
    pub fn bowl(
        &mut self,
        situation: &BowlingSituation,
        plan: &BowlingPlan,
        pitch: &PitchInPlay,
        towards: End,
    ) -> Trajectory {
        let bowling = situation.bowling();
        let hand = situation.hand();
        let on_the_day = situation.bowler.form as f64 - situation.fatigue;
        let movement = (bowling.movement as f64 + on_the_day).clamp(0.0, 100.0) / 100.0;
        let swing = (bowling.swing as f64 + on_the_day).clamp(0.0, 100.0) / 100.0;
        let seam = (bowling.seam as f64 + on_the_day).clamp(0.0, 100.0) / 100.0;
        let z = self.quantile(Self::hit_chance(bowling.accuracy as f64 + on_the_day).sqrt());
        let target = plan.target;
        let length_spread = Length::Good.half_width_m(bowling.speed) / z;
        let line_spread = Line::of(target, hand).half_width_cm() / z
            * if plan.angle.wide() { Self::WIDE_LINE_SPREAD } else { 1.0 };
        let random = &mut self.random;
        let length_draw = random.next_gaussian();
        let line_draw = random.next_gaussian();
        let swing_draw = random.next_gaussian();
        let deviation_draw = random.next_gaussian();
        let bounce_draw = random.next_double();
        let expected_swing = Self::expected_swing(situation, swing)
            * if plan.set_up == SetUpKind::TheOtherWay { -1.0 } else { 1.0 }
            * Self::swing_of(plan.variation);
        let swing_spread = (expected_swing.abs() / 2.0).min(line_spread / 2.0);
        let swing_variation = swing_draw * swing_spread;
        let line_miss = line_draw * (line_spread * line_spread - swing_spread * swing_spread).sqrt();
        let landed = target.plus(length_draw * length_spread, line_miss + swing_variation);
        let surface = pitch.at(towards, landed);
        let deviation = if bowling.style.is_spin() {
            let away = if hand == Hand::Left { 1 } else { -1 };
            let direction = if bowling.turns_away_from(hand) { away } else { -away };
            let turn = if plan.set_up == SetUpKind::StraightOn {
                Self::STRAIGHT_ON_TURN
            } else {
                Self::turn_of(plan.variation)
            };
            direction as f64 * Self::TURN_CM * turn * movement * surface.spin as f64 / 100.0
                * (1.0 + deviation_draw / 2.0)
        } else {
            Self::SEAM_CM * seam * surface.seam_movement as f64 / 100.0
                * Self::seam_of(plan.variation, bowling.arm, deviation_draw)
        };
        let uneven = Self::UNEVEN_CHANCE * surface.uneven_bounce as f64 / 100.0;
        let bounce = if bounce_draw < uneven / 2.0 {
            Bounce::KeptLow
        } else if bounce_draw < uneven {
            Bounce::Steep
        } else if bounce_draw < uneven + Self::PATCH_CHANCE {
            pitch.bounce_bias_at(towards, landed)
        } else {
            Bounce::True
        };
        Trajectory {
            angle: plan.angle,
            target,
            landed,
            swing_cm: expected_swing + swing_variation,
            deviation_cm: deviation,
            bounce,
            variation: Variation::STOCK,
        }
    }

    fn swing_of(variation: VariationKind) -> f64 {
        match variation {
            VariationKind::SlowerBall => Self::SLOWER_BALL_SWING,
            VariationKind::Cutter => Self::CUTTER_SWING,
            _ => 1.0,
        }
    }

    fn turn_of(variation: VariationKind) -> f64 {
        match variation {
            VariationKind::Googly => Self::GOOGLY_TURN,
            VariationKind::TopSpinner | VariationKind::ArmBall => Self::STRAIGHT_ON_TURN,
            _ => 1.0,
        }
    }

    fn seam_of(variation: VariationKind, arm: Hand, draw: f64) -> f64 {
        match variation {
            VariationKind::SlowerBall => Self::SLOWER_BALL_SEAM * draw,
            VariationKind::Cutter => {
                Self::CUTTER_SEAM * if arm == Hand::Right { 1.0 } else { -1.0 } * (1.0 + draw / 2.0)
            }
            _ => draw,
        }
    }

    fn expected_swing(situation: &BowlingSituation, swing: f64) -> f64 {
        let bowling = situation.bowling();
        if bowling.style.is_spin() {
            return 0.0;
        }
        let age = situation.ball_age;
        let weather = &situation.weather;
        let light = weather.light;
        let from_sky = match weather.sky {
            Sky::Clear => 0.5,
            Sky::Cloudy => 1.0,
            Sky::Overcast => 1.5,
        };
        Swing::direction(bowling, age, light) as f64
            * Self::SWING_CM
            * swing
            * Swing::in_the_ball(bowling, age, light)
            * from_sky
            * if weather.dew { 0.5 } else { 1.0 }
            * if light.under_lights() { Self::LIGHTS_SWING } else { 1.0 }
            * situation.breeze.swing(bowling, age, light)
    }

    fn quantile(&mut self, probability: f64) -> f64 {
        if self.last_quantile.0 != probability {
            self.last_quantile = (probability, Self::two_sided_quantile(probability));
        }
        self.last_quantile.1
    }

    fn two_sided_quantile(probability: f64) -> f64 {
        let mut low = 0.0;
        let mut high = 6.0;
        for _ in 0..40 {
            let middle = (low + high) / 2.0;
            if Self::erf(middle / 2.0_f64.sqrt()) < probability {
                low = middle;
            } else {
                high = middle;
            }
        }
        (low + high) / 2.0
    }

    /// Abramowitz and Stegun's approximation 7.1.26.
    #[allow(clippy::excessive_precision)]
    fn erf(x: f64) -> f64 {
        let t = 1.0 / (1.0 + 0.3275911 * x);
        let sum = t
            * (0.254829592 + t * (-0.284496736 + t * (1.421413741 + t * (-1.453152027 + t * 1.061405429))));
        1.0 - sum * (-x * x).exp()
    }
}
