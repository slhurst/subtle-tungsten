//! `full::over` against what `NativeOverHarness` wrote of the Java's: whole overs of made-up innings, bowled one after
//! another by the same calculator, with the minds, the pitch and everything else an over may be bowled under.

mod fuzz;

use fuzz::*;
use subtle_tungsten_native::full::bowling::{Delivering, Variations};
use subtle_tungsten_native::full::captain::{Difficulty, RulebookCaptain};
use subtle_tungsten_native::full::delivery::BallWear;
use subtle_tungsten_native::full::fielding::*;
use subtle_tungsten_native::full::minds::{Following, Juncture};
use subtle_tungsten_native::full::over::*;
use subtle_tungsten_native::full::scorebook::{Innings, InningsStatus};
use subtle_tungsten_native::full::strokes::{Improvising, Strokeplay};
use subtle_tungsten_native::full::surface::{PitchInPlay, RollerEffect};
use subtle_tungsten_native::full::types::*;
use subtle_tungsten_native::java_random::{JavaRandom, L32X64MixRandom, SplittableRandom};
use subtle_tungsten_native::model::{Bowling, Hand, Style};

const SPELLS: usize = 10;

struct Bowled {
    hash: Hash,
    /// Overs finished and stopped, then balls, wickets and reviews.
    counts: [i32; 5],
}

impl Bowled {
    fn add(
        &mut self,
        balls: &[BallResult],
        bowler: PlayerId,
        striker: Option<PlayerId>,
        non_striker: Option<PlayerId>,
    ) {
        self.hash.int(balls.len() as i32);
        for ball in balls {
            self.hash.ball(ball);
            self.counts[2] += 1;
            self.counts[3] += ball.wicket as i32;
            self.counts[4] += ball.appeal.is_some_and(|appeal| appeal.status as i32 > 1) as i32;
        }
        for player in [Some(bowler), striker, non_striker] {
            self.hash.int(player.map_or(-1, |player| player.0 as i32));
        }
    }
}

fn another(bowling: &Team, last: PlayerId, random: &mut SplittableRandom) -> PlayerId {
    loop {
        let bowler = any(&bowling.players, random);
        if bowler != last && Some(bowler) != bowling.keeper {
            return bowler;
        }
    }
}

fn history(batting: &Team, bowling: &Team, random: &mut SplittableRandom) -> HeadToHead {
    let known = |&bowler: &PlayerId| {
        let batter = any(&batting.players, random);
        let times = 1 + random.next_below(4);
        (batter, bowler, Dismissals { times, at_stumps: random.next_below(times + 1) })
    };
    HeadToHead { dismissals: bowling.players.iter().map(known).collect() }
}

/// What the conditions of an over borrow.
struct Ground {
    yet_to_bat: Vec<PlayerId>,
    field: Option<Field>,
    surface: PitchSurface,
}

/// The conditions of an over, as `NativeOverHarness.conditions` draws them, then the pitch if the balls are landed.
struct Drawn {
    ground: Ground,
    pitch: Option<(Footmarks, f64, i32, Vec<PitchFeature>)>,
    end: End,
    base: Box<dyn for<'a> Fn(Conditions<'a>) -> Conditions<'a>>,
}

fn draw(innings: &Innings, start: &PartOver, cast: &Cast, random: &mut SplittableRandom) -> Drawn {
    let bowling = &innings.bowling_team;
    let match_type = innings.match_type;
    let runs_needed = (random.next_below(3) == 0).then(|| 1 + random.next_below(12));
    let on_wicket = any(&[OnWicket::SendInNext, OnWicket::Stop], random);
    let ball_age = random.next_below(90);
    let end = any(&ENDS, random);
    let category = any(&CATEGORIES, random);
    let pitch = pitch(random);
    let weather = weather(random);
    let phase = any(&PHASES, random);
    let reviews = Reviews {
        batting: random.next_below(3),
        bowling: random.next_below(3),
        juncture: Juncture { critical: random.next_boolean(), situation: random.next_long() },
    };
    let ground = ground(category, random);
    let free_hits = random.next_boolean();
    let knock_risk = [0.0, Knocks::CAREER_RISK, 0.03][random.next_below(3) as usize];
    let fielders = bowling.fielders();
    let field = (fielders < 9 || random.next_below(4) > 0).then(|| field(fielders, random));
    let in_the_field = if random.next_below(4) > 0 {
        let overs = random.next_below(40);
        let home_batting = random.next_boolean();
        InTheField::of(overs, InTheField::SESSION_OVERS, home_batting).with_yet_to_bat(random.next_boolean())
    } else {
        InTheField::AS_CALIBRATED
    };
    let wear = if random.next_boolean() { BallWear::of(&match_type, ball_age) } else { BallWear::NEUTRAL };
    let mut surface = PitchSurface { kind: PitchType::Balanced, features: Vec::new() };
    let pitch_in_play = (random.next_below(6) > 0).then(|| {
        let kinds = [PitchType::Balanced, PitchType::GreenSeamer, PitchType::Dustbowl, PitchType::Road];
        surface.kind = any(&kinds, random);
        let mut learnt = Vec::new();
        for _ in 0..random.next_below(5) {
            let end = any(&ENDS, random);
            let from_stumps_m = 3.0 + random.next_double() * 6.0;
            let centre = PitchSpot { from_stumps_m, line_cm: random.next_double() * 60.0 - 30.0 };
            let length_m = 1.0 + random.next_double() * 3.0;
            let area = PitchArea { centre, length_m, width_cm: 10.0 + random.next_double() * 40.0 };
            let kind = any(&[FeatureKind::Crack, FeatureKind::LowPatch, FeatureKind::HighSpot], random);
            let feature = PitchFeature { kind, end, area };
            surface.features.push(feature);
            if random.next_boolean() && kind != FeatureKind::Crack {
                learnt.push(feature);
            }
        }
        let footmarks = footmarks(random);
        let progress = random.next_double();
        (footmarks, progress, 1 + random.next_below(5), learnt)
    });
    Drawn {
        ground: Ground { yet_to_bat: innings.yet_to_bat_in(start, cast), field, surface },
        pitch: pitch_in_play,
        end,
        base: Box::new(move |conditions| Conditions {
            runs_needed,
            on_wicket,
            ball_age,
            category,
            pitch,
            weather,
            phase,
            reviews,
            ground,
            free_hits,
            knock_risk,
            in_the_field,
            wear,
            ..conditions
        }),
    }
}

fn batch(batch: i64) -> String {
    let mut random = SplittableRandom::new(batch);
    let random = &mut random;
    let mut cast = Cast { players: Vec::new() };
    let batting = team(&mut cast, random);
    let bowling = team(&mut cast, random);
    let match_type = any(&TYPES, random);
    let (mut innings, current) = innings(&cast, &batting, &bowling, match_type, random);
    let mut calculator = OverCalculator {
        ball_calculator: L32X64MixRandom::new(batch),
        fielding: Fielding::seeded(random.split()),
        umpiring: Umpiring::seeded(random.split()),
        delivering: Delivering::seeded(random.split()),
        strokeplay: Strokeplay::seeded(random.split()),
        knocks: Knocks::seeded(random.split()),
        fumbling: Fumbling::seeded(random.split()),
        variations: Variations::seeded(random.split()),
        improvising: Improvising::seeded(random.split()),
        rare_laws: RareLaws::seeded(random.split(), if batch % 2 == 0 { 1.0 } else { 100.0 }),
    };
    let home = [None, Some(batting.id), Some(bowling.id)][random.next_below(3) as usize];
    let (mut nerves, mut confidence) = (Vec::new(), Vec::new());
    for _ in &cast.players {
        nerves.push(if random.next_below(3) == 0 { random.next_double() * 0.2 } else { 0.0 });
        confidence.push(if random.next_below(3) == 0 { random.next_double() * 2.0 - 1.0 } else { 0.0 });
    }
    let history = history(&batting, &bowling, random);
    let captain = RulebookCaptain::judging(batting.id, Difficulty::Normal, Difficulty::Normal);
    let workload = no_workload();
    let mut following = Following::default();
    following.start_innings();
    let mut bowled = Bowled { hash: Hash::new(), counts: [0; 5] };
    let mut next = Some(current);
    for _ in 0..SPELLS {
        let Some(start) = next else {
            break;
        };
        for i in 0..cast.players.len() {
            innings.set_aggression(PlayerId(i as u8), any(&AGGRESSIONS, random));
        }
        let mut minds =
            following.minds(&cast, &innings, Some(&start), &workload, home, &nerves, &confidence);
        let drawn = draw(&innings, &start, &cast, random);
        let pitch = drawn.pitch.map(|(footmarks, progress, days, learnt)| {
            PitchInPlay::new(&drawn.ground.surface, footmarks, progress, days, learnt, RollerEffect::NONE)
        });
        let conditions = Conditions {
            yet_to_bat: &drawn.ground.yet_to_bat,
            field: drawn.ground.field.as_ref(),
            landing_on: pitch.as_ref(),
            // An over whose balls aren't landed is left at the end the Java's starts with
            end: if pitch.is_some() { drawn.end } else { End::B },
            ..(drawn.base)(Conditions::of(&cast, &captain, &history, &match_type, &bowling))
        };
        next = match calculator.bowl(start, &conditions, &mut minds) {
            OverResult::Finished(over) => {
                bowled.add(&over.balls, over.bowler, over.next_striker, over.next_non_striker);
                bowled.counts[0] += 1;
                let bowler = over.bowler;
                innings.add_over(over, &cast);
                (innings.status != InningsStatus::Complete).then(|| {
                    let bowler = another(&bowling, bowler, random);
                    PartOver::start(bowler, innings.next_striker(), innings.next_non_striker())
                })
            }
            OverResult::Stopped(part) => {
                bowled.add(&part.balls, part.bowler, part.striker, part.non_striker);
                bowled.counts[1] += 1;
                part.awaiting_replacement().is_none().then(|| {
                    let batter = innings.yet_to_bat_in(&part, &cast)[0];
                    part.with_new_batter(batter)
                })
            }
        };
    }
    // Only a bowler whose detail is known has a whim, so nobody of the cast might
    let mut whimsical = cast.players[0].clone();
    whimsical.ratings.bowling =
        Bowling { accuracy: 50, ..Bowling::flat(100, Hand::Right, Style::WristSpin) };
    let mut left = Hash::new();
    left.long(calculator.fielding.random().next_long());
    left.long(calculator.umpiring.random().unwrap().next_long());
    left.long(calculator.delivering.into_random().next_long());
    left.long(calculator.strokeplay.into_random().next_long());
    left.long(calculator.knocks.random().next_long());
    left.long(calculator.fumbling.random().unwrap().next_long());
    left.double(calculator.variations.whim(&whimsical));
    left.long(calculator.improvising.into_random().next_long());
    left.long(calculator.rare_laws.random().unwrap().next_long());
    let counts = bowled.counts.map(|count| count.to_string()).join(" ");
    format!("{} {} {counts}", bowled.hash.hex(), left.hex())
}

#[test]
fn overs_are_bowled_as_in_the_java() {
    let lines = golden("overs.txt");
    assert_eq!(lines.len(), 5000);
    let differing: Vec<String> = lines
        .iter()
        .enumerate()
        .map(|(i, line)| (i, batch(i as i64), line))
        .filter(|(_, bowled, line)| bowled != *line)
        .map(|(i, bowled, line)| format!("innings {i}: {bowled}\n  the Java's: {line}"))
        .collect();
    let first = differing.iter().take(5).cloned().collect::<Vec<_>>().join("\n");
    assert!(differing.is_empty(), "{} of {} differ\n{first}", differing.len(), lines.len());
}
