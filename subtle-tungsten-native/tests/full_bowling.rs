//! The weather, the pitch, the bowling and the strokes of the port, checked against what the Java engine makes of the same cases.
//! `NativePitchAndBowlingHarness` and `NativeStrokesHarness` in the main module's tests write the goldens. They write only what comes out of a
//! case, a line each: what goes in is drawn here as it's drawn there, from a generator seeded with the line's number.

use std::fmt::Write;
use subtle_tungsten_native::full::bowling::*;
use subtle_tungsten_native::full::climate::*;
use subtle_tungsten_native::full::delivery::{Delivery, GroundEffect};
use subtle_tungsten_native::full::fielding::FieldPlacement;
use subtle_tungsten_native::full::fields::FieldReading;
use subtle_tungsten_native::full::scorebook::Innings;
use subtle_tungsten_native::full::strokes::*;
use subtle_tungsten_native::full::surface::*;
use subtle_tungsten_native::full::types::*;
use subtle_tungsten_native::java_random::{JavaRandom, SplittableRandom};
use subtle_tungsten_native::model::{self, Batting, Bowling, Fielding, Hand, Sky, Style};

/// Compares each line with what `case` makes of its number, with the doubles as their bits.
fn check(golden: &str, case: impl Fn(i32) -> String) {
    let mut lines = 0;
    for (i, expected) in golden.lines().enumerate() {
        let actual = case(i as i32);
        assert_eq!(actual.trim(), expected, "case {i}");
        lines += 1;
    }
    assert!(lines > 0, "the golden is empty");
}

fn hex(out: &mut String, values: &[f64]) {
    for value in values {
        write!(out, "{:x} ", value.to_bits()).unwrap();
    }
}

macro_rules! put {
    ($out:expr, $($arg:tt)*) => { write!($out, $($arg)*).unwrap() };
}

const ENDS: [End; 2] = [End::A, End::B];
const PITCHES: [PitchType; 4] =
    [PitchType::Balanced, PitchType::GreenSeamer, PitchType::Dustbowl, PitchType::Road];
const ROLLERS: [Roller; 3] = [Roller::None, Roller::Light, Roller::Heavy];
const HANDS: [Hand; 2] = [Hand::Left, Hand::Right];
const STYLES: [Style; 6] =
    [Style::Fast, Style::FastMedium, Style::MediumFast, Style::Medium, Style::FingerSpin, Style::WristSpin];
const ANGLES: [Angle; 4] =
    [Angle::OverTheWicket, Angle::RoundTheWicket, Angle::WideOverTheWicket, Angle::WideRoundTheWicket];

fn pick<T: Copy>(random: &mut SplittableRandom, from: &[T]) -> T {
    from[random.next_below(from.len() as i32) as usize]
}

fn keeping(random: &mut SplittableRandom) -> Groundkeeping {
    if random.next_below(3) == 0 {
        Groundkeeping::STANDARD
    } else {
        Groundkeeping::of(random.next_double() * 2.4 - 0.2)
    }
}

#[test]
fn the_weather_is_drawn_as_the_javas() {
    check(include_str!("golden/full/climate_weather.txt"), |seed| {
        let mut random = SplittableRandom::new(seed as i64);
        let match_type = pick(&mut random, &MatchType::ALL);
        let time = pick(&mut random, &TimeOfYear::ALL);
        let keeping = keeping(&mut random);
        let mut draws = random.split();
        let weather = WeatherForecast::draw(&match_type, time, &mut draws);
        let weather = RainForecast::add_to(weather, &match_type, time, &mut draws);
        let weather = keeping.weather(RainForecast::add_in_play(weather, &match_type, &mut draws));
        let wind_seed = random.next_long();
        let winds = WindForecast::for_attempt(&match_type, wind_seed, random.next_below(3));
        let weather = weather.with_winds(winds);
        let mut out = String::new();
        for &sky in &weather.skies {
            put!(out, "{}", sky as i32);
        }
        put!(out, " {} ", weather.dew as i32);
        hex(&mut out, &[weather.bad_light]);
        for stoppage in &weather.stoppages {
            put!(out, "{}:{}:{} ", stoppage.cause as i32, stoppage.from, stoppage.overs);
        }
        for wind in &weather.winds {
            put!(out, "{:?}@{} ", wind.mph, wind.towards);
        }
        let overs_per_day = 90 + random.next_below(9);
        hex(&mut out, &[RainForecast::expected_loss(weather.skies[0], overs_per_day, weather.bad_light)]);
        put!(out, "{}", draws.next_long());
        out
    });
}

#[test]
fn each_month_has_the_javas_chances() {
    check(include_str!("golden/full/climate_months.txt"), |ordinal| {
        let time = TimeOfYear::ALL[ordinal as usize];
        let mut out = String::new();
        let factors = [time.dew_factor(), time.bad_light_factor(), time.bad_light_cost(), time.seam_lean()];
        hex(&mut out, &[time.clear(), time.overcast()]);
        hex(&mut out, &factors);
        for kind in PITCHES {
            hex(&mut out, &[time.chance(kind), time.shift(kind)]);
        }
        put!(out, "{}", time.most_lost_to_light());
        out
    });
    assert_eq!(TimeOfYear::of_week(0), None);
    assert_eq!(TimeOfYear::of_week(1), Some(TimeOfYear::April));
    assert_eq!(TimeOfYear::of_week(5), Some(TimeOfYear::May));
    assert_eq!(TimeOfYear::of_week(24), Some(TimeOfYear::September));
    assert_eq!(TimeOfYear::of_week(25), None);
}

/// Every half degree from -900 to 900, which takes in every difference between a wind's bearing and a hit's.
#[test]
fn cosines_are_the_javas_to_the_last_bit() {
    check(include_str!("golden/full/climate_cosines.txt"), |i| {
        let mut out = String::new();
        hex(&mut out, &[cos_degrees((i - 1800) as f64 / 2.0)]);
        out
    });
}

/// Every whole bearing a wind can have, and both ends, so that the cosines are known to be the Java's to the last
/// bit for all a bowler can feel of them.
#[test]
fn a_breeze_blows_as_the_javas() {
    check(include_str!("golden/full/climate_wind.txt"), |towards| {
        let wind = Wind::new((1 + towards % 28) as f64, towards);
        let mut out = String::new();
        for end in ENDS {
            let breeze = Breeze::of(wind, end);
            hex(&mut out, &[breeze.behind, breeze.across]);
        }
        out
    });
}

fn prepare(random: &mut SplittableRandom, draws: &mut SplittableRandom, out: &mut String) -> PitchSurface {
    let leaning = pick(random, &PITCHES);
    let asked = if random.next_below(3) == 0 { None } else { Some(pick(random, &PITCHES)) };
    let specialism = if random.next_boolean() { None } else { Some(pick(random, &PITCHES)) };
    let groundsperson = Groundsperson { skill: 1 + random.next_below(100), specialism };
    let employed = random.next_below(4) != 0;
    let keeping = keeping(random);
    let time = pick(random, &TimeOfYear::ALL);
    if random.next_below(10) == 0 {
        return PitchPreparation::draw_anywhere(draws);
    }
    hex(out, &[PitchPreparation::chance(leaning, asked.unwrap_or(leaning), groundsperson, time)]);
    PitchPreparation::draw_asked(leaning, asked, employed.then_some(groundsperson), keeping, time, draws)
}

#[test]
fn a_pitch_is_prepared_as_the_javas() {
    check(include_str!("golden/full/surface_prepared.txt"), |seed| {
        let mut random = SplittableRandom::new(seed as i64);
        let mut draws = random.split();
        let mut out = String::new();
        let surface = prepare(&mut random, &mut draws, &mut out);
        put!(out, "{} ", surface.kind as i32);
        for feature in &surface.features {
            let PitchArea { centre, length_m, width_cm } = feature.area;
            put!(out, "{} {} ", feature.kind as i32, feature.end as i32);
            hex(&mut out, &[centre.from_stumps_m, centre.line_cm, length_m, width_cm]);
        }
        put!(out, "{}", draws.next_long());
        out
    });
}

fn surface(random: &mut SplittableRandom) -> PitchSurface {
    let mut draws = random.split();
    prepare(random, &mut draws, &mut String::new())
}

fn pitch<'a>(random: &mut SplittableRandom, surface: &'a PitchSurface) -> PitchInPlay<'a> {
    let mut wear = Wear::default();
    let balls = if random.next_below(4) == 0 { 0 } else { random.next_below(900) };
    for _ in 0..balls {
        let (end, arm, angle) = (pick(random, &ENDS), pick(random, &HANDS), pick(random, &ANGLES));
        wear.add(end, arm, angle, 40 + random.next_below(60));
    }
    let progress = random.next_double() * 1.2 - 0.1;
    let days = 1 + random.next_below(5);
    let elapsed = random.next_below(450);
    let mut rollings = Vec::new();
    for i in (1..=random.next_below(4)).rev() {
        let elapsed = (elapsed - random.next_below(i * 25)).max(0);
        rollings.push(Rolled { over: 0, elapsed, roller: pick(random, &ROLLERS) });
    }
    let features = surface.features.iter().copied();
    let learnt = features.filter(|f| f.kind != FeatureKind::Crack && random.next_boolean()).collect();
    let rolled = RollerEffect::of(&rollings, surface, elapsed, 450);
    let pitch = PitchInPlay::new(surface, wear.footmarks(), progress, days, learnt, rolled);
    if random.next_below(4) == 0 {
        pitch.knowing_every_patch()
    } else {
        pitch
    }
}

fn put_pitch(out: &mut String, pitch: Pitch) {
    put!(out, "{}/{}/{} ", pitch.seam_movement, pitch.uneven_bounce, pitch.spin);
}

fn put_effect(out: &mut String, effect: RollerEffect) {
    put!(out, "{} ", effect.latest as i32);
    hex(out, &[effect.flattening, effect.moisture, effect.break_up]);
}

fn spot(random: &mut SplittableRandom, pitch: &PitchInPlay) -> PitchSpot {
    let mut areas: Vec<PitchArea> = pitch.surface.features.iter().map(|f| f.area).collect();
    let rough = pitch.footmarks.patches.iter();
    areas.extend(rough.map(|r| PitchArea { centre: r.centre, length_m: 3.0, width_cm: 50.0 }));
    if areas.is_empty() || random.next_boolean() {
        let from_stumps_m = random.next_double() * 13.0 - 1.0;
        return PitchSpot { from_stumps_m, line_cm: random.next_double() * 160.0 - 80.0 };
    }
    let area = pick(random, &areas);
    let metres = (random.next_double() - 0.5) * 1.2 * area.length_m;
    area.centre.plus(metres, (random.next_double() - 0.5) * 1.2 * area.width_cm)
}

#[test]
fn a_pitch_in_play_is_the_javas() {
    check(include_str!("golden/full/surface_in_play.txt"), |seed| {
        let mut random = SplittableRandom::new(seed as i64);
        let surface = surface(&mut random);
        let pitch = pitch(&mut random, &surface);
        let mut out = String::new();
        put_pitch(&mut out, pitch.overall());
        put_effect(&mut out, pitch.rolled);
        let roller = pick(&mut random, &ROLLERS);
        put_effect(&mut out, RollerEffect::expected(roller, &surface.visible(), pitch.progress));
        for rough in &pitch.footmarks.patches {
            hex(&mut out, &[rough.depth]);
        }
        for end in ENDS {
            let (patches, rough, cracks) = (pitch.patches_at(end), pitch.rough_at(end), pitch.cracks_at(end));
            put!(out, "{}{}{} ", patches.len(), rough.len(), cracks.len());
        }
        for _ in 0..8 {
            let end = pick(&mut random, &ENDS);
            let spot = spot(&mut random, &pitch);
            put_pitch(&mut out, pitch.at(end, spot));
            put!(out, "{} ", pitch.bounce_bias_at(end, spot) as i32);
        }
        out
    });
}

#[test]
fn each_length_is_as_long_as_the_javas() {
    check(include_str!("golden/full/bowling_lengths.txt"), |slowest| {
        let speed = slowest + 30;
        let mut out = String::new();
        for length in Length::ALL {
            hex(&mut out, &[length.middle_m(speed), length.half_width_m(speed), length.up_to_m(speed)]);
        }
        out
    });
}

fn rating(random: &mut SplittableRandom) -> i32 {
    random.next_below(101)
}

fn gap(random: &mut SplittableRandom) -> i32 {
    if random.next_below(3) == 0 {
        0
    } else {
        random.next_below(61) - 30
    }
}

/// A player as the harness makes one, with the ratings a bowler's detail comes to.
fn player(random: &mut SplittableRandom) -> Player {
    let batting = Batting {
        overall: if random.next_below(4) == 0 { random.next_below(50) } else { rating(random) },
        seam: rating(random),
        spin: rating(random),
        aggressive: rating(random),
        defensive: rating(random),
        hand: pick(random, &HANDS),
        running: rating(random),
        power: rating(random),
        short_ball: rating(random),
        composure: rating(random),
    };
    let style = pick(random, &STYLES);
    let overall = rating(random);
    let rated = random.next_below(5) != 0;
    let arm = pick(random, &HANDS);
    let speed = (style.typical_speed(Category::Men) - 20 + random.next_below(30)).clamp(30, 105);
    let accuracy = if rated { rating(random) } else { overall };
    let movement = if rated { rating(random) } else { overall };
    let (stamina, death) = (rating(random), rating(random));
    let [swing, seam, bounce, flight, variation, composure] = std::array::from_fn(|_| gap(random));
    let detailed = |rating: i32, gap: i32, has: bool| if has { (rating + gap).clamp(0, 100) } else { rating };
    let spin = style.is_spin();
    let bowling = Bowling {
        overall,
        arm,
        style,
        speed,
        accuracy,
        movement,
        stamina,
        death,
        swing: detailed(movement, swing, !spin),
        seam: detailed(movement, seam, !spin),
        bounce: detailed(overall, bounce, !spin),
        flight: detailed(overall, flight, spin),
        composure: detailed(overall, composure, true),
    };
    Player {
        ratings: model::Player {
            name: String::new(),
            batting,
            bowling,
            keeper: false,
            fielding: Fielding::AVERAGE,
            preference: None,
        },
        form: random.next_below(31) - 15,
        captaincy: CaptaincyRatings::AVERAGE,
        variation: detailed(overall, variation, spin),
    }
}

fn field(random: &mut SplittableRandom, phase: Phase, style: Style) -> Field {
    if random.next_boolean() {
        return pick(random, &FieldPreset::ALL).field(phase, style).clone();
    }
    let mut positions = Vec::new();
    let size = Field::FEWEST + random.next_below(4) as usize;
    while positions.len() < size {
        let position = pick(random, &Position::ALL);
        if !positions.contains(&position) && (position.is_leg_side() || random.next_below(3) != 0) {
            positions.push(position);
        }
    }
    Field::of(&positions)
}

fn aims(random: &mut SplittableRandom, bowler: &Player, batter: &Player) -> Vec<PitchSpot> {
    let good = Length::Good.middle_m(bowler.ratings.bowling.speed);
    let balls = random.next_below(4);
    (0..balls)
        .map(|_| {
            let from_stumps_m = if random.next_below(6) == 0 { 11.0 } else { good };
            let offside_cm = if random.next_below(5) == 0 { 0.0 } else { 26.43 };
            PitchSpot::for_batter(from_stumps_m, offside_cm, batter.ratings.batting.hand)
        })
        .collect()
}

#[test]
fn balls_are_planned_and_bowled_as_the_javas() {
    check(include_str!("golden/full/bowling_balls.txt"), |seed| {
        let random = &mut SplittableRandom::new(seed as i64);
        let surface = surface(random);
        let pitch = pitch(random, &surface);
        let towards = pick(random, &ENDS);

        let bowler = player(random);
        let batter = player(random);
        let bowling = &bowler.ratings.bowling;
        let batting = &batter.ratings.batting;
        let match_type = pick(random, &MatchType::ALL);
        let phase = if match_type.is_multi_day() {
            Phase::None
        } else {
            pick(random, &[Phase::Powerplay, Phase::MiddleOvers, Phase::DeathOvers])
        };
        let wind = if random.next_below(3) == 0 {
            Wind::CALM
        } else {
            let mph = random.next_below(29) as f64;
            Wind::new(mph, random.next_below(360))
        };
        let lights =
            [PlayingLight::Ordinary, PlayingLight::Afternoon, PlayingLight::Twilight, PlayingLight::Floodlit];
        let weather = Weather {
            sky: pick(random, &[Sky::Clear, Sky::Cloudy, Sky::Overcast]),
            dew: random.next_below(4) == 0,
            light: pick(random, &lights),
            wind,
        };
        let placed = (random.next_below(4) != 0).then(|| field(random, phase, bowling.style));
        let mut recent = RecentBalls::NONE;
        let repertoire = Variation::repertoire(bowling);
        for _ in 0..random.next_below(8) {
            recent = recent.after_kind(if repertoire.is_empty() || random.next_below(3) != 0 {
                VariationKind::Stock
            } else {
                pick(random, repertoire)
            });
        }
        let times = random.next_below(4);
        let ball_age = random.next_below(90);
        let fatigue = random.next_double() * 30.0 - 5.0;
        let rough = pitch.rough_at(towards);
        let cracks = pitch.cracks_at(towards);
        let patches = pitch.patches_at(towards);
        let category = pick(random, &[Category::Men, Category::Women]);
        let aimed_at = aims(random, &bowler, &batter);
        let mut situation = BowlingSituation {
            phase,
            ball_age,
            fatigue,
            weather,
            rough: &rough,
            cracks: &cracks,
            patches: &patches,
            field: placed.as_ref(),
            wide_lines: WideLines::of(&match_type),
            category,
            aimed_at: &aimed_at,
            bouncers_left: random.next_below(3),
            history: Dismissals { times, at_stumps: random.next_below(times + 1) },
            variety: Variety { tempo: match_type.tempo, recent, whim: random.next_double() },
            breeze: Breeze::of(wind, towards),
            ..BowlingSituation::of(&bowler, &batter)
        };

        let mut out = String::new();
        let breeze = situation.breeze;
        let light = weather.light;
        hex(&mut out, &[breeze.rating(bowling, ball_age, light), breeze.end_preference(bowling, ball_age, light)]);
        hex(&mut out, &[breeze.effort(bowling.style)]);
        let mut delivering = Delivering::seeded(SplittableRandom::new(random.next_long()));
        let mut variations = Variations::for_match(random.next_long());
        let faced = random.next_below(45);
        for i in 0..2 {
            if i > 0 {
                situation.aimed_at = &[];
                situation.variety.whim = variations.whim(&bowler) / 3.0;
            }
            let plan = TargetChooser::choose(&situation);
            let set_up = SetUpReader::read(plan.set_up, batting, faced, &bowler);
            let chance = if plan.variation == VariationKind::Stock {
                0.0
            } else {
                VariationReader::chance(plan.variation, batting, faced, &bowler, recent)
            };
            let ball = delivering.bowl(&situation, &plan, &pitch, towards);
            let variation = variations.faced(plan.variation, || chance);
            put!(out, "{}{}{}", plan.set_up as i32, plan.variation as i32, ball.angle as i32);
            put!(out, "{}{} ", ball.bounce as i32, variation.picked as i32);
            hex(&mut out, &[set_up.read_chance, chance]);
            hex(&mut out, &[ball.target.from_stumps_m, ball.target.line_cm]);
            hex(&mut out, &[ball.landed.from_stumps_m, ball.landed.line_cm, ball.swing_cm, ball.deviation_cm]);
        }
        hex(&mut out, &[variations.whim(&bowler)]);
        // The Gaussians take no fixed number of longs, so the generator is left where the Java's is only if every
        // draw was the same
        put!(out, "{}", delivering.into_random().next_long());
        out
    });
}

/// How many are in the harness's side, whose players are followed by the batter.
const SIDE: i32 = 11;
const BATTER: PlayerId = PlayerId(SIDE as _);
const KEEPER: PlayerId = PlayerId(5);
const SHOTS: [ShotKind; 4] = [ShotKind::Orthodox, ShotKind::Ramp, ShotKind::ReverseSweep, ShotKind::SwitchHit];
const READINGS: [FieldReading; 8] = [
    FieldReading::None,
    FieldReading::WorkSingles,
    FieldReading::TakeOn,
    FieldReading::SoftHands,
    FieldReading::Hook,
    FieldReading::Duck,
    FieldReading::IntoTheOffSide,
    FieldReading::IntoTheLegSide,
];

fn cast(random: &mut SplittableRandom) -> Cast {
    Cast { players: (0..=SIDE).map(|_| player(random)).collect() }
}

fn side(keeper: Option<PlayerId>) -> Team {
    let players = (0..SIDE).map(|i| PlayerId(i as _)).collect();
    Team { id: 1, name: String::new(), players, keeper, captain: None }
}

fn one_of(random: &mut SplittableRandom, players: i32) -> PlayerId {
    PlayerId(random.next_below(players) as _)
}

fn straight_on(angle: Angle, landed: PitchSpot, bounce: Bounce) -> Trajectory {
    let variation = Variation::STOCK;
    Trajectory { angle, target: landed, landed, swing_cm: 0.0, deviation_cm: 0.0, bounce, variation }
}

fn ball(random: &mut SplittableRandom) -> BallResult {
    let fielder = one_of(random, SIDE + 1);
    let runs = random.next_below(7);
    let out = |runs, kind, fielder| BallResult::new(runs, true, BATTER, Some(kind), fielder, None);
    match random.next_below(16) {
        0 => out(0, WicketType::Caught, Some(fielder)),
        1 => out(runs % 3, WicketType::RunOut, Some(fielder)),
        2 => out(0, WicketType::Bowled, None),
        3 => BallResult::missed_chance(BATTER, MissedChance { kind: WicketType::Caught, fielder }),
        4 => BallResult::missed_chance(BATTER, MissedChance { kind: WicketType::Stumped, fielder }),
        5 => dot().with_appeal(Appeal::pending(WicketType::Lbw, None, false, true, 10)),
        6 => BallResult::extra(Extra::Wide, 1 + runs % 5, BATTER),
        7 => BallResult::extra(Extra::Bye, 1 + runs % 4, BATTER),
        8 => BallResult::extra(Extra::LegBye, 1 + runs % 4, BATTER),
        9 => BallResult::extra(Extra::NoBall, 1 + runs, BATTER),
        _ => BallResult::new(runs, false, BATTER, None, None, None),
    }
}

fn dot() -> BallResult {
    BallResult::new(0, false, BATTER, None, None, None)
}

#[test]
fn shots_go_where_the_javas_do() {
    check(include_str!("golden/full/strokes_shots.txt"), |seed| {
        let random = &mut SplittableRandom::new(seed as i64);
        let cast = cast(random);
        let bowler = one_of(random, 4);
        let keeper = (random.next_below(8) != 0).then_some(KEEPER);
        let match_type =
            if random.next_below(8) == 0 { MatchType::SUPER_OVER } else { pick(random, &MatchType::ALL) };
        let phase = if match_type.is_multi_day() {
            Phase::None
        } else {
            pick(random, &[Phase::Powerplay, Phase::MiddleOvers, Phase::DeathOvers])
        };
        let field = field(random, phase, cast[bowler].ratings.bowling.style);
        let placement = FieldPlacement::of(&field, &side(keeper), bowler, &cast);
        let from_stumps_m = random.next_double() * 12.0 - 0.5;
        let landed = PitchSpot { from_stumps_m, line_cm: random.next_double() * 120.0 - 60.0 };
        let trajectory = straight_on(Angle::OverTheWicket, landed, Bounce::True);
        let category = pick(random, &[Category::Men, Category::Women]);
        let mph = if random.next_below(3) == 0 { 0 } else { random.next_below(29) };
        let wind = Wind::new(mph as f64, random.next_below(360));
        let aggression = pick(random, &[Aggression::Attack, Aggression::Neutral, Aggression::Defend]);
        let reading = pick(random, &READINGS);
        let delivery = Delivery {
            phase,
            category,
            aggression,
            reading,
            weather: Weather { wind, ..Weather::NEUTRAL },
            ground: GroundEffect::new(Boundary::REFERENCE).bowled_towards(pick(random, &ENDS)),
            ..Delivery::of(&cast[bowler], &cast[BATTER], &match_type)
        };

        let mut strokeplay = Strokeplay::seeded(random.split());
        let mut out = String::new();
        put!(out, "{} ", strokeplay.aim(&trajectory, &field, &delivery) as i32);
        let mut improvising = Improvising::seeded(random.split());
        let unorthodox = UnorthodoxBall {
            trajectory: &trajectory,
            bowling: &cast[bowler].ratings.bowling,
            category,
            field: &field,
            match_type: &match_type,
            phase,
            free_hit: random.next_below(8) == 0,
        };
        let batting = &cast[BATTER].ratings.batting;
        let options = UnorthodoxShots::options(&unorthodox, batting, aggression, random.next_below(20));
        for option in options.iter() {
            put!(out, "{}{} ", option.shot as i32, option.towards as i32);
            hex(&mut out, &[option.chance]);
        }
        match improvising.choose(&options) {
            None => put!(out, "- "),
            Some(chosen) => put!(out, "{} ", options.iter().position(|&option| option == chosen).unwrap()),
        }
        for _ in 0..4 {
            let ball = ball(random);
            let towards = pick(random, &Zone::ALL);
            let shot = strokeplay.place(&ball, towards, pick(random, &SHOTS), &placement, bowler, keeper);
            let fielder = shot.fielder.map_or("-".to_string(), |at| (at as i32).to_string());
            put!(out, "{},{},{},{fielder},{} ", shot.angle, shot.reach, shot.aerial as i32, shot.kind as i32);
        }
        put!(out, "{} {}", strokeplay.into_random().next_long(), improvising.into_random().next_long());
        out
    });
}

fn balls(random: &mut SplittableRandom, surface: &PitchSurface, count: i32) -> Vec<BallResult> {
    let bounces = [Bounce::KeptLow, Bounce::True, Bounce::Steep];
    let bowled = |_| {
        if random.next_below(8) == 0 {
            return dot();
        }
        let from_stumps_m = random.next_double() * 10.0;
        let mut spot = PitchSpot { from_stumps_m, line_cm: random.next_double() * 60.0 - 30.0 };
        if !surface.features.is_empty() && random.next_below(8) == 0 {
            spot = pick(random, &surface.features).area.centre;
        }
        let angle = pick(random, &ANGLES);
        let bounce = if random.next_below(4) == 0 { pick(random, &bounces) } else { Bounce::True };
        dot().with_trajectory(Some(straight_on(angle, spot, bounce)))
    };
    (0..count).map(bowled).collect()
}

/// The wear of a match's inningses is the Java's as each ends, and the tracker's is the same as the whole match's
/// whenever it's asked: after some overs and not others, and with an over begun.
#[test]
fn a_match_wears_its_pitch_as_the_javas() {
    check(include_str!("golden/full/surface_wear.txt"), |seed| {
        let random = &mut SplittableRandom::new(seed as i64);
        let cast = cast(random);
        let surface = PitchPreparation::draw_anywhere(&mut random.split());
        let mut tracker = PitchWearTracker::new(&surface);
        let mut agrees = |inningses: &[Innings]| {
            let footmarks = PitchWear::footmarks(inningses, &cast);
            assert_eq!(tracker.footmarks(inningses, &cast), footmarks);
            let learnt = PitchWear::learnt_patches(&surface, inningses);
            assert_eq!(tracker.learnt_patches(inningses, &cast), learnt);
            (footmarks, learnt)
        };
        let mut inningses: Vec<Innings> = Vec::new();
        let mut out = String::new();
        for _ in 0..1 + random.next_below(4) {
            let team = side(Some(KEEPER));
            inningses.push(Innings::new(team.clone(), team, MatchType::TEST));
            let latest = inningses.len() - 1;
            for i in 0..random.next_below(40) {
                let bowler = one_of(random, SIDE);
                let balls = balls(random, &surface, 6);
                if i % 5 == 1 {
                    let begun = balls[..3].to_vec();
                    inningses[latest].set_part_over(Some(part_over(bowler, begun)));
                    agrees(&inningses);
                }
                let (next_striker, next_non_striker) = (Some(PlayerId(0)), Some(PlayerId(1)));
                inningses[latest].add_over(Over { bowler, balls, next_striker, next_non_striker }, &cast);
                if i % 3 == 0 {
                    agrees(&inningses);
                }
            }
            if random.next_boolean() {
                let bowler = one_of(random, SIDE);
                let count = 1 + random.next_below(5);
                inningses[latest].set_part_over(Some(part_over(bowler, balls(random, &surface, count))));
            }
            let (footmarks, learnt) = agrees(&inningses);
            for rough in &footmarks.patches {
                hex(&mut out, &[rough.depth]);
            }
            for patch in &learnt {
                put!(out, "{}", surface.features.iter().position(|feature| feature == patch).unwrap());
            }
            put!(out, "; ");
        }
        out
    });
}

fn part_over(bowler: PlayerId, balls: Vec<BallResult>) -> PartOver {
    PartOver { bowler, balls, striker: Some(PlayerId(0)), non_striker: Some(PlayerId(1)) }
}
