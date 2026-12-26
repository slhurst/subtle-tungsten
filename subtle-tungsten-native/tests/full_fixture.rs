//! Whole fixtures against `FixtureSimulator`'s, which `NativeFixtures` writes to `tests/golden/full` with everything a
//! setup can hold drawn at random. Far more are compared, field by field, by `NativeFixtureSimulatorTest`.
//!
//! The hashes are of the exact bits of where each ball went. They have the last place of a few sines and exponentials in
//! them, which a C library is free to round differently from Java, so if only the hashes differ on a new platform, that's
//! the first thing to rule out.

use std::fmt::Write;
use subtle_tungsten_native::ffi::fixtures::setup;
use subtle_tungsten_native::full::fixture::Game;
use subtle_tungsten_native::full::types::*;

struct Hash(i64);

impl Hash {
    fn add(&mut self, part: i64) {
        self.0 = self.0.wrapping_mul(1_000_003).wrapping_add(part);
    }

    fn double(&mut self, part: f64) {
        self.add(part.to_bits() as i64);
    }

    fn spot(&mut self, spot: PitchSpot) {
        self.double(spot.from_stumps_m);
        self.double(spot.line_cm);
    }

    fn player(&mut self, player: Option<PlayerId>) {
        self.add(player.map_or(0, |player| player.0 as i64 + 1));
    }

    fn ball(&mut self, ball: &BallResult) {
        self.add(ball.runs as i64);
        self.add(ball.wicket as i64);
        self.add(ball.wicket_type.map_or(0, |wicket| wicket as i64 + 1));
        self.add(ball.extra.map_or(0, |extra| extra as i64 + 1));
        self.add(ball.rare_call.map_or(0, |call| call as i64 + 1));
        self.add(ball.non_striker_out as i64);
        self.player(Some(ball.batter));
        self.player(ball.non_striker);
        self.player(ball.fielder);
        if let Some(missed) = ball.missed {
            self.add(missed.kind as i64 + 1);
            self.player(Some(missed.fielder));
        }
        if let Some(appeal) = ball.appeal {
            self.add(appeal.kind as i64 + 1);
            self.player(appeal.fielder);
            self.add(appeal.given_out as i64);
            self.add(appeal.out as i64);
            self.add(appeal.doubt as i64);
            self.add(appeal.status as i64 + 1);
        }
        if let Some(retired) = ball.retired {
            self.add(retired.injury as i64 + 1);
            self.player(retired.replacement);
        }
        if let Some(fumble) = ball.fumble {
            self.add(fumble.kind as i64 + 1);
            self.player(Some(fumble.fielder));
            self.add(fumble.runs as i64);
        }
        if let Some(shot) = ball.shot {
            self.add(shot.angle as i64);
            self.add(shot.reach as i64);
            self.add(shot.aerial as i64);
            self.add(shot.fielder.map_or(0, |fielder| fielder as i64 + 1));
            self.add(shot.kind as i64 + 1);
        }
        if let Some(trajectory) = ball.trajectory {
            self.add(trajectory.angle as i64 + 1);
            self.spot(trajectory.target);
            self.spot(trajectory.landed);
            self.double(trajectory.swing_cm);
            self.double(trajectory.deviation_cm);
            self.add(trajectory.bounce as i64 + 1);
            self.add(trajectory.variation.kind as i64 + 1);
            self.add(trajectory.variation.picked as i64);
        }
    }
}

fn list<T>(items: impl Iterator<Item = T>, text: impl Fn(T) -> String) -> String {
    format!("[{}]", items.map(text).collect::<Vec<_>>().join(","))
}

/// The match as `NativeFixtures.golden` writes it, a cup tie's reserve day's if its first was washed out.
fn played(line: &str) -> String {
    let fields: Vec<f64> = line
        .split(' ')
        .skip(1)
        .map(|bits| f64::from_bits(u64::from_str_radix(bits, 16).expect("a number's bits")))
        .collect();
    let setup = setup(&fields);
    // Only a limited-overs fixture is a cup tie here, and nothing but a cup tie's reserve day needs it told
    let mut game = Game::new(setup);
    let mut text = text(&game.play().game);
    if text.is_empty() {
        text = self::text(&game.play().game);
    }
    text
}

fn text(game: &subtle_tungsten_native::full::matches::Match) -> String {
    let mut text = String::new();
    for innings in &game.inningses {
        let mut fields = Hash(17);
        for change in &innings.field_changes {
            fields.add(change.ball as i64);
            change.setting.field.positions.iter().for_each(|&position| fields.add(position as i64));
            fields.add(change.setting.preset.map_or(0, |preset| preset as i64 + 1));
            fields.add(change.setting.adjusted as i64);
        }
        let mut unfit = innings.unfit.clone();
        unfit.sort_unstable();
        writeln!(
            text,
            "I {} {} {} {} {} {} {} {} {:x}",
            (innings.batting_team == game.home) as i32,
            innings.declared as i32,
            innings.get_runs(),
            innings.get_wickets(),
            innings.get_max_overs(),
            innings.runs_to_win.unwrap_or(-1),
            list(unfit.iter(), |player| player.0.to_string()),
            list(innings.get_rollings().iter(), |r| format!("{}:{}:{}", r.over, r.elapsed, r.roller as i32)),
            fields.0
        )
        .unwrap();
        for over in &innings.overs {
            let mut hash = Hash(17);
            write!(text, "O {} ", over.bowler.0).unwrap();
            for ball in &over.balls {
                write!(text, "{}{},", ball.runs, if ball.wicket { "W" } else { "" }).unwrap();
                hash.ball(ball);
            }
            writeln!(text, " {:x}", hash.0).unwrap();
        }
    }
    text
}

fn plays_as_the_java_does(golden: &str, fixtures: usize) {
    let mut count = 0;
    for fixture in golden.split("F ").skip(1) {
        let (setup, expected) = fixture.split_once('\n').expect("a setup, then its match");
        let actual = played(&format!("F {setup}"));
        for (line, (expected, actual)) in expected.lines().zip(actual.lines()).enumerate() {
            assert_eq!(actual, expected, "line {line} of fixture {count}");
        }
        assert_eq!(actual.lines().count(), expected.lines().count(), "fixture {count}");
        count += 1;
    }
    assert_eq!(count, fixtures);
}

#[test]
fn four_day_fixtures_are_the_javas() {
    plays_as_the_java_does(include_str!("golden/full/fixtures_four_day.txt"), 8);
}

#[test]
fn one_day_fixtures_are_the_javas() {
    plays_as_the_java_does(include_str!("golden/full/fixtures_one_day.txt"), 10);
}

#[test]
fn t20_fixtures_are_the_javas() {
    plays_as_the_java_does(include_str!("golden/full/fixtures_t20.txt"), 10);
}
