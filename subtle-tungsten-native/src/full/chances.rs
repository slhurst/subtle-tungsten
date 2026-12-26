//! `engine.chance.WinSimulator`: the chances of a match's results from where it stands, by playing the rest of it out
//! many times. Each run draws what the Java's draws, so the same runs have the same results.
//!
//! Finding where the match stood at a ball of it (`WinSimulator.at`) is still the Java's, as it's done once a position.

use std::sync::atomic::{AtomicUsize, Ordering};

use crate::java_random::{JavaRandom, L32X64MixRandom, SplittableRandom};

use super::bowling::{Delivering, Variations};
use super::captain::{enforces_follow_on, follow_on_situation, should_forfeit, Declaring, Difficulty, RulebookCaptain};
use super::fielding::{Fielding, Fumbling, Knocks, RareLaws, Umpiring};
use super::innings::{InningsCalculator, OverSetting};
use super::matches::Match;
use super::over::OverCalculator;
use super::scorebook::{Innings, InningsStatus, PlayerSet};
use super::strokes::{Improvising, Strokeplay};
use super::surface::{PitchInPlay, PitchWearTracker};
use super::types::*;
use super::workload::{MatchStage, Workload};

/// `SuperOver.BATTERS`.
pub const SUPER_OVER_BATTERS: usize = 3;

/// A side's part of a super over (`SuperOver.Side`).
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct SuperOverSide {
    /// Its batters for it, the user's or its best, who go to the top of its order.
    pub batters: Vec<PlayerId>,
    pub hurt: PlayerSet,
    /// Those who bowled an earlier super over of the match, and so can't bowl this one.
    pub have_bowled: Vec<PlayerId>,
}

/// A match under way, whose latest innings has been started.
#[derive(Clone, Debug)]
pub struct Position {
    /// `Match.id`, which seeds the runs.
    pub id: i64,
    pub cast: Cast,
    /// The match, with nobody in it to be hurt, as `WinSimulator` plays on without injuries.
    pub game: Match,
    /// The home side's super over and the away side's, if the match is one.
    pub super_over: Option<[SuperOverSide; 2]>,
}

/// How many of the runs the home side won, how many nobody did and how many it lost, and the cricket in the finished
/// matches, which tells two engines apart far sooner than their results do.
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
pub struct Tally {
    pub won: i64,
    pub level: i64,
    pub lost: i64,
    pub runs: i64,
    pub wickets: i64,
    pub balls: i64,
}

impl Tally {
    fn and(self, other: Tally) -> Tally {
        Tally {
            won: self.won + other.won,
            level: self.level + other.level,
            lost: self.lost + other.lost,
            runs: self.runs + other.runs,
            wickets: self.wickets + other.wickets,
            balls: self.balls + other.balls,
        }
    }
}

/// `WinSimulator.chance`, as counts. How many threads play the runs makes no difference to them.
pub fn chances(position: &Position, runs: usize, threads: usize) -> Tally {
    let start = Start::of(position);
    let threads = threads.clamp(1, runs.max(1));
    // Each takes the next run there is, so that none is left waiting for one that has had less of a processor
    let next = AtomicUsize::new(0);
    let share = || {
        let mut tally = Tally::default();
        loop {
            let run = next.fetch_add(1, Ordering::Relaxed);
            if run >= runs {
                return tally;
            }
            let seed = position.id.wrapping_mul(0x9E37_79B9_7F4A_7C15_u64 as i64).wrapping_add(run as i64);
            tally = tally.and(start.play_out(SplittableRandom::new(seed)));
        }
    };
    if threads == 1 {
        return share();
    }
    let share = &share;
    std::thread::scope(|scope| {
        let others: Vec<_> = (1..threads).map(|_| scope.spawn(share)).collect();
        let first = share();
        others.into_iter().fold(first, |tally, other| tally.and(other.join().expect("a playout panicked")))
    })
}

/// What's true of every run, with whatever follows a match caught up with this one, so that no run reads its overs again.
struct Start<'a> {
    position: &'a Position,
    game: Match,
    /// The pitch without what can't be seen of it, which the captains go by.
    visible: PitchSurface,
    captain: RulebookCaptain,
    wear: PitchWearTracker,
    current: Option<(Workload, Declaring)>,
}

impl<'a> Start<'a> {
    fn of(position: &'a Position) -> Start<'a> {
        let cast = &position.cast;
        let mut game = position.game.clone();
        let latest = game.inningses.pop().expect("a match being played out has started");
        let under_way = latest.status != InningsStatus::Complete;
        let declaring = under_way.then(|| Declaring::by_the_rule(&game, &latest.get_batting_team(cast)));
        // Evenings follow from the weather known now, which `at` has changed since the innings was told of them
        game.add_innings(latest);
        let mut captain = RulebookCaptain::judging(game.home.id, Difficulty::Normal, Difficulty::Normal);
        let mut wear = PitchWearTracker::new(&game.pitch);
        wear.footmarks(&game.inningses, cast);
        let current = declaring.map(|declaring| {
            captain.take_new_ball(cast, &game.inningses[game.inningses.len() - 1]);
            (Workload::of(cast, &game), declaring)
        });
        Start { position, visible: game.pitch.visible(), captain, wear, current, game }
    }

    /// `playOut`.
    fn play_out(&self, mut random: SplittableRandom) -> Tally {
        let mut run = Run {
            position: self.position,
            visible: &self.visible,
            game: self.game.clone(),
            calculator: InningsCalculator::new(over_calculator(&mut random)),
            captain: self.captain.clone(),
            wear: self.wear.clone(),
        };
        let mut current = self.current.clone();
        while !run.game.is_complete() {
            let (workload, declaring) = match &mut current {
                Some(current) if run.latest().status != InningsStatus::Complete => current,
                _ => {
                    current = Some(run.start_next_innings());
                    continue;
                }
            };
            run.bowl_over(workload, declaring);
        }
        let winner = run.game.result(&self.position.cast).and_then(|result| result.winner);
        let mut tally = match winner {
            None => Tally { level: 1, ..Tally::default() },
            Some(winner) if winner == run.game.home => Tally { won: 1, ..Tally::default() },
            Some(_) => Tally { lost: 1, ..Tally::default() },
        };
        for innings in &run.game.inningses {
            tally.runs += innings.get_runs() as i64;
            tally.wickets += innings.get_wickets() as i64;
            tally.balls += innings.overs.iter().map(|over| over.balls.len() as i64).sum::<i64>();
        }
        tally
    }
}

/// A run's generators, split in the order the Java splits them.
fn over_calculator(random: &mut SplittableRandom) -> OverCalculator {
    let ball_calculator = L32X64MixRandom::new(random.next_int() as i64);
    let fielding = Fielding::seeded(random.split());
    let umpiring = Umpiring::seeded(random.split());
    let delivering = Delivering::seeded(random.split());
    let strokeplay = Strokeplay::seeded(random.split());
    let knocks = Knocks::seeded(random.split());
    // Each salts it, so they share one draw and still draw apart
    let calls = random.next_int() as i64;
    OverCalculator {
        ball_calculator,
        fielding,
        umpiring,
        delivering,
        strokeplay,
        knocks,
        fumbling: Fumbling::for_match(calls),
        variations: Variations::seeded(random.split()),
        improvising: Improvising::seeded(random.split()),
        rare_laws: RareLaws::for_match(calls),
    }
}

/// One playing out of a match.
struct Run<'a> {
    position: &'a Position,
    visible: &'a PitchSurface,
    game: Match,
    calculator: InningsCalculator,
    captain: RulebookCaptain,
    wear: PitchWearTracker,
}

impl Run<'_> {
    fn latest(&self) -> &Innings {
        self.game.inningses.last().expect("a match being played out has started")
    }

    /// `nextInnings`, by the rules themselves: both sides are taken to be captained as they would.
    fn start_next_innings(&mut self) -> (Workload, Declaring) {
        let cast = &self.position.cast;
        let game = &self.game;
        let latest = self.latest();
        let follows_on = game.is_follow_on_available()
            && enforces_follow_on(&game.match_type, &follow_on_situation(cast, game, latest));
        let batting = if follows_on { &latest.batting_team } else { &latest.bowling_team };
        let bowling = game.as_it_stands(game.opponent_of(batting), cast).into_owned();
        let mut batting = game.as_it_stands(batting, cast).into_owned();
        let super_over = |team: &Team| {
            self.position.super_over.as_ref().map(|sides| &sides[(*team != game.home) as usize])
        };
        if let Some(side) = super_over(&batting) {
            // `SuperOver.lineUp`
            let rest: Vec<PlayerId> = batting.players.iter().copied().filter(|p| !side.batters.contains(p)).collect();
            batting.players = side.batters.iter().copied().chain(rest).collect();
        }
        let declaring = Declaring::by_the_rule(game, &batting);
        let forfeits = should_forfeit(game, &batting);
        let runs_to_win = game.is_final_innings_next().then(|| {
            if game.match_type.is_multi_day() {
                game.runs_for(&bowling) - game.runs_for(&batting) + 1
            } else {
                game.target()
            }
        });
        let mut injured = game.injured();
        for side in self.position.super_over.iter().flatten() {
            injured.add_all(&side.hurt);
        }
        let limits = super_over(&bowling).map(|side| side.have_bowled.clone());
        let substitutes = game.reserves_left(&bowling, cast);
        let mut innings = Innings::new(bowling, batting, game.match_type)
            .with_substitutes(substitutes)
            .offer_rollers()
            .coming_after(game);
        if let Some(barred) = limits {
            innings = innings.limited_to(SUPER_OVER_BATTERS, barred);
        }
        for hurt in injured.iter() {
            if innings.bowling_team.contains(hurt) {
                innings.injure(hurt);
            }
        }
        innings.set_runs_to_win(runs_to_win);
        innings.set_max_overs(game.max_overs_for_next_innings());
        if forfeits {
            innings.forfeit();
        }
        self.game.add_innings(innings);
        self.captain.start_innings();
        self.calculator.start_innings();
        (Workload::of(cast, &self.game), declaring)
    }

    /// The next over, or the rest of the one the match was left in.
    fn bowl_over(&mut self, workload: &Workload, declaring: &mut Declaring) {
        let cast = &self.position.cast;
        let game = &mut self.game;
        self.captain.roll_if_due(cast, game);
        let footmarks = self.wear.footmarks(&game.inningses, cast);
        let patches = self.wear.learnt_patches(&game.inningses, cast);
        let progress = game.progress();
        // Written out rather than asked of `MatchStage::of`, so that it doesn't borrow the innings being played
        let stage = MatchStage {
            progress,
            first_session: game.is_first_session_of_day(),
            workload,
            match_type: game.match_type,
            weather: game.weather_now(),
            pitch: self.visible,
            footmarks: &footmarks,
            patches: &patches,
            in_match: true,
            boundary: &self.position.game.ground.boundary,
            category: game.category,
            history: &self.position.game.fitness.history,
        };
        let (days, rolled) = (game.pitch_days(), game.rolled());
        let surface = &self.position.game.pitch;
        let pitch = PitchInPlay::new(surface, footmarks.clone(), progress, days, patches.clone(), rolled);
        let batting = &game.inningses[game.inningses.len() - 1].batting_team;
        let lead = game.lead_of(batting);
        let reserves = game.reserves_left(batting, cast);
        let setting = OverSetting {
            cast,
            pitch: &pitch,
            stage: &stage,
            ground: &self.position.game.ground,
            fitness: &self.position.game.fitness,
            reserves: &reserves,
        };
        let innings = game.inningses.last_mut().expect("an innings is being played");
        let before = innings.overs.len();
        if innings.part_over.is_some() {
            self.calculator.play_on(innings, &mut self.captain, &setting);
        } else {
            let bowler = self.captain.choose_bowler(cast, innings, &stage).expect("somebody can bowl the over");
            self.captain.instruct_batters(cast, innings, lead);
            self.calculator.calculate_next_over(innings, bowler, &mut self.captain, &setting);
        }
        // Otherwise the match would never end
        assert!(innings.overs.len() > before, "match {} has stopped going on", self.position.id);
        // The Java's innings asks as the over is added to it, and nothing comes between the two
        if self.latest().can_declare() && declaring.declares(cast, &self.game, &self.latest().overs) {
            self.game.inningses.last_mut().expect("an innings is being played").declare();
        }
        let game = &mut self.game;
        if game.match_type.is_multi_day() {
            let left = game.overs_available_to_latest_innings();
            game.inningses.last_mut().expect("an innings is being played").cut_short(left);
        }
        game.apply_rain();
    }
}
