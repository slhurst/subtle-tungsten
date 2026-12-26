//! `Delivery` and what it comes to for `ball::calculate_full`: `LandingEffect`, `FieldOdds`, `CatchingWeights`,
//! `ShotZones`, `GroundEffect`, `GroundOdds`, `WindOdds`, `BallWear`, `PinkBall`, `VariationOdds`, `UnorthodoxOdds`,
//! `SetUp`'s edges, `Confidence`, `Leadership` and `Approach.of(FieldReading)`, with `Boundary` and `BatterState`.
//!
//! `Delivery::full` puts them together as `NativeBallCalculator` does for the app's balls.

use super::bowling::{Bouncer, Breeze, Length, Line, SetUp, SetUpKind, WideLines};
use super::fields::{Depth, FieldReading};
use super::types::*;
use crate::ball::{
    self, clamp, movement_factor, swing_factor, Ball, BatterState, Farming, FullDelivery, KeeperStance, Pressure,
    Unorthodox, WideCall, NEW_BALL_OVERS, REVERSE_SWING_FROM,
};
use crate::java_random::JavaRandom;
use crate::model::{Batting, Bowling, Hand, Style};
use std::sync::LazyLock;

/// `Landing.Pitched`. The Java's neutral landing, of a ball that isn't modelled landing anywhere, is none.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Pitched {
    pub trajectory: Trajectory,
    /// The pitch where it landed.
    pub surface: Pitch,
}

/// `FieldEffect`: the field that's set, or none for the standard one of the phase and bowler.
pub type FieldEffect<'a> = Option<&'a Field>;

impl SetUp {
    pub fn survival_edge(&self) -> f64 {
        if self.kind == SetUpKind::None {
            0.0
        } else {
            self.read_chance * 6.0 + (1.0 - self.read_chance) * -8.0
        }
    }

    pub fn scoring_edge(&self) -> f64 {
        if self.kind == SetUpKind::None {
            0.0
        } else {
            self.read_chance * 6.0
        }
    }
}

/// `Confidence`: from -1 to 1 each.
#[derive(Clone, Copy, Debug, Default, PartialEq)]
pub struct Confidence {
    pub batter: f64,
    pub bowler: f64,
}

/// `Leadership`: the rating points each is lifted by their captain.
#[derive(Clone, Copy, Debug, Default, PartialEq)]
pub struct Leadership {
    pub batter: f64,
    pub bowler: f64,
}

/// `BallWear`.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct BallWear {
    pub spin_rating: f64,
    pub boundary_factor: f64,
}

impl BallWear {
    pub const NEUTRAL: BallWear = BallWear { spin_rating: 0.0, boundary_factor: 1.0 };

    pub fn of(match_type: &MatchType, age_in_play: i32) -> BallWear {
        if !match_type.is_multi_day() {
            return BallWear::NEUTRAL;
        }
        let newness = clamp(1.0 - age_in_play as f64 / NEW_BALL_OVERS as f64, 0.0, 1.0);
        let softness = clamp((age_in_play - NEW_BALL_OVERS) as f64 / 10.0, 0.0, 1.0);
        let roughness = clamp((age_in_play - REVERSE_SWING_FROM) as f64 / 20.0, 0.0, 1.0);
        BallWear {
            spin_rating: -8.0 * newness + 3.0 * roughness,
            // As the Java writes them, since 1.12 - 1 isn't quite 0.12
            boundary_factor: 1.0 + (1.12 - 1.0) * newness + (0.985 - 1.0) * softness,
        }
    }
}

impl BatterState {
    /// `BatterState.after`.
    pub fn after(self, ball: &BallResult) -> BatterState {
        let faced = (ball.extra != Some(Extra::Wide)) as i32;
        let batter_runs = match ball.extra {
            None => ball.runs,
            Some(Extra::NoBall) => ball.runs - 1,
            Some(_) => 0,
        };
        BatterState {
            balls_faced: self.balls_faced + faced,
            balls_since_break: self.balls_since_break + faced,
            runs: self.runs + batter_runs,
        }
    }

    pub fn after_break(self) -> BatterState {
        BatterState { balls_since_break: 0, ..self }
    }
}

impl Boundary {
    pub const REFERENCE_M: f64 = 68.0;
    pub const WOMEN_REFERENCE_M: f64 = 60.0;
    pub const REFERENCE: Boundary = Boundary::round(Self::REFERENCE_M);

    pub const fn round(metres: f64) -> Boundary {
        Boundary { radii_m: [metres; 16] }
    }

    /// `forWomen`: the rope brought in for a women's match.
    pub fn for_women(&self) -> Boundary {
        let mean = self.mean_m();
        if self.circular() {
            return Boundary::round(clamp(mean - 8.0, 55.0, 64.0));
        }
        let scale = (mean - 8.0) / mean;
        Boundary { radii_m: self.radii_m.map(|radius| clamp(radius * scale, 55.0, 64.0)) }
    }

    pub fn circular(&self) -> bool {
        self.radii_m.iter().all(|&radius| radius == self.radii_m[0])
    }

    pub fn distance_towards(&self, bearing_deg: f64) -> f64 {
        let at = ((bearing_deg % 360.0) + 360.0) % 360.0 / 22.5;
        let below = at.floor() as usize % 16;
        let above = (below + 1) % 16;
        let along = at - at.floor();
        self.radii_m[below] * (1.0 - along) + self.radii_m[above] * along
    }

    /// The mean of a rope that isn't round is a stream's average, whose sum Java compensates for rounding.
    pub fn mean_m(&self) -> f64 {
        if self.circular() {
            self.radii_m[0]
        } else {
            compensated_sum(self.radii_m.iter().copied()) / 16.0
        }
    }
}

/// `DoubleStream.sum()`, which carries the rounding error of each addition into the next.
pub fn compensated_sum(values: impl Iterator<Item = f64>) -> f64 {
    let (mut sum, mut compensation) = (0.0f64, 0.0f64);
    for value in values {
        let corrected = value - compensation;
        let next = sum + corrected;
        compensation = (next - sum) - corrected;
        sum = next;
    }
    sum - compensation
}

/// `GroundEffect`, with what's asked of its rope for every ball worked out once.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct GroundEffect {
    pub boundary: Boundary,
    pub towards: End,
    pub reference_m: f64,
    circular: bool,
    mean_m: f64,
}

impl GroundEffect {
    /// `new GroundEffect(boundary)`: a men's match's, with the ball bowled towards end A.
    pub fn new(boundary: Boundary) -> GroundEffect {
        GroundEffect {
            boundary,
            towards: End::A,
            reference_m: Boundary::REFERENCE_M,
            circular: boundary.circular(),
            mean_m: boundary.mean_m(),
        }
    }

    pub fn of(ground: &MatchGround) -> GroundEffect {
        GroundEffect::new(ground.boundary)
    }

    pub fn judged_as(self, category: Category) -> GroundEffect {
        let reference_m = match category {
            Category::Men => Boundary::REFERENCE_M,
            Category::Women => Boundary::WOMEN_REFERENCE_M,
        };
        GroundEffect { reference_m, ..self }
    }

    pub fn bowled_towards(self, towards: End) -> GroundEffect {
        GroundEffect { towards, ..self }
    }

    /// The bearing a shot at this angle to the batter goes on.
    #[inline]
    pub fn bearing(&self, angle: f64, hand: Hand) -> f64 {
        let off_side = if hand == Hand::Left { -angle } else { angle };
        match self.towards {
            End::A => 180.0 - off_side,
            End::B => -off_side,
        }
    }

    pub fn distance_m(&self, zone: Zone, hand: Hand) -> f64 {
        if self.circular {
            return self.mean_m;
        }
        self.boundary.distance_towards(self.bearing(middle(zone), hand))
    }

    fn average_distance_m(&self, weights: &[i32; 10], hand: Hand) -> f64 {
        if self.circular {
            return self.mean_m;
        }
        average(weights, |zone| self.distance_m(zone, hand))
    }

    /// `deepCatchFactor(Zone, BattingHand)`.
    pub fn deep_catch_factor(&self, zone: Zone, hand: Hand) -> f64 {
        GroundOdds::at(self.distance_m(zone, hand), self.reference_m).deep_catch_factor
    }
}

#[inline]
fn middle(zone: Zone) -> f64 {
    (zone.from() + zone.to()) as f64 / 2.0
}

/// The average over the zones of what each comes to, weighted by how often shots go there.
#[inline]
fn average(weights: &[i32; 10], of: impl Fn(Zone) -> f64) -> f64 {
    let (mut total, mut sum) = (0.0, 0.0);
    for zone in Zone::ALL {
        let weight = weights[zone as usize] as f64;
        total += weight;
        sum += weight * of(zone);
    }
    sum / total
}

const SIXES_PER_METRE: f64 = 0.055;
const DEEP_CATCHES_PER_METRE: f64 = 0.035;

/// `GroundOdds`.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct GroundOdds {
    pub boundary_factor: f64,
    pub six_factor: f64,
    pub deep_catch_factor: f64,
}

impl GroundOdds {
    pub fn at(distance_m: f64, reference_m: f64) -> GroundOdds {
        let shorter = reference_m - clamp(distance_m, 50.0, 80.0);
        let boundaries = 1.0 + 0.02 * shorter;
        GroundOdds {
            boundary_factor: boundaries,
            six_factor: (1.0 + SIXES_PER_METRE * shorter) / boundaries,
            deep_catch_factor: 1.0 - DEEP_CATCHES_PER_METRE * shorter,
        }
    }

    fn of(delivery: &Delivery) -> GroundOdds {
        let rope = GroundOdds::of_rope(delivery);
        let wind = &delivery.weather.wind;
        if wind.calm() {
            return rope;
        }
        let (ground, hand) = (&delivery.ground, delivery.batter.ratings.batting.hand);
        match delivery.towards {
            Some(zone) => {
                let carry = carry_m(wind, ground, middle(zone), hand);
                rope.in_wind(carry, carry)
            }
            None => {
                let carry = |weights| average(weights, |zone| carry_m(wind, ground, middle(zone), hand));
                rope.in_wind(carry(&USUAL_SHOTS), carry(&USUAL_SIXES))
            }
        }
    }

    fn of_rope(delivery: &Delivery) -> GroundOdds {
        let ground = &delivery.ground;
        if ground.circular {
            return GroundOdds::at(ground.mean_m, ground.reference_m);
        }
        let hand = delivery.batter.ratings.batting.hand;
        if let Some(zone) = delivery.towards {
            return GroundOdds::at(ground.distance_m(zone, hand), ground.reference_m);
        }
        let shots = GroundOdds::at(ground.average_distance_m(&USUAL_SHOTS, hand), ground.reference_m);
        let sixes = GroundOdds::at(ground.average_distance_m(&USUAL_SIXES, hand), ground.reference_m);
        GroundOdds {
            boundary_factor: shots.boundary_factor,
            six_factor: sixes.boundary_factor * sixes.six_factor / shots.boundary_factor,
            deep_catch_factor: shots.deep_catch_factor,
        }
    }

    /// `WindOdds.on(rope, shots, sixes)`.
    fn in_wind(self, shots: f64, sixes: f64) -> GroundOdds {
        let boundaries = 1.0 + 0.01 * sixes;
        GroundOdds {
            boundary_factor: self.boundary_factor * boundaries,
            six_factor: self.six_factor * (1.0 + SIXES_PER_METRE * sixes) / boundaries,
            deep_catch_factor: self.deep_catch_factor * (1.0 - DEEP_CATCHES_PER_METRE * shots),
        }
    }
}

/// `WindOdds.carryM`.
pub fn carry_m(wind: &Wind, ground: &GroundEffect, angle: f64, hand: Hand) -> f64 {
    if wind.calm() {
        return 0.0;
    }
    clamp(0.35 * wind.along(ground.bearing(angle, hand)), -12.0, 12.0)
}

/// `WindOdds.deepCatchFactor(Wind, GroundEffect, Zone, BattingHand)`.
pub fn wind_deep_catch_factor(wind: &Wind, ground: &GroundEffect, zone: Zone, hand: Hand) -> f64 {
    if wind.calm() {
        1.0
    } else {
        1.0 - DEEP_CATCHES_PER_METRE * carry_m(wind, ground, middle(zone), hand)
    }
}

/// `WindOdds.dropped`.
pub fn wind_dropped(wind: &Wind) -> f64 {
    1.0 + 0.015 * (wind.mph - 10.0).max(0.0)
}

/// `WindOdds.aimed`: how often shots go to each zone once the wind has had its say.
pub fn wind_aimed(weights: [i32; 10], delivery: &Delivery) -> [i32; 10] {
    let wind = &delivery.weather.wind;
    let keen = if wind.calm() {
        0.0
    } else {
        match (delivery.aggression, delivery.match_type.tempo) {
            (Aggression::Attack, _) => 1.0,
            (Aggression::Defend, _) | (Aggression::Neutral, Tempo::Long) => 0.0,
            (Aggression::Neutral, Tempo::Twenty20) => 0.6,
            (Aggression::Neutral, Tempo::OneDay) => 0.3,
        }
    };
    if keen == 0.0 {
        return weights;
    }
    let hand = delivery.batter.ratings.batting.hand;
    Zone::ALL.map(|zone| {
        let along = wind.along(delivery.ground.bearing(middle(zone), hand));
        let weight = (weights[zone as usize] * 100) as f64;
        (weight * clamp(1.0 + keen * 0.015 * along, 0.5, 1.5) + 0.5).floor() as i32
    })
}

/// `ShotZones.SHOTS`.
pub const USUAL_SHOTS: [i32; 10] = [12, 12, 18, 10, 6, 8, 12, 18, 12, 10];
/// `ShotZones.SIXES`.
pub const USUAL_SIXES: [i32; 10] = [18, 12, 8, 3, 1, 3, 14, 25, 12, 4];

/// How many lines and lengths there are for a ball to land on, and a place after them for one that lands nowhere.
const LANDINGS: usize = 5 * 6 + 1;
const NOWHERE: usize = LANDINGS - 1;

/// `ShotZones.SHOTS_BY_LANDING`.
const SHOTS_BY_LANDING: [[i32; 10]; LANDINGS] = {
    const LINES: [[i32; 10]; 5] = [
        [3, 2, 1, 1, 1, 1, 8, 15, 25, 30],
        [8, 6, 3, 2, 2, 3, 15, 18, 18, 20],
        [14, 12, 8, 6, 6, 8, 13, 13, 10, 10],
        [10, 13, 15, 13, 13, 15, 7, 6, 4, 3],
        [4, 8, 20, 25, 22, 18, 2, 2, 1, 1],
    ];
    const LENGTHS: [[i32; 10]; 6] = [
        [12, 12, 12, 5, 4, 4, 12, 18, 12, 6],
        [15, 12, 6, 4, 6, 12, 12, 8, 8, 15],
        [16, 16, 15, 7, 6, 8, 14, 11, 7, 7],
        [10, 10, 10, 10, 10, 10, 10, 10, 10, 10],
        [7, 8, 10, 15, 14, 12, 8, 11, 14, 12],
        [3, 3, 5, 18, 15, 15, 4, 18, 22, 18],
    ];
    let mut landings = [USUAL_SHOTS; LANDINGS];
    let mut i = 0;
    while i < NOWHERE {
        let mut zone = 0;
        while zone < 10 {
            landings[i][zone] *= LINES[i / 6][zone] * LENGTHS[i % 6][zone];
            zone += 1;
        }
        i += 1;
    }
    landings
};

/// The same as a static, for what's borrowed from it to outlive the borrower.
static SHOTS: [[i32; 10]; LANDINGS] = SHOTS_BY_LANDING;

#[inline]
fn landing_index(spot: PitchSpot, hand: Hand, speed: i32) -> usize {
    Line::of(spot, hand) as usize * 6 + Length::of(spot, speed) as usize
}

/// `ShotZones.shots`: how often a shot at a ball that landed there goes to each zone.
#[inline]
pub fn shots(trajectory: Option<&Trajectory>, hand: Hand, speed: i32) -> &'static [i32; 10] {
    &SHOTS[trajectory.map_or(NOWHERE, |t| landing_index(t.landed, hand, speed))]
}

/// `CatchingWeights.KEEPER_CATCHES_ONE_IN`.
pub const KEEPER_CATCHES_ONE_IN: i32 = 4;
/// `CatchingWeights.CAUGHT_AND_BOWLED_ONE_IN`.
pub const CAUGHT_AND_BOWLED_ONE_IN: i32 = 20;

/// Whether anybody in the ring or the deep is where the shot goes.
fn aimed_at_a_fielder(positions: &[Position], towards: Option<Zone>) -> bool {
    towards.is_some_and(|zone| positions.iter().any(|at| at.depth() != Depth::Close && at.zone() == zone))
}

fn catching_weight(at: Position, shots: &[i32; 10], towards: Option<Zone>, aimed: bool, total: f64) -> f64 {
    if at.depth() == Depth::Close {
        (shots[at.zone() as usize] * 4) as f64
    } else if !aimed {
        shots[at.zone() as usize] as f64
    } else if Some(at.zone()) == towards {
        total
    } else {
        0.0
    }
}

/// `CatchingWeights.of`: how likely a catch is to go to each position of a field, the rest of the array being 0.
pub fn catching_weights(
    positions: &[Position],
    shots: &[i32; 10],
    towards: Option<Zone>,
    deep_catches: impl Fn(Zone) -> f64,
) -> [f64; Field::SIZE] {
    let aimed = aimed_at_a_fielder(positions, towards);
    let total = shots.iter().sum::<i32>() as f64;
    let mut weights = [0.0; Field::SIZE];
    for (weight, &at) in weights.iter_mut().zip(positions) {
        *weight = catching_weight(at, shots, towards, aimed, total);
        if at.depth() == Depth::Deep {
            // Multiplying by exactly 1 changes nothing, so unlike the Java this needn't look for it
            *weight *= deep_catches(at.zone());
        }
    }
    weights
}

/// `CatchingWeights.inTheDeep`: the share of catches taken in the deep.
fn caught_in_the_deep(field: &Field, shots: &[i32; 10], towards: Option<Zone>) -> f64 {
    let aimed = aimed_at_a_fielder(&field.positions, towards);
    let total = shots.iter().sum::<i32>() as f64;
    let (mut all, mut deep) = (0.0, 0.0);
    for &at in &field.positions {
        let weight = catching_weight(at, shots, towards, aimed, total);
        all += weight;
        if at.depth() == Depth::Deep {
            deep += weight;
        }
    }
    if deep == 0.0 {
        return 0.0;
    }
    (1.0 - 1.0 / KEEPER_CATCHES_ONE_IN as f64) * (1.0 - 1.0 / CAUGHT_AND_BOWLED_ONE_IN as f64) * deep / all
}

/// `FieldOdds.COVERED`: how much of a zone so many fielders cover, `1 - pow(0.4, fielders)` as Java works it out.
const COVERED: [f64; 10] = [
    0.0,
    0.6,
    0.84,
    0.9359999999999999,
    0.9744,
    0.98976,
    0.995904,
    0.9983616,
    0.99934464,
    0.999737856,
];

/// `FieldOdds.CATCHERS`: what so many close catchers in a zone are worth, by the first of them.
const CATCHERS: [f64; 10] = [
    0.0,
    1.0,
    1.6999999999999997,
    2.19,
    2.5329999999999995,
    2.7731,
    2.9411699999999996,
    3.0588189999999997,
    3.1411732999999997,
    3.1988213099999996,
];

/// `FieldOdds.raw`: the wicket, scoring and boundary factors of a field by itself.
fn raw(field: &Field, weights: &[i32; 10], towards: Option<Zone>) -> [f64; 3] {
    let total = weights.iter().sum::<i32>() as f64;
    let usual_total = USUAL_SHOTS.iter().sum::<i32>() as f64;
    let mut fielders = [[0usize; 3]; 10];
    for position in &field.positions {
        fielders[position.zone() as usize][position.depth() as usize] += 1;
    }
    let (mut wickets, mut scoring, mut boundaries) = (1.0, 1.0, 1.0);
    for zone in Zone::ALL {
        let i = zone as usize;
        let share = weights[i] as f64 / total;
        let aimed = match towards {
            None => share,
            Some(towards) => (zone == towards) as i32 as f64,
        };
        let ring = COVERED[fielders[i][Depth::Ring as usize]];
        let deep = COVERED[fielders[i][Depth::Deep as usize]];
        let busy = share / (USUAL_SHOTS[i] as f64 / usual_total);
        let catchers = CATCHERS[fielders[i][Depth::Close as usize]];
        wickets += 0.03 * busy * catchers + aimed * (0.15 * ring + 0.08 * deep);
        scoring += aimed * (0.1 * deep - 0.25 * ring);
        boundaries -= aimed * (0.6 * deep + 0.1 * ring);
    }
    [wickets, scoring, boundaries]
}

/// The raw odds of the standard field for each phase, pace or spin and landing, which every ball to a field that's set
/// is judged against.
static STANDARD_RAW: LazyLock<Vec<[f64; 3]>> = LazyLock::new(|| {
    let mut odds = Vec::with_capacity(4 * 2 * LANDINGS);
    for phase in [Phase::Powerplay, Phase::MiddleOvers, Phase::DeathOvers, Phase::None] {
        for style in [Style::Fast, Style::FingerSpin] {
            for weights in &SHOTS {
                odds.push(raw(FieldPreset::Standard.field(phase, style), weights, None));
            }
        }
    }
    odds
});

/// `Approach.inPhase`.
fn in_phase(phase: Phase) -> [f64; 3] {
    match phase {
        Phase::Powerplay => [0.85, 1.05, 1.3],
        Phase::MiddleOvers => [1.0, 0.98, 0.9],
        Phase::DeathOvers => [1.65, 1.0, 1.0],
        Phase::None => [1.0, 1.0, 1.0],
    }
}

/// `Approach.of(FieldReading, BattingAttributes)`.
fn reading_approach(reading: FieldReading, batting: &Batting) -> [f64; 3] {
    let skill = |ability: i32| clamp(ability as f64 / 100.0, 0.0, 1.0);
    match reading {
        FieldReading::None => [1.0, 1.0, 1.0],
        FieldReading::WorkSingles => [1.0, 1.02 + 0.05 * skill(batting.running), 0.8],
        FieldReading::TakeOn => {
            let skill = skill(batting.aggressive);
            [1.25 - 0.15 * skill, 1.0, 1.15 + 0.2 * skill]
        }
        FieldReading::SoftHands => {
            let skill = skill(batting.defensive);
            [0.95 - 0.05 * skill, 0.88 + 0.04 * skill, 0.85]
        }
        FieldReading::Hook => {
            let skill = skill(batting.short_ball);
            [1.3 - 0.2 * skill, 1.0, 1.15 + 0.25 * skill]
        }
        FieldReading::Duck => [0.95 - 0.1 * skill(batting.short_ball), 0.85, 0.75],
        FieldReading::IntoTheOffSide | FieldReading::IntoTheLegSide => {
            let skill = skill(batting.aggressive);
            [1.1 - 0.05 * skill, 1.03 + 0.05 * skill, 1.0]
        }
    }
}

/// `LandingEffect`.
struct LandingEffect {
    surface: Pitch,
    survival_edge: f64,
    scoring_edge: f64,
    boundary_factor: f64,
    wide: WideCall,
    bowled_factor: f64,
    lbw_factor: f64,
    stumped_factor: f64,
    no_ball: bool,
}

/// `LandingEffect.Worth`: the survival and scoring edges, and the factors on boundaries and on hitting the stumps.
struct Worth(f64, f64, f64, f64);

impl LandingEffect {
    fn of(delivery: &Delivery) -> LandingEffect {
        let Some(pitched) = &delivery.landing else {
            return LandingEffect {
                surface: delivery.pitch,
                survival_edge: 0.0,
                scoring_edge: 0.0,
                boundary_factor: 1.0,
                wide: WideCall::Drawn,
                bowled_factor: 1.0,
                lbw_factor: 1.0,
                stumped_factor: 1.0,
                no_ball: false,
            };
        };
        let bowling = &delivery.bowler.ratings.bowling;
        let batting = &delivery.batter.ratings.batting;
        let hand = batting.hand;
        let trajectory = &pitched.trajectory;
        let length = Length::of(trajectory.landed, bowling.speed);
        let line = Line::of(trajectory.landed, hand);
        let spin = bowling.style.is_spin();
        let bouncer = !spin && length == Length::Short;
        let bounced = length != Length::FullToss;
        let by_length = match length {
            Length::FullToss => Worth(10.0, 25.0, 1.6, 1.0),
            Length::Yorker => Worth(-8.0, -20.0, 0.6, 1.8),
            Length::Full => Worth(-3.0, 10.0, 1.2, 1.2),
            Length::Good => Worth(-0.5, -1.5, 0.98, 1.0),
            Length::BackOfLength => Worth(10.0, 4.0, 0.98, 0.7),
            Length::Short => Worth(8.0, 12.0, 1.3, 0.2),
        };
        let by_line = match line {
            Line::WideDownLeg => Worth(20.0, 10.0, 1.2, 0.5),
            Line::Leg => Worth(4.0, 12.0, 1.15, 0.8),
            Line::Stumps => Worth(-5.0, 6.0, 1.0, 1.4),
            Line::OffChannel => Worth(-0.5, -1.5, 0.99, 1.0),
            Line::WideOutsideOff => Worth(12.0, 8.0, 1.14, 0.5),
        };
        let fear = if bouncer {
            (50 - batting.short_ball).max(0) as f64 * 0.5 * ball::short_ball_threat(bowling, delivery.category)
        } else {
            0.0
        };
        let by_bounce = match trajectory.bounce {
            Bounce::KeptLow if bounced => Worth(-8.0, 0.0, 0.8, 1.8),
            Bounce::Steep if bounced => Worth(-5.0, -5.0, 1.0, 0.3),
            _ => Worth(0.0, 0.0, 1.0, 1.0),
        };
        // Judged where the ball reaches the batter, so after it has moved off the pitch, if it bounced at all
        let passing =
            if bounced { trajectory.landed.plus(0.0, trajectory.deviation_cm) } else { trajectory.landed };
        let wide = if WideLines::of(delivery.match_type).is_wide(passing, hand) {
            WideCall::Called
        } else {
            WideCall::NotCalled
        };
        let typical = if spin { 12.0 } else { 4.0 };
        let deviation =
            if bounced { clamp(trajectory.deviation_cm.abs() / typical - 1.0, -1.0, 2.0) } else { 0.0 };
        let rough = if spin && bounced {
            clamp((pitched.surface.spin - delivery.pitch.spin) as f64 / 40.0, 0.0, 1.0)
        } else {
            0.0
        };
        let stumps = by_length.3 * by_line.3 * by_bounce.3 * (1.0 - 0.15 * deviation) * (1.0 - 0.25 * rough);
        // Nobody is LBW to a ball that pitched outside leg stump, though a full toss doesn't pitch at all
        let pitched_outside_leg = bounced && matches!(line, Line::Leg | Line::WideDownLeg);
        LandingEffect {
            surface: pitched.surface,
            survival_edge: by_length.0 + by_line.0 + by_bounce.0 + -3.0 * deviation - fear,
            scoring_edge: by_length.1 + by_line.1 + by_bounce.1 - fear,
            boundary_factor: by_length.2 * by_line.2 * by_bounce.2,
            wide,
            bowled_factor: stumps,
            lbw_factor: if pitched_outside_leg {
                0.0
            } else {
                stumps * lbw_by_angle(trajectory.angle, bowling.arm, hand)
            },
            stumped_factor: if spin { (1.0 + 0.25 * deviation.max(0.0)) * (1.0 + 1.0 * rough) } else { 1.0 },
            no_ball: bouncer && delivery.bouncers_bowled >= Bouncer::per_over(delivery.match_type),
        }
    }
}

fn lbw_by_angle(angle: Angle, arm: Hand, hand: Hand) -> f64 {
    match (angle.wide(), angle.comes_in(arm, hand)) {
        (true, true) => 1.15,
        (true, false) => 0.6,
        (false, true) => 1.0,
        (false, false) => 0.75,
    }
}

/// `PinkBall.rating`.
pub fn pink_ball_rating(bowling: &Bowling, ball_age: i32, light: PlayingLight) -> f64 {
    if !light.pink_ball() {
        return 0.0;
    }
    let in_the_light = pink_ball_light_rating(bowling, ball_age, light);
    if bowling.style.is_spin() {
        return in_the_light;
    }
    let reverse_swing = if matches!(bowling.style, Style::Fast | Style::FastMedium) {
        6.0 * clamp((ball_age - REVERSE_SWING_FROM) as f64 / 20.0, 0.0, 1.0)
    } else {
        0.0
    };
    in_the_light - swing_factor(bowling) * 0.75 * reverse_swing
}

/// `PinkBall.lightRating`.
pub fn pink_ball_light_rating(bowling: &Bowling, ball_age: i32, light: PlayingLight) -> f64 {
    if !light.pink_ball() {
        return 0.0;
    }
    if bowling.style.is_spin() {
        return movement_factor(bowling) * -3.0;
    }
    let newness = if light.under_lights() {
        clamp(1.0 - ball_age as f64 / NEW_BALL_OVERS as f64, 0.0, 1.0)
    } else {
        0.0
    };
    let from_light = match light {
        PlayingLight::Twilight => 15.0,
        PlayingLight::Floodlit => 11.0,
        PlayingLight::Afternoon | PlayingLight::Ordinary => 0.0,
    };
    swing_factor(bowling) * (from_light + 10.0 * newness)
}

/// `VariationOdds.of`: what the kind of ball adds to the survival and scoring edges.
fn variation_odds(delivery: &Delivery) -> [f64; 2] {
    let Some(pitched) = &delivery.landing else {
        return [0.0, 0.0];
    };
    let variation = pitched.trajectory.variation;
    let [missed, picked] = match variation.kind {
        VariationKind::Stock => return [0.0, 0.0],
        VariationKind::Googly => [[-14.0, -8.0], [8.0, 6.0]],
        VariationKind::TopSpinner => [[-12.0, -6.0], [3.0, 4.0]],
        VariationKind::ArmBall => [[-14.0, -4.0], [2.0, 2.0]],
        VariationKind::SlowerBall => [[-8.0, -16.0], [6.0, 11.0]],
        VariationKind::Cutter => [[-10.0, -8.0], [6.0, 5.0]],
    };
    let worth = if variation.picked { picked } else { missed };
    if variation.kind != VariationKind::Googly {
        return worth;
    }
    let bowling = &delivery.bowler.ratings.bowling;
    let turn = 5.0 * movement_factor(bowling);
    let edge = if bowling.turns_away_from(delivery.batter.ratings.batting.hand) { turn } else { -turn };
    [worth[0] + edge, worth[1] + edge]
}

/// `UnorthodoxOdds.ability`.
pub fn unorthodox_ability(shot: ShotKind, batting: &Batting) -> i32 {
    match shot {
        ShotKind::Orthodox => batting.overall,
        ShotKind::Ramp => (batting.aggressive + batting.seam) / 2,
        ShotKind::ReverseSweep => (batting.aggressive + batting.spin) / 2,
        ShotKind::SwitchHit => (batting.aggressive + batting.spin + batting.power) / 3,
    }
}

/// `UnorthodoxOdds.mishits`: how often a mistimed one goes to each zone, for any shot but an orthodox one.
pub fn mishits(shot: ShotKind) -> Option<&'static [i32; 10]> {
    match shot {
        ShotKind::Orthodox => None,
        ShotKind::Ramp => Some(&[1, 1, 1, 3, 6, 14, 1, 1, 4, 14]),
        ShotKind::ReverseSweep => Some(&[1, 1, 4, 14, 12, 12, 1, 1, 3, 4]),
        ShotKind::SwitchHit => Some(&[2, 4, 14, 14, 4, 2, 1, 2, 2, 1]),
    }
}

/// `UnorthodoxOdds.of`.
fn unorthodox_odds(shot: ShotKind, batting: &Batting) -> Option<Unorthodox> {
    let skill = clamp(unorthodox_ability(shot, batting) as f64 / 100.0, 0.0, 1.0);
    match shot {
        ShotKind::Orthodox => None,
        ShotKind::Ramp => Some(Unorthodox {
            scoring: [1.0, 0.75 + 0.2 * skill, 1.1 + 0.3 * skill, 0.8],
            wickets: 1.4 - 0.44 * skill,
            bowled: 1.1,
            lbw: 0.9,
            stumped: 1.0,
        }),
        ShotKind::ReverseSweep => Some(Unorthodox {
            scoring: [1.0, 0.85 + 0.2 * skill, 0.9 + 0.25 * skill, 0.4],
            wickets: 1.36 - 0.4 * skill,
            bowled: 0.7,
            lbw: 1.4,
            stumped: 0.5,
        }),
        ShotKind::SwitchHit => Some(Unorthodox {
            scoring: [1.0, 0.7 + 0.2 * skill, 1.1 + 0.4 * skill, 1.4],
            wickets: 2.15 - 0.6 * skill,
            bowled: 1.0,
            lbw: 1.1,
            stumped: 1.0,
        }),
    }
}

/// `Delivery`. Its pressure's nerves are apart from the rest, as `ball::Pressure` leaves them out.
#[derive(Clone, Debug)]
pub struct Delivery<'a> {
    pub bowler: &'a Player,
    pub batter: &'a Player,
    pub match_type: &'a MatchType,
    pub aggression: Aggression,
    pub pitch: Pitch,
    pub batter_state: BatterState,
    pub ball_age: i32,
    pub fatigue: f64,
    pub keeping: i32,
    pub pressure: Pressure,
    pub nerves: f64,
    pub weather: Weather,
    pub phase: Phase,
    pub non_striker: Option<&'a Player>,
    pub landing: Option<Pitched>,
    pub field: FieldEffect<'a>,
    pub towards: Option<Zone>,
    pub ground: GroundEffect,
    pub reading: FieldReading,
    pub category: Category,
    pub arm: f64,
    pub farming: Farming,
    pub free_hit: bool,
    pub keeper_stance: KeeperStance,
    pub set_up: SetUp,
    pub bouncers_bowled: i32,
    pub confidence: Confidence,
    pub leadership: Leadership,
    pub wear: BallWear,
    pub role_fit: f64,
    pub shot: ShotKind,
}

impl<'a> Delivery<'a> {
    /// `Delivery.of`: a ball with nothing else going on.
    pub fn of(bowler: &'a Player, batter: &'a Player, match_type: &'a MatchType) -> Delivery<'a> {
        Delivery {
            bowler,
            batter,
            match_type,
            aggression: Aggression::Neutral,
            pitch: Pitch::MIDWAY,
            batter_state: BatterState::default(),
            ball_age: NEW_BALL_OVERS,
            fatigue: 0.0,
            keeping: crate::model::AVERAGE_FIELDING,
            pressure: Pressure::default(),
            nerves: 0.0,
            weather: Weather::NEUTRAL,
            phase: Phase::None,
            non_striker: None,
            landing: None,
            field: None,
            towards: None,
            ground: GroundEffect::new(Boundary::REFERENCE),
            reading: FieldReading::None,
            category: Category::Men,
            arm: 0.0,
            farming: Farming::None,
            free_hit: false,
            keeper_stance: KeeperStance::Usual,
            set_up: SetUp::NONE,
            bouncers_bowled: 0,
            confidence: Confidence::default(),
            leadership: Leadership::default(),
            wear: BallWear::NEUTRAL,
            role_fit: 0.0,
            shot: ShotKind::Orthodox,
        }
    }

    /// Where the ball landed among `SHOTS`.
    fn landing_index(&self) -> usize {
        self.landing.as_ref().map_or(NOWHERE, |pitched| {
            landing_index(
                pitched.trajectory.landed,
                self.batter.ratings.batting.hand,
                self.bowler.ratings.bowling.speed,
            )
        })
    }

    /// `FieldOdds.of`, whose six factor is always 1.
    fn field_odds(&self) -> [f64; 4] {
        let phase = in_phase(self.phase);
        let Some(field) = self.field else {
            return [phase[0], phase[1], phase[2], 1.0];
        };
        let landing = self.landing_index();
        let set = raw(field, &SHOTS[landing], self.towards);
        let spin = self.bowler.ratings.bowling.style.is_spin() as usize;
        let standard = &STANDARD_RAW[(self.phase as usize * 2 + spin) * LANDINGS + landing];
        [
            phase[0] * (set[0] / standard[0]),
            phase[1] * (set[1] / standard[1]),
            phase[2] * (set[2] / standard[2]),
            1.0,
        ]
    }

    /// `FieldOdds.caughtInTheDeep`.
    fn caught_in_the_deep(&self) -> f64 {
        let field =
            self.field.unwrap_or_else(|| FieldPreset::Standard.field(self.phase, self.bowler.ratings.bowling.style));
        let shots = mishits(self.shot).unwrap_or_else(|| &SHOTS[self.landing_index()]);
        caught_in_the_deep(field, shots, self.towards)
    }

    /// `keepingForByes`.
    fn keeping_for_byes(&self) -> i32 {
        if self.keeper_stance == KeeperStance::Up && !self.bowler.ratings.bowling.style.is_spin() {
            self.keeping - 15
        } else {
            self.keeping
        }
    }

    /// Everything the ball calculator is told, as `NativeBallCalculator` writes it.
    pub fn full(&self) -> FullDelivery {
        let batting = &self.batter.ratings.batting;
        let bowling = &self.bowler.ratings.bowling;
        let landing = LandingEffect::of(self);
        let ground = GroundOdds::of(self);
        let partner = self.non_striker.map_or(batting, |partner| &partner.ratings.batting);
        let light = self.weather.light;
        FullDelivery {
            tempo: self.match_type.tempo,
            category: self.category,
            aggression: self.aggression,
            phase: self.phase,
            batting: *batting,
            batter_form: self.batter.form,
            bowling: *bowling,
            bowler_form: self.bowler.form,
            partner_running: partner.running,
            partner_overall: partner.overall,
            surface: landing.surface,
            batter_state: self.batter_state,
            pressure: self.pressure,
            nerves: self.nerves,
            ball_age: self.ball_age,
            fatigue: self.fatigue,
            keeping: self.keeping_for_byes(),
            weather: crate::model::Weather { sky: self.weather.sky, dew: self.weather.dew },
            arm: self.arm,
            farming: self.farming,
            pitched: self.landing.is_some(),
            landing_survival_edge: landing.survival_edge,
            landing_scoring_edge: landing.scoring_edge,
            landing_boundary_factor: landing.boundary_factor,
            wide: landing.wide,
            bowled_factor: landing.bowled_factor,
            lbw_factor: landing.lbw_factor,
            stumped_factor: landing.stumped_factor,
            no_ball_called: landing.no_ball,
            set_up_survival_edge: self.set_up.survival_edge(),
            set_up_scoring_edge: self.set_up.scoring_edge(),
            reading: reading_approach(self.reading, batting),
            free_hit: self.free_hit,
            confidence: [self.confidence.batter, self.confidence.bowler],
            leadership: [self.leadership.batter, self.leadership.bowler],
            field: self.field_odds(),
            ground: [ground.boundary_factor, ground.six_factor, ground.deep_catch_factor],
            // Only a ground that isn't the reference one changes the catches in the deep, so only there is it asked
            caught_in_the_deep: if ground.deep_catch_factor == 1.0 { 0.0 } else { self.caught_in_the_deep() },
            keeper_stance: self.keeper_stance,
            conditions_ratings: [
                Breeze::of(self.weather.wind, self.ground.towards).rating(bowling, self.ball_age, light),
                if bowling.style.is_spin() { movement_factor(bowling) * self.wear.spin_rating } else { 0.0 },
                pink_ball_rating(bowling, self.ball_age, light),
            ],
            wear_boundary_factor: self.wear.boundary_factor,
            role_fit: self.role_fit,
            variation: variation_odds(self),
            unorthodox: unorthodox_odds(self.shot, batting),
        }
    }

    /// `AttributeBasedBallCalculator.calculateBall`.
    #[inline]
    pub fn calculate_ball<R: JavaRandom>(&self, random: &mut R) -> Ball {
        ball::calculate_full(&self.full(), random)
    }
}
