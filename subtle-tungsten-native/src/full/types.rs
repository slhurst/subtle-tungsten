//! The values a match is made of, as the Java engine's `model` records hold them. Enums are in the Java's order, as
//! some are drawn or saved by it.

use crate::model::{self, Hand, Sky, Style};

pub use crate::model::{Aggression, Category, Extra, MatchType, Phase, Pitch, Tempo, WicketType};

/// A player of the match, by their place in its `Cast`. The Java tells players apart by name alone, and no two players
/// of a match share one, so two of these are equal when the Java's players are.
#[derive(Clone, Copy, Debug, PartialEq, Eq, Hash, PartialOrd, Ord)]
pub struct PlayerId(pub u8);

/// `CaptaincyAttributes`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct CaptaincyRatings {
    pub management: i32,
    pub tactics: i32,
}

impl CaptaincyRatings {
    pub const AVERAGE: CaptaincyRatings = CaptaincyRatings { management: 50, tactics: 50 };
}

/// `Player`, with the match's form drawn onto them.
#[derive(Clone, Debug, PartialEq)]
pub struct Player {
    pub ratings: model::Player,
    pub form: i32,
    pub captaincy: CaptaincyRatings,
    /// `BowlingAttributes.variation()`: a spinner's variation, or a seamer's overall rating, which `model::Bowling`
    /// leaves out as nobody varies the ball in the neutral innings.
    pub variation: i32,
}

/// Everybody who may play in the match: both sides, then the reserves of each.
#[derive(Clone, Debug, PartialEq)]
pub struct Cast {
    pub players: Vec<Player>,
}

impl std::ops::Index<PlayerId> for Cast {
    type Output = Player;

    fn index(&self, id: PlayerId) -> &Player {
        &self.players[id.0 as usize]
    }
}

/// `Team`: from eight to eleven players in batting order. Two are equal when their ids are, as in the Java.
#[derive(Clone, Debug)]
pub struct Team {
    pub id: i64,
    pub name: String,
    pub players: Vec<PlayerId>,
    pub keeper: Option<PlayerId>,
    pub captain: Option<PlayerId>,
}

impl PartialEq for Team {
    fn eq(&self, other: &Team) -> bool {
        self.id == other.id
    }
}

/// `End`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum End {
    A,
    B,
}

impl End {
    pub fn of(over: usize) -> End {
        if over % 2 == 0 {
            End::A
        } else {
            End::B
        }
    }

    pub fn opposite(self) -> End {
        match self {
            End::A => End::B,
            End::B => End::A,
        }
    }
}

/// `PitchSpot`.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct PitchSpot {
    pub from_stumps_m: f64,
    pub line_cm: f64,
}

impl PitchSpot {
    pub const PITCH_LENGTH_M: f64 = 20.12;
    pub const HALF_STUMPS_CM: f64 = 11.43;

    pub fn for_batter(from_stumps_m: f64, offside_cm: f64, hand: Hand) -> PitchSpot {
        PitchSpot { from_stumps_m, line_cm: offside_cm * offside_sign(hand) }
    }

    pub fn offside_cm(&self, hand: Hand) -> f64 {
        self.line_cm * offside_sign(hand)
    }

    pub fn plus(&self, metres: f64, centimetres: f64) -> PitchSpot {
        PitchSpot { from_stumps_m: self.from_stumps_m + metres, line_cm: self.line_cm + centimetres }
    }
}

fn offside_sign(hand: Hand) -> f64 {
    if hand == Hand::Left {
        1.0
    } else {
        -1.0
    }
}

/// `PitchArea`.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct PitchArea {
    pub centre: PitchSpot,
    pub length_m: f64,
    pub width_cm: f64,
}

impl PitchArea {
    pub fn contains(&self, spot: PitchSpot) -> bool {
        (spot.from_stumps_m - self.centre.from_stumps_m).abs() <= self.length_m / 2.0
            && (spot.line_cm - self.centre.line_cm).abs() <= self.width_cm / 2.0
    }
}

/// Which `PitchFeature` it is.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum FeatureKind {
    Crack,
    LowPatch,
    HighSpot,
}

/// `PitchFeature`.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct PitchFeature {
    pub kind: FeatureKind,
    pub end: End,
    pub area: PitchArea,
}

/// `PitchType`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum PitchType {
    Balanced,
    GreenSeamer,
    Dustbowl,
    Road,
}

/// `PitchSurface`.
#[derive(Clone, Debug, PartialEq)]
pub struct PitchSurface {
    pub kind: PitchType,
    pub features: Vec<PitchFeature>,
}

/// `Footmarks.Rough`.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Rough {
    pub end: End,
    pub centre: PitchSpot,
    pub depth: f64,
}

/// `Footmarks`.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Footmarks {
    pub patches: Vec<Rough>,
}

/// `Roller`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Roller {
    None,
    Light,
    Heavy,
}

/// `Rolled`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Rolled {
    pub over: i32,
    pub elapsed: i32,
    pub roller: Roller,
}

/// `Angle`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Angle {
    OverTheWicket,
    RoundTheWicket,
    WideOverTheWicket,
    WideRoundTheWicket,
}

/// `Bounce`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Bounce {
    KeptLow,
    True,
    Steep,
}

/// `Variation.Kind`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum VariationKind {
    Stock,
    Googly,
    TopSpinner,
    ArmBall,
    SlowerBall,
    Cutter,
}

/// `Variation`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Variation {
    pub kind: VariationKind,
    pub picked: bool,
}

impl Variation {
    pub const STOCK: Variation = Variation { kind: VariationKind::Stock, picked: false };
}

/// `Trajectory`.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Trajectory {
    pub angle: Angle,
    pub target: PitchSpot,
    pub landed: PitchSpot,
    pub swing_cm: f64,
    pub deviation_cm: f64,
    pub bounce: Bounce,
    pub variation: Variation,
}

/// `Zone`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Zone {
    Straight,
    MidOff,
    Cover,
    Point,
    BackwardPoint,
    ThirdMan,
    MidOn,
    Midwicket,
    SquareLeg,
    FineLeg,
}

/// `Position`.
#[derive(Clone, Copy, Debug, PartialEq, Eq, PartialOrd, Ord)]
pub enum Position {
    FirstSlip,
    SecondSlip,
    ThirdSlip,
    FourthSlip,
    Gully,
    LegSlip,
    LegGully,
    ShortLeg,
    SillyPoint,
    SillyMidOff,
    SillyMidOn,
    Point,
    CoverPoint,
    Cover,
    ExtraCover,
    MidOff,
    MidOn,
    Midwicket,
    SquareLeg,
    ShortFineLeg,
    ShortThirdMan,
    LongLeg,
    DeepThirdMan,
    DeepPoint,
    DeepCover,
    LongOff,
    LongOn,
    CowCorner,
    DeepMidwicket,
    DeepSquareLeg,
}

/// `ShotKind`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum ShotKind {
    Orthodox,
    Ramp,
    ReverseSweep,
    SwitchHit,
}

/// `Shot`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Shot {
    pub angle: i32,
    pub reach: i32,
    pub aerial: bool,
    pub fielder: Option<Position>,
    pub kind: ShotKind,
}

impl Shot {
    pub const NOWHERE: Shot = Shot { angle: 0, reach: 0, aerial: false, fielder: None, kind: ShotKind::Orthodox };
}

/// `MissedChance`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct MissedChance {
    pub kind: WicketType,
    pub fielder: PlayerId,
}

/// `Appeal.Status`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum AppealStatus {
    Pending,
    NotReviewed,
    Upheld,
    Overturned,
}

/// `Appeal.Side`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Side {
    Batting,
    Bowling,
}

/// `Appeal`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Appeal {
    pub kind: WicketType,
    pub fielder: Option<PlayerId>,
    pub given_out: bool,
    pub out: bool,
    pub doubt: i32,
    pub status: AppealStatus,
}

/// `RetiredHurt.Injury`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Injury {
    Knock,
    Serious,
    Concussion,
}

/// `RetiredHurt`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct RetiredHurt {
    pub injury: Injury,
    pub replacement: Option<PlayerId>,
}

/// `Fumble.Kind`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum FumbleKind {
    Misfield,
    Overthrow,
}

/// `Fumble`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Fumble {
    pub kind: FumbleKind,
    pub fielder: PlayerId,
    pub runs: i32,
}

/// `RareCall`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum RareCall {
    ShortRun,
    HelmetStruck,
    FielderOnPitch,
    DeliberateShortRun,
    BatterOnPitch,
}

impl RareCall {
    pub fn to_batting_side(self) -> i32 {
        match self {
            RareCall::HelmetStruck | RareCall::FielderOnPitch => 5,
            _ => 0,
        }
    }

    pub fn to_fielding_side(self) -> i32 {
        match self {
            RareCall::DeliberateShortRun | RareCall::BatterOnPitch => 5,
            _ => 0,
        }
    }
}

/// `BallResult`. Its methods, and `Appeal`'s and `RetiredHurt`'s, are in `scorebook`.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct BallResult {
    pub runs: i32,
    pub wicket: bool,
    pub batter: PlayerId,
    pub wicket_type: Option<WicketType>,
    pub fielder: Option<PlayerId>,
    pub extra: Option<Extra>,
    pub non_striker: Option<PlayerId>,
    pub non_striker_out: bool,
    pub missed: Option<MissedChance>,
    pub appeal: Option<Appeal>,
    pub trajectory: Option<Trajectory>,
    pub shot: Option<Shot>,
    pub retired: Option<RetiredHurt>,
    pub fumble: Option<Fumble>,
    pub rare_call: Option<RareCall>,
}

/// `Over`.
#[derive(Clone, Debug, PartialEq)]
pub struct Over {
    pub bowler: PlayerId,
    pub balls: Vec<BallResult>,
    pub next_striker: Option<PlayerId>,
    pub next_non_striker: Option<PlayerId>,
}

/// `PartOver`.
#[derive(Clone, Debug, PartialEq)]
pub struct PartOver {
    pub bowler: PlayerId,
    pub balls: Vec<BallResult>,
    pub striker: Option<PlayerId>,
    pub non_striker: Option<PlayerId>,
}

/// `Field`: its positions sorted into the enum's order, as the Java's constructor leaves them.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct Field {
    pub positions: Vec<Position>,
}

/// `FieldPreset`, in the Java's order. What each places is in `fields`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum FieldPreset {
    Attacking,
    Standard,
    Defensive,
    ShortBallTrap,
    SpinAttacking,
    SpinDefensive,
    Powerplay,
    Death,
    SaveTheSingle,
}

/// `FieldSetting`.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct FieldSetting {
    pub field: Field,
    pub preset: Option<FieldPreset>,
    pub adjusted: bool,
}

/// `FieldChange`.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct FieldChange {
    pub ball: i32,
    pub setting: FieldSetting,
}

/// `PlayingLight`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum PlayingLight {
    Ordinary,
    Afternoon,
    Twilight,
    Floodlit,
}

/// `Wind`.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Wind {
    pub mph: f64,
    pub towards: i32,
}

impl Wind {
    pub const CALM: Wind = Wind { mph: 0.0, towards: 0 };
}

/// `Weather`.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Weather {
    pub sky: Sky,
    pub dew: bool,
    pub light: PlayingLight,
    pub wind: Wind,
}

impl Weather {
    pub const NEUTRAL: Weather =
        Weather { sky: Sky::Cloudy, dew: false, light: PlayingLight::Ordinary, wind: Wind::CALM };
}

/// `Stoppage.Cause`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum StoppageCause {
    Rain,
    BadLight,
}

/// `Stoppage`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Stoppage {
    pub cause: StoppageCause,
    pub from: i32,
    pub overs: i32,
}

/// `MatchWeather`, whose winds are empty when every day is calm.
#[derive(Clone, Debug, PartialEq)]
pub struct MatchWeather {
    pub skies: Vec<Sky>,
    pub dew: bool,
    pub stoppages: Vec<Stoppage>,
    pub bad_light: f64,
    pub winds: Vec<Wind>,
}

/// `Dismissals`.
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
pub struct Dismissals {
    pub times: i32,
    pub at_stumps: i32,
}

/// `HeadToHead`, by batter and then bowler, each batter and bowler once.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct HeadToHead {
    pub dismissals: Vec<(PlayerId, PlayerId, Dismissals)>,
}

/// `Boundary`: how far the rope is at each of its sixteen bearings.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Boundary {
    pub radii_m: [f64; 16],
}

/// `MatchGround`, less its name.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct MatchGround {
    pub boundary: Boundary,
    pub home_team: Option<i64>,
}

/// The style of a bowler of the cast, which is asked for everywhere.
impl Player {
    pub fn style(&self) -> Style {
        self.ratings.bowling.style
    }
}
