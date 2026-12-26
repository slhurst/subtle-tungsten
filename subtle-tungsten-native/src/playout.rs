//! The chances of each result of a match from any ball of it, found by playing the rest out many times
//! (`WinSimulator`).
//!
//! It agrees with the Java on average and not ball for ball. The Java plays the app's whole engine, whose balls land
//! somewhere on a pitch with cracks and rough, are hit to set fields and may be fumbled. This plays the neutral
//! simulator's balls instead, on the pitch as worn as it is and to the captains' rules for a match, and `tuning` makes
//! up the difference in runs and wickets those details come to.

use crate::ball::Ball;
use crate::innings::{lead_to_declare, Fixture, InMatch, Mood, OverSoFar, Play, Tiredness, Tuning, SESSIONS_PER_DAY};
use crate::java_random::SplittableRandom;
use crate::landing::{Wind, Feature, FeatureKind, Wear, MOST_FEATURES};
use crate::model::*;

/// The overs lost between one innings and the next (`Match.CHANGEOVER_OVERS`).
const CHANGEOVER_OVERS: i32 = 2;

/// One of a match's sides, in the form and as tired as it is.
#[derive(Clone, Debug)]
pub struct Side {
    pub team: Team,
    pub form: [i32; TEAM_SIZE],
    pub tiredness: [Tiredness; TEAM_SIZE],
    pub moods: [Mood; TEAM_SIZE],
    pub variation: [i32; TEAM_SIZE],
}

/// A ball already bowled.
#[derive(Clone, Copy, Debug)]
pub struct PastBall {
    pub over: i32,
    pub bowler: usize,
    pub striker: usize,
    pub non_striker: usize,
    pub ball: Ball,
}

/// A match as it stands. Sides are 0, whose chance of winning is asked for, and 1.
#[derive(Clone, Debug)]
pub struct Position {
    pub match_type: MatchType,
    pub category: Category,
    pub follow_on_lead: i32,
    pub sides: [Side; 2],
    pub fresh: Pitch,
    pub worn: Pitch,
    pub pitch_type: PitchType,
    /// The pitch's cracks and patches, at most `MOST_FEATURES`, and what the match's balls have done to it.
    pub features: Vec<Feature>,
    pub wear: Wear,
    pub wind: Wind,
    /// As it is now, and in the second innings of a limited-overs match, when dew may have come.
    pub weather: Weather,
    pub later_weather: Weather,
    /// The overs a day is likely to lose to weather, which only the follow-on is decided by.
    pub rain_a_day: f64,
    /// Whose ground it is, if either's.
    pub home: Option<usize>,
    /// What the ground multiplies boundaries, sixes and catches in the deep by.
    pub ground: [f64; 3],
    /// The match's overs so far, lost ones and all.
    pub elapsed: i32,
    /// The innings started, counting the one the match has got to, which is `current`.
    pub inningses: i32,
    /// Each side's runs before the current innings.
    pub runs: [i32; 2],
    pub batting: usize,
    /// Whether the current innings is over, in which case only its runs and `overs` are looked at.
    pub complete: bool,
    pub current_runs: i32,
    pub overs: i32,
    pub max_overs: i32,
    pub target: Option<i32>,
    /// The overs and target of a limited-overs match's second innings, if it hasn't begun. Without a target it's what
    /// the first makes and one more.
    pub next_max_overs: i32,
    pub next_target: Option<i32>,
    pub reviews_lost: [i32; 2],
    pub striker: Option<usize>,
    pub non_striker: Option<usize>,
    pub balls: Vec<PastBall>,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum PitchType {
    Balanced,
    GreenSeamer,
    Dustbowl,
    Road,
}

/// How often each result came up, and what was played to find out.
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
pub struct Tally {
    pub won: i64,
    pub drawn: i64,
    pub lost: i64,
    pub runs: i64,
    pub wickets: i64,
    pub balls: i64,
}

impl Tally {
    fn and(self, other: Tally) -> Tally {
        Tally {
            won: self.won + other.won,
            drawn: self.drawn + other.drawn,
            lost: self.lost + other.lost,
            runs: self.runs + other.runs,
            wickets: self.wickets + other.wickets,
            balls: self.balls + other.balls,
        }
    }
}

/// What the app's engine multiplies this one's odds by on average, for the detail left out here. They're measured over
/// whole men's matches by `NativeWinChanceComparison rates` in the main module's tests, and want measuring again after a
/// change to how either engine scores.
pub fn tuning(mt: &MatchType) -> Tuning {
    let (wicket, scoring) = match mt.tempo {
        Tempo::Long => (1.0, 0.99),
        Tempo::OneDay => (0.99, 1.017),
        Tempo::Twenty20 => (1.0, 1.005),
    };
    Tuning { wicket, scoring, ..Tuning::NONE }
}

/// Plays the match out `runs` times on `threads` threads, each run with luck of its own that `seed` and its number give.
/// The number of threads doesn't change the answer.
pub fn chances(position: &Position, tuning: Tuning, seed: i64, runs: usize, threads: usize) -> Tally {
    let start = Start::of(position, tuning);
    let threads = threads.clamp(1, runs.max(1));
    let share = |thread: usize| {
        (thread..runs).step_by(threads).fold(Tally::default(), |tally, run| {
            let seed = seed.wrapping_mul(0x9E37_79B9_7F4A_7C15_u64 as i64).wrapping_add(run as i64);
            tally.and(start.play_out(&mut SplittableRandom::new(seed)))
        })
    };
    if threads == 1 {
        return share(0);
    }
    let share = &share;
    std::thread::scope(|scope| {
        let others: Vec<_> = (1..threads).map(|thread| scope.spawn(move || share(thread))).collect();
        let first = share(0);
        others.into_iter().fold(first, |tally, other| tally.and(other.join().expect("a playout panicked")))
    })
}

/// A match under way, less its players, who never change.
#[derive(Clone)]
struct Standing {
    runs: [i32; 2],
    tiredness: [[Tiredness; TEAM_SIZE]; 2],
    elapsed: i32,
    inningses: i32,
    batting: usize,
    wear: Wear,
}

/// The position with its current innings rebuilt, for every run to start from.
struct Start<'a> {
    position: &'a Position,
    tuning: Tuning,
    pitch: [Feature; MOST_FEATURES],
    current: Option<(Play<'a>, Option<(usize, OverSoFar)>)>,
}

impl<'a> Start<'a> {
    fn of(position: &'a Position, tuning: Tuning) -> Start<'a> {
        let ground = position.ground;
        let tuning = Tuning {
            // About a third of wickets are caught in the deep, which is what the ground's catches come and go with
            wicket: tuning.wicket * (1.0 + 0.3 * (ground[2] - 1.0)),
            scoring: tuning.scoring,
            boundary: tuning.boundary * ground[0],
            six: tuning.six * ground[1],
        };
        let nothing =
            Feature { kind: FeatureKind::Crack, end: 0, from_stumps_m: 0.0, line_cm: 0.0, length_m: 0.0, width_cm: 0.0 };
        let pitch = std::array::from_fn(|i| position.features.get(i).copied().unwrap_or(nothing));
        let mut start = Start { position, tuning, pitch, current: None };
        if !position.complete {
            start.current = Some(start.rebuilt());
        }
        start
    }

    fn standing(&self) -> Standing {
        let p = self.position;
        Standing {
            runs: p.runs,
            tiredness: [p.sides[0].tiredness, p.sides[1].tiredness],
            elapsed: p.elapsed,
            inningses: p.inningses,
            batting: p.batting,
            wear: p.wear,
        }
    }

    fn scheduled(&self) -> i32 {
        let mt = &self.position.match_type;
        if mt.is_multi_day() {
            mt.days * mt.overs_per_day
        } else {
            2 * mt.max_overs
        }
    }

    fn innings(
        &self,
        standing: &Standing,
        start_elapsed: i32,
        max_overs: i32,
        target: Option<i32>,
        random: &mut SplittableRandom,
    ) -> Play<'a> {
        let p = self.position;
        let (batting, bowling) = (standing.batting, 1 - standing.batting);
        let edge = match p.match_type.tempo {
            Tempo::Long => 0.6,
            Tempo::OneDay => 1.2,
            Tempo::Twenty20 => 1.0,
        };
        let in_match = InMatch {
            max_overs,
            target,
            start_elapsed,
            scheduled: self.scheduled(),
            innings_of_match: standing.inningses,
            lead_before: standing.runs[batting] - standing.runs[bowling],
            fresh: p.fresh,
            worn: p.worn,
            pitch: self.pitch,
            features: p.features.len(),
            at_home: p.home == Some(bowling),
            dustbowl: p.pitch_type == PitchType::Dustbowl,
            weather: if standing.inningses > p.inningses { p.later_weather } else { p.weather },
            home_edge: p.home.map_or(0.0, |home| if home == bowling { edge } else { -edge }),
            batting_moods: p.sides[batting].moods,
            bowling_moods: p.sides[bowling].moods,
            variation: p.sides[bowling].variation,
            wind: p.wind,
            tuning: self.tuning,
        };
        let fixture = Fixture {
            bowling: &p.sides[bowling].team,
            batting: &p.sides[batting].team,
            match_type: p.match_type,
            category: p.category,
        };
        Play::in_match(
            &fixture,
            in_match,
            p.sides[bowling].form,
            p.sides[batting].form,
            standing.tiredness[bowling],
            standing.wear,
            random,
        )
    }

    /// The current innings with its balls in the book, and the over that's under way, if one is.
    fn rebuilt(&self) -> (Play<'a>, Option<(usize, OverSoFar)>) {
        let p = self.position;
        let mut random = SplittableRandom::new(0);
        let mut play = self.innings(&self.standing(), p.elapsed - p.overs, p.max_overs, p.target, &mut random);
        let mut part = None;
        for over in p.balls.chunk_by(|a, b| a.over == b.over) {
            let mut so_far = OverSoFar::default();
            for past in over {
                play.bowled(past.striker, past.non_striker, &past.ball);
                so_far.legal_balls += past.ball.is_legal() as i32;
                so_far.runs += past.ball.runs;
                so_far.wickets += past.ball.wicket.is_some() as u8;
                so_far.bowler_wicket |= past.ball.wicket.is_some_and(WicketType::bowler_credit);
            }
            let bowler = over[0].bowler;
            if over[0].over < p.overs {
                play.over_finished(bowler, so_far);
            } else {
                part = Some((bowler, so_far));
            }
        }
        if p.overs > 0 || part.is_some() {
            play.at_the_crease(p.striker, p.non_striker, p.reviews_lost);
        }
        (play, part)
    }

    fn play_out(&self, random: &mut SplittableRandom) -> Tally {
        let p = self.position;
        let mt = &p.match_type;
        let multi_day = mt.is_multi_day();
        let last = 2 * mt.max_inningses_per_team;
        let mut tally = Tally::default();
        let mut standing = self.standing();
        // The runs of the current innings, and how it ended
        let mut runs = p.current_runs;
        let mut target = p.target;
        let mut finished = true;
        if let Some((play, part)) = &self.current {
            let mut play = play.with_luck(random);
            let before = play.balls_bowled();
            let wickets = play.wickets();
            play.play_on(*part);
            tally.runs -= play_runs(&self.current);
            tally.wickets -= wickets as i64;
            tally.balls -= before;
            finished = play.is_all_out() || play.is_declared() || !multi_day;
            runs = play.runs();
            self.close(&mut standing, &play, p.elapsed - p.overs, &mut tally);
        }
        loop {
            let batting = standing.batting;
            standing.runs[batting] += runs;
            let lead = standing.runs[batting] - standing.runs[1 - batting];
            if standing.inningses == last {
                // A chase that stops short with time up and wickets in hand is nobody's win
                let lead = target.map_or(lead, |target| runs - (target - 1));
                let result = if lead > 0 {
                    1
                } else if lead == 0 || (multi_day && !finished) {
                    0
                } else {
                    -1
                };
                return tally.result(if batting == 0 { result } else { -result });
            }
            if standing.inningses == last - 1 && multi_day && finished && lead < 0 {
                return tally.result(if batting == 0 { -1 } else { 1 });
            }
            // Only a position taken between innings has had its changeover already
            if multi_day && !(p.complete && standing.inningses == p.inningses) {
                let session = mt.overs_per_day / SESSIONS_PER_DAY;
                if standing.elapsed % session != 0 {
                    let next_break = (standing.elapsed / session + 1) * session;
                    let to = (standing.elapsed + CHANGEOVER_OVERS).min(next_break);
                    self.rest(&mut standing, to);
                }
            }
            let left = self.scheduled() - standing.elapsed;
            if multi_day && left <= 0 {
                return tally.result(0);
            }
            let follows_on = p.follow_on_lead > 0
                && standing.inningses == 2
                && -lead >= p.follow_on_lead
                && self.enforces_follow_on(&standing, -lead, left);
            if !follows_on {
                standing.batting = 1 - batting;
            }
            standing.inningses += 1;
            let to_win = standing.runs[1 - standing.batting] - standing.runs[standing.batting] + 1;
            target = (standing.inningses == last)
                .then(|| if multi_day { to_win } else { p.next_target.unwrap_or(to_win) });
            let max_overs = if multi_day { left } else { p.next_max_overs };
            let start_elapsed = standing.elapsed;
            let mut play = self.innings(&standing, start_elapsed, max_overs, target, random);
            play.play_on(None);
            finished = play.is_all_out() || play.is_declared() || !multi_day;
            runs = play.runs();
            self.close(&mut standing, &play, start_elapsed, &mut tally);
        }
    }

    /// Moves the match on past an innings.
    fn close(&self, standing: &mut Standing, play: &Play, start_elapsed: i32, tally: &mut Tally) {
        let elapsed = start_elapsed + play.overs_bowled();
        let batting = standing.batting;
        standing.wear = *play.wear();
        standing.tiredness[1 - batting] = *play.tiredness();
        let session = self.session();
        for over in standing.elapsed + 1..=elapsed {
            for tired in standing.tiredness[batting].iter_mut() {
                *tired = tired.after(0.0, over, session);
            }
        }
        standing.elapsed = elapsed;
        tally.runs += play.runs() as i64;
        tally.wickets += play.wickets() as i64;
        tally.balls += play.balls_bowled();
    }

    fn session(&self) -> i32 {
        self.position.match_type.overs_per_day / SESSIONS_PER_DAY
    }

    fn rest(&self, standing: &mut Standing, to: i32) {
        let session = self.session();
        for over in standing.elapsed + 1..=to {
            for tired in standing.tiredness.iter_mut().flatten() {
                *tired = tired.after(0.0, over, session);
            }
        }
        standing.elapsed = to;
    }

    /// `FollowOnRule.judge`, for the side that bowled last and is `lead` ahead.
    fn enforces_follow_on(&self, standing: &Standing, lead: i32, overs_left: i32) -> bool {
        let p = self.position;
        let mt = &p.match_type;
        let ahead = 1 - standing.batting;
        let bowlers = &p.sides[ahead].team;
        let mut attack: Vec<usize> = (0..TEAM_SIZE).filter(|&i| Some(i) != bowlers.keeper).collect();
        attack.sort_by_key(|&i| -bowlers.players[i].bowling.overall);
        attack.truncate(5);
        let tiredness = attack.iter().map(|&i| standing.tiredness[ahead][i].total()).sum::<f64>() / 5.0;
        let bowling = attack.iter().map(|&i| bowlers.players[i].bowling.overall as f64).sum::<f64>() / 5.0;
        let mut batters: Vec<i32> =
            p.sides[standing.batting].team.players.iter().map(|player| player.batting.overall).collect();
        batters.sort_unstable_by(|a, b| b.cmp(a));
        let edge = bowling - batters[..6].iter().sum::<i32>() as f64 / 6.0;

        let progress = standing.elapsed as f64 / self.scheduled() as f64;
        let left = overs_left as f64 - p.rain_a_day * overs_left as f64 / mt.overs_per_day as f64;
        let wanted = (lead_to_declare(mt, left, progress) - lead as f64).max(0.0);
        let to_bowl_out = (90.0 - edge).clamp(75.0, 110.0);
        if left - wanted / 3.7 - CHANGEOVER_OVERS as f64 - to_bowl_out < 15.0 {
            return true;
        }
        let comfortable = if *mt == MatchType::FOUR_DAY { 240.0 } else { 260.0 };
        let pitch = match p.pitch_type {
            PitchType::Balanced => -0.1,
            PitchType::GreenSeamer => 0.0,
            PitchType::Dustbowl => -0.3,
            PitchType::Road => 0.4,
        };
        let points = ((lead as f64 - comfortable) / 80.0).max(-1.0)
            + (0.7 - tiredness).clamp(-1.0, 1.0)
            + pitch
            + ((edge - 5.0) / 20.0).clamp(-0.3, 0.3);
        points >= 0.0
    }
}

/// The runs in the book when the runs of play start, with those of an over part way through.
fn play_runs(current: &Option<(Play, Option<(usize, OverSoFar)>)>) -> i64 {
    current.as_ref().map_or(0, |(play, part)| (play.runs() + part.map_or(0, |(_, so_far)| so_far.runs)) as i64)
}

impl Tally {
    /// With a match won (1), lost (-1) or neither by side 0.
    fn result(mut self, result: i32) -> Tally {
        match result {
            1 => self.won += 1,
            -1 => self.lost += 1,
            _ => self.drawn += 1,
        }
        self
    }
}
