//! `Field`, `FieldPreset`, `FieldRestrictions`, `FieldChooser`, `FieldReader` and `UnorthodoxThreat`, with `Zone`,
//! `Position` and `FieldSetting`'s rules.

use super::types::*;
use crate::model::Style;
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
