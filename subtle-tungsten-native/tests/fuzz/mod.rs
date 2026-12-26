//! Players, sides and deliveries made up from a seed, as the Java's `NativeFuzz` makes them up from the same one, so
//! that the goldens needn't hold them: whatever is drawn here is drawn in the same order there.
#![allow(dead_code)]

use std::fs;
use std::path::Path;
use subtle_tungsten_native::ball::{BatterState, Farming, KeeperStance, Pressure};
use subtle_tungsten_native::full::bowling::{SetUp, SetUpKind};
use subtle_tungsten_native::full::delivery::*;
use subtle_tungsten_native::full::fields::*;
use subtle_tungsten_native::full::scorebook::{legal_balls, Innings};
use subtle_tungsten_native::full::types::*;
use subtle_tungsten_native::full::workload::Workload;
use subtle_tungsten_native::java_random::{JavaRandom, SplittableRandom};
use subtle_tungsten_native::model::{self, Batting, Bowling, Fielding, Hand, Sky, Style};

pub const TYPES: [MatchType; 7] = [
    MatchType::TEST,
    MatchType::FOUR_DAY,
    MatchType::FIFTY_OVER,
    MatchType::TWENTY_OVER,
    MatchType::T10,
    MatchType::HUNDRED,
    MatchType::SUPER_OVER,
];
pub const PHASES: [Phase; 4] = [Phase::Powerplay, Phase::MiddleOvers, Phase::DeathOvers, Phase::None];
pub const STYLES: [Style; 6] =
    [Style::Fast, Style::FastMedium, Style::MediumFast, Style::Medium, Style::FingerSpin, Style::WristSpin];
pub const HANDS: [Hand; 2] = [Hand::Left, Hand::Right];
pub const AGGRESSIONS: [Aggression; 3] = [Aggression::Attack, Aggression::Neutral, Aggression::Defend];
pub const CATEGORIES: [Category; 2] = [Category::Men, Category::Women];
pub const ENDS: [End; 2] = [End::A, End::B];
pub const EXTRAS: [Extra; 4] = [Extra::Wide, Extra::NoBall, Extra::Bye, Extra::LegBye];
const SKIES: [Sky; 3] = [Sky::Clear, Sky::Cloudy, Sky::Overcast];
const LIGHTS: [PlayingLight; 4] =
    [PlayingLight::Ordinary, PlayingLight::Afternoon, PlayingLight::Twilight, PlayingLight::Floodlit];
const ANGLES: [Angle; 4] =
    [Angle::OverTheWicket, Angle::RoundTheWicket, Angle::WideOverTheWicket, Angle::WideRoundTheWicket];
const BOUNCES: [Bounce; 3] = [Bounce::KeptLow, Bounce::True, Bounce::Steep];
const VARIATIONS: [VariationKind; 6] = [
    VariationKind::Stock,
    VariationKind::Googly,
    VariationKind::TopSpinner,
    VariationKind::ArmBall,
    VariationKind::SlowerBall,
    VariationKind::Cutter,
];
pub const READINGS: [FieldReading; 8] = [
    FieldReading::None,
    FieldReading::WorkSingles,
    FieldReading::TakeOn,
    FieldReading::SoftHands,
    FieldReading::Hook,
    FieldReading::Duck,
    FieldReading::IntoTheOffSide,
    FieldReading::IntoTheLegSide,
];
pub const SHOTS: [ShotKind; 4] =
    [ShotKind::Orthodox, ShotKind::Ramp, ShotKind::ReverseSweep, ShotKind::SwitchHit];
const FARMINGS: [Farming; 3] = [Farming::None, Farming::RefuseSingles, Farming::LookForOne];
const STANCES: [KeeperStance; 3] = [KeeperStance::Usual, KeeperStance::Up, KeeperStance::Back];
const SET_UPS: [SetUpKind; 4] =
    [SetUpKind::None, SetUpKind::TheOtherWay, SetUpKind::FullAfterShort, SetUpKind::StraightOn];

/// The lines of a golden but its comments.
pub fn golden(name: &str) -> Vec<String> {
    let path = Path::new(env!("CARGO_MANIFEST_DIR")).join("tests/golden/full").join(name);
    let text = fs::read_to_string(&path).unwrap_or_else(|e| panic!("{}: {e}", path.display()));
    text.lines().filter(|line| !line.starts_with('#')).map(String::from).collect()
}

pub fn any<T: Copy>(values: &[T], random: &mut SplittableRandom) -> T {
    values[random.next_below(values.len() as i32) as usize]
}

pub fn one_in(n: i32, random: &mut SplittableRandom) -> bool {
    random.next_below(n) == 0
}

fn near(rating: i32, random: &mut SplittableRandom) -> i32 {
    (rating + random.next_below(51) - 25).clamp(0, 100)
}

pub fn player(id: usize, keeper: bool, random: &mut SplittableRandom) -> Player {
    let flat = one_in(4, random);
    let bat = random.next_below(101);
    let hand = any(&HANDS, random);
    let batting = if flat {
        Batting::flat(bat, hand)
    } else {
        Batting {
            overall: bat,
            seam: near(bat, random),
            spin: near(bat, random),
            aggressive: near(bat, random),
            defensive: near(bat, random),
            hand,
            running: near(bat, random),
            power: near(bat, random),
            short_ball: near(bat, random),
            composure: near(bat, random),
        }
    };
    let bowl = random.next_below(101);
    let arm = any(&HANDS, random);
    let style = any(&STYLES, random);
    let speed = style.typical_speed(Category::Men) + random.next_below(21) - 12;
    let mut variation = bowl;
    let bowling = if flat {
        Bowling { speed, ..Bowling::flat(bowl, arm, style) }
    } else {
        let (accuracy, movement) = (near(bowl, random), near(bowl, random));
        let (stamina, death) = (near(bowl, random), near(bowl, random));
        let detail: [i32; 6] = std::array::from_fn(|_| random.next_below(41) - 20);
        let rating = |rating: i32, gap: i32| (rating + gap).clamp(0, 100);
        let spin = style.is_spin();
        if spin {
            variation = rating(bowl, detail[4]);
        }
        Bowling {
            overall: bowl,
            arm,
            style,
            speed,
            accuracy,
            movement,
            stamina,
            death,
            swing: if spin { movement } else { rating(movement, detail[0]) },
            seam: if spin { movement } else { rating(movement, detail[1]) },
            bounce: if spin { bowl } else { rating(bowl, detail[2]) },
            flight: if spin { rating(bowl, detail[3]) } else { bowl },
            composure: rating(bowl, detail[5]),
        }
    };
    let field = random.next_below(101);
    let fielding = if flat {
        let keeping = near(field, random);
        Fielding { fielding: field, keeping, speed: 70, close_catching: field, throwing: 70 }
    } else {
        Fielding {
            fielding: field / 10 * 10,
            keeping: near(field, random),
            speed: random.next_below(11) * 10,
            close_catching: random.next_below(11) * 10,
            throwing: random.next_below(101),
        }
    };
    let form = random.next_below(21) - 10;
    let name = format!("Player {id}");
    let ratings = model::Player { name, batting, bowling, keeper, fielding, preference: None };
    Player { ratings, form, captaincy: CaptaincyRatings::AVERAGE, variation }
}

/// A side, whose players are added to the cast, as the next ones of it.
pub fn team(cast: &mut Cast, random: &mut SplittableRandom) -> Team {
    let first = cast.players.len();
    let size = if one_in(3, random) { 8 + random.next_below(4) as usize } else { 11 };
    let keeper = (!one_in(6, random)).then(|| random.next_below(size as i32) as usize);
    for i in 0..size {
        cast.players.push(player(first + i, keeper == Some(i), random));
    }
    let id = |i: usize| PlayerId((first + i) as u8);
    let captain = one_in(2, random).then(|| id(random.next_below(size as i32) as usize));
    Team {
        id: first as i64 + 1,
        name: format!("Side {first}"),
        players: (0..size).map(id).collect(),
        keeper: keeper.map(id),
        captain,
    }
}

pub fn boundary(random: &mut SplittableRandom) -> Boundary {
    let boundary = match random.next_below(3) {
        0 => Boundary::REFERENCE,
        1 => Boundary::round(45.0 + random.next_below(41) as f64),
        _ => Boundary { radii_m: std::array::from_fn(|_| 48.0 + random.next_double() * 38.0) },
    };
    if one_in(4, random) {
        boundary.for_women()
    } else {
        boundary
    }
}

pub fn ground(category: Category, random: &mut SplittableRandom) -> GroundEffect {
    let boundary = boundary(random);
    GroundEffect::new(boundary).judged_as(category).bowled_towards(any(&ENDS, random))
}

pub fn wind(random: &mut SplittableRandom) -> Wind {
    if random.next_boolean() {
        Wind::CALM
    } else {
        Wind::new(random.next_double() * 40.0, random.next_below(360))
    }
}

pub fn weather(random: &mut SplittableRandom) -> Weather {
    Weather { sky: any(&SKIES, random), dew: one_in(4, random), light: any(&LIGHTS, random), wind: wind(random) }
}

pub fn field(fielders: usize, random: &mut SplittableRandom) -> Field {
    if !one_in(3, random) {
        let preset = any(&FieldPreset::ALL, random);
        let phase = any(&PHASES, random);
        return preset.field(phase, any(&STYLES, random)).thinned_to(fielders);
    }
    let mut positions = Vec::new();
    while positions.len() < fielders {
        let position = any(&Position::ALL, random);
        if !positions.contains(&position) {
            positions.push(position);
        }
    }
    Field::of(&positions)
}

pub fn pitch(random: &mut SplittableRandom) -> Pitch {
    Pitch {
        seam_movement: random.next_below(101),
        uneven_bounce: random.next_below(101),
        spin: random.next_below(101),
    }
}

pub fn trajectory(random: &mut SplittableRandom) -> Trajectory {
    let angle = any(&ANGLES, random);
    let mut spot = |length: f64, from: f64, width: f64| PitchSpot {
        from_stumps_m: random.next_double() * length - from,
        line_cm: random.next_double() * width - width / 2.0,
    };
    let target = spot(12.0, 0.0, 100.0);
    let landed = spot(14.0, 1.0, 140.0);
    let swing_cm = random.next_double() * 40.0 - 20.0;
    let deviation_cm = random.next_double() * 60.0 - 30.0;
    let bounce = any(&BOUNCES, random);
    let kind = any(&VARIATIONS, random);
    let picked = random.next_boolean() && kind != VariationKind::Stock;
    Trajectory { angle, target, landed, swing_cm, deviation_cm, bounce, variation: Variation { kind, picked } }
}

/// A made-up delivery's field, which the delivery borrows, is put in `set`.
pub fn delivery<'a>(
    players: &'a [Player],
    set: &'a mut Option<Field>,
    random: &mut SplittableRandom,
) -> Delivery<'a> {
    let bowler = &players[random.next_below(players.len() as i32) as usize];
    let batter = &players[random.next_below(players.len() as i32) as usize];
    let match_type = &TYPES[random.next_below(TYPES.len() as i32) as usize];
    let faced = random.next_below(300);
    let mut d = Delivery::of(bowler, batter, match_type);
    d.category = any(&CATEGORIES, random);
    d.aggression = any(&AGGRESSIONS, random);
    d.pitch = pitch(random);
    d.batter_state = BatterState {
        balls_faced: faced,
        balls_since_break: random.next_below(faced + 1),
        runs: random.next_below(230),
    };
    d.ball_age = random.next_below(120);
    d.fatigue = if one_in(3, random) { random.next_double() * 20.0 } else { 0.0 };
    d.keeping = random.next_below(101);
    let (dot_balls, partnership_balls) = (random.next_below(12), random.next_below(80));
    d.nerves = if random.next_boolean() { 0.0 } else { random.next_double() * 0.2 };
    d.pressure = Pressure { dot_balls, partnership_balls, quick_wickets: random.next_below(4) };
    d.weather = weather(random);
    d.phase = any(&PHASES, random);
    d.reading = any(&READINGS, random);
    d.arm = if one_in(3, random) { random.next_double() * 30.0 - 15.0 } else { 0.0 };
    d.farming = any(&FARMINGS, random);
    d.free_hit = one_in(10, random);
    d.keeper_stance = any(&STANCES, random);
    d.ground = ground(d.category, random);
    d.bouncers_bowled = random.next_below(4);
    if random.next_boolean() {
        d.non_striker = Some(&players[random.next_below(players.len() as i32) as usize]);
    }
    if random.next_boolean() {
        *set = Some(field(6 + random.next_below(4) as usize, random));
        d.field = set.as_ref();
    }
    if one_in(3, random) {
        d.set_up = SetUp { kind: any(&SET_UPS, random), read_chance: random.next_double() };
    }
    if one_in(3, random) {
        d.confidence =
            Confidence { batter: random.next_double() * 2.0 - 1.0, bowler: random.next_double() * 2.0 - 1.0 };
    }
    if one_in(3, random) {
        d.leadership =
            Leadership { batter: random.next_double() * 6.0 - 3.0, bowler: random.next_double() * 6.0 - 3.0 };
    }
    if random.next_boolean() {
        d.wear = BallWear::of(match_type, d.ball_age);
    }
    if one_in(3, random) {
        d.role_fit = random.next_double() * 6.0 - 5.0;
    }
    if random.next_below(4) > 0 {
        let trajectory = trajectory(random);
        let surface = if random.next_boolean() { d.pitch } else { pitch(random) };
        d.landing = Some(Pitched { trajectory, surface });
        d.towards = Some(any(&Zone::ALL, random));
        d.shot = any(&SHOTS, random);
    }
    d
}

/// `NativeFuzz.Hash`.
pub struct Hash(u64);

impl Hash {
    pub fn new() -> Hash {
        Hash(0xcbf2_9ce4_8422_2325)
    }

    pub fn long(&mut self, value: i64) {
        self.0 = (self.0 ^ value as u64).wrapping_mul(0x100_0000_01b3);
        self.0 ^= self.0 >> 32;
    }

    pub fn int(&mut self, value: i32) {
        self.long(value as i64);
    }

    pub fn double(&mut self, value: f64) {
        self.long((value + 0.0).to_bits() as i64);
    }

    pub fn doubles(&mut self, values: &[f64]) {
        for &value in values {
            self.double(value);
        }
    }

    pub fn hex(&self) -> String {
        format!("{:x}", self.0)
    }
}

impl Hash {
    fn player(&mut self, player: Option<PlayerId>) {
        self.int(player.map_or(-1, |player| player.0 as i32));
    }

    /// `NativeFieldingHarness.ball`: every field of a ball, with whatever it hasn't got as -1.
    pub fn ball(&mut self, ball: &BallResult) {
        self.int(ball.runs);
        self.int(ball.wicket as i32);
        self.player(Some(ball.batter));
        self.int(ball.wicket_type.map_or(-1, |kind| kind as i32));
        self.player(ball.fielder);
        self.int(ball.extra.map_or(-1, |extra| extra as i32));
        self.player(ball.non_striker);
        self.int(ball.non_striker_out as i32);
        if let Some(missed) = ball.missed {
            self.int(missed.kind as i32);
            self.player(Some(missed.fielder));
        }
        if let Some(appeal) = ball.appeal {
            self.int(appeal.kind as i32);
            self.player(appeal.fielder);
            self.int(appeal.given_out as i32);
            self.int(appeal.out as i32);
            self.int(appeal.doubt);
            self.int(appeal.status as i32);
        }
        if let Some(t) = ball.trajectory {
            self.int(t.angle as i32);
            self.doubles(&[t.target.from_stumps_m, t.target.line_cm, t.landed.from_stumps_m, t.landed.line_cm]);
            self.doubles(&[t.swing_cm, t.deviation_cm]);
            self.int(t.bounce as i32);
            self.int(t.variation.kind as i32);
            self.int(t.variation.picked as i32);
        }
        if let Some(shot) = ball.shot {
            self.int(shot.angle);
            self.int(shot.reach);
            self.int(shot.aerial as i32);
            self.int(shot.fielder.map_or(-1, |at| at as i32));
            self.int(shot.kind as i32);
        }
        if let Some(retired) = ball.retired {
            self.int(retired.injury as i32);
            self.player(retired.replacement);
        }
        if let Some(fumble) = ball.fumble {
            self.int(fumble.kind as i32);
            self.player(Some(fumble.fielder));
            self.int(fumble.runs);
        }
        self.int(ball.rare_call.map_or(-1, |call| call as i32));
    }
}

const RUNS: [i32; 9] = [0, 0, 0, 1, 1, 2, 3, 4, 6];

/// `NativeFuzz.innings`: an innings some way through, with the over being bowled, which it hasn't been told of.
pub fn innings(
    cast: &Cast,
    batting: &Team,
    bowling: &Team,
    match_type: MatchType,
    random: &mut SplittableRandom,
) -> (Innings, PartOver) {
    let mut innings = Innings::new(bowling.clone(), batting.clone(), match_type);
    let overs = random.next_below(match_type.max_overs.min(100));
    if random.next_boolean() {
        innings.set_max_overs(overs + 1 + random.next_below(200));
    }
    let mut waiting = batting.players[2..].iter().copied();
    let (mut striker, mut non_striker) = (batting.players[0], batting.players[1]);
    let mut last = None;
    for over in 0..=overs {
        let bowler = loop {
            let bowler = any(&bowling.players, random);
            if Some(bowler) != bowling.keeper && Some(bowler) != last {
                break bowler;
            }
        };
        last = Some(bowler);
        let per_over = match_type.balls_per_over;
        let legal = if over < overs { per_over } else { random.next_below(per_over) };
        let mut balls = Vec::new();
        while legal_balls(&balls) < legal {
            let ball = ball(striker, waiting.len() > 0, random).with_non_striker(Some(non_striker));
            balls.push(ball);
            if ball.wicket {
                striker = waiting.next().unwrap();
            } else if ball.runs_run() % 2 != 0 {
                std::mem::swap(&mut striker, &mut non_striker);
            }
        }
        if over == overs {
            return (innings, PartOver { bowler, balls, striker: Some(striker), non_striker: Some(non_striker) });
        }
        let over = Over { bowler, balls, next_striker: Some(non_striker), next_non_striker: Some(striker) };
        innings.add_over(over, cast);
        std::mem::swap(&mut striker, &mut non_striker);
    }
    unreachable!("the last over is always the one being bowled")
}

fn ball(striker: PlayerId, anybody_waiting: bool, random: &mut SplittableRandom) -> BallResult {
    let what = random.next_below(20);
    let mut ball = if what == 0 && anybody_waiting {
        let kind = any(&[WicketType::Bowled, WicketType::Caught, WicketType::Lbw], random);
        BallResult::new(0, true, striker, Some(kind), None, None)
    } else if what == 1 {
        BallResult::extra(any(&EXTRAS, random), 1, striker)
    } else {
        BallResult::new(any(&RUNS, random), false, striker, None, None, None)
    };
    if random.next_boolean() {
        let angle = random.next_below(361) - 180;
        let reach = random.next_below(80);
        let aerial = random.next_boolean();
        ball = ball.with_shot(Some(Shot { angle, reach, aerial, fielder: None, kind: any(&SHOTS, random) }));
    }
    if random.next_boolean() {
        ball = ball.with_trajectory(Some(trajectory(random)));
    }
    ball
}

pub fn footmarks(random: &mut SplittableRandom) -> Footmarks {
    let count = random.next_below(3);
    let rough = |_| {
        let end = any(&ENDS, random);
        let from_stumps_m = 2.0 + random.next_double() * 4.0;
        let centre = PitchSpot { from_stumps_m, line_cm: random.next_double() * 100.0 - 50.0 };
        Rough { end, centre, depth: random.next_double() }
    };
    Footmarks { patches: (0..count).map(rough).collect() }
}

/// `Workload.NONE`: nobody is tired from before, and there are no breaks.
pub fn no_workload() -> Workload {
    let dry = MatchWeather { skies: vec![Sky::Cloudy], dew: false, stoppages: vec![], bad_light: 0.0, winds: vec![] };
    Workload { carried: vec![], start_elapsed: 0, overs_per_session: 0, stoppages: vec![], weather: dry }
}
