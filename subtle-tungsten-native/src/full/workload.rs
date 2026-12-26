//! `Workload`, `MatchStage`, `BasedOnPreviousSpellBowlerChooser`, `BowlerStrengths`, `BallChanges` and
//! `PartnershipTally`.
//!
//! What follows an innings from over to over here (each `Following`) doesn't recognise its innings, as the Java does by
//! identity: whoever plays the match calls `start_innings` as each one begins.

use super::bowling::{Breeze, TargetChooser, WideLines};
use super::captain::NewBallFollowing;
use super::delivery::pink_ball_light_rating;
use super::matches::Match;
use super::minds;
use super::types::*;
use crate::ball::{self, clamp};
use crate::java_random::{JavaRandom, SplittableRandom};
use crate::model::{Batting, Bowling, Style};

/// `Interval.Kind.values().length`: lunch, tea and stumps.
pub const SESSIONS_PER_DAY: i32 = 3;

const RECOVERY_PER_OVER: f64 = 0.4;
const OVERS_RESTED_PER_BREAK: f64 = 10.0;
const WORKLOAD_WEIGHT: f64 = 0.06;
const OVERNIGHT_CARRY: f64 = 0.6;
/// `Workload.FRESH`.
const FRESH: f64 = 1.8;
const RATING_PER_TIREDNESS: f64 = 6.0;
const STAMINA_POINTS: f64 = 32.0;

/// The sums of a Java `DoubleStream`, which are compensated, and so differ in the last place from adding up.
#[derive(Clone, Copy, Default)]
pub(crate) struct StreamSum {
    sum: f64,
    compensation: f64,
}

impl StreamSum {
    pub(crate) fn of(values: impl IntoIterator<Item = f64>) -> f64 {
        let mut total = StreamSum::default();
        for value in values {
            let tmp = value - total.compensation;
            let velvel = total.sum + tmp;
            total.compensation = (velvel - total.sum) - tmp;
            total.sum = velvel;
        }
        total.sum - total.compensation
    }
}

/// `Workload.Tiredness`.
#[derive(Clone, Copy, Debug, Default, PartialEq)]
pub struct Tiredness {
    pub spell: f64,
    pub workload: f64,
}

impl Tiredness {
    /// `Tiredness.FRESH`.
    pub const FRESH: Tiredness = Tiredness { spell: 0.0, workload: 0.0 };

    pub fn total(&self) -> f64 {
        self.spell + WORKLOAD_WEIGHT * self.workload
    }

    fn bowled(self, effort: f64) -> Tiredness {
        Tiredness { spell: self.spell + effort, workload: self.workload + effort }
    }

    fn rested(self, overs: f64) -> Tiredness {
        Tiredness { spell: (self.spell - overs * RECOVERY_PER_OVER).max(0.0), workload: self.workload }
    }

    fn overnight(self) -> Tiredness {
        Tiredness { spell: 0.0, workload: self.workload * OVERNIGHT_CARRY }
    }

    /// `Workload.after`.
    fn after(self, effort: f64, elapsed: i32, overs_per_session: i32) -> Tiredness {
        let after = if effort > 0.0 { self.bowled(effort) } else { self.rested(1.0) };
        if overs_per_session == 0 || elapsed % overs_per_session != 0 {
            return after;
        }
        if elapsed % (overs_per_session * SESSIONS_PER_DAY) == 0 {
            after.overnight()
        } else {
            after.rested(OVERS_RESTED_PER_BREAK)
        }
    }
}

/// `Workload.effort(BowlingStyle)`.
pub fn effort(style: Style) -> f64 {
    match style {
        Style::Fast => 1.0,
        Style::FastMedium => 0.95,
        Style::MediumFast => 0.9,
        Style::Medium => 0.85,
        Style::FingerSpin | Style::WristSpin => 0.6,
    }
}

fn stamina_factor(bowling: &Bowling) -> f64 {
    clamp(1.0 - (bowling.stamina - bowling.overall) as f64 / STAMINA_POINTS, 0.5, 1.5)
}

/// `Workload.effort(Player)`.
fn effort_of(bowling: &Bowling) -> f64 {
    effort(bowling.style) * stamina_factor(bowling)
}

fn in_the_breeze(style: Style, effort: f64, breeze: &Breeze) -> f64 {
    if breeze.none() {
        effort
    } else {
        effort * breeze.effort(style)
    }
}

/// `Workload.ratingCost(double)`.
pub fn rating_cost(tiredness: f64) -> f64 {
    (tiredness - FRESH).max(0.0) * RATING_PER_TIREDNESS
}

/// `Workload`.
#[derive(Clone, Debug, PartialEq)]
pub struct Workload {
    /// By player id, how tired each was as the innings began. Anyone past its end was fresh.
    pub carried: Vec<Tiredness>,
    pub start_elapsed: i32,
    /// 0 if there are no breaks.
    pub overs_per_session: i32,
    pub stoppages: Vec<Stoppage>,
    pub weather: MatchWeather,
}

impl Workload {
    /// `Workload.of(Match)`, of the side bowling in the match's latest innings.
    pub fn of(cast: &Cast, m: &Match) -> Workload {
        match m.inningses.last() {
            Some(latest) => Workload::before(cast, m, m.inningses.len() - 1, &latest.bowling_team),
            None => {
                let overs_per_session = m.overs_per_session();
                let carried = (0..cast.players.len()).map(|p| brought(m, p)).collect();
                Workload {
                    carried,
                    start_elapsed: 0,
                    overs_per_session,
                    stoppages: Vec::new(),
                    weather: m.weather.clone(),
                }
            }
        }
    }

    /// As `of`, for the innings at `index` with this side bowling, which needn't have been added to the match yet.
    pub fn before(cast: &Cast, m: &Match, index: usize, fielding: &Team) -> Workload {
        let overs_per_session = m.overs_per_session();
        let stoppages = if m.match_type.is_multi_day() { m.weather.stoppages.clone() } else { Vec::new() };
        let mut carried = vec![Tiredness::FRESH; cast.players.len()];
        for &p in &fielding.players {
            carried[p.0 as usize] = brought(m, p.0 as usize);
        }
        let mut elapsed = 0;
        let rest_until = |carried: &mut [Tiredness], from: i32, to: i32| {
            for elapsed in from + 1..=to {
                for &p in &fielding.players {
                    let t = &mut carried[p.0 as usize];
                    *t = t.after(0.0, elapsed, overs_per_session);
                }
            }
            from.max(to)
        };
        for (i, innings) in m.inningses[..index].iter().enumerate() {
            elapsed = rest_until(&mut carried, elapsed, m.overs_elapsed_before(i));
            let bowling = innings.bowling_team == *fielding;
            for (n, over) in innings.overs.iter().enumerate() {
                let breeze = breeze(&m.weather, overs_per_session, elapsed, n);
                elapsed += 1;
                for &p in &fielding.players {
                    let effort = if bowling && p == over.bowler {
                        let bowler = &cast[p].ratings.bowling;
                        in_the_breeze(bowler.style, effort_of(bowler), &breeze)
                    } else {
                        0.0
                    };
                    let t = &mut carried[p.0 as usize];
                    *t = t.after(effort, elapsed, overs_per_session);
                }
                elapsed = rest_until(&mut carried, elapsed, Stoppage::play_resumes(&stoppages, elapsed));
            }
        }
        let start_elapsed = m.overs_elapsed_before(index);
        rest_until(&mut carried, elapsed, start_elapsed);
        Workload { carried, start_elapsed, overs_per_session, stoppages, weather: m.weather.clone() }
    }

    fn carried(&self, player: PlayerId) -> Tiredness {
        self.carried.get(player.0 as usize).copied().unwrap_or(Tiredness::FRESH)
    }

    /// `Workload.tiredness(Player, List)`.
    pub fn tiredness(&self, cast: &Cast, bowler: PlayerId, overs: &[Over]) -> Tiredness {
        let mut following = Following::default();
        following.catch_up(cast, self, &[bowler], overs);
        following.tiredness(bowler)
    }

    pub fn elapsed_after(&self, overs_bowled: i32) -> i32 {
        Stoppage::elapsed_after(&self.stoppages, self.start_elapsed, overs_bowled)
    }

    pub fn overs_before_latest_break(&self, overs_bowled: i32) -> i32 {
        if self.overs_per_session == 0 {
            return 0;
        }
        let mut elapsed = self.start_elapsed;
        let mut latest = 0;
        let mut over = 0;
        while over < overs_bowled {
            let quiet = (overs_bowled - over).min(Stoppage::quiet_overs(&self.stoppages, elapsed));
            if quiet > 0 {
                let last_session_end = (elapsed + quiet) / self.overs_per_session * self.overs_per_session;
                if last_session_end > elapsed {
                    latest = over + last_session_end - elapsed;
                }
                elapsed += quiet;
                over += quiet;
            } else {
                let resumes = Stoppage::play_resumes(&self.stoppages, elapsed + 1);
                over += 1;
                if resumes > elapsed + 1 || resumes / self.overs_per_session > elapsed / self.overs_per_session {
                    latest = over;
                }
                elapsed = resumes;
            }
        }
        latest
    }
}

/// How tired the player was as the match began.
fn brought(m: &Match, player: usize) -> Tiredness {
    match m.fitness.carried.get(player) {
        Some(&carried) if carried > 0.0 => Tiredness { spell: 0.0, workload: carried },
        _ => Tiredness::FRESH,
    }
}

/// `Workload.breeze`: the wind as the bowler of an over felt it.
fn breeze(weather: &MatchWeather, overs_per_session: i32, elapsed: i32, over: usize) -> Breeze {
    Breeze::of(weather.wind_after(elapsed, overs_per_session * SESSIONS_PER_DAY), End::of(over).opposite())
}

/// `Workload.Following`.
#[derive(Clone, Debug, Default)]
pub struct Following {
    players: Vec<PlayerId>,
    /// By place in `players`.
    tiredness: Vec<Tiredness>,
    effort: Vec<f64>,
    counted: usize,
    elapsed: i32,
}

impl Following {
    pub fn start_innings(&mut self) {
        self.players.clear();
        self.counted = 0;
    }

    /// Takes in the overs bowled since it was last asked.
    pub fn catch_up(&mut self, cast: &Cast, workload: &Workload, bowlers: &[PlayerId], overs: &[Over]) {
        if self.players != bowlers || overs.len() < self.counted {
            self.players = bowlers.to_vec();
            self.tiredness = bowlers.iter().map(|&p| workload.carried(p)).collect();
            self.effort = bowlers.iter().map(|&p| effort_of(&cast[p].ratings.bowling)).collect();
            self.counted = 0;
            self.elapsed = workload.start_elapsed;
        }
        for (n, over) in overs.iter().enumerate().skip(self.counted) {
            let breeze = breeze(&workload.weather, workload.overs_per_session, self.elapsed, n);
            let after = self.elapsed + 1;
            let resumes = Stoppage::play_resumes(&workload.stoppages, after);
            for (i, &player) in self.players.iter().enumerate() {
                let effort = if over.bowler == player {
                    in_the_breeze(cast[player].style(), self.effort[i], &breeze)
                } else {
                    0.0
                };
                let mut now = self.tiredness[i].after(effort, after, workload.overs_per_session);
                for rested in after + 1..=resumes {
                    now = now.after(0.0, rested, workload.overs_per_session);
                }
                self.tiredness[i] = now;
            }
            self.elapsed = after.max(resumes);
        }
        self.counted = overs.len();
    }

    /// How tired one of the bowlers it follows is. Anyone else is fresh.
    pub fn tiredness(&self, player: PlayerId) -> Tiredness {
        self.players.iter().position(|&p| p == player).map_or(Tiredness::FRESH, |i| self.tiredness[i])
    }
}

/// `MatchStage`, which borrows what it's made of, as one is made before every over.
#[derive(Clone, Copy, Debug)]
pub struct MatchStage<'a> {
    pub progress: f64,
    pub first_session: bool,
    pub workload: &'a Workload,
    pub match_type: MatchType,
    pub weather: Weather,
    /// The pitch as it looks (`PitchSurface.visible`), which the caller works out once for the match.
    pub pitch: &'a PitchSurface,
    pub footmarks: &'a Footmarks,
    pub patches: &'a [PitchFeature],
    pub in_match: bool,
    pub boundary: &'a Boundary,
    pub category: Category,
    pub history: &'a HeadToHead,
}

impl<'a> MatchStage<'a> {
    /// `MatchStage.of(Match, Workload, PitchWear.Tracker)`, given what the tracker says of the match's innings.
    pub fn of(
        m: &'a Match,
        workload: &'a Workload,
        visible: &'a PitchSurface,
        footmarks: &'a Footmarks,
        learnt_patches: &'a [PitchFeature],
    ) -> MatchStage<'a> {
        MatchStage {
            progress: m.progress(),
            first_session: m.is_first_session_of_day(),
            workload,
            match_type: m.match_type,
            weather: m.weather_now(),
            pitch: visible,
            footmarks,
            patches: learnt_patches,
            in_match: true,
            boundary: &m.ground.boundary,
            category: m.category,
            history: &m.fitness.history,
        }
    }
}

const PREFERENCE_PER_PROGRESS: f64 = 10.0;
/// `PitchAttributes.ONE_DAY_WEAR`.
const ONE_DAY_WEAR: f64 = 0.2;
const MORNING_SEAM_PREFERENCE: f64 = 5.0;
const REST_AT: f64 = 2.8;
const SHORT_SPELL: f64 = 1.5;
const WICKET_LEEWAY: f64 = 0.6;
const RESTED_AT: f64 = 1.0;
const TURNING_AWAY_PREFERENCE: f64 = 5.0;
const ROUGH_PREFERENCE: f64 = 10.0;
const MIDDLE_OVERS_SPIN_PREFERENCE: f64 = 30.0;
const NEW_BALL_SEAM_PREFERENCE: f64 = 30.0;
const OPENING_OVERS: i32 = 2;
const HISTORY_PREFERENCE: f64 = 3.0;
const HISTORY_COUNTED: i32 = 3;
const SHARE_OF_THE_OVER: f64 = 0.5;
/// `AttributeBasedBallCalculator.DEATH_WEIGHT`.
const DEATH_WEIGHT: f64 = 0.5;

/// `BasedOnPreviousSpellBowlerChooser`, as one that follows an innings.
#[derive(Clone, Debug, Default)]
pub struct BowlerChooser {
    following: Following,
    new_ball: NewBallFollowing,
}

impl BowlerChooser {
    pub fn start_innings(&mut self) {
        self.following.start_innings();
        self.new_ball.start_innings();
    }

    /// `choose`, or `None` if nobody at all can bowl the over, when the Java throws.
    ///
    /// `ball_age` is how old the ball for the next over is, or `None` for the rule's call.
    #[allow(clippy::too_many_arguments)]
    pub fn choose(
        &mut self,
        cast: &Cast,
        team: &Team,
        previous_overs: &[Over],
        max_overs_per_bowler: i32,
        stage: &MatchStage,
        batters: &[PlayerId],
        unfit: &[PlayerId],
        ball_age: Option<i32>,
    ) -> Option<PlayerId> {
        let size = previous_overs.len();
        let bowler_ago = |ago: usize| (size >= ago).then(|| previous_overs[size - ago].bowler);
        let last_other_end = bowler_ago(1);
        let last_this_end = bowler_ago(2);
        let last_but_one_this_end = bowler_ago(3);
        self.following.catch_up(cast, stage.workload, &team.players, previous_overs);
        // Nobody can have bowled their share while there have been fewer overs than that
        let counting = size as i64 >= max_overs_per_bowler as i64;
        let has_overs_left = |p: PlayerId| {
            let bowled =
                if counting { previous_overs.iter().filter(|o| o.bowler == p).count() as i32 } else { 0 };
            bowled < max_overs_per_bowler
        };
        let eligible: Vec<PlayerId> = team
            .players
            .iter()
            .copied()
            .filter(|&p| {
                Some(p) != team.keeper && Some(p) != last_other_end && !unfit.contains(&p) && has_overs_left(p)
            })
            .collect();
        if eligible.is_empty() && !unfit.is_empty() {
            return self.choose(cast, team, previous_overs, max_overs_per_bowler, stage, batters, &[], ball_age);
        }
        if let Some(last) = last_this_end.filter(|p| eligible.contains(p)) {
            let tiredness = self.following.tiredness(last);
            if tiredness.spell < SHORT_SPELL
                || tiredness.total() < REST_AT + WICKET_LEEWAY * wickets_in_spell(previous_overs, last) as f64
            {
                return Some(last);
            }
        }
        let age = ball_age.unwrap_or_else(|| self.new_ball.by_the_rule(cast, &stage.match_type, previous_overs).age);
        let strengths = BowlerStrengths::of(stage, previous_overs, age);
        let rough = rough_preference(cast, stage, End::of(size).opposite(), batters);
        let phase = phase_preference(stage, size as i32);

        // Best first, those rated equally in team order
        let mut sorted: Vec<(PlayerId, f64)> = Vec::with_capacity(eligible.len());
        for &player in &eligible {
            let bowling = &cast[player].ratings.bowling;
            let strength = strengths.preference(bowling, stage)
                + new_ball_preference(bowling, stage, age)
                + death_preference(bowling, stage, size as i32)
                + history_preference(player, stage, batters)
                + if bowling.style.is_spin() { rough + phase } else { 0.0 };
            let rating = expected_rating(cast, bowling, stage, batters) + strength
                - rating_cost(self.following.tiredness(player).total());
            let at = sorted.iter().rposition(|(_, r)| rating.total_cmp(r).is_le()).map_or(0, |i| i + 1);
            sorted.insert(at, (player, rating));
        }

        let mut best_not_just_off = None;
        for &(player, _) in &sorted {
            if Some(player) == last_this_end || Some(player) == last_but_one_this_end {
                continue;
            }
            if self.following.tiredness(player).spell <= RESTED_AT {
                return Some(player);
            }
            best_not_just_off = best_not_just_off.or(Some(player));
        }
        best_not_just_off.or(sorted.first().map(|&(player, _)| player))
    }
}

fn wickets_in_spell(previous_overs: &[Over], bowler: PlayerId) -> i64 {
    previous_overs
        .iter()
        .rev()
        .skip(1)
        .step_by(2)
        .take_while(|over| over.bowler == bowler)
        .map(|over| over.balls.iter().filter(|b| b.wicket).count() as i64)
        .sum()
}

fn history_preference(bowler: PlayerId, stage: &MatchStage, batters: &[PlayerId]) -> f64 {
    // Whole numbers, whose sum is exact in any order
    batters
        .iter()
        .map(|&batter| (dismissals(stage.history, batter, bowler).times - 1).clamp(0, HISTORY_COUNTED) as f64)
        .map(|counted| counted * HISTORY_PREFERENCE)
        .sum()
}

/// `HeadToHead.of`.
pub fn dismissals(history: &HeadToHead, batter: PlayerId, bowler: PlayerId) -> Dismissals {
    history.dismissals.iter().find(|(b, by, _)| *b == batter && *by == bowler).map_or_else(Dismissals::default, |d| d.2)
}

fn phase_now(stage: &MatchStage, overs_bowled: i32) -> Phase {
    if !stage.in_match || stage.match_type.is_multi_day() {
        return Phase::None;
    }
    Phase::of(&stage.match_type, stage.match_type.max_overs, overs_bowled)
}

fn phase_preference(stage: &MatchStage, overs_bowled: i32) -> f64 {
    match phase_now(stage, overs_bowled) {
        Phase::MiddleOvers => MIDDLE_OVERS_SPIN_PREFERENCE,
        Phase::DeathOvers => -MIDDLE_OVERS_SPIN_PREFERENCE,
        Phase::Powerplay | Phase::None => 0.0,
    }
}

fn death_preference(bowling: &Bowling, stage: &MatchStage, overs_bowled: i32) -> f64 {
    if phase_now(stage, overs_bowled) == Phase::DeathOvers {
        (bowling.death - bowling.overall) as f64 * DEATH_WEIGHT
    } else {
        0.0
    }
}

fn new_ball_preference(bowling: &Bowling, stage: &MatchStage, ball_age: i32) -> f64 {
    if !stage.in_match
        || bowling.style.is_spin()
        || ball_age >= OPENING_OVERS
        || stage.pitch.kind == PitchType::Dustbowl
    {
        0.0
    } else {
        NEW_BALL_SEAM_PREFERENCE
    }
}

fn rough_preference(cast: &Cast, stage: &MatchStage, pitching_at: End, batters: &[PlayerId]) -> f64 {
    let wide_lines = WideLines::of(&stage.match_type);
    let exposed = batters
        .iter()
        .filter(|&&batter| {
            let hand = cast[batter].ratings.batting.hand;
            stage
                .footmarks
                .patches
                .iter()
                .any(|r| r.end == pitching_at && TargetChooser::worth_aiming_at(r, hand, &wide_lines))
        })
        .count();
    exposed as f64 * ROUGH_PREFERENCE / 2.0
}

fn expected_rating(cast: &Cast, bowling: &Bowling, stage: &MatchStage, batters: &[PlayerId]) -> f64 {
    let rating = bowling.overall as f64;
    let batting = |&p: &PlayerId| -> &Batting { &cast[p].ratings.batting };
    let spin = bowling.style.is_spin();
    let style = StreamSum::of(batters.iter().map(batting).map(|b| {
        let against = if spin { b.spin } else { b.seam };
        (b.overall - against).max(0) as f64 / 2.0 * SHARE_OF_THE_OVER
    }));
    if spin {
        let turned_away_from = batters.iter().map(batting).filter(|b| bowling.turns_away_from(b.hand)).count();
        return rating
            + pitch_preference(bowling, stage)
            + turned_away_from as f64 * TURNING_AWAY_PREFERENCE / 2.0
            + style;
    }
    let short_ball = StreamSum::of(batters.iter().map(batting).map(|b| {
        let threat = -ball::short_ball_edge(b, bowling, stage.category);
        // Math.max gives 0 and not -0, though neither changes the sum
        if threat > 0.0 { threat * SHARE_OF_THE_OVER } else { 0.0 }
    }));
    rating + pitch_preference(bowling, stage) + short_ball + style
}

fn pitch_preference(bowling: &Bowling, stage: &MatchStage) -> f64 {
    let wear = if stage.match_type.is_multi_day() { 1.0 } else { ONE_DAY_WEAR };
    let spin_favoured = (clamp(stage.progress, 0.0, 1.0) - 0.5) * PREFERENCE_PER_PROGRESS * wear;
    if bowling.style.is_spin() {
        return spin_favoured;
    }
    -spin_favoured + if stage.first_session { MORNING_SEAM_PREFERENCE } else { 0.0 }
}

/// `BowlerStrengths`: what's the same for every bowler of the over.
struct BowlerStrengths {
    ball_age: i32,
    build_pressure: bool,
    breeze: Breeze,
}

/// `AttributeBasedBallCalculator.MOVEMENT_WEIGHT`.
const SWING_PREFERENCE: f64 = 0.5;
/// `AttributeBasedBallCalculator.ACCURACY_WEIGHT`.
const PRESSURE_PREFERENCE: f64 = 0.5;

impl BowlerStrengths {
    fn of(stage: &MatchStage, previous_overs: &[Over], ball_age: i32) -> BowlerStrengths {
        let pressure = minds::pressure_after_overs(previous_overs);
        BowlerStrengths {
            ball_age,
            build_pressure: minds::is_building(pressure, &stage.match_type)
                || minds::settled_partnership(pressure, &stage.match_type),
            breeze: Breeze::of(stage.weather.wind, End::of(previous_overs.len()).opposite()),
        }
    }

    fn preference(&self, bowling: &Bowling, stage: &MatchStage) -> f64 {
        self.by_the_conditions(bowling, stage)
            + self.breeze.end_preference(bowling, self.ball_age, stage.weather.light)
    }

    fn by_the_conditions(&self, bowling: &Bowling, stage: &MatchStage) -> f64 {
        let weather = crate::model::Weather { sky: stage.weather.sky, dew: stage.weather.dew };
        let extra_movement = ball::movement_factor(bowling) - 1.0;
        let mut preference = ball::weather_rating(bowling, weather)
            + pink_ball_light_rating(bowling, self.ball_age, stage.weather.light)
            + extra_movement * pitch_preference(bowling, stage);
        if !bowling.style.is_spin() {
            let newness = clamp(1.0 - self.ball_age as f64 / ball::NEW_BALL_OVERS as f64, 0.0, 1.0);
            let swinging = if stage.weather.sky == crate::model::Sky::Overcast { 1.0 } else { newness };
            let extra_swing = ball::swing_factor(bowling) - 1.0;
            preference += extra_swing * ball::ball_age_rating(bowling.style, self.ball_age)
                + swinging * (bowling.swing - bowling.overall) as f64 * SWING_PREFERENCE;
        }
        if self.build_pressure {
            preference += (bowling.accuracy - bowling.overall) as f64 * PRESSURE_PREFERENCE;
        }
        preference
    }
}

const RED_OUT_OF_SHAPE_PER_OVER: f64 = 0.005;
const WHITE_OUT_OF_SHAPE_PER_OVER: f64 = 0.002;
const LOST_PER_SIX: f64 = 0.01;
const MOST_AGE_CHANGE: i32 = 8;

/// `String.hashCode`, which the Java seeds some generators from.
pub fn java_hash(name: &str) -> i32 {
    name.encode_utf16().fold(0i32, |hash, unit| hash.wrapping_mul(31).wrapping_add(unit as i32))
}

/// `BallChanges.after`: how many overs older the ball put in use after the over plays, or `None` if it wasn't changed.
/// Why it was is only for the commentary.
pub fn ball_change_after(cast: &Cast, over: &Over, index: usize, match_type: &MatchType) -> Option<i32> {
    let sixes = over.balls.iter().filter(|b| b.batter_runs() == 6).count() as i32;
    let lost = 1.0 - (1.0 - LOST_PER_SIX).powi(sixes);
    let out_of_shape =
        if match_type.is_multi_day() { RED_OUT_OF_SHAPE_PER_OVER } else { WHITE_OUT_OF_SHAPE_PER_OVER };
    let mut random = ball_change_generator(cast, over, index);
    let draw = random.next_double();
    if draw >= lost + (1.0 - lost) * out_of_shape {
        return None;
    }
    Some(random.next_below(2 * MOST_AGE_CHANGE + 1) - MOST_AGE_CHANGE)
}

fn ball_change_generator(cast: &Cast, over: &Over, index: usize) -> SplittableRandom {
    let hash = |p: PlayerId| java_hash(&cast[p].ratings.name) as i64;
    let mut seed = index as i64;
    let mut add = |value: i64| seed = seed.wrapping_mul(31).wrapping_add(value);
    add(hash(over.bowler));
    // The same two batters face nearly all of an over, so each name is only gone through when it changes
    let mut last = None;
    for ball in &over.balls {
        let batter = match last {
            Some((p, hash)) if p == ball.batter => hash,
            _ => hash(ball.batter),
        };
        last = Some((ball.batter, batter));
        add(batter);
        add(ball.runs as i64);
        add(ball.wicket as i64);
        add(ball.extra.map_or(0, |e| e as i64 + 1));
    }
    SplittableRandom::new(seed)
}

/// `BallChanges.Following`.
#[derive(Clone, Debug, Default)]
pub struct BallChangesFollowing {
    changes: Vec<Option<i32>>,
}

impl BallChangesFollowing {
    pub fn start_innings(&mut self) {
        self.changes.clear();
    }

    /// `BallChanges.ageInPlay`.
    pub fn age_in_play(&mut self, cast: &Cast, match_type: &MatchType, overs: &[Over], age: i32) -> i32 {
        if overs.len() < self.changes.len() {
            self.changes.clear();
        }
        for (i, over) in overs.iter().enumerate().skip(self.changes.len()) {
            self.changes.push(ball_change_after(cast, over, i, match_type));
        }
        let bowled = overs.len() as i32;
        let first = match match_type.tempo {
            Tempo::Long => (bowled - age).max(0),
            Tempo::OneDay => bowled % 2,
            Tempo::Twenty20 => 0,
        };
        let step = if match_type.tempo == Tempo::OneDay { 2 } else { 1 };
        let mut change = 0;
        for i in (first..bowled).step_by(step as usize) {
            if let Some(age_change) = self.changes[i as usize] {
                let age_then = age - (bowled - 1 - i) / step;
                change = (change + age_change).max(-age_then);
            }
        }
        age + change
    }
}

/// `PartnershipTally.Stand`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Stand {
    pub wicket: i32,
    pub first: PlayerId,
    pub second: PlayerId,
    pub runs: i32,
    pub unbroken: bool,
}

/// `PartnershipTally`.
#[derive(Clone, Debug, Default)]
pub struct PartnershipTally {
    ended: Vec<Stand>,
    pair: Option<(PlayerId, PlayerId)>,
    runs: i32,
    wickets: i32,
}

impl PartnershipTally {
    /// The partnership the ball was part of, as it stands after it.
    pub fn add(&mut self, ball: &BallResult) -> Stand {
        if let (Some((first, second)), Some(partner)) = (self.pair, ball.non_striker) {
            if (ball.batter, partner) != (first, second) && (partner, ball.batter) != (first, second) {
                self.end(true);
            }
        }
        let pair = *self.pair.get_or_insert((ball.batter, ball.non_striker.unwrap_or(ball.batter)));
        self.runs += ball.runs;
        let stand = self.stand(pair, !ball.wicket);
        if ball.wicket {
            self.end(false);
            self.wickets += 1;
        }
        stand
    }

    /// Every partnership that has scored, the one still going last.
    pub fn stands(&self) -> Vec<Stand> {
        let going = self.pair.filter(|_| self.runs > 0).map(|pair| self.stand(pair, true));
        self.ended.iter().copied().chain(going).collect()
    }

    fn stand(&self, (first, second): (PlayerId, PlayerId), unbroken: bool) -> Stand {
        Stand { wicket: (self.wickets + 1).min(10), first, second, runs: self.runs, unbroken }
    }

    fn end(&mut self, unbroken: bool) {
        if let Some(pair) = self.pair.filter(|_| self.runs > 0) {
            self.ended.push(self.stand(pair, unbroken));
        }
        self.pair = None;
        self.runs = 0;
    }
}
