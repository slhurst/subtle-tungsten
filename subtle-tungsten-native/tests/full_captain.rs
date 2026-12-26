//! The workload, the minds and the captain say what the Java's do before and during every over of a career's fixtures.
//! The Java's `NativeCaptainHarness` wrote `tests/golden/full/captain_*`, asking the classes that read the whole match
//! before every ball; here the followers a simulated match uses are asked instead, so they're checked to say the same.
//!
//! Each line of a log is one of these, by its letter, and `replay_match` reads them as the harness writes them:
//! - `M`, `P`, `T`, `W`, `K` and `H`: a match's format, players, teams, weather, pitch, and who has got whom out before.
//! - `V`: what each side would do on winning the toss, and who would come on for each player concussed.
//! - `X`: how a side would start a super over.
//! - `F`: whether each side would forfeit, had that much rain fallen.
//! - `I`: an innings starts, with whether either side would forfeit it and what's thought of the follow-on.
//! - `G` and `R`: the footmarks captains see from now on, and a roller used.
//! - `Q`: everything asked before an over.
//! - `O`: the over about to be bowled.
//! - `D`: everything asked with it stopped after some of its balls.
//! - `A`: it's over, with whether the side would declare, whether it did, and whether the bowler was hurt.
//! - `S` and `E`: an innings' partnerships, and the match's end.
//!
//! Where a line has a hash, it's of the bits of every number each player's workload or mind holds, or of a field's places.

use std::path::Path;

use subtle_tungsten_native::full::captain::{self, Difficulty, RulebookCaptain};
use subtle_tungsten_native::full::matches::{Match, MatchFitness};
use subtle_tungsten_native::full::minds::{self, Juncture, Led, MatchMinds};
use subtle_tungsten_native::full::scorebook::Innings;
use subtle_tungsten_native::full::types::*;
use subtle_tungsten_native::full::workload::{self, BowlerChooser, MatchStage, PartnershipTally, Workload};
use subtle_tungsten_native::model::{self, Batting, Bowling, Fielding, Hand, Preference, Sky, Style};

const TEMPOS: [Tempo; 3] = [Tempo::Long, Tempo::OneDay, Tempo::Twenty20];
const CATEGORIES: [Category; 2] = [Category::Men, Category::Women];
const LEVELS: [Difficulty; 3] = [Difficulty::Easy, Difficulty::Normal, Difficulty::Hard];
const PITCHES: [PitchType; 4] = [PitchType::Balanced, PitchType::GreenSeamer, PitchType::Dustbowl, PitchType::Road];
const SKIES: [Sky; 3] = [Sky::Clear, Sky::Cloudy, Sky::Overcast];
const HANDS: [Hand; 2] = [Hand::Left, Hand::Right];
const ENDS: [End; 2] = [End::A, End::B];
const ROLLERS: [Roller; 3] = [Roller::None, Roller::Light, Roller::Heavy];
const STYLES: [Style; 6] =
    [Style::Fast, Style::FastMedium, Style::MediumFast, Style::Medium, Style::FingerSpin, Style::WristSpin];
const VARIATIONS: [VariationKind; 6] = [
    VariationKind::Stock,
    VariationKind::Googly,
    VariationKind::TopSpinner,
    VariationKind::ArmBall,
    VariationKind::SlowerBall,
    VariationKind::Cutter,
];
const WICKETS: [WicketType; 10] = [
    WicketType::Bowled,
    WicketType::Caught,
    WicketType::Lbw,
    WicketType::RunOut,
    WicketType::Stumped,
    WicketType::RetiredOut,
    WicketType::HitTheBallTwice,
    WicketType::HitWicket,
    WicketType::ObstructingTheField,
    WicketType::TimedOut,
];

/// The directory of the goldens, or one of longer logs that `CAPTAIN_GOLDENS` names, written for a closer look.
fn golden(name: &str) -> String {
    let directory = std::env::var("CAPTAIN_GOLDENS")
        .unwrap_or_else(|_| Path::new(env!("CARGO_MANIFEST_DIR")).join("tests/golden/full").display().to_string());
    std::fs::read_to_string(Path::new(&directory).join(name)).unwrap_or_else(|e| panic!("{name}: {e}"))
}

#[test]
fn four_day_fixtures_are_captained_as_the_java_captains_them() {
    let mut seen = Seen::default();
    replay("captain_four_day_1.txt", &mut seen);
    replay("captain_four_day_2.txt", &mut seen);
    replay("captain_four_day_rare.txt", &mut seen);
    assert!(seen.innings > 0 && seen.forfeited > 0, "{seen:?}");
    assert!(seen.replaced > 0, "{seen:?}");
    assert!(seen.declared > 0 && seen.new_balls > 0 && seen.follow_ons > 0 && seen.rolled > 0, "{seen:?}");
    assert!(seen.ball_changes > 0 && seen.next_batters > 0 && seen.critical > 0, "{seen:?}");
}

#[test]
fn limited_overs_fixtures_are_captained_as_the_java_captains_them() {
    let mut seen = Seen::default();
    replay("captain_one_day.txt", &mut seen);
    replay("captain_t20.txt", &mut seen);
    replay("captain_t20_rare.txt", &mut seen);
    assert!(seen.super_overs > 0 && seen.innings > 0 && seen.next_batters > 0 && seen.critical > 0, "{seen:?}");
}

#[test]
fn made_up_situations_are_judged_as_the_java_judges_them() {
    let mut lines = 0;
    for line in golden("captain_rules.txt").lines() {
        let w: Vec<&str> = line.split(' ').collect();
        let n = |i: usize| num(w[i]);
        let long = |i: usize| if w[i] == "1" { MatchType::TEST } else { MatchType::FOUR_DAY };
        let says = |i: usize| w[i] == "1";
        match w[0] {
            "follow" => {
                let s = captain::FollowOnSituation {
                    lead: n(2),
                    overs_left: n(3),
                    overs_to_rain: bits(w[4]),
                    progress: bits(w[5]),
                    tiredness: bits(w[6]),
                    edge: bits(w[7]),
                    pitch: PITCHES[n(8) as usize],
                };
                assert_eq!(captain::enforces_follow_on(&long(1), &s), says(9), "{line}");
            }
            "declare" => {
                let s = captain::DeclarationSituation {
                    innings_of_match: n(2) as usize,
                    innings_runs: n(3),
                    lead: n(4),
                    overs_left: n(5),
                    progress: bits(w[6]),
                    wickets: n(7),
                    evening: n(8),
                };
                assert_eq!(captain::should_declare(&long(1), &s), says(9), "{line}");
            }
            "roller" => {
                let roller = captain::choose_roller(PITCHES[n(1) as usize], n(2) as usize, bits(w[3]), n(4) as usize);
                assert_eq!(roller as i32, n(5), "{line}");
            }
            "toss" => {
                let weather = MatchWeather {
                    skies: vec![SKIES[n(2) as usize]],
                    dew: says(3),
                    stoppages: Vec::new(),
                    bad_light: 1.0,
                    winds: Vec::new(),
                };
                assert_eq!(captain::bats_first(PITCHES[n(1) as usize], &weather, says(4)), says(5), "{line}");
            }
            "review" => {
                let said = format!("{}{}", bit(captain::reviews(n(1), n(2), false)), bit(captain::reviews(n(1), n(2), true)));
                assert_eq!(said, w[3], "{line}");
            }
            "ball" => {
                let cast = Cast { players: vec![flat_player()] };
                let mut overs = Vec::new();
                let mut following = captain::NewBallFollowing::default();
                let mut ages = Vec::new();
                for (n, wicket) in w[1].chars().enumerate() {
                    let kind = match wicket {
                        'w' => Some(WicketType::Bowled),
                        'r' => Some(WicketType::RunOut),
                        _ => None,
                    };
                    overs.push(Over {
                        bowler: PlayerId(0),
                        balls: vec![BallResult::new(0, kind.is_some(), PlayerId(0), kind, None, None)],
                        next_striker: None,
                        next_non_striker: None,
                    });
                    let age = following.by_the_rule(&cast, &MatchType::FOUR_DAY, &overs).age;
                    if n >= 78 {
                        ages.push(age.to_string());
                    }
                }
                assert_eq!(ages.join(","), w[2], "{line}");
            }
            other => panic!("{other}"),
        }
        lines += 1;
    }
    assert!(lines > 3000);
}

fn flat_player() -> Player {
    Player {
        ratings: model::Player {
            name: "Batter".to_string(),
            batting: Batting::flat(50, Hand::Right),
            bowling: Bowling::flat(50, Hand::Right, Style::Medium),
            keeper: false,
            fielding: Fielding::AVERAGE,
            preference: None,
        },
        form: 0,
        captaincy: CaptaincyRatings::AVERAGE,
        variation: 50,
    }
}

/// How often the rarer things came up, so that a golden without them can't pass for one that checks them.
#[derive(Debug, Default)]
struct Seen {
    replaced: i32,
    super_overs: i32,
    innings: i32,
    forfeited: i32,
    declared: i32,
    new_balls: i32,
    ball_changes: i32,
    follow_ons: i32,
    rolled: i32,
    next_batters: i32,
    critical: i32,
}

type Lines<'a> = std::iter::Peekable<std::str::Lines<'a>>;

fn replay(name: &str, seen: &mut Seen) {
    let text = golden(name);
    let mut lines = text.lines().peekable();
    let mut matches = 0;
    while lines.peek().is_some() {
        replay_match(&mut lines, &format!("{name}, match {matches}"), seen);
        matches += 1;
    }
    assert!(matches > 0);
}

fn replay_match(lines: &mut Lines, which: &str, seen: &mut Seen) {
    let Start { mut game, cast, mut captain, id: match_id } = parse_match(lines);
    let visible = PitchSurface {
        kind: game.pitch.kind,
        features: game.pitch.features.iter().copied().filter(|f| f.kind == FeatureKind::Crack).collect(),
    };
    let mut footmarks = Footmarks::default();
    // Asked by itself for the bowlers when someone is hurt, as the simulator's is
    let mut chooser = BowlerChooser::default();
    let mut following = minds::Following::default();
    let mut tired = workload::Following::default();
    let mut workload = None;
    let mut declaring = None;
    let mut tally = PartnershipTally::default();
    let mut over: Option<Over> = None;
    for (step, line) in lines.enumerate() {
        let at = || format!("{which}, step {step}: {line}");
        let (kind, rest) = line.split_once(' ').unwrap_or((line, ""));
        let w: Vec<&str> = rest.split(' ').filter(|word| !word.is_empty()).collect();
        match kind {
            "V" => {
                let said = [&game.home, &game.away].map(|side| bit(captain.bat_first(&cast, &game, side, match_id)));
                assert_eq!(said.concat(), w[0], "{}", at());
                for (i, side) in [&game.home, &game.away].iter().enumerate() {
                    let on: Vec<String> = side
                        .players
                        .iter()
                        .map(|&p| id(captain::like_for_like(&cast, side, p, &game.reserves[i])))
                        .collect();
                    assert_eq!(on.join(","), w[1 + i], "{}", at());
                }
            }
            "X" => {
                let side = if w[0].parse() == Ok(game.home.id) { &game.home } else { &game.away };
                let three = &side.players[..3];
                let bowling = game.opponent_of(side);
                let last = bowling.players[bowling.players.len() - 1];
                let target = Some(num(w[1])).filter(|&target| target > 0);
                let mut innings = Innings::new(bowling.clone(), side.clone(), MatchType::SUPER_OVER);
                innings.set_runs_to_win(target);
                // The scorebook has no limit on who bats, so the three who may are the side for the wickets in hand
                let batting = Team { players: three.to_vec(), ..side.clone() };
                let mut limited = Innings::new(bowling.clone(), batting, MatchType::SUPER_OVER);
                limited.set_runs_to_win(target);
                let mut single = BallResult::new(1, false, three[0], None, None, None);
                single.non_striker = Some(three[1]);
                let stopped = PartOver {
                    bowler: last,
                    balls: vec![single],
                    striker: Some(three[1]),
                    non_striker: Some(three[0]),
                };
                let fresh = Workload {
                    carried: Vec::new(),
                    start_elapsed: 0,
                    overs_per_session: 0,
                    stoppages: Vec::new(),
                    weather: game.weather.clone(),
                };
                let hashes = [None, Some(&stopped)].map(|current| {
                    let mut following = minds::Following::default();
                    let minds = minds_of(&mut following, &cast, &game, &innings, current, &fresh);
                    hash_minds(&minds, &cast, &innings)
                });
                assert_eq!(captain::choose_approach(&limited, 0) as i32, num(w[2]), "approach of {}", at());
                assert_eq!(hashes.join(" "), w[3..].join(" "), "minds of {}", at());
                seen.super_overs += 1;
            }
            "F" => {
                let mut shorter = game.clone();
                let elapsed = num(w[0]);
                shorter.weather.stoppages.retain(|s| s.end() <= elapsed);
                shorter.weather.stoppages.push(Stoppage { cause: StoppageCause::Rain, from: elapsed, overs: num(w[1]) });
                let forfeits = [&game.home, &game.away].map(|side| bit(captain.forfeits(&cast, &shorter, side)));
                assert_eq!(forfeits.concat(), w[2], "{}", at());
                seen.forfeited += (w[2] != "00") as i32;
            }
            "I" => {
                let forfeits = [&game.home, &game.away].map(|side| bit(captain.forfeits(&cast, &game, side)));
                assert_eq!(forfeits.concat(), w[2], "{}", at());
                assert_eq!(game.is_follow_on_available(), w[3] != "-", "{}", at());
                if w[3] != "-" {
                    let s = captain::follow_on_situation(&cast, &game, game.get_latest_innings().unwrap());
                    let said = format!(
                        "{}/{}/{}/{:x}/{:x}/{:x}/{:x}/{}",
                        bit(captain.follow_on(&cast, &game)),
                        s.lead,
                        s.overs_left,
                        s.overs_to_rain.to_bits(),
                        s.progress.to_bits(),
                        s.tiredness.to_bits(),
                        s.edge.to_bits(),
                        s.pitch as i32
                    );
                    assert_eq!(said, w[3], "{}", at());
                    seen.follow_ons += 1;
                }
                let side = if w[0].parse() == Ok(game.home.id) { &game.home } else { &game.away };
                let batting = game.as_it_stands(side, &cast).into_owned();
                declaring = Some(captain.declare(&game, &batting));
                start_innings(&mut game, &cast, batting, w[1] == "1");
                workload = Some(Workload::of(&cast, &game));
                captain.start_innings();
                chooser.start_innings();
                following.start_innings();
                tired.start_innings();
                tally = PartnershipTally::default();
                seen.innings += 1;
            }
            "G" => {
                footmarks.patches = w
                    .iter()
                    .map(|rough| {
                        let r: Vec<&str> = rough.split(':').collect();
                        Rough {
                            end: ENDS[num(r[0]) as usize],
                            centre: PitchSpot { from_stumps_m: bits(r[1]), line_cm: bits(r[2]) },
                            depth: bits(r[3]),
                        }
                    })
                    .collect();
            }
            "R" => {
                let latest = game.get_latest_innings().unwrap();
                assert_eq!(captain.choose_roller(&cast, &game, latest) as i32, num(w[0]), "{}", at());
                let elapsed = game.overs_elapsed();
                game.inningses.last_mut().unwrap().roll(ROLLERS[num(w[1]) as usize], elapsed);
                seen.rolled += 1;
            }
            "Q" => {
                let workload = workload.as_ref().unwrap();
                let mut innings = game.inningses.pop().unwrap();
                game.inningses.push(innings.clone());
                let overs = &innings.overs;
                tired.catch_up(&cast, workload, &innings.bowling_team.players, overs);
                let mut hash = Hash::default();
                for &p in &innings.bowling_team.players {
                    let now = tired.tiredness(p);
                    assert_eq!(now, workload.tiredness(&cast, p, overs), "{}", at());
                    hash.add(now.spell).add(now.workload).add(workload::rating_cost(now.total()));
                }
                hash.long(workload.overs_before_latest_break(overs.len() as i32) as i64);
                assert_eq!(hash.text(), w[0], "tiredness of {}", at());

                let lead = game.lead_of(&innings.batting_team);
                assert_eq!(lead, num(w[1]), "{}", at());
                let approach = captain::choose_approach(&innings, lead);
                captain.instruct_batters(&cast, &mut innings, lead);
                let told = innings.get_aggression(innings.get_batting_team(&cast).players[0]);
                assert_eq!(format!("{}{}", approach as i32, told as i32), w[2], "approach of {}", at());

                let ball = captain.take_new_ball(&cast, &innings);
                let by_the_rule =
                    captain::NewBallFollowing::default().by_the_rule(&cast, &game.match_type, &innings.overs);
                let age = following.ball_changes.age_in_play(&cast, &game.match_type, &innings.overs, ball.age);
                let said = format!("{}/{}/{}/{age}", ball.age, ball.earlier_balls, by_the_rule.age);
                assert_eq!(said, w[3], "ball of {}", at());
                seen.ball_changes += (age != ball.age) as i32;
                seen.new_balls += (ball.earlier_balls > 0 && ball.age == 0) as i32;

                let stage = MatchStage::of(&game, workload, &visible, &footmarks, &[]);
                let batters: Vec<PlayerId> = innings.batters_at_the_crease().collect();
                let by_itself = chooser.choose(
                    &cast,
                    &innings.bowling_team,
                    &innings.overs,
                    innings.get_max_overs_per_bowler(),
                    &stage,
                    &batters,
                    &innings.unfit,
                    None,
                );
                let chosen = captain.choose_bowler(&cast, &innings, &stage);
                assert_eq!(format!("{}/{}", id(chosen), id(by_itself)), w[4], "bowler of {}", at());

                let minds = minds_of(&mut following, &cast, &game, &innings, None, workload);
                assert_eq!(hash_minds(&minds, &cast, &innings), w[5], "minds of {}", at());
                assert_eq!(juncture(minds::juncture(&cast, &innings, None)), w[6], "juncture of {}", at());
                seen.critical += w[6].starts_with('1') as i32;
                if w[7] != "-" {
                    let roller = captain.choose_roller(&cast, &game, &innings);
                    assert_eq!(roller as i32, num(w[7]), "roller of {}", at());
                }
                assert_eq!(captain::evening_to_bowl_in(&game, game.overs_elapsed()), num(w[8]), "evening of {}", at());
                let bowler = innings.bowling_team.players[innings.bowling_team.players.len() - 1];
                let current = PartOver::start(bowler, innings.next_striker(), innings.next_non_striker());
                captain.set_field(&cast, &mut innings, &current, &stage);
                assert_eq!(hash_field(&innings), w[9], "field of {}", at());
                *game.inningses.last_mut().unwrap() = innings;
            }
            "O" => {
                over = Some(Over {
                    bowler: player(w[0]).unwrap(),
                    next_striker: player(w[1]),
                    next_non_striker: player(w[2]),
                    balls: w[3..].iter().map(|ball| parse_ball(ball)).collect(),
                });
            }
            "D" => {
                let workload = workload.as_ref().unwrap();
                let bowled = over.as_ref().unwrap();
                let stopped = PartOver {
                    bowler: bowled.bowler,
                    balls: bowled.balls[..num(w[0]) as usize].to_vec(),
                    striker: player(w[1]),
                    non_striker: player(w[2]),
                };
                // As the simulator does once a replacement comes on, or the side wouldn't have them
                let replaced = stopped.balls.iter().any(|b| b.retired.is_some_and(|r| r.replacement.is_some()));
                game.inningses.last_mut().unwrap().set_part_over(replaced.then(|| stopped.clone()));
                seen.replaced += replaced as i32;
                let innings = game.get_latest_innings().unwrap();
                let minds = minds_of(&mut following, &cast, &game, innings, Some(&stopped), workload);
                assert_eq!(hash_minds(&minds, &cast, innings), w[3], "minds of {}", at());
                let now = minds::juncture(&cast, innings, Some(&stopped));
                assert_eq!(juncture(now), w[4], "juncture of {}", at());
                if w[5] != "-" {
                    let next = captain.next_batter(&cast, innings, &stopped, workload);
                    assert_eq!(id(Some(next)), w[5], "next batter of {}", at());
                    seen.next_batters += 1;
                }
                let r: Vec<&str> = w[6].split('/').collect();
                let review = |side: &Team| bit(captain.review(&cast, side.into(), num(r[0]), num(r[1]), r[2] == "1", now));
                let batting = innings.get_batting_team(&cast);
                assert_eq!(format!("{}{}", review(&batting), review(&innings.bowling_team)), w[7], "reviews of {}", at());
                let mut innings = innings.clone();
                // No field is set until both ends have a batter
                if w[8] != "-" {
                    let stage = MatchStage::of(&game, workload, &visible, &footmarks, &[]);
                    captain.set_field(&cast, &mut innings, &stopped, &stage);
                    assert_eq!(hash_field(&innings), w[8], "field of {}", at());
                }
                innings.set_part_over(None);
                *game.inningses.last_mut().unwrap() = innings;
            }
            "A" => {
                let over = over.take().unwrap();
                let bowler = over.bowler;
                for ball in &over.balls {
                    tally.add(ball);
                }
                game.inningses.last_mut().unwrap().add_over(over, &cast);
                let innings = game.get_latest_innings().unwrap();
                let said = if innings.can_declare() {
                    bit(declaring.as_mut().unwrap().declares(&cast, &game, &innings.overs))
                } else {
                    "-"
                };
                assert_eq!(said, w[0], "declaration of {}", at());
                seen.declared += (said == "1") as i32;
                if w[1] == "1" {
                    game.inningses.last_mut().unwrap().declare();
                }
                if game.match_type.is_multi_day() {
                    let available = game.overs_available_to_latest_innings();
                    game.inningses.last_mut().unwrap().cut_short(available);
                }
                game.apply_rain();
                if w[2] == "1" {
                    game.inningses.last_mut().unwrap().injure(bowler);
                }
            }
            "S" => {
                let stands: Vec<String> = tally
                    .stands()
                    .iter()
                    .map(|s| format!("{},{},{},{},{}", s.wicket, s.first.0, s.second.0, s.runs, bit(s.unbroken)))
                    .collect();
                assert_eq!(stands, w, "{}", at());
            }
            // One washed out has no innings
            "E" => return,
            other => panic!("{other}"),
        }
    }
    panic!("{which} never ended");
}

fn hash_field(innings: &Innings) -> String {
    let setting = innings.get_field().unwrap();
    let mut hash = Hash::default();
    for &position in &setting.field.positions {
        hash.long(position as i64);
    }
    hash.long(setting.preset.map_or(-1, |preset| preset as i64)).long(setting.adjusted as i64);
    hash.text()
}

fn minds_of(
    following: &mut minds::Following,
    cast: &Cast,
    game: &Match,
    innings: &Innings,
    current: Option<&PartOver>,
    workload: &Workload,
) -> MatchMinds {
    let MatchFitness { nerves, confidence, .. } = &game.fitness;
    following.minds(cast, innings, current, workload, game.ground.home_team, nerves, confidence)
}

fn hash_minds(minds: &MatchMinds, cast: &Cast, innings: &Innings) -> String {
    let mut hash = Hash::default();
    let batting = innings.get_batting_team(cast);
    assert_eq!((minds.side_of(Side::Batting), minds.side_of(Side::Bowling)), (Led::from(&*batting), Led::from(&innings.bowling_team)));
    let needed = innings.runs_to_win.map(|runs| runs - innings.get_runs());
    for side in [&*batting, &innings.bowling_team] {
        let (first, last) = (side.players[0], side.players[side.players.len() - 1]);
        for &p in &side.players {
            let mind = minds.mind(p);
            let state = mind.batter_state;
            hash.long(mind.intent as i64)
                .add(mind.fatigue)
                .add(mind.bowling_rating_lost(cast))
                .add(mind.nerves)
                .add(mind.confidence)
                .add(mind.lift)
                .add(mind.role_fit)
                .long(state.balls_faced as i64)
                .long(state.balls_since_break as i64)
                .long(state.runs as i64)
                .long(mind.bowled_lately.packed as i64)
                .long(minds.pressure.dot_balls as i64)
                .long(minds.pressure.partnership_balls as i64)
                .long(minds.pressure.quick_wickets as i64)
                .long(mind.farm(cast, Some(if p == first { last } else { first }), 2, needed) as i64);
        }
    }
    hash.text()
}

/// As `FixtureSimulator.nextInnings` does.
fn start_innings(game: &mut Match, cast: &Cast, batting: Team, forfeited: bool) {
    let bowling = game.as_it_stands(game.opponent_of(&batting), cast).into_owned();
    let mut innings = Innings::new(bowling.clone(), batting.clone(), game.match_type)
        .with_substitutes(game.reserves_left(&bowling, cast))
        .offer_rollers()
        .coming_after(game);
    for hurt in game.injured().iter().filter(|p| bowling.contains(*p)) {
        innings.injure(hurt);
    }
    if game.is_final_innings_next() {
        innings.set_runs_to_win(Some(if game.match_type.is_multi_day() {
            game.runs_for(&bowling) - game.runs_for(&batting) + 1
        } else {
            game.target()
        }));
    }
    innings.set_max_overs(game.max_overs_for_next_innings());
    if forfeited {
        innings.forfeit();
    }
    game.add_innings(innings);
}

fn juncture(juncture: Juncture) -> String {
    format!("{}{:x}", bit(juncture.critical), juncture.situation)
}

/// The harness's hash of many numbers, or the numbers themselves for goldens written with `-Dtrace=true`, which
/// `CAPTAIN_TRACE` says they were.
struct Hash {
    hash: u64,
    trace: Option<String>,
}

impl Default for Hash {
    fn default() -> Hash {
        Hash { hash: 0xcbf2_9ce4_8422_2325, trace: std::env::var("CAPTAIN_TRACE").ok().map(|_| String::new()) }
    }
}

impl Hash {
    fn long(&mut self, value: i64) -> &mut Hash {
        if let Some(trace) = &mut self.trace {
            trace.push_str(&format!("{value:x},"));
        }
        self.hash = (self.hash ^ value as u64).wrapping_mul(0x100_0000_01b3);
        self.hash ^= self.hash >> 29;
        self
    }

    fn add(&mut self, value: f64) -> &mut Hash {
        self.long(value.to_bits() as i64)
    }

    fn text(&self) -> String {
        self.trace.clone().unwrap_or_else(|| format!("{:x}", self.hash >> 32))
    }
}

fn bit(set: bool) -> &'static str {
    if set {
        "1"
    } else {
        "0"
    }
}

fn bits(text: &str) -> f64 {
    f64::from_bits(u64::from_str_radix(text, 16).unwrap())
}

fn num(text: &str) -> i32 {
    text.parse().unwrap_or_else(|_| panic!("not a number: {text}"))
}

fn id(player: Option<PlayerId>) -> String {
    player.map_or("-".to_string(), |p| p.0.to_string())
}

fn player(text: &str) -> Option<PlayerId> {
    (text != "-").then(|| PlayerId(text.parse().unwrap()))
}

fn players(text: &str) -> Vec<PlayerId> {
    text.split(',').filter_map(player).collect()
}

fn parse_ball(text: &str) -> BallResult {
    let mut parts = text.split(',');
    let runs = num(parts.next().unwrap());
    let batter = player(parts.next().unwrap()).unwrap();
    let mut ball = BallResult::new(runs, false, batter, None, None, None);
    ball.non_striker = player(parts.next().unwrap());
    for part in parts {
        let values: Vec<&str> = part[1..].split(':').collect();
        let kind = || num(values[0]) as usize;
        match &part[..1] {
            "w" => (ball.wicket, ball.wicket_type) = (true, Some(WICKETS[kind()])),
            "n" => ball.non_striker_out = true,
            "x" => ball.extra = Some([Extra::Wide, Extra::NoBall, Extra::Bye, Extra::LegBye][kind()]),
            "v" => {
                let spot = PitchSpot { from_stumps_m: 6.0, line_cm: 0.0 };
                // Only what kind of ball it was is remembered of it
                ball.trajectory = Some(Trajectory {
                    angle: Angle::OverTheWicket,
                    target: spot,
                    landed: spot,
                    swing_cm: 0.0,
                    deviation_cm: 0.0,
                    bounce: Bounce::True,
                    variation: Variation { kind: VARIATIONS[kind()], picked: false },
                });
            }
            "s" => {
                let kinds = [ShotKind::Orthodox, ShotKind::Ramp, ShotKind::ReverseSweep, ShotKind::SwitchHit];
                ball.shot = Some(Shot {
                    angle: num(values[1]),
                    reach: num(values[2]),
                    kind: kinds[kind()],
                    ..Shot::NOWHERE
                });
            }
            "h" => {
                ball.retired = Some(RetiredHurt {
                    injury: [Injury::Knock, Injury::Serious, Injury::Concussion][kind()],
                    replacement: player(values[1]),
                });
            }
            "u" => {
                ball.fumble = Some(Fumble {
                    kind: [FumbleKind::Misfield, FumbleKind::Overthrow][kind()],
                    fielder: player(values[1]).unwrap(),
                    runs: num(values[2]),
                });
            }
            "c" => {
                ball.rare_call = Some(
                    [
                        RareCall::ShortRun,
                        RareCall::HelmetStruck,
                        RareCall::FielderOnPitch,
                        RareCall::DeliberateShortRun,
                        RareCall::BatterOnPitch,
                    ][kind()],
                );
            }
            other => panic!("{other} of {text}"),
        }
    }
    ball
}

struct Start {
    game: Match,
    cast: Cast,
    captain: RulebookCaptain,
    id: i64,
}

fn parse_match(lines: &mut Lines) -> Start {
    fn words<'a>(lines: &mut Lines<'a>, kind: &str) -> Vec<&'a str> {
        let mut words = lines.next().unwrap().split(' ');
        assert_eq!(words.next(), Some(kind));
        words.collect()
    }
    let listed = |text: &str| -> Vec<Vec<String>> {
        text.split(',').filter(|s| *s != "-").map(|s| s.split(':').map(str::to_string).collect()).collect()
    };
    let format = words(lines, "M");
    let number = |i: usize| num(format[i]);
    let match_type = MatchType {
        name: "PLAYED",
        tempo: TEMPOS[number(0) as usize],
        max_overs: number(1),
        balls_per_over: number(2),
        powerplay_overs: number(3),
        max_inningses_per_team: number(4),
        days: number(5),
        overs_per_day: number(6),
        fewest_overs: number(7),
        follow_on_lead: number(8),
    };
    // A four-day match is told from a Test by being that very format
    let match_type = [MatchType::FOUR_DAY, MatchType::FIFTY_OVER, MatchType::TWENTY_OVER]
        .into_iter()
        .find(|known| MatchType { name: known.name, ..match_type } == *known)
        .expect("a format of the career's");
    let mut cast = Cast { players: Vec::new() };
    let mut fitness = MatchFitness {
        carried: Vec::new(),
        over_risk: Vec::new(),
        nerves: Vec::new(),
        confidence: Vec::new(),
        knock_risk: 0.0,
        history: HeadToHead::default(),
    };
    while lines.peek().unwrap().starts_with("P ") {
        let w = words(lines, "P");
        let mut values = w[..30].iter().map(|word| num(word));
        let mut next = || values.next().unwrap();
        let (keeper, form) = (next() == 1, next());
        let captaincy = CaptaincyRatings { management: next(), tactics: next() };
        let (role, strength) = (next(), next());
        let batting = Batting {
            overall: next(),
            seam: next(),
            spin: next(),
            aggressive: next(),
            defensive: next(),
            hand: HANDS[next() as usize],
            running: next(),
            power: next(),
            short_ball: next(),
            composure: next(),
        };
        let bowling = Bowling {
            overall: next(),
            arm: HANDS[next() as usize],
            style: STYLES[next() as usize],
            speed: next(),
            accuracy: next(),
            movement: next(),
            stamina: next(),
            death: next(),
            swing: next(),
            seam: next(),
            bounce: next(),
            flight: next(),
            composure: next(),
        };
        cast.players.push(Player {
            ratings: model::Player {
                name: w[33..].join(" "),
                batting,
                bowling,
                keeper,
                fielding: Fielding::AVERAGE,
                preference: (role >= 0).then_some(Preference { role, strength }),
            },
            form,
            captaincy,
            variation: next(),
        });
        fitness.carried.push(bits(w[30]));
        fitness.nerves.push(bits(w[31]));
        fitness.confidence.push(bits(w[32]));
        fitness.over_risk.push(0.0);
    }
    let mut side = || {
        let w = words(lines, "T");
        let team = Team {
            id: w[0].parse().unwrap(),
            name: w[0].to_string(),
            players: players(w[1]),
            keeper: player(w[2]),
            captain: player(w[3]),
        };
        (team, players(w[4]))
    };
    let (home, home_reserves) = side();
    let (away, away_reserves) = side();
    let w = words(lines, "W");
    let weather = MatchWeather {
        skies: w[0].split(',').map(|s| SKIES[num(s) as usize]).collect(),
        dew: w[1] == "1",
        stoppages: listed(w[2])
            .iter()
            .map(|s| Stoppage {
                cause: [StoppageCause::Rain, StoppageCause::BadLight][num(&s[0]) as usize],
                from: num(&s[1]),
                overs: num(&s[2]),
            })
            .collect(),
        bad_light: bits(w[3]),
        winds: listed(w[4]).iter().map(|s| Wind { mph: bits(&s[0]), towards: num(&s[1]) }).collect(),
    };
    let w = words(lines, "K");
    let kinds = [FeatureKind::Crack, FeatureKind::LowPatch, FeatureKind::HighSpot];
    let features = w[1..]
        .iter()
        .map(|feature| {
            let f: Vec<&str> = feature.split(':').collect();
            PitchFeature {
                kind: kinds[num(f[0]) as usize],
                end: ENDS[num(f[1]) as usize],
                area: PitchArea {
                    centre: PitchSpot { from_stumps_m: bits(f[2]), line_cm: bits(f[3]) },
                    length_m: bits(f[4]),
                    width_cm: bits(f[5]),
                },
            }
        })
        .collect();
    let pitch = PitchSurface { kind: PITCHES[num(w[0]) as usize], features };
    fitness.history.dismissals = listed(words(lines, "H")[0])
        .iter()
        .map(|d| {
            let who = |i: usize| player(&d[i]).unwrap();
            (who(0), who(1), Dismissals { times: num(&d[2]), at_stumps: num(&d[3]) })
        })
        .collect();
    let level = |i: usize| LEVELS[number(i) as usize];
    let captain = RulebookCaptain::judging(home.id, level(11), level(12));
    let game = Match {
        inningses: Vec::new(),
        home,
        away,
        match_type,
        weather,
        pitch,
        ground: MatchGround { boundary: Boundary::REFERENCE, home_team: format[13].parse().ok() },
        reserves: [home_reserves, away_reserves],
        fitness,
        category: CATEGORIES[number(10) as usize],
        day_night: false,
    };
    Start { game: game.with_day_night(number(9) == 1), cast, captain, id: format[14].parse().unwrap() }
}
