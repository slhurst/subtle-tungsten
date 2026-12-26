//! The scorebook and its match say what the Java's do after every over and every stop: of random matches, which have the
//! wildest scorebooks, and of a career's fixtures. The Java's `NativeScorebookHarness` wrote `tests/golden/full/scorebook_*`:
//! each is a log of what was done, with what had changed in what the methods say after each thing.

use std::collections::HashMap;
use std::fmt::Write;
use std::path::Path;

use subtle_tungsten_native::full::matches::{DayNight, Match, MatchFitness, OverRate, RainRule};
use subtle_tungsten_native::full::scorebook::{FreeHit, Innings, InningsStatus, PlayerSet};
use subtle_tungsten_native::full::surface::RollerEffect;
use subtle_tungsten_native::full::types::*;
use subtle_tungsten_native::model::{self, Batting, Bowling, Fielding, Hand, Sky, Style};

const TEMPOS: [Tempo; 3] = [Tempo::Long, Tempo::OneDay, Tempo::Twenty20];
const CATEGORIES: [Category; 2] = [Category::Men, Category::Women];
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

/// The directory of the goldens, or one of longer logs that `SCOREBOOK_GOLDENS` names, written for a closer look.
fn golden(name: &str) -> String {
    let directory = std::env::var("SCOREBOOK_GOLDENS")
        .unwrap_or_else(|_| Path::new(env!("CARGO_MANIFEST_DIR")).join("tests/golden/full").display().to_string());
    std::fs::read_to_string(Path::new(&directory).join(name)).unwrap_or_else(|e| panic!("{name}: {e}"))
}

#[test]
fn random_matches_are_scored_as_the_java_scores_them() {
    replay("scorebook_random_1.txt");
    replay("scorebook_random_2.txt");
}

#[test]
fn four_day_fixtures_are_scored_as_the_java_scores_them() {
    replay("scorebook_four_day.txt");
}

#[test]
fn limited_overs_fixtures_are_scored_as_the_java_scores_them() {
    replay("scorebook_one_day.txt");
    replay("scorebook_t20.txt");
}

/// `Math.expm1` isn't Rust's to the last place, so the resources it gives are compared to within a rounding of one.
#[test]
fn rain_light_and_slow_sides_follow_the_java_tables() {
    let close = |actual: f64, expected: &str| {
        let expected = f64::from_bits(u64::from_str_radix(expected, 16).unwrap());
        assert!((actual - expected).abs() <= 1e-12 * expected.abs(), "{actual} isn't {expected}");
    };
    let mut rule: Option<(RainRule, i32)> = None;
    let mut lines = 0;
    for line in golden("scorebook_rules.txt").lines() {
        let words: Vec<&str> = line.split(' ').collect();
        let number = |i: usize| words[i].parse::<i32>().unwrap();
        match words[0] {
            "rule" => {
                let match_type = MatchType {
                    tempo: TEMPOS[number(1) as usize],
                    max_overs: number(2),
                    balls_per_over: number(3),
                    ..MatchType::FIFTY_OVER
                };
                let made = RainRule::of(&match_type, CATEGORIES[number(4) as usize]);
                close(made.average_score(), words[5]);
                rule = Some((made, number(2)));
            }
            "resources" => {
                for (i, word) in words[2..].iter().enumerate() {
                    close(rule.as_ref().unwrap().0.resources(i as i32 * 5, number(1)), word);
                }
            }
            "targets" => {
                let (rule, overs) = rule.as_ref().unwrap();
                let mut expected = words[2..].iter();
                for first in [0.35, 0.8, 1.0] {
                    for second in [0.0, 0.2, 0.35, 0.77, 1.0] {
                        let target = rule.target(number(1), first, second);
                        let par = rule.par_score(number(1), first, second, overs / 3, 4);
                        assert_eq!(&format!("{target}/{par}"), expected.next().unwrap(), "{line}");
                    }
                }
            }
            "light" => {
                assert_eq!(DayNight::light_at(number(1), number(2)) as i32, number(3), "{line}");
                assert_eq!(DayNight::overs_left_under_lights(number(1), number(2)), number(4), "{line}");
            }
            "in" => {
                let positions = words[1].split(',').map(|p| Position::ALL[num(p) as usize]).collect::<Vec<_>>();
                assert_eq!(places(&OverRate::brought_in(&Field::of(&positions))), words[2], "{line}");
            }
            other => panic!("{other}"),
        }
        lines += 1;
    }
    assert!(lines > 1000);
}

#[test]
fn setting_the_field_already_set_changes_nothing() {
    let (game, _) = parse_match(&mut golden("scorebook_t20.txt").lines().peekable());
    let mut innings = Innings::new(game.away.clone(), game.home.clone(), game.match_type);
    let field = |position| FieldSetting { field: Field { positions: vec![position] }, preset: None, adjusted: true };
    innings.set_field(field(Position::Gully), None);
    innings.set_field(field(Position::Gully), None);
    assert_eq!(innings.field_changes.len(), 1);
    let mut part = PartOver::start(game.away.players[9], innings.next_striker(), innings.next_non_striker());
    part.balls.push(BallResult::new(1, false, game.home.players[0], None, None, None));
    innings.set_field(field(Position::Gully), Some(&part));
    assert_eq!(innings.field_changes.len(), 1);
    innings.set_field(field(Position::Cover), Some(&part));
    assert_eq!((innings.field_changes.len(), innings.field_changes[1].ball), (2, 1));
    // Going back to the field before replaces the change, which then was never made
    innings.set_field(field(Position::Gully), Some(&part));
    assert_eq!(innings.field_changes.len(), 1);
}

type Lines<'a> = std::iter::Peekable<std::str::Lines<'a>>;
type Said = HashMap<String, String>;

fn replay(name: &str) {
    let text = golden(name);
    let mut lines = text.lines().peekable();
    let mut matches = 0;
    while lines.peek().is_some() {
        replay_match(&mut lines, &format!("{name}, match {matches}"));
        matches += 1;
    }
    assert!(matches > 0);
}

fn replay_match(lines: &mut Lines, which: &str) {
    let (mut game, cast) = parse_match(lines);
    let mut said = Said::new();
    let mut balls = Vec::new();
    for (step, line) in lines.enumerate() {
        let at = || format!("{which}, step {step}: {line}");
        let (kind, rest) = line.split_once(' ').unwrap_or((line, ""));
        let words: Vec<&str> = rest.split(' ').collect();
        match kind {
            "=" => {
                for change in rest.split(' ').filter(|change| !change.is_empty()) {
                    let (key, value) = change.split_once('=').unwrap();
                    said.insert(key.to_string(), value.to_string());
                }
                let mut now = describe_match(&game, &cast);
                if let Some(innings) = game.get_latest_innings() {
                    now.extend(describe_innings(innings, &cast));
                }
                assert_eq!(now.len(), said.len(), "{}", at());
                for (key, value) in &now {
                    assert_eq!(Some(value), said.get(*key), "{key} of {}", at());
                }
            }
            "I" => start_innings(&mut game, &cast, &words),
            "R" => {
                let rollers = [Roller::None, Roller::Light, Roller::Heavy];
                assert_eq!(game.overs_elapsed(), num(words[1]), "{}", at());
                let elapsed = game.overs_elapsed();
                latest(&mut game).roll(rollers[num(words[0]) as usize], elapsed);
            }
            "F" => {
                let mut part = PartOver::start(player(words[0]).unwrap(), None, None);
                part.balls = parse_balls(&words[4..]);
                let positions = words[1].split(',').map(|p| Position::ALL[num(p) as usize]).collect();
                let preset = (words[2] != "-").then(|| FieldPreset::ALL[num(words[2]) as usize]);
                let setting = FieldSetting { field: Field { positions }, preset, adjusted: words[3] == "1" };
                latest(&mut game).set_field(setting.clone(), Some(&part));
                let innings = game.get_latest_innings().unwrap();
                assert_eq!(*innings.field_for(&part, &cast), setting.field, "{}", at());
            }
            "O" => {
                balls = parse_balls(&words[3..]);
                let over = Over {
                    bowler: player(words[0]).unwrap(),
                    balls: balls.clone(),
                    next_striker: player(words[1]),
                    next_non_striker: player(words[2]),
                };
                latest(&mut game).add_over(over, &cast);
            }
            "U" => {
                let part = parse_part(&words);
                balls.clone_from(&part.balls);
                latest(&mut game).set_part_over(Some(part));
            }
            "V" | "X" => {
                let part = game.get_latest_innings().unwrap().part_over.clone().unwrap();
                assert!(part.awaiting_review(), "{}", at());
                assert_eq!(part.decide_review(kind == "V"), parse_part(&words), "{}", at());
            }
            "B" => {
                let innings = game.get_latest_innings().unwrap();
                let part = innings.part_over.as_ref().unwrap();
                let side = innings.batting_side(Some(part), &cast);
                let bench = innings.bench(&game.reserves_left(&side, &cast), part, &cast);
                let actual = format!(
                    "{} {} {} {}",
                    id(part.awaiting_replacement()),
                    list(&bench),
                    part.needs_batter() as i32,
                    part.legal_balls()
                );
                assert_eq!(actual, rest, "{}", at());
            }
            "Y" => {
                let innings = game.get_latest_innings().unwrap();
                let part = innings.part_over.clone().unwrap();
                let side = innings.batting_side(Some(&part), &cast);
                let bench = innings.bench(&game.reserves_left(&side, &cast), &part, &cast);
                assert_eq!(part.with_replacement(*bench.last().unwrap()), parse_part(&words), "{}", at());
            }
            "Z" => assert_eq!(tallies(&balls), rest, "{}", at()),
            "J" => latest(&mut game).injure(player(words[0]).unwrap()),
            "D" => latest(&mut game).declare(),
            "W" => {
                if game.match_type.is_multi_day() {
                    let available = game.overs_available_to_latest_innings();
                    latest(&mut game).cut_short(available);
                }
                game.apply_rain();
            }
            "C" => {
                let innings = &game.inningses[num(words[0]) as usize];
                let (overs, balls) = words[1].split_once(':').map_or((words[1], None), |(o, b)| (o, Some(b)));
                let overs = num(overs) as usize;
                let part = balls.map(|balls| part_at(innings, overs, num(balls) as usize));
                let copy = innings.copy_at(overs, part.clone(), &cast);
                assert_eq!(copy.part_over, part, "{}", at());
                let mut text = format!("{} {}", words[0], words[1]);
                for (key, value) in describe_innings(&copy, &cast) {
                    write!(text, " {key}={value}").unwrap();
                }
                assert_eq!(text, rest, "{}", at());
            }
            "E" => return,
            other => panic!("{other}"),
        }
    }
    panic!("{which} never ended");
}

/// The over after some of an innings', once so many of its balls have been bowled: its own part-over if that's as far as
/// it's got, and otherwise as a win chance's position has one.
fn part_at(innings: &Innings, overs: usize, balls: usize) -> PartOver {
    let Some(over) = innings.overs.get(overs) else {
        return innings.part_over.clone().filter(|part| part.balls.len() == balls).unwrap();
    };
    let next = over.balls[balls];
    let balls = over.balls[..balls].to_vec();
    PartOver { bowler: over.bowler, balls, striker: Some(next.batter), non_striker: next.non_striker }
}

fn latest(game: &mut Match) -> &mut Innings {
    game.inningses.last_mut().unwrap()
}

/// As `FixtureSimulator.nextInnings` and `RandomMatch.startInnings` do, told only what a captain decided.
fn start_innings(game: &mut Match, cast: &Cast, words: &[&str]) {
    let side = if words[0].parse() == Ok(game.home.id) { &game.home } else { &game.away };
    let batting = game.as_it_stands(side, cast).into_owned();
    let bowling = game.as_it_stands(game.opponent_of(side), cast).into_owned();
    let mut innings = Innings::new(bowling.clone(), batting.clone(), game.match_type);
    // Only a fixture's innings have substitutes and rollers
    if words[2] == "1" {
        innings = innings.with_substitutes(game.reserves_left(&bowling, cast)).offer_rollers();
    }
    innings = innings.coming_after(game);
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
    if words[1] == "1" {
        innings.forfeit();
    }
    game.add_innings(innings);
}

fn describe_innings(innings: &Innings, cast: &Cast) -> Vec<(&'static str, String)> {
    let part = innings.part_over.as_ref();
    let overs = innings.overs.len();
    let b = |set: bool| set as i32;
    let max = innings.get_max_overs();
    let batting = innings.get_batting_team(cast);
    let place = |setting: Option<&FieldSetting>| match setting {
        None => "-".to_string(),
        Some(set) => innings.field_changes.iter().position(|change| change.setting == *set).unwrap().to_string(),
    };
    let field_at_half = innings.field_at(innings.balls_bowled(part) / 2);
    let faced: Vec<String> = batting.players.iter().map(|p| innings.balls_faced(*p, part).to_string()).collect();
    let bowled_out: Vec<PlayerId> =
        innings.bowling_team.players.iter().copied().filter(|p| innings.has_bowled_out_allowance(*p)).collect();
    // Whoever bats last bowls it, as only a bowler's style makes a difference
    let opening = PartOver::start(innings.bowling_team.players[innings.bowling_team.players.len() - 1], None, None);
    let status = match innings.status {
        InningsStatus::New => 0,
        InningsStatus::InProgress => 1,
        InningsStatus::Complete => 2,
    };
    vec![
        (
            "runs",
            format!("{}/{}/{}", innings.get_runs(), innings.get_wickets(), innings.get_runs_in_finished_overs()),
        ),
        (
            "status",
            format!(
                "{status}{}{}{}{}",
                b(innings.declared),
                b(innings.is_forfeited()),
                b(innings.is_all_out()),
                b(innings.can_declare())
            ),
        ),
        ("max", format!("{max}/{}", innings.get_max_overs_per_bowler())),
        ("win", innings.runs_to_win.map_or("null".to_string(), |runs| runs.to_string())),
        ("lose", innings.get_wickets_to_lose().to_string()),
        ("phase", (innings.phase() as i32).to_string()),
        (
            "crease",
            format!(
                "{},{},{}",
                id(innings.next_striker()),
                id(innings.next_non_striker()),
                innings.batters_at_the_crease().count()
            ),
        ),
        ("yet", list(&innings.yet_to_bat(cast))),
        ("hurt", sorted(innings.get_hurt())),
        ("replaced", sorted(innings.get_replaced())),
        ("unfit", sorted(innings.unfit.iter().copied().collect())),
        ("batting", team(&batting)),
        ("fielding", team(&innings.get_fielding_team(cast))),
        ("fieldingAtHalf", team(&innings.fielding_side(overs / 2, cast))),
        (
            "reviews",
            format!("{}{}", innings.reviews_left(Side::Batting, part), innings.reviews_left(Side::Bowling, part)),
        ),
        ("balls", innings.balls_bowled(part).to_string()),
        ("faced", faced.join(",")),
        ("bowledOut", list(&bowled_out)),
        (
            "roller",
            innings.get_roller_for_next_over().map_or("-".to_string(), |roller| (roller as i32).to_string()),
        ),
        ("rollings", innings.get_rollings().len().to_string()),
        ("penalties", format!("{}{}", innings.opening_penalties, b(innings.fielders_yet_to_bat))),
        ("fields", format!("{}/{}/{}", innings.field_changes.len(), place(innings.get_field()), place(field_at_half))),
        ("standing", places(&innings.field_for(&opening, cast))),
        ("behind", b(OverRate::behind(innings, cast)).to_string()),
        ("short", OverRate::overs_short(&innings.overs, cast).to_string()),
        (
            "evenings",
            innings.day_night.as_ref().map_or("-".to_string(), |evenings| {
                format!("{}/{}", evenings.light_after(overs as i32) as i32, evenings.overs_until_lights(overs as i32))
            }),
        ),
    ]
}

fn describe_match(game: &Match, cast: &Cast) -> Vec<(&'static str, String)> {
    let b = |set: bool| set as i32;
    let inningses = game.inningses.len();
    let overs = game.get_latest_innings().map_or(0, |latest| latest.overs.len() as i32);
    let one_day = !game.match_type.is_multi_day();
    let started: Vec<String> = (0..inningses).map(|i| game.overs_elapsed_before(i).to_string()).collect();
    let (home, away) = (&game.home, &game.away);
    vec![
        ("complete", b(game.is_complete()).to_string()),
        ("elapsed", format!("{}/{}/{}", game.overs_elapsed(), game.overs_lost_to_weather(), game.overs_bowled())),
        ("before", started.join(",")),
        ("day", format!("{}/{}/{}", game.day(), b(game.is_first_session_of_day()), game.overs_until_break())),
        ("progress", format!("{:x}", game.progress().to_bits())),
        ("rolled", {
            let rolled = game.rolled();
            if rolled == RollerEffect::NONE {
                "-".to_string()
            } else {
                let bits = [rolled.flattening, rolled.moisture, rolled.break_up].map(f64::to_bits);
                format!("{}/{:x}/{:x}/{:x}", rolled.latest as i32, bits[0], bits[1], bits[2])
            }
        }),
        ("pitch", format!("{}/{}", pitch(game.pitch()), pitch(game.unrolled_pitch()))),
        ("features", {
            let features = game.pitch.features.iter();
            or(features.map(|f| pitch(game.pitch_at(f.end, f.area.centre))).collect::<Vec<_>>().join("/"))
        }),
        (
            "weather",
            format!(
                "{}/{}/{}",
                weather(game.weather_now()),
                weather(game.weather_after_play()),
                b(game.is_dew_to_come())
            ),
        ),
        (
            "wind",
            if inningses == 0 {
                "-".to_string()
            } else {
                let blown = |over| wind(game.wind_for(inningses - 1, over));
                format!("{}/{}", blown(overs), blown(overs / 2))
            },
        ),
        (
            "overs",
            format!(
                "{}/{}/{}",
                game.overs_per_innings(),
                game.max_overs_for_next_innings(),
                if inningses == 0 { 0 } else { game.overs_available_to_latest_innings() }
            ),
        ),
        ("lead", format!("{}/{}", game.runs_for(home), game.lead_of(away))),
        ("followOn", format!("{}{}", b(game.is_follow_on_available()), b(game.is_final_innings_next()))),
        ("next", game.next_batting_team().map_or("-".to_string(), |next| next.id.to_string())),
        ("forfeit", format!("{}{}", b(game.can_forfeit(home)), b(game.can_forfeit(away)))),
        ("owed", format!("{}/{}", game.penalties_owed_to(home), game.penalties_owed_to(away))),
        ("target", if one_day && inningses > 0 { game.target().to_string() } else { "-".to_string() }),
        ("par", game.par_score().map_or("-".to_string(), |par| par.to_string())),
        ("roll", b(game.is_roller_on_offer()).to_string()),
        ("injured", sorted(game.injured())),
        (
            "reserves",
            format!("{}/{}", list(&game.reserves_left(home, cast)), list(&game.reserves_left(away, cast))),
        ),
        ("stands", format!("{}/{}", team(&game.as_it_stands(home, cast)), team(&game.as_it_stands(away, cast)))),
        (
            "result",
            game.result(cast).map_or("-".to_string(), |result| {
                format!(
                    "{}|{}|{}|{}{}{}",
                    result.summary(),
                    result.winner_runs,
                    result.loser_runs,
                    b(result.is_tie()),
                    b(result.drawn),
                    b(result.no_result)
                )
                .replace(' ', "_")
            }),
        ),
    ]
}

fn tallies(balls: &[BallResult]) -> String {
    let sum = |of: fn(&BallResult) -> i32| balls.iter().map(of).sum::<i32>();
    let mut free = String::new();
    let mut out = String::new();
    for (i, ball) in balls.iter().enumerate() {
        write!(free, "{}", FreeHit::is_next(&MatchType::TWENTY_OVER, &balls[..=i]) as i32).unwrap();
        if let Some(dismissed) = ball.dismissed() {
            write!(out, ",{}", dismissed.0).unwrap();
        }
    }
    format!(
        "{} {} {} {} {} {} {} {}",
        sum(BallResult::batter_runs),
        sum(BallResult::extra_runs),
        sum(BallResult::bowler_runs),
        sum(BallResult::runs_run),
        sum(|ball| ball.faced() as i32),
        sum(|ball| ball.is_legal() as i32),
        or(free),
        or(out)
    )
}

fn places(field: &Field) -> String {
    field.positions.iter().map(|p| (*p as i32).to_string()).collect::<Vec<_>>().join(",")
}

fn weather(weather: Weather) -> String {
    format!("{}{}{}:{}", weather.sky as i32, weather.dew as i32, weather.light as i32, wind(weather.wind))
}

fn pitch(pitch: Pitch) -> String {
    format!("{},{},{}", pitch.seam_movement, pitch.uneven_bounce, pitch.spin)
}

fn wind(wind: Wind) -> String {
    format!("{:x}:{}", wind.mph.to_bits(), wind.towards)
}

fn team(team: &Team) -> String {
    format!("{}:{}:{}", list(&team.players), id(team.keeper), id(team.captain))
}

fn id(player: Option<PlayerId>) -> String {
    player.map_or("-".to_string(), |p| p.0.to_string())
}

fn list(players: &[PlayerId]) -> String {
    or(players.iter().map(|p| p.0.to_string()).collect::<Vec<_>>().join(","))
}

fn sorted(players: PlayerSet) -> String {
    list(&players.iter().collect::<Vec<_>>())
}

fn or(text: String) -> String {
    if text.is_empty() {
        "-".to_string()
    } else {
        text
    }
}

fn num(text: &str) -> i32 {
    text.parse().unwrap_or_else(|_| panic!("not a number: {text}"))
}

fn player(text: &str) -> Option<PlayerId> {
    (text != "-").then(|| PlayerId(text.parse().unwrap()))
}

fn players(text: &str) -> Vec<PlayerId> {
    text.split(',').filter_map(player).collect()
}

fn parse_part(words: &[&str]) -> PartOver {
    PartOver {
        bowler: player(words[0]).unwrap(),
        striker: player(words[1]),
        non_striker: player(words[2]),
        balls: parse_balls(&words[3..]),
    }
}

fn parse_balls(words: &[&str]) -> Vec<BallResult> {
    words.iter().map(|word| parse_ball(word)).collect()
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
            "f" => ball.fielder = player(values[0]),
            "x" => ball.extra = Some([Extra::Wide, Extra::NoBall, Extra::Bye, Extra::LegBye][kind()]),
            "m" => {
                ball.missed = Some(MissedChance { kind: WICKETS[kind()], fielder: player(values[1]).unwrap() });
            }
            "a" => {
                ball.appeal = Some(Appeal {
                    kind: WICKETS[kind()],
                    fielder: player(values[1]),
                    given_out: values[2] == "1",
                    out: values[3] == "1",
                    doubt: num(values[4]),
                    status: [
                        AppealStatus::Pending,
                        AppealStatus::NotReviewed,
                        AppealStatus::Upheld,
                        AppealStatus::Overturned,
                    ][num(values[5]) as usize],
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

fn parse_match(lines: &mut Lines) -> (Match, Cast) {
    let words = |line: &str| line.split(' ').skip(1).map(str::to_string).collect::<Vec<_>>();
    let format = words(lines.next().unwrap());
    let number = |i: usize| num(&format[i]);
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
    let mut cast = Cast { players: Vec::new() };
    while lines.peek().unwrap().starts_with("P ") {
        let p: Vec<i32> = words(lines.next().unwrap()).iter().map(|word| num(word)).collect();
        let styles =
            [Style::Fast, Style::FastMedium, Style::MediumFast, Style::Medium, Style::FingerSpin, Style::WristSpin];
        cast.players.push(Player {
            ratings: model::Player {
                name: cast.players.len().to_string(),
                batting: Batting { composure: p[2], ..Batting::flat(p[1], Hand::Right) },
                bowling: Bowling::flat(50, Hand::Right, styles[p[5] as usize]),
                keeper: p[0] == 1,
                fielding: Fielding::AVERAGE,
                preference: None,
            },
            form: 0,
            variation: 50,
            captaincy: CaptaincyRatings { management: p[3], tactics: p[4] },
        });
    }
    let mut side = || {
        let w = words(lines.next().unwrap());
        let parts: Vec<&str> = w[2].split(':').collect();
        let team = Team {
            id: w[0].parse().unwrap(),
            name: w[1].clone(),
            players: players(parts[0]),
            keeper: player(parts[1]),
            captain: player(parts[2]),
        };
        (team, players(&w[3]))
    };
    let (home, home_reserves) = side();
    let (away, away_reserves) = side();
    let w = words(lines.next().unwrap());
    let listed = |text: &str| -> Vec<Vec<String>> {
        text.split(',').filter(|s| *s != "-").map(|s| s.split(':').map(str::to_string).collect()).collect()
    };
    let bits = |text: &str| f64::from_bits(u64::from_str_radix(text, 16).unwrap());
    let weather = MatchWeather {
        skies: w[0].split(',').map(|s| [Sky::Clear, Sky::Cloudy, Sky::Overcast][num(s) as usize]).collect(),
        dew: w[1] == "1",
        stoppages: listed(&w[2])
            .iter()
            .map(|s| Stoppage {
                cause: [StoppageCause::Rain, StoppageCause::BadLight][num(&s[0]) as usize],
                from: num(&s[1]),
                overs: num(&s[2]),
            })
            .collect(),
        bad_light: bits(&w[3]),
        winds: listed(&w[4]).iter().map(|s| Wind { mph: bits(&s[0]), towards: num(&s[1]) }).collect(),
    };
    let w = words(lines.next().unwrap());
    let types = [PitchType::Balanced, PitchType::GreenSeamer, PitchType::Dustbowl, PitchType::Road];
    let feature = |text: &String| {
        let f: Vec<&str> = text.split(':').collect();
        PitchFeature {
            kind: [FeatureKind::Crack, FeatureKind::LowPatch, FeatureKind::HighSpot][num(f[0]) as usize],
            end: [End::A, End::B][num(f[1]) as usize],
            area: PitchArea {
                centre: PitchSpot { from_stumps_m: bits(f[2]), line_cm: bits(f[3]) },
                length_m: bits(f[4]),
                width_cm: bits(f[5]),
            },
        }
    };
    let pitch = PitchSurface { kind: types[num(&w[0]) as usize], features: w[1..].iter().map(feature).collect() };
    let game = Match {
        inningses: Vec::new(),
        home,
        away,
        match_type,
        weather,
        pitch,
        ground: MatchGround { boundary: Boundary { radii_m: [70.0; 16] }, home_team: None },
        reserves: [home_reserves, away_reserves],
        fitness: MatchFitness {
            carried: Vec::new(),
            over_risk: Vec::new(),
            nerves: Vec::new(),
            confidence: Vec::new(),
            knock_risk: 0.0,
            history: HeadToHead::default(),
        },
        category: CATEGORIES[number(10) as usize],
        day_night: false,
    };
    (game.with_day_night(number(9) == 1), cast)
}
