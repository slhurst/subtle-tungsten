//! `RulebookCaptain` and its rules: `TossChooser`, `DeclarationRule`, `FollowOnRule`, `ForfeitureRule`, `NewBallRule`,
//! `RollerChooser`, `ReviewRule`, `SituationalBattingApproachChooser`, `BattingOrderCaptain`, `ConcussionReplacement`
//! and `UnderLights`.
//!
//! What the user alone does is left out, as are the reasons the rules give.

use super::climate::RainForecast;
use super::delivery::compensated_sum;
use super::fields;
use super::matches::{DayNight, Match};
use super::minds::{self, Call, Juncture, Led};
use super::scorebook::{Innings, NewBallCalls};
use super::types::*;
use super::workload::{BowlerChooser, MatchStage, Workload, SESSIONS_PER_DAY};
use crate::ball::clamp;
use crate::model::{Sky, OVERS_PER_TEST_BALL};

/// `career.model.Difficulty`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Difficulty {
    Easy,
    Normal,
    Hard,
}

/// `Match.CHANGEOVER_OVERS`.
const CHANGEOVER_OVERS: i32 = 2;

/// `RulebookCaptain`, as the simulator's: one who follows the innings, and decides for both sides, each as well as its
/// difficulty says. Whoever plays the match calls `start_innings` as each innings begins.
#[derive(Clone, Debug)]
pub struct RulebookCaptain {
    chooser: BowlerChooser,
    new_ball: NewBallFollowing,
    home: i64,
    /// The home side's, then the away side's.
    levels: [Difficulty; 2],
}

impl RulebookCaptain {
    /// `RulebookCaptain.followingTheInnings().judging(…)`.
    pub fn judging(home: i64, home_level: Difficulty, away_level: Difficulty) -> RulebookCaptain {
        RulebookCaptain {
            chooser: BowlerChooser::default(),
            new_ball: NewBallFollowing::default(),
            home,
            levels: [home_level, away_level],
        }
    }

    pub fn start_innings(&mut self) {
        self.chooser.start_innings();
        self.new_ball.start_innings();
    }

    fn level(&self, side: i64) -> Difficulty {
        self.levels[(side != self.home) as usize]
    }

    fn misses(&self, cast: &Cast, side: Led, call: Call, critical: bool, situation: i64) -> bool {
        misses(cast, self.level(side.id), side, call, critical, situation)
    }

    /// Whether the captain misses a call made on the innings as it stands.
    fn misses_in(&self, cast: &Cast, side: Led, call: Call, innings: &Innings, current: Option<&PartOver>) -> bool {
        if self.never_misses(side) {
            return false;
        }
        // Only a captain's own nerve is any the worse for the moment
        let critical = side.captain.is_some() && minds::is_critical(innings);
        self.misses(cast, side, call, critical, minds::situation(innings, current))
    }

    /// Whether there's nothing to work out, as the side's captain makes every call as the rules would.
    fn never_misses(&self, side: Led) -> bool {
        match self.level(side.id) {
            Difficulty::Hard => true,
            Difficulty::Normal => side.captain.is_none(),
            Difficulty::Easy => false,
        }
    }

    /// `chooseBowler`, or `None` if nobody at all can bowl, when the Java throws.
    pub fn choose_bowler(&mut self, cast: &Cast, innings: &Innings, stage: &MatchStage) -> Option<PlayerId> {
        let side = &innings.bowling_team;
        let ball_age = Some(self.take_new_ball(cast, innings).age);
        let most = innings.get_max_overs_per_bowler();
        let batters: Vec<PlayerId> = innings.batters_at_the_crease().collect();
        let chosen =
            self.chooser.choose(cast, side, &innings.overs, most, stage, &batters, &innings.cannot_bowl(), ball_age)?;
        if !self.misses_in(cast, side.into(), Call::Bowler, innings, None) {
            return Some(chosen);
        }
        let mut passed_over = innings.cannot_bowl().into_owned();
        passed_over.push(chosen);
        self.chooser.choose(cast, side, &innings.overs, most, stage, &batters, &passed_over, ball_age)
    }

    /// `instructBatters`.
    pub fn instruct_batters(&self, cast: &Cast, innings: &mut Innings, lead: i32) {
        let approach = choose_approach(innings, lead);
        let side = innings.get_batting_team(cast).into_owned();
        let told = if !self.misses_in(cast, (&side).into(), Call::Batting, innings, None) {
            approach
        } else if approach != Aggression::Neutral {
            Aggression::Neutral
        } else if innings.overs.len().is_multiple_of(2) {
            Aggression::Attack
        } else {
            Aggression::Defend
        };
        for &batter in &side.players {
            innings.set_aggression(batter, told);
        }
    }

    /// `setField`.
    pub fn set_field(&mut self, cast: &Cast, innings: &mut Innings, current: &PartOver, stage: &MatchStage) {
        let side = Led::from(&innings.bowling_team);
        let field = if self.misses_in(cast, side, Call::Field, innings, Some(current)) {
            fields::standard_field(cast, innings, current, stage)
        } else {
            let age = self.take_new_ball(cast, innings).age;
            fields::choose_field(cast, innings, current, stage, age)
        };
        innings.set_field(field, Some(current));
    }

    /// `nextBatter`: who comes in for the over a wicket has stopped, with somebody still to bat.
    pub fn next_batter(&self, cast: &Cast, innings: &Innings, stopped: &PartOver, workload: &Workload) -> PlayerId {
        next_batter(cast, innings, stopped, workload)
    }

    /// `replaceConcussed`, or `None` if nobody is waiting to be replaced or there's nobody to bring on.
    pub fn replace_concussed(
        &self,
        cast: &Cast,
        innings: &Innings,
        stopped: &PartOver,
        reserves: &[PlayerId],
    ) -> Option<PlayerId> {
        let side = innings.batting_side(Some(stopped), cast);
        like_for_like(cast, &side, stopped.awaiting_replacement()?, reserves)
    }

    /// `review`.
    pub fn review(
        &self,
        cast: &Cast,
        side: Led,
        doubt: i32,
        left: i32,
        last_wicket: bool,
        juncture: Juncture,
    ) -> bool {
        let reviews = reviews(doubt, left, last_wicket);
        // With none left, there's nothing to miss
        if left <= 0 {
            return reviews;
        }
        reviews != self.misses(cast, side, Call::Review, juncture.critical, juncture.situation)
    }

    /// `declare(Match, Team)`: the rule for the innings the side is about to start, with the match as it stands.
    pub fn declare(&self, m: &Match, batting: &Team) -> Declaring {
        let level = if self.never_misses(batting.into()) { Difficulty::Hard } else { self.level(batting.id) };
        Declaring::next_innings(level, m, batting)
    }

    /// `forfeits`, asked with the match as it stands before the innings is added to it.
    pub fn forfeits(&self, cast: &Cast, m: &Match, side: &Team) -> bool {
        if !should_forfeit(m, side) {
            return false;
        }
        let situation = minds::situation_after(side.id, m.opponent_of(side).id, 0, 0, 0);
        !self.misses(cast, side.into(), Call::Declaration, false, situation)
    }

    /// `batFirst`. The Java's match has an id, which seeds whether the call is missed: a fixture's own.
    pub fn bat_first(&self, cast: &Cast, m: &Match, side: &Team, match_id: i64) -> bool {
        let pitch = pitch_as_read(m.pitch.kind, &m.ground, side);
        bats_first(pitch, &m.weather, m.day_night) != self.misses(cast, side.into(), Call::Toss, false, match_id)
    }

    /// `chooseRoller`, for the match's latest innings.
    pub fn choose_roller(&self, cast: &Cast, m: &Match, latest: &Innings) -> Roller {
        let cracks = m.pitch.features.iter().filter(|f| f.kind == FeatureKind::Crack).count();
        let chosen = choose_roller(m.pitch.kind, cracks, m.progress(), m.inningses.len());
        let batting = Led::from(&*latest.get_batting_team(cast));
        if !self.misses_in(cast, batting, Call::Roller, latest, None) {
            chosen
        } else if chosen == Roller::Heavy {
            Roller::Light
        } else {
            Roller::Heavy
        }
    }

    /// `Captain.rollIfDue`.
    pub fn roll_if_due(&self, cast: &Cast, m: &mut Match) {
        if !m.is_roller_on_offer() {
            return;
        }
        let Some(latest) = m.get_latest_innings().filter(|i| i.get_roller_for_next_over().is_none()) else { return };
        let roller = self.choose_roller(cast, m, latest);
        let elapsed = m.overs_elapsed();
        if let Some(latest) = m.inningses.last_mut() {
            latest.roll(roller, elapsed);
        }
    }

    /// `followOn(…).enforce()`, for a match whose follow-on is available.
    pub fn follow_on(&self, cast: &Cast, m: &Match) -> bool {
        let Some(second) = m.get_latest_innings() else { return false };
        let enforces = enforces_follow_on(&m.match_type, &follow_on_situation(cast, m, second));
        let situation = minds::situation(second, None);
        enforces != self.misses(cast, (&second.bowling_team).into(), Call::FollowOn, false, situation)
    }

    /// `takeNewBall`: the ball for the next over, or the one in progress.
    pub fn take_new_ball(&mut self, cast: &Cast, innings: &Innings) -> BallInUse {
        let side = Led::from(&innings.bowling_team);
        let judgement = (!self.never_misses(side)).then(|| NewBallJudgement {
            level: self.level(side.id),
            side,
            batting: innings.batting_team.id,
            runs_to_win: innings.runs_to_win,
        });
        self.new_ball.ball_for(
            cast,
            &innings.match_type,
            &innings.overs,
            judgement.as_ref(),
            true,
            innings.new_ball_calls.as_ref(),
            innings.day_night.as_ref(),
        )
    }
}

fn misses(cast: &Cast, level: Difficulty, side: Led, call: Call, critical: bool, situation: i64) -> bool {
    match level {
        Difficulty::Normal => minds::lapses(cast, side, call, critical, situation),
        Difficulty::Easy => {
            minds::lapses(cast, side, call, critical, situation) || minds::eased_off(side, call, situation)
        }
        Difficulty::Hard => false,
    }
}

/// `ReviewRule.reviews`.
pub fn reviews(doubt: i32, left: i32, last_wicket: bool) -> bool {
    left > 0 && (last_wicket || doubt >= if left == 1 { 75 } else { 60 })
}

/// `TossChooser.pitchAsRead`.
pub fn pitch_as_read(pitch: PitchType, ground: &MatchGround, side: &Team) -> PitchType {
    let visiting = ground.home_team.is_some_and(|home| home != side.id);
    if visiting && pitch != PitchType::GreenSeamer {
        PitchType::Balanced
    } else {
        pitch
    }
}

/// `TossChooser.batsFirst`, which goes by no format.
pub fn bats_first(pitch: PitchType, weather: &MatchWeather, day_night: bool) -> bool {
    if pitch == PitchType::GreenSeamer {
        return false;
    }
    day_night || !(weather.dew || (pitch == PitchType::Balanced && weather.sky_on(1) == Sky::Overcast))
}

/// `RollerChooser.choose`. `innings` counts from 1.
pub fn choose_roller(pitch: PitchType, cracks: usize, progress: f64, innings: usize) -> Roller {
    if progress < 0.25 {
        return if pitch == PitchType::GreenSeamer { Roller::None } else { Roller::Light };
    }
    let breaking_up = progress >= 0.4 && cracks >= 2;
    if breaking_up && innings < 3 {
        Roller::Light
    } else {
        Roller::Heavy
    }
}

/// `ConcussionReplacement.likeForLike`: the first of the reserves least unlike the concussed player.
pub fn like_for_like(cast: &Cast, side: &Team, concussed: PlayerId, reserves: &[PlayerId]) -> Option<PlayerId> {
    const BOWLER_RATING: i32 = 50;
    const ANOTHER_JOB: i32 = 100;
    let keeper = side.keeper == Some(concussed);
    let out = &cast[concussed].ratings;
    reserves.iter().copied().min_by_key(|&reserve| {
        let coming = &cast[reserve].ratings;
        let mut unlike = (out.batting.overall - coming.batting.overall).abs()
            + (out.bowling.overall - coming.bowling.overall).abs();
        if keeper != coming.keeper {
            unlike += ANOTHER_JOB;
        }
        if out.bowling.overall >= BOWLER_RATING && out.bowling.style.is_spin() != coming.bowling.style.is_spin() {
            unlike += ANOTHER_JOB;
        }
        unlike
    })
}

// ---- UnderLights ----

const WAIT_FOR_LIGHTS: i32 = 12;
const LIGHTS_NIGHTWATCH_OVERS: i32 = 12;
const DECLARE_BEFORE_LIGHTS: i32 = 5;
const WORTHWHILE_EVENING: i32 = 12;

/// `UnderLights.eveningToBowlIn`.
pub fn evening_to_bowl_in(m: &Match, elapsed: i32) -> i32 {
    if !m.day_night {
        return 0;
    }
    let per_day = m.match_type.overs_per_day;
    // The stoppages can't move the start of an innings that begins now, so they're left out
    let from_now = DayNight { start_elapsed: elapsed, overs_per_day: per_day, stoppages: Vec::new() };
    if from_now.overs_until_lights(0) > DECLARE_BEFORE_LIGHTS {
        return 0;
    }
    let today = elapsed % per_day + CHANGEOVER_OVERS;
    let left = if today >= per_day { 0 } else { DayNight::overs_left_under_lights(today, per_day) };
    if left >= WORTHWHILE_EVENING {
        left
    } else {
        0
    }
}

// ---- NewBallRule ----

const OVERS_WITHOUT_A_WICKET: i32 = 6;
const TAIL_WICKETS_DOWN: i32 = 7;
const OLDEST_BALL: i32 = 100;
const SPIN_OVERS_WITHOUT_A_WICKET: usize = 12;
const HOLDING_WINDOW: usize = 6;
const SPIN_HOLDING_OVERS: i32 = 4;
const HOLDING_RUN_RATE: f64 = 2.5;

/// `NewBallRule.BallInUse`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct BallInUse {
    pub age: i32,
    pub earlier_balls: i32,
}

/// `RulebookCaptain.NewBallJudgement`. A side with none takes the ball by the rule.
#[derive(Clone, Copy, Debug)]
struct NewBallJudgement {
    level: Difficulty,
    side: Led,
    batting: i64,
    runs_to_win: Option<i32>,
}

/// `NewBallRule.Following`. It goes by one judgement and the same calls of the user's for the whole of an innings, which
/// is all one ever has here, as the user makes no more of them once a match is played on by the computer.
#[derive(Clone, Debug, Default)]
pub struct NewBallFollowing {
    counted: usize,
    taken_after: i32,
    earlier_balls: i32,
    wickets: i32,
    runs: i32,
    last_wicket_over: i32,
}

impl NewBallFollowing {
    pub fn start_innings(&mut self) {
        *self = NewBallFollowing::default();
    }

    /// `NewBallRule.ballFor(MatchType, List)`: the rule's own call, by the wickets alone and with no evenings.
    pub fn by_the_rule(&mut self, cast: &Cast, match_type: &MatchType, overs: &[Over]) -> BallInUse {
        self.ball_for(cast, match_type, overs, None, false, None, None)
    }

    #[allow(clippy::too_many_arguments)]
    fn ball_for(
        &mut self,
        cast: &Cast,
        match_type: &MatchType,
        overs: &[Over],
        judgement: Option<&NewBallJudgement>,
        wear_counts: bool,
        calls: Option<&NewBallCalls>,
        day_night: Option<&DayNight>,
    ) -> BallInUse {
        if !match_type.is_multi_day() {
            return BallInUse { age: match_type.ball_age(overs.len() as i32), earlier_balls: 0 };
        }
        if overs.len() < self.counted {
            self.start_innings();
        }
        while self.counted < overs.len() {
            self.counted += 1;
            let bowled = &overs[..self.counted];
            let called = calls.filter(|calls| self.counted as i32 <= calls.through);
            self.count(cast, match_type, bowled, judgement, wear_counts, called, day_night);
        }
        BallInUse { age: self.counted as i32 - self.taken_after, earlier_balls: self.earlier_balls }
    }

    #[allow(clippy::too_many_arguments)]
    fn count(
        &mut self,
        cast: &Cast,
        match_type: &MatchType,
        overs: &[Over],
        judgement: Option<&NewBallJudgement>,
        wear_counts: bool,
        called: Option<&NewBallCalls>,
        day_night: Option<&DayNight>,
    ) {
        let bowled = overs.len() as i32;
        for ball in &overs[overs.len() - 1].balls {
            self.runs += ball.runs;
            if ball.wicket {
                self.wickets += 1;
                if bowler_credit(ball) {
                    self.last_wicket_over = bowled;
                }
            }
        }
        if let Some(calls) = called {
            // The side's own call, which it may make whenever it chooses, as the Laws allow once one is due
            if calls.taken_after.contains(&bowled) {
                self.taken_after = bowled;
                self.earlier_balls += 1;
            }
            return;
        }
        let age = bowled - self.taken_after;
        if age < OVERS_PER_TEST_BALL {
            return;
        }
        let mut takes = self.takes(cast, overs, age, wear_counts, day_night);
        if let Some(j) = judgement.filter(|_| age < OLDEST_BALL) {
            let critical = j.side.captain.is_some()
                && minds::critical(match_type, overs, self.runs, self.wickets, j.runs_to_win, 0);
            let situation = minds::situation_after(j.batting, j.side.id, overs.len(), self.runs, self.wickets);
            takes ^= misses(cast, j.level, j.side, Call::NewBall, critical, situation);
        }
        if takes {
            self.taken_after = bowled;
            self.earlier_balls += 1;
        }
    }

    /// `NewBallRule.takes`, of a new ball that's due.
    fn takes(
        &self,
        cast: &Cast,
        overs: &[Over],
        age: i32,
        wear_counts: bool,
        day_night: Option<&DayNight>,
    ) -> bool {
        let bowled = overs.len() as i32;
        if self.wickets >= TAIL_WICKETS_DOWN || age >= OLDEST_BALL {
            return true;
        }
        if let Some(evenings) = day_night {
            let until = evenings.overs_until_lights(bowled);
            if until <= WAIT_FOR_LIGHTS {
                return until == 0;
            }
        }
        let still_working = self.last_wicket_over > 0 && bowled - self.last_wicket_over < OVERS_WITHOUT_A_WICKET;
        !still_working && !(wear_counts && spinners_on_top(cast, overs))
    }
}

/// `NewBallRule.spinnersOnTop`.
fn spinners_on_top(cast: &Cast, overs: &[Over]) -> bool {
    let mut spin_overs = 0;
    let mut spin_runs = 0;
    for (ago, over) in overs.iter().rev().take(SPIN_OVERS_WITHOUT_A_WICKET).enumerate() {
        if !cast[over.bowler].style().is_spin() {
            continue;
        }
        if over.balls.iter().any(|b| b.wicket && bowler_credit(b)) {
            return true;
        }
        if ago < HOLDING_WINDOW {
            spin_overs += 1;
            spin_runs += over.balls.iter().map(|b| b.runs).sum::<i32>();
        }
    }
    spin_overs >= SPIN_HOLDING_OVERS && spin_runs as f64 <= HOLDING_RUN_RATE * spin_overs as f64
}

fn bowler_credit(ball: &BallResult) -> bool {
    ball.wicket_type.is_none_or(|kind| kind.bowler_credit())
}

// ---- DeclarationRule and ForfeitureRule ----

// `DeclarationRule.Thresholds`, which are the same for a Test and a four-day match but for the chase's
const FRESH_PITCH_TOTAL: f64 = 650.0;
const TOTAL_FALL: f64 = 400.0;
const LOWEST_TOTAL: f64 = 400.0;
const LEAD_TO_DECLARE_SECOND: i32 = 150;
const OVERS_TO_FORCE_A_RESULT: i32 = 180;
const COMPETITIVE_TOTAL: i32 = 300;
const SAFE_TARGET: f64 = 450.0;
const OVERS_TO_BOWL_A_SIDE_OUT: i32 = 20;
const EVENING_TOTAL: f64 = 0.75;
const EVENING_LEAD: f64 = 0.9;
const LAST_PAIR: i32 = 9;
const LAST_PAIR_TOTAL: i32 = 250;

/// `DeclarationRule.Situation`.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct DeclarationSituation {
    /// Counting from 1.
    pub innings_of_match: usize,
    pub innings_runs: i32,
    pub lead: i32,
    pub overs_left: i32,
    pub progress: f64,
    pub wickets: i32,
    pub evening: i32,
}

/// `DeclarationRule.shouldDeclare`.
pub fn should_declare(match_type: &MatchType, s: &DeclarationSituation) -> bool {
    let big_total = LOWEST_TOTAL.max(FRESH_PITCH_TOTAL - TOTAL_FALL * s.progress);
    if s.evening > 0 && worth_an_evening(match_type, s, big_total) {
        return true;
    }
    let enough = s.innings_runs as f64 >= big_total;
    let short_of_time = s.overs_left <= OVERS_TO_FORCE_A_RESULT && s.overs_left >= OVERS_TO_BOWL_A_SIDE_OUT;
    match s.innings_of_match {
        1 => enough || (short_of_time && s.innings_runs >= COMPETITIVE_TOTAL),
        2 => s.lead >= LEAD_TO_DECLARE_SECOND && (enough || short_of_time),
        3 => {
            s.overs_left >= OVERS_TO_BOWL_A_SIDE_OUT
                && s.lead as f64 >= lead_to_declare(match_type, s.overs_left as f64, s.progress)
        }
        // The side batting last is chasing a target, so it can't declare
        _ => false,
    }
}

fn worth_an_evening(match_type: &MatchType, s: &DeclarationSituation, big_total: f64) -> bool {
    let enough = s.innings_runs as f64 >= EVENING_TOTAL * big_total;
    let last_pair = s.wickets >= LAST_PAIR && s.innings_runs >= LAST_PAIR_TOTAL;
    match s.innings_of_match {
        1 => enough || last_pair,
        2 => {
            (s.lead as f64 >= LEAD_TO_DECLARE_SECOND as f64 * EVENING_LEAD && enough) || (last_pair && s.lead >= 0)
        }
        3 => {
            s.overs_left >= OVERS_TO_BOWL_A_SIDE_OUT
                && s.lead as f64 >= EVENING_LEAD * lead_to_declare(match_type, s.overs_left as f64, s.progress)
        }
        _ => false,
    }
}

/// `DeclarationRule.leadToDeclare`.
pub fn lead_to_declare(match_type: &MatchType, overs_left: f64, progress: f64) -> f64 {
    let (unchaseable_rate, rate_fall) = if *match_type == MatchType::FOUR_DAY { (5.0, 0.5) } else { (4.5, 1.0) };
    SAFE_TARGET.min(overs_left * (unchaseable_rate - rate_fall * progress))
}

/// `ForfeitureRule.shouldForfeit`.
pub fn should_forfeit(m: &Match, side: &Team) -> bool {
    if m.inningses.len() != 2 || !m.can_forfeit(side) {
        return false;
    }
    should_declare(
        &m.match_type,
        &DeclarationSituation {
            innings_of_match: 3,
            innings_runs: 0,
            lead: m.lead_of(side),
            overs_left: m.max_overs_for_next_innings(),
            progress: m.progress(),
            wickets: 0,
            evening: evening_to_bowl_in(m, m.overs_elapsed()),
        },
    )
}

/// What `RulebookCaptain.declare(Match, Team)` returns: whether the side batting declares after each over of the innings
/// it was made for, by `DeclarationRule.forNextInnings` and by whether its captain misses the call.
#[derive(Clone, Debug)]
pub struct Declaring {
    /// `None` in a match where each side bats once, whose innings are never declared.
    rule: Option<NextInnings>,
    /// `Hard` for a side that never misses, whoever it is that says so.
    level: Difficulty,
    batting: Led,
    bowling: i64,
}

/// `DeclarationRule.forNextInnings`.
#[derive(Clone, Debug)]
struct NextInnings {
    innings_of_match: usize,
    lead_before: i32,
    opening_penalties: i32,
    elapsed_before: i32,
    overs_left_before: i32,
    scheduled: f64,
    /// Those a short side is without, who are as good as out.
    missing: i32,
    counted: usize,
    runs: i32,
    wickets: i32,
}

impl Declaring {
    /// `DeclarationRule.forNextInnings`: the rule alone, for a side that never misses when to.
    pub fn by_the_rule(m: &Match, batting: &Team) -> Declaring {
        Declaring::next_innings(Difficulty::Hard, m, batting)
    }

    fn next_innings(level: Difficulty, m: &Match, batting: &Team) -> Declaring {
        let bowling = m.opponent_of(batting);
        let rule = (m.match_type.max_inningses_per_team >= 2).then(|| {
            let elapsed_before = m.overs_elapsed();
            let overs_left_before = m.max_overs_for_next_innings();
            NextInnings {
                innings_of_match: m.inningses.len() + 1,
                lead_before: m.runs_for(batting) - m.runs_for(bowling),
                opening_penalties: m.penalties_owed_to(batting),
                elapsed_before,
                overs_left_before,
                scheduled: (elapsed_before + overs_left_before) as f64,
                missing: Team::FULL as i32 - batting.players.len() as i32,
                counted: 0,
                runs: 0,
                wickets: 0,
            }
        });
        Declaring { rule, level, batting: batting.into(), bowling: bowling.id }
    }

    /// Whether to declare after the last of these overs, all those of the innings. The Java asks only while the
    /// innings `can_declare`, which is for the caller to check.
    pub fn declares(&mut self, cast: &Cast, m: &Match, overs: &[Over]) -> bool {
        let Some(rule) = &mut self.rule else { return false };
        for ball in overs[rule.counted..].iter().flat_map(|o| &o.balls) {
            rule.runs += ball.runs;
            rule.wickets += ball.wicket as i32;
        }
        rule.counted = overs.len();
        let runs = rule.opening_penalties + rule.runs;
        let elapsed = Stoppage::elapsed_after(&m.weather.stoppages, rule.elapsed_before, overs.len() as i32);
        let situation = DeclarationSituation {
            innings_of_match: rule.innings_of_match,
            innings_runs: runs,
            lead: rule.lead_before + runs,
            overs_left: rule.overs_left_before - (elapsed - rule.elapsed_before),
            progress: elapsed as f64 / rule.scheduled,
            wickets: rule.wickets + rule.missing,
            evening: evening_to_bowl_in(m, elapsed),
        };
        if !should_declare(&m.match_type, &situation) {
            return false;
        }
        if self.level == Difficulty::Hard {
            return true;
        }
        // Seeded without any penalty runs the innings opened with, as the Java adds up only the balls
        let seed = minds::situation_after(self.batting.id, self.bowling, overs.len(), rule.runs, rule.wickets);
        !misses(cast, self.level, self.batting, Call::Declaration, minds::is_collapsing(overs), seed)
    }
}

// ---- FollowOnRule ----

/// `FollowOnRule.Situation`, less the overs in the field, which only its reasons go by.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct FollowOnSituation {
    pub lead: i32,
    pub overs_left: i32,
    pub overs_to_rain: f64,
    pub progress: f64,
    pub tiredness: f64,
    pub edge: f64,
    pub pitch: PitchType,
}

const OVERS_IN_HAND: f64 = 15.0;
const SCORING_RATE: f64 = 3.7;
/// How many bowlers do most of a side's bowling.
const ATTACK: usize = 5;
/// How many batters are judged against them.
const BATTERS: usize = 6;

/// An `IntStream`'s average, or 0 of nobody.
fn average(ratings: impl ExactSizeIterator<Item = i32>) -> f64 {
    match ratings.len() {
        0 => 0.0,
        count => ratings.sum::<i32>() as f64 / count as f64,
    }
}

/// `FollowOnRule.situationOf`, of a match whose latest innings is `second`.
pub fn follow_on_situation(cast: &Cast, m: &Match, second: &Innings) -> FollowOnSituation {
    let ahead = m.as_it_stands(&second.bowling_team, cast);
    let batted = second.get_batting_team(cast);
    let behind = m.as_it_stands(&batted, cast);
    let hurt = m.injured();
    let bowling_rating = |p: PlayerId| cast[p].ratings.bowling.overall;
    let mut attack: Vec<PlayerId> =
        ahead.players.iter().copied().filter(|&p| Some(p) != ahead.keeper && !hurt.contains(p)).collect();
    // Stable, as the Java's is, so that of bowlers rated alike the first in the side are the attack
    attack.sort_by_key(|&p| std::cmp::Reverse(bowling_rating(p)));
    attack.truncate(ATTACK);
    let workload = Workload::before(cast, m, m.inningses.len(), &ahead);
    let tiredness = if attack.is_empty() {
        0.0
    } else {
        compensated_sum(attack.iter().map(|p| workload.carried[p.0 as usize].total())) / attack.len() as f64
    };
    let mut batters: Vec<i32> = behind.players.iter().map(|&p| cast[p].ratings.batting.overall).collect();
    batters.sort_unstable_by_key(|&rating| std::cmp::Reverse(rating));
    batters.truncate(BATTERS);
    FollowOnSituation {
        lead: m.lead_of(&ahead),
        overs_left: m.max_overs_for_next_innings(),
        overs_to_rain: overs_to_rain(m),
        progress: m.progress(),
        tiredness,
        edge: average(attack.iter().map(|&p| bowling_rating(p))) - average(batters.iter().copied()),
        pitch: m.pitch.kind,
    }
}

fn overs_to_rain(m: &Match) -> f64 {
    let per_day = m.match_type.overs_per_day;
    let mut left = m.max_overs_for_next_innings() as f64;
    let mut lost = 0.0;
    let mut day = m.match_type.days;
    while left > 0.0 && day > 0 {
        let expected = RainForecast::expected_loss(m.weather.sky_on(day), per_day, m.weather.bad_light);
        lost += expected * (left / per_day as f64).min(1.0);
        left -= per_day as f64;
        day -= 1;
    }
    lost
}

/// `FollowOnRule.judge(MatchType, Situation).enforce()`.
pub fn enforces_follow_on(match_type: &MatchType, s: &FollowOnSituation) -> bool {
    let overs_left = s.overs_left as f64 - s.overs_to_rain;
    let runs_wanted = (lead_to_declare(match_type, overs_left, s.progress) - s.lead as f64).max(0.0);
    let to_bowl_out = clamp(90.0 - s.edge, 75.0, 110.0);
    let spare = overs_left - runs_wanted / SCORING_RATE - CHANGEOVER_OVERS as f64 - to_bowl_out;
    if spare < OVERS_IN_HAND {
        return true;
    }
    let comfortable_lead = if *match_type == MatchType::FOUR_DAY { 240 } else { 260 };
    let pitch = match s.pitch {
        PitchType::Balanced => -0.1,
        PitchType::GreenSeamer => 0.0,
        PitchType::Dustbowl => -0.3,
        PitchType::Road => 0.4,
    };
    let points = [
        ((s.lead - comfortable_lead) as f64 / 80.0).max(-1.0),
        clamp(0.7 - s.tiredness, -1.0, 1.0),
        pitch,
        clamp((s.edge - 5.0) / 20.0, -0.3, 0.3),
    ];
    compensated_sum(points.into_iter()) >= 0.0
}

// ---- SituationalBattingApproachChooser ----

const BEHIND: f64 = 1.2;
const LIMITED_OVERS_BEHIND: f64 = 1.6;
const OUT_OF_REACH: f64 = 1.5;
const FULL_REACH: f64 = 2.0;
const WICKETS_FOR_FULL_REACH: i32 = 8;
const AHEAD: f64 = 0.75;
const WICKETS_TO_CHASE: i32 = 5;
const TAIL: i32 = 3;
const OVERS_TO_WIN_IN: f64 = 50.0;
const SHORT_INNINGS_BALLS: i32 = 72;

/// `SituationalBattingApproachChooser.choose`.
pub fn choose_approach(innings: &Innings, lead: i32) -> Aggression {
    let match_type = &innings.match_type;
    let wickets_in_hand = innings.get_wickets_to_lose() - innings.get_wickets();
    // A super over has two wickets to lose and a ball for each, so there's no tail to protect
    let tail = if *match_type == MatchType::SUPER_OVER { 0 } else { TAIL };
    let overs_left = innings.get_max_overs() - innings.overs.len() as i32;
    if let Some(runs_to_win) = innings.runs_to_win {
        let share = (runs_to_win - innings.get_runs()) as f64 / overs_left.max(1) as f64 / par_rate(match_type);
        if match_type.is_multi_day() {
            return if is_saving_the_match(share, wickets_in_hand) {
                Aggression::Defend
            } else if share > BEHIND {
                Aggression::Attack
            } else {
                Aggression::Neutral
            };
        }
        if share > LIMITED_OVERS_BEHIND {
            return Aggression::Attack;
        }
        if share < AHEAD {
            return if wickets_in_hand <= tail { Aggression::Defend } else { Aggression::Neutral };
        }
    }
    if match_type.is_multi_day() {
        let to_win = OVERS_TO_WIN_IN + (-lead).max(0) as f64 / par_rate(match_type);
        return if (overs_left as f64) < to_win { Aggression::Defend } else { Aggression::Neutral };
    }
    if match_type.max_balls() <= SHORT_INNINGS_BALLS && wickets_in_hand > tail {
        return Aggression::Attack;
    }
    match innings.phase() {
        Phase::DeathOvers => return Aggression::Attack,
        Phase::Powerplay if match_type.tempo == Tempo::Twenty20 && innings.get_wickets() == 0 => {
            return Aggression::Attack;
        }
        _ => {}
    }
    if wickets_in_hand <= TAIL {
        Aggression::Defend
    } else {
        Aggression::Neutral
    }
}

fn is_saving_the_match(share: f64, wickets_in_hand: i32) -> bool {
    let most_spare = WICKETS_FOR_FULL_REACH - WICKETS_TO_CHASE;
    let spare = (wickets_in_hand - WICKETS_TO_CHASE).clamp(0, most_spare);
    let reach = OUT_OF_REACH + (FULL_REACH - OUT_OF_REACH) * spare as f64 / most_spare as f64;
    share > reach
        || (share > BEHIND && wickets_in_hand < WICKETS_TO_CHASE)
        || (share > AHEAD && wickets_in_hand <= TAIL)
}

fn par_rate(match_type: &MatchType) -> f64 {
    let six_ball_overs = match match_type.tempo {
        Tempo::Long => 3.0,
        Tempo::OneDay => 5.5,
        Tempo::Twenty20 => 7.5,
    };
    six_ball_overs * match_type.balls_per_over as f64 / 6.0
}

// ---- BattingOrderCaptain ----

const NIGHTWATCH_OVERS: i32 = 8;
const SPECIALIST_RATING: i32 = 60;
const NIGHTWATCHMAN_DEFENCE: i32 = 30;
const POWER_TO_PROMOTE: i32 = 5;
const MOST_RATING_GIVEN_UP: i32 = 20;

/// `BattingOrderCaptain.nextBatter`.
fn next_batter(cast: &Cast, innings: &Innings, stopped: &PartOver, workload: &Workload) -> PlayerId {
    let waiting = innings.yet_to_bat_in(stopped, cast);
    if is_nearly_stumps(innings, stopped, workload) {
        nightwatchman(cast, innings, stopped, &waiting)
    } else if needs_runs_quickly(innings, stopped) {
        hitter(cast, &waiting)
    } else {
        waiting[0]
    }
}

fn is_nearly_stumps(innings: &Innings, stopped: &PartOver, workload: &Workload) -> bool {
    let match_type = &innings.match_type;
    let overs_per_day = workload.overs_per_session * SESSIONS_PER_DAY;
    if !match_type.is_multi_day() || overs_per_day == 0 {
        return false;
    }
    let elapsed = workload.elapsed_after(innings.overs.len() as i32);
    let left_today = overs_per_day - elapsed % overs_per_day;
    let watch = if innings.day_night.is_none() { NIGHTWATCH_OVERS } else { LIGHTS_NIGHTWATCH_OVERS };
    let last_ball_of_day = left_today == 1 && stopped.legal_balls() == match_type.balls_per_over;
    elapsed / overs_per_day < match_type.days - 1 && left_today <= watch && !last_ball_of_day
}

/// The first of the players with the most of something, as a Java stream's `max` finds.
fn first_most(players: impl Iterator<Item = PlayerId>, rating: impl Fn(PlayerId) -> i32) -> Option<PlayerId> {
    players.min_by_key(|&p| std::cmp::Reverse(rating(p)))
}

fn nightwatchman(cast: &Cast, innings: &Innings, stopped: &PartOver, waiting: &[PlayerId]) -> PlayerId {
    let specialist = |p: PlayerId| cast[p].ratings.batting.overall >= SPECIALIST_RATING;
    let defence = |p: PlayerId| cast[p].ratings.batting.defensive;
    let next = waiting[0];
    let survivor = stopped.striker.or(stopped.non_striker);
    if !specialist(next) || !survivor.is_some_and(specialist) {
        return next;
    }
    let keeper = innings.get_batting_team(cast).keeper;
    let watchmen = waiting
        .iter()
        .copied()
        .filter(|&p| !specialist(p) && Some(p) != keeper && defence(p) >= NIGHTWATCHMAN_DEFENCE);
    first_most(watchmen, defence).unwrap_or(next)
}

fn needs_runs_quickly(innings: &Innings, stopped: &PartOver) -> bool {
    let match_type = &innings.match_type;
    if innings.phase() == Phase::DeathOvers {
        return true;
    }
    let Some(runs_to_win) = innings.runs_to_win else { return false };
    // Without any penalty runs the side began with, as the Java adds up only the balls
    let (mut runs, mut wickets) = (0, 0);
    for ball in innings.overs.iter().flat_map(|o| &o.balls).chain(&stopped.balls) {
        runs += ball.runs;
        wickets += ball.wicket as i32;
    }
    let overs_left = innings.get_max_overs() as i64 - innings.overs.len() as i64;
    let balls_left = overs_left * match_type.balls_per_over as i64 - stopped.legal_balls() as i64;
    let share = (runs_to_win - runs) as f64 * match_type.balls_per_over as f64
        / balls_left.max(1) as f64
        / par_rate(match_type);
    if share <= BEHIND {
        return false;
    }
    !match_type.is_multi_day() || !is_saving_the_match(share, innings.get_wickets_to_lose() - wickets)
}

fn hitter(cast: &Cast, waiting: &[PlayerId]) -> PlayerId {
    let batting = |p: PlayerId| &cast[p].ratings.batting;
    let next = batting(waiting[0]);
    let hitters = waiting.iter().copied().filter(|&p| {
        let b = batting(p);
        b.power > b.overall
            && b.power >= next.power + POWER_TO_PROMOTE
            && b.overall >= next.overall - MOST_RATING_GIVEN_UP
    });
    first_most(hitters, |p| batting(p).power).unwrap_or(waiting[0])
}
