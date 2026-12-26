//! `Field`, `FieldPreset`, `FieldRestrictions`, `FieldChooser`, `FieldReader` and `UnorthodoxThreat`, with `Zone`,
//! `Position` and `FieldSetting`'s rules.

use super::bowling::{Packed, TargetChooser, WideLines};
use super::delivery::{carry_m, GroundEffect};
use super::scorebook::Innings;
use super::types::*;
use super::workload::MatchStage;
use crate::ball::NEW_BALL_OVERS;
use crate::model::{Batting, Hand, Style};
use std::sync::LazyLock;

/// `Depth`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Depth {
    Close,
    Ring,
    Deep,
}

impl Zone {
    pub const ALL: [Zone; 10] = [
        Zone::Straight,
        Zone::MidOff,
        Zone::Cover,
        Zone::Point,
        Zone::BackwardPoint,
        Zone::ThirdMan,
        Zone::MidOn,
        Zone::Midwicket,
        Zone::SquareLeg,
        Zone::FineLeg,
    ];

    /// The smallest and largest angles of each zone, in whole degrees.
    const ANGLES: [(i32, i32); 10] = [
        (-12, 12),
        (13, 35),
        (36, 70),
        (71, 100),
        (101, 130),
        (131, 164),
        (-35, -13),
        (-70, -36),
        (-110, -71),
        (-164, -111),
    ];

    #[inline]
    pub const fn from(self) -> i32 {
        Self::ANGLES[self as usize].0
    }

    #[inline]
    pub const fn to(self) -> i32 {
        Self::ANGLES[self as usize].1
    }

    /// `Zone.at`, with nothing for an angle behind the wicket, where the Java throws.
    pub const fn at(angle: i32) -> Option<Zone> {
        let mut i = 0;
        while i < Self::ALL.len() {
            if angle >= Self::ANGLES[i].0 && angle <= Self::ANGLES[i].1 {
                return Some(Self::ALL[i]);
            }
            i += 1;
        }
        None
    }
}

/// Each position's angle and depth, in the enum's order.
const PLACES: [(i32, Depth); 30] = [
    (163, Depth::Close),
    (157, Depth::Close),
    (151, Depth::Close),
    (145, Depth::Close),
    (125, Depth::Close),
    (-160, Depth::Close),
    (-125, Depth::Close),
    (-75, Depth::Close),
    (80, Depth::Close),
    (25, Depth::Close),
    (-25, Depth::Close),
    (90, Depth::Ring),
    (75, Depth::Ring),
    (60, Depth::Ring),
    (45, Depth::Ring),
    (20, Depth::Ring),
    (-20, Depth::Ring),
    (-55, Depth::Ring),
    (-90, Depth::Ring),
    (-140, Depth::Ring),
    (145, Depth::Ring),
    (-145, Depth::Deep),
    (145, Depth::Deep),
    (95, Depth::Deep),
    (60, Depth::Deep),
    (20, Depth::Deep),
    (-20, Depth::Deep),
    (-38, Depth::Deep),
    (-55, Depth::Deep),
    (-90, Depth::Deep),
];

/// Worked out once, as it's asked of every fielder for every ball.
const POSITION_ZONES: [Zone; 30] = {
    let mut zones = [Zone::Straight; 30];
    let mut i = 0;
    while i < zones.len() {
        zones[i] = match Zone::at(PLACES[i].0) {
            Some(zone) => zone,
            None => panic!("every position is in a zone"),
        };
        i += 1;
    }
    zones
};

impl Position {
    pub const ALL: [Position; 30] = [
        Position::FirstSlip,
        Position::SecondSlip,
        Position::ThirdSlip,
        Position::FourthSlip,
        Position::Gully,
        Position::LegSlip,
        Position::LegGully,
        Position::ShortLeg,
        Position::SillyPoint,
        Position::SillyMidOff,
        Position::SillyMidOn,
        Position::Point,
        Position::CoverPoint,
        Position::Cover,
        Position::ExtraCover,
        Position::MidOff,
        Position::MidOn,
        Position::Midwicket,
        Position::SquareLeg,
        Position::ShortFineLeg,
        Position::ShortThirdMan,
        Position::LongLeg,
        Position::DeepThirdMan,
        Position::DeepPoint,
        Position::DeepCover,
        Position::LongOff,
        Position::LongOn,
        Position::CowCorner,
        Position::DeepMidwicket,
        Position::DeepSquareLeg,
    ];

    #[inline]
    pub const fn angle(self) -> i32 {
        PLACES[self as usize].0
    }

    #[inline]
    pub const fn depth(self) -> Depth {
        PLACES[self as usize].1
    }

    #[inline]
    pub const fn zone(self) -> Zone {
        POSITION_ZONES[self as usize]
    }

    pub const fn is_leg_side(self) -> bool {
        self.angle() < 0
    }

    pub const fn is_behind_square_on_leg_side(self) -> bool {
        self.angle() < -90
    }

    pub const fn is_outside_circle(self) -> bool {
        matches!(self.depth(), Depth::Deep)
    }

    #[inline]
    const fn bit(self) -> u32 {
        1 << self as u32
    }
}

/// `Field.SPARED`: who a captain short of fielders does without, the first of them first.
const SPARED: [Position; 30] = [
    Position::FourthSlip,
    Position::ThirdSlip,
    Position::LegSlip,
    Position::LegGully,
    Position::SillyMidOn,
    Position::SillyMidOff,
    Position::SillyPoint,
    Position::ShortLeg,
    Position::Gully,
    Position::SecondSlip,
    Position::CoverPoint,
    Position::ExtraCover,
    Position::ShortThirdMan,
    Position::SquareLeg,
    Position::ShortFineLeg,
    Position::DeepPoint,
    Position::DeepThirdMan,
    Position::CowCorner,
    Position::LongOff,
    Position::Point,
    Position::DeepSquareLeg,
    Position::FirstSlip,
    Position::MidOn,
    Position::LongLeg,
    Position::DeepCover,
    Position::LongOn,
    Position::Midwicket,
    Position::MidOff,
    Position::DeepMidwicket,
    Position::Cover,
];

impl Field {
    pub const SIZE: usize = 9;
    pub const FEWEST: usize = 6;

    /// The positions in any order, which are to be from six to nine different ones, as every caller here gives.
    pub fn of(positions: &[Position]) -> Field {
        let mut positions = positions.to_vec();
        positions.sort_unstable();
        assert!((Self::FEWEST..=Self::SIZE).contains(&positions.len()), "a field of six to nine");
        debug_assert!(positions.windows(2).all(|pair| pair[0] != pair[1]));
        Field { positions }
    }

    pub fn has(&self, position: Position) -> bool {
        self.positions.contains(&position)
    }

    /// `Field.count(Predicate)`.
    #[inline]
    pub fn count(&self, matching: impl Fn(Position) -> bool) -> usize {
        self.positions.iter().filter(|&&position| matching(position)).count()
    }

    /// `Field.count(Depth)`.
    #[inline]
    pub fn count_at(&self, depth: Depth) -> usize {
        self.count(|position| position.depth() == depth)
    }

    /// `Field.count(Zone, Depth)`.
    #[inline]
    pub fn count_in(&self, zone: Zone, depth: Depth) -> usize {
        self.count(|position| position.depth() == depth && position.zone() == zone)
    }

    /// `thinnedTo`: the field as a side with only so many fielders sets it.
    pub fn thinned_to(&self, fielders: usize) -> Field {
        let mut left = self.positions.len();
        if left <= fielders {
            return self.clone();
        }
        let mut positions = self.positions.clone();
        for spared in SPARED {
            if left == fielders {
                break;
            }
            if let Some(at) = positions.iter().position(|&position| position == spared) {
                positions.remove(at);
                left -= 1;
            }
        }
        Field { positions }
    }

    /// `Field.move`, for a `from` where somebody stands and a `to` where nobody does, or the same place.
    pub fn moved(&self, from: Position, to: Position) -> Field {
        debug_assert!(self.has(from) && (from == to || !self.has(to)));
        let mut positions = self.positions.clone();
        for position in &mut positions {
            if *position == from {
                *position = to;
            }
        }
        positions.sort_unstable();
        Field { positions }
    }

    /// The positions as a set of bits, which says as much as the field does, its positions being different and sorted.
    fn bits(&self) -> u32 {
        self.positions.iter().fold(0, |bits, position| bits | position.bit())
    }
}

const PHASES: [Phase; 4] = [Phase::Powerplay, Phase::MiddleOvers, Phase::DeathOvers, Phase::None];
const PRESETS: usize = 9;
/// How many sizes of side there are, from six fielders to nine.
const SIZES: usize = Field::SIZE - Field::FEWEST + 1;
/// How many fields a preset has: one for each phase, for pace and for spin.
const FIELDS_PER_PRESET: usize = PHASES.len() * 2;

/// Every preset's field for each phase, for pace and then spin, as no preset tells one pace bowler from another.
static PLACED: LazyLock<[[[Field; 2]; 4]; PRESETS]> = LazyLock::new(|| {
    FieldPreset::ALL
        .map(|preset| PHASES.map(|phase| [false, true].map(|spin| Field::of(&preset.place(phase, spin)))))
});

/// The bits of every version of each preset's field, thinned to each size from six fielders to nine.
static VERSIONS: LazyLock<[[[u32; FIELDS_PER_PRESET]; SIZES]; PRESETS]> = LazyLock::new(|| {
    std::array::from_fn(|preset| {
        std::array::from_fn(|size| {
            std::array::from_fn(|version| {
                PLACED[preset][version / 2][version % 2].thinned_to(Field::FEWEST + size).bits()
            })
        })
    })
});

impl FieldPreset {
    pub const ALL: [FieldPreset; PRESETS] = [
        FieldPreset::Attacking,
        FieldPreset::Standard,
        FieldPreset::Defensive,
        FieldPreset::ShortBallTrap,
        FieldPreset::SpinAttacking,
        FieldPreset::SpinDefensive,
        FieldPreset::Powerplay,
        FieldPreset::Death,
        FieldPreset::SaveTheSingle,
    ];

    /// Where this preset puts the fielders, kept once placed.
    #[inline]
    pub fn field(self, phase: Phase, style: Style) -> &'static Field {
        &PLACED[self as usize][phase as usize][style.is_spin() as usize]
    }

    fn place(self, phase: Phase, spin: bool) -> [Position; Field::SIZE] {
        use Position::*;
        match self {
            FieldPreset::Attacking => {
                [FirstSlip, SecondSlip, ThirdSlip, Gully, ShortLeg, Cover, MidOff, MidOn, LongLeg]
            }
            FieldPreset::Standard => match (phase, spin) {
                (Phase::None, true) => {
                    [FirstSlip, ShortLeg, Point, Cover, MidOff, MidOn, Midwicket, SquareLeg, ShortFineLeg]
                }
                (Phase::None, false) => {
                    [FirstSlip, SecondSlip, Gully, Point, Cover, MidOff, MidOn, Midwicket, LongLeg]
                }
                (Phase::Powerplay, true) => {
                    [FirstSlip, Point, Cover, ExtraCover, MidOff, MidOn, Midwicket, ShortFineLeg, DeepSquareLeg]
                }
                (Phase::Powerplay, false) => {
                    [FirstSlip, SecondSlip, Gully, Cover, MidOff, MidOn, Midwicket, ShortThirdMan, LongLeg]
                }
                (Phase::MiddleOvers, true) => {
                    [FirstSlip, Point, Cover, MidOff, Midwicket, ShortFineLeg, DeepCover, LongOn, DeepMidwicket]
                }
                (Phase::MiddleOvers, false) => {
                    [FirstSlip, Point, Cover, MidOff, MidOn, Midwicket, DeepThirdMan, LongLeg, DeepSquareLeg]
                }
                (Phase::DeathOvers, true) => {
                    [ShortThirdMan, Point, Cover, SquareLeg, ShortFineLeg, DeepCover, LongOff, LongOn, DeepMidwicket]
                }
                (Phase::DeathOvers, false) => {
                    [ShortThirdMan, Point, Cover, ExtraCover, MidOff, Midwicket, LongOn, DeepMidwicket, LongLeg]
                }
            },
            FieldPreset::Defensive => {
                [FirstSlip, Cover, ExtraCover, Midwicket, ShortFineLeg, DeepPoint, LongOff, LongOn, DeepMidwicket]
            }
            FieldPreset::ShortBallTrap => {
                [FirstSlip, Gully, Cover, MidOff, Midwicket, LegGully, ShortLeg, LongLeg, DeepSquareLeg]
            }
            FieldPreset::SpinAttacking => {
                [FirstSlip, LegSlip, ShortLeg, SillyPoint, Point, Cover, MidOff, MidOn, Midwicket]
            }
            FieldPreset::SpinDefensive => {
                [Point, Cover, Midwicket, SquareLeg, ShortFineLeg, DeepCover, LongOff, LongOn, DeepMidwicket]
            }
            FieldPreset::Powerplay if spin => {
                [FirstSlip, Point, Cover, MidOff, MidOn, Midwicket, ShortFineLeg, DeepCover, DeepMidwicket]
            }
            FieldPreset::Powerplay => {
                [FirstSlip, SecondSlip, Point, Cover, MidOff, MidOn, Midwicket, DeepThirdMan, LongLeg]
            }
            FieldPreset::Death if spin => {
                [Point, Cover, Midwicket, ShortFineLeg, DeepCover, LongOff, LongOn, DeepMidwicket, DeepSquareLeg]
            }
            FieldPreset::Death => {
                [ShortThirdMan, Cover, ExtraCover, SquareLeg, LongLeg, DeepPoint, LongOff, LongOn, DeepMidwicket]
            }
            FieldPreset::SaveTheSingle => {
                [Point, Cover, ExtraCover, MidOff, MidOn, Midwicket, SquareLeg, ShortFineLeg, ShortThirdMan]
            }
        }
    }

    fn is_for(self, phase: Phase, style: Style) -> bool {
        match self {
            FieldPreset::Attacking | FieldPreset::Defensive | FieldPreset::ShortBallTrap => !style.is_spin(),
            FieldPreset::Standard | FieldPreset::SaveTheSingle => true,
            FieldPreset::SpinAttacking | FieldPreset::SpinDefensive => style.is_spin(),
            FieldPreset::Powerplay => phase == Phase::Powerplay,
            FieldPreset::Death => phase == Phase::DeathOvers,
        }
    }

    /// Whether the preset is meant for the phase and bowler, and is legal there.
    pub fn suits(self, match_type: &MatchType, phase: Phase, style: Style) -> bool {
        self.is_for(phase, style) && is_legal(self.field(phase, style), match_type, phase, false)
    }
}

impl FieldSetting {
    /// `new FieldSetting(field, preset)`: a field adjusted only if its preset doesn't give it.
    pub fn new(field: Field, preset: Option<FieldPreset>) -> FieldSetting {
        let adjusted = !preset.is_some_and(|preset| {
            let bits = field.bits();
            VERSIONS[preset as usize][field.positions.len() - Field::FEWEST].contains(&bits)
        });
        FieldSetting { field, preset, adjusted }
    }
}

/// `FieldRestrictions.MAX_BEHIND_SQUARE_ON_LEG_SIDE`.
const MAX_BEHIND_SQUARE_ON_LEG_SIDE: usize = 2;
/// `FieldRestrictions.MAX_LEG_SIDE`.
const MAX_LEG_SIDE: usize = 5;

/// `FieldRestrictions.maxOutsideCircle`, for a side that may be behind the over rate.
pub fn max_outside_circle(match_type: &MatchType, phase: Phase, behind_the_rate: bool) -> usize {
    let most = if match_type.is_multi_day() {
        Field::SIZE
    } else {
        match phase {
            Phase::Powerplay => 2,
            Phase::MiddleOvers if match_type.tempo == Tempo::OneDay => 4,
            Phase::MiddleOvers | Phase::DeathOvers => 5,
            Phase::None => Field::SIZE,
        }
    };
    if behind_the_rate && most < Field::SIZE {
        most - 1
    } else {
        most
    }
}

/// `FieldRestrictions.check(...).isEmpty()`: whether the field is allowed.
pub fn is_legal(field: &Field, match_type: &MatchType, phase: Phase, behind_the_rate: bool) -> bool {
    field.count(Position::is_behind_square_on_leg_side) <= MAX_BEHIND_SQUARE_ON_LEG_SIDE
        && (match_type.is_multi_day() || field.count(Position::is_leg_side) <= MAX_LEG_SIDE)
        && field.count(Position::is_outside_circle) <= max_outside_circle(match_type, phase, behind_the_rate)
}

/// `FieldReading`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum FieldReading {
    None,
    WorkSingles,
    TakeOn,
    SoftHands,
    Hook,
    Duck,
    IntoTheOffSide,
    IntoTheLegSide,
}

/// `FieldChooser.SET_IN_MULTI_DAY` and `SET_IN_LIMITED_OVERS`: the balls after which a batter is set.
fn is_set(match_type: &MatchType, balls_faced: i32) -> bool {
    balls_faced >= if match_type.is_multi_day() { 60 } else { 20 }
}

/// `FieldChooser.choose`: the field the computer's captain sets for the next ball of `current`.
pub fn choose_field(
    cast: &Cast,
    innings: &Innings,
    current: &PartOver,
    stage: &MatchStage,
    ball_age: i32,
) -> FieldSetting {
    set_field(cast, preference(cast, innings, current, stage, ball_age), innings, current, stage, true)
}

/// `FieldChooser.standard`.
pub fn standard_field(cast: &Cast, innings: &Innings, current: &PartOver, stage: &MatchStage) -> FieldSetting {
    set_field(cast, FieldPreset::Standard, innings, current, stage, false)
}

/// `FieldChooser.set`.
fn set_field(
    cast: &Cast,
    preferred: FieldPreset,
    innings: &Innings,
    current: &PartOver,
    stage: &MatchStage,
    guarding: bool,
) -> FieldSetting {
    let phase = innings.phase();
    let match_type = &innings.match_type;
    let style = cast[current.bowler].style();
    let preset = if preferred.suits(match_type, phase, style) { preferred } else { FieldPreset::Standard };
    // Overs alternate ends, and balls are hit from the end they're bowled towards
    let towards = End::of(innings.overs.len()).opposite();
    // A side saving the single has everybody where they're wanted already
    let threat = if guarding && preferred != FieldPreset::SaveTheSingle {
        threat(cast, innings, current)
    } else {
        None
    };
    let mut field = preset.field(phase, style).thinned_to(innings.bowling_team.fielders());
    if let Some(threat) = &threat {
        field = threat.guard(field, match_type, phase);
    }
    let striker = current.striker.expect("a field is set for a batter on strike");
    let field = towards_the_short_side(
        field,
        stage.boundary,
        towards,
        &stage.weather.wind,
        cast[striker].ratings.batting.hand,
        match_type,
        phase,
        threat.map(|threat| threat.zone),
    );
    FieldSetting::new(field, Some(preset))
}

/// `FieldChooser.threat`: what the batters at the crease have been playing unorthodox shots at, the striker first.
fn threat(cast: &Cast, innings: &Innings, current: &PartOver) -> Option<UnorthodoxThreat> {
    if innings.match_type.is_multi_day() {
        return None;
    }
    let spin = cast[current.bowler].style().is_spin();
    let batters = [current.striker, current.non_striker];
    batters.into_iter().flatten().find_map(|batter| UnorthodoxThreat::of(innings, current, batter, spin))
}

/// `FieldChooser.towardsTheShortSide`: the field with one of its fielders in the deep moved over to protect the shorter
/// side, where that's worth it.
#[allow(clippy::too_many_arguments)]
fn towards_the_short_side(
    field: Field,
    boundary: &Boundary,
    towards: End,
    wind: &Wind,
    hand: Hand,
    match_type: &MatchType,
    phase: Phase,
    guarded: Option<Zone>,
) -> Field {
    if wind.calm() && boundary.circular() {
        return field;
    }
    let ground = GroundEffect::new(*boundary).bowled_towards(towards);
    let distance_m = |position: Position| {
        let angle = position.angle() as f64;
        boundary.distance_towards(ground.bearing(angle, hand)) - carry_m(wind, &ground, angle, hand)
    };
    let mut best = None;
    let mut most = if wind.calm() { 2.0 } else { 4.0 };
    for &deep in &field.positions {
        if deep.depth() != Depth::Deep || Some(deep.zone()) == guarded {
            continue;
        }
        let mirror = mirror(deep);
        if field.count_in(mirror.zone(), Depth::Deep) > 0 {
            continue;
        }
        let gain = distance_m(deep) - distance_m(mirror);
        if gain > most {
            let moved = field.moved(deep, mirror);
            if is_legal(&moved, match_type, phase, false) {
                best = Some(moved);
                most = gain;
            }
        }
    }
    best.unwrap_or(field)
}

/// `FieldChooser.mirror`: the place in the deep on the other side nearest to where a deep one would be in a mirror.
fn mirror(deep: Position) -> Position {
    match deep {
        Position::LongLeg => Position::DeepThirdMan,
        Position::DeepThirdMan => Position::LongLeg,
        Position::DeepPoint => Position::DeepSquareLeg,
        Position::DeepCover => Position::DeepMidwicket,
        Position::LongOff => Position::LongOn,
        Position::LongOn | Position::CowCorner => Position::LongOff,
        Position::DeepMidwicket => Position::DeepCover,
        Position::DeepSquareLeg => Position::DeepPoint,
        _ => unreachable!("only the deep has a mirror"),
    }
}

/// `FieldChooser.preference`.
fn preference(
    cast: &Cast,
    innings: &Innings,
    current: &PartOver,
    stage: &MatchStage,
    ball_age: i32,
) -> FieldPreset {
    let match_type = &innings.match_type;
    let multi_day = match_type.is_multi_day();
    let bowling = &cast[current.bowler].ratings.bowling;
    let spin = bowling.style.is_spin();
    let striker = current.striker.expect("a field is set for a batter on strike");
    let batting = &cast[striker].ratings.batting;
    let aggression = innings.get_aggression(striker);
    let (attack, defend) = if spin {
        (FieldPreset::SpinAttacking, FieldPreset::SpinDefensive)
    } else {
        (FieldPreset::Attacking, FieldPreset::Defensive)
    };
    // Wide, because an innings outside a match may have no limit on its overs
    let overs_left = innings.get_max_overs() as i64 - innings.overs.len() as i64;
    let needed = innings.runs_to_win.map(|to_win| {
        let so_far: i32 = current.balls.iter().map(|ball| ball.runs).sum();
        to_win - (innings.get_runs_in_finished_overs() + so_far)
    });
    if let Some(needed) = needed {
        let balls_left = match_type.balls_per_over as i64 * overs_left - current.legal_balls() as i64;
        if needed <= 2 || (!multi_day && balls_left <= 6 && needed as i64 <= balls_left) {
            return FieldPreset::SaveTheSingle;
        }
    }
    // A side blocking with no more than a day's overs left is batting out a draw, and only wickets can win it now
    if multi_day && overs_left <= match_type.overs_per_day as i64 && aggression == Aggression::Defend {
        return attack;
    }
    if let Some(needed) = needed {
        if multi_day && needed >= 150 && stage.progress >= 0.8 && aggression != Aggression::Attack {
            return attack;
        }
        if multi_day && needed <= 50 {
            return defend;
        }
    }
    let faced = innings.balls_faced(striker, Some(current));
    let set = is_set(match_type, faced);
    match innings.phase() {
        Phase::DeathOvers => return FieldPreset::Death,
        // The standard field has the more catchers, so it stays until the batter looks like hurting
        Phase::Powerplay if set || aggression == Aggression::Attack => return FieldPreset::Powerplay,
        Phase::Powerplay => return FieldPreset::Standard,
        _ => {}
    }
    if faced < 12 {
        // A T20 side can't afford the runs a ring of catchers gives away once the powerplay is over
        return if match_type.tempo == Tempo::Twenty20 { FieldPreset::Standard } else { attack };
    }
    if multi_day
        && !spin
        && (ball_age < NEW_BALL_OVERS
            || ((stage.first_session || stage.weather.light.under_lights()) && ball_age < 30))
    {
        return FieldPreset::Attacking;
    }
    if !spin
        && bowling.speed_as_mens(stage.category) >= TargetChooser::SHORT_BALL_MPH
        && batting.overall - batting.short_ball >= 10
    {
        return FieldPreset::ShortBallTrap;
    }
    let landing = End::of(innings.overs.len()).opposite();
    let wide_lines = WideLines::of(&stage.match_type);
    let rough_to_aim_at = |rough: &Rough| {
        rough.end == landing && TargetChooser::worth_aiming_at(rough, batting.hand, &wide_lines)
    };
    if spin && !set && stage.footmarks.patches.iter().any(rough_to_aim_at) {
        return FieldPreset::SpinAttacking;
    }
    if set {
        defend
    } else {
        FieldPreset::Standard
    }
}

/// `UnorthodoxThreat`: the zone a batter has been finding with ramps, reverse sweeps and switch hits.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
struct UnorthodoxThreat {
    zone: Zone,
    boundaries: i32,
}

impl UnorthodoxThreat {
    /// `UnorthodoxThreat.of`, of the last eight overs and the one being bowled.
    fn of(innings: &Innings, current: &PartOver, batter: PlayerId, spin: bool) -> Option<UnorthodoxThreat> {
        let mut played = [0; 10];
        let mut boundaries = [0; 10];
        let overs = &innings.overs[innings.overs.len().saturating_sub(8)..];
        for ball in overs.iter().flat_map(|over| &over.balls).chain(&current.balls) {
            let Some(shot) = ball.shot else {
                continue;
            };
            // Behind the keeper's shoulders is in no zone, and is an edge rather than the shot
            if shot.kind == ShotKind::Orthodox
                || shot.reach == 0
                || shot.angle.abs() > 164
                || (shot.kind == ShotKind::Ramp) == spin
                || ball.batter != batter
            {
                continue;
            }
            let zone = Zone::at(shot.angle).expect("only behind the keeper is in no zone") as usize;
            played[zone] += 1;
            boundaries[zone] += (ball.batter_runs() >= 4) as i32;
        }
        let weight = |zone: usize| played[zone] + 2 * boundaries[zone];
        let mut most: Option<usize> = None;
        for zone in 0..10 {
            if (played[zone] >= 2 || boundaries[zone] > 0) && most.is_none_or(|most| weight(zone) > weight(most)) {
                most = Some(zone);
            }
        }
        most.map(|zone| UnorthodoxThreat { zone: Zone::ALL[zone], boundaries: boundaries[zone] })
    }

    /// `UnorthodoxThreat.guard`.
    fn guard(&self, field: Field, match_type: &MatchType, phase: Phase) -> Field {
        const SPARED: [Position; 10] = [
            Position::ThirdSlip,
            Position::SecondSlip,
            Position::Gully,
            Position::FirstSlip,
            Position::ExtraCover,
            Position::SquareLeg,
            Position::Midwicket,
            Position::MidOff,
            Position::Cover,
            Position::MidOn,
        ];
        const BROUGHT_UP: [(Position, Position); 5] = [
            (Position::LongOff, Position::MidOff),
            (Position::LongOn, Position::MidOn),
            (Position::DeepCover, Position::Cover),
            (Position::DeepPoint, Position::Point),
            (Position::DeepSquareLeg, Position::SquareLeg),
        ];
        let (ring, deep) = match self.zone {
            Zone::FineLeg => (Position::ShortFineLeg, Position::LongLeg),
            Zone::ThirdMan => (Position::ShortThirdMan, Position::DeepThirdMan),
            Zone::Point => (Position::Point, Position::DeepPoint),
            Zone::Cover => (Position::Cover, Position::DeepCover),
            _ => return field,
        };
        if field.count_in(self.zone, Depth::Deep) > 0 {
            return field;
        }
        let legal = |field: &Field| is_legal(field, match_type, phase, false);
        if field.count_in(self.zone, Depth::Ring) == 0 {
            let spared = SPARED.into_iter().filter(|&spared| field.has(spared));
            let moved = spared.map(|spared| field.moved(spared, ring)).find(legal);
            return moved.unwrap_or(field);
        }
        if self.boundaries == 0 || !field.has(ring) {
            return field;
        }
        let back = field.moved(ring, deep);
        if legal(&back) {
            return back;
        }
        let moved = BROUGHT_UP
            .into_iter()
            .filter(|&(from, to)| back.has(from) && !back.has(to) && from != deep)
            .map(|(from, to)| back.moved(from, to))
            .find(legal);
        moved.unwrap_or(field)
    }
}

/// `FieldReader.read`: what a batter makes of the field that's set, against the standard one.
pub fn read_field(
    field: &Field,
    standard: &Field,
    match_type: &MatchType,
    instruction: Aggression,
    balls_faced: i32,
    batting: &Batting,
    bowler_mph: i32,
) -> FieldReading {
    if bowler_mph >= TargetChooser::SHORT_BALL_MPH
        && TargetChooser::is_set_for_the_short_ball(field)
        && !TargetChooser::is_set_for_the_short_ball(standard)
    {
        return match instruction {
            Aggression::Attack => FieldReading::Hook,
            Aggression::Neutral if batting.short_ball >= batting.overall => FieldReading::Hook,
            _ => FieldReading::Duck,
        };
    }
    let more = |depth| field.count_at(depth) as i32 - standard.count_at(depth) as i32;
    let (catchers, outfield) = (more(Depth::Close), more(Depth::Deep));
    let attacking = instruction == Aggression::Attack;
    let going_for_it = attacking || (is_set(match_type, balls_faced) && instruction != Aggression::Defend);
    if catchers >= 2 {
        return if going_for_it { FieldReading::TakeOn } else { FieldReading::SoftHands };
    }
    if outfield >= 2 {
        return if attacking { FieldReading::None } else { FieldReading::WorkSingles };
    }
    let packed = TargetChooser::packed_side(field);
    if packed != Packed::Neither && TargetChooser::packed_side(standard) != packed {
        return if instruction == Aggression::Defend {
            FieldReading::None
        } else if packed == Packed::Off {
            FieldReading::IntoTheLegSide
        } else {
            FieldReading::IntoTheOffSide
        };
    }
    if outfield < 0 && catchers <= 0 && going_for_it {
        FieldReading::TakeOn
    } else {
        FieldReading::None
    }
}
