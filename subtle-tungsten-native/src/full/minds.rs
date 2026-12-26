//! `MatchMinds`, `SideMinds`, `PlayerMind`, `RecentBalls`, `BatterState`, `Pressure`, `Confidence`, `Leadership`,
//! `StrikeFarming` and `Captaincy`.
//!
//! The Java gives every player of a side the same pressure with their own nerves, so here the pressure is kept once, on
//! `MatchMinds`, and a mind has only its nerves. `ball::FullDelivery` takes the two apart as well.

use super::scorebook::Innings;
use super::types::*;
use super::workload::{self, BallChangesFollowing, Workload};
use crate::ball::{clamp, BallOdds, BatterState, Farming, Pressure};
use crate::java_random::{JavaRandom, SplittableRandom};
use crate::model::Batting;

/// `Pressure.QUICK_BALLS`.
const QUICK_BALLS: i32 = 18;

impl BatterState {
    /// `BatterState.after`, for the batter who faced the ball.
    pub fn after_result(self, ball: &BallResult) -> BatterState {
        let faced = ball.faced() as i32;
        BatterState {
            balls_faced: self.balls_faced + faced,
            balls_since_break: self.balls_since_break + faced,
            runs: self.runs + ball.batter_runs(),
        }
    }

    pub fn after_break(self) -> BatterState {
        BatterState { balls_since_break: 0, ..self }
    }
}

impl Pressure {
    /// `Pressure.after`.
    pub fn after_result(self, ball: &BallResult) -> Pressure {
        let dot_balls = if ball.runs > 0 { 0 } else { self.dot_balls + 1 };
        if ball.wicket {
            let quick_wickets = if self.quick_wickets > 0 { self.quick_wickets + 1 } else { 1 };
            return Pressure { dot_balls, partnership_balls: 0, quick_wickets };
        }
        let partnership_balls = self.partnership_balls + ball.faced() as i32;
        let quick_wickets = if partnership_balls >= QUICK_BALLS { 0 } else { self.quick_wickets };
        Pressure { dot_balls, partnership_balls, quick_wickets }
    }
}

/// `Pressure.afterOvers`: read back from the end only as far as counts.
pub fn pressure_after_overs(overs: &[Over]) -> Pressure {
    let mut dot_balls = 0;
    let mut partnership_balls = 0;
    let mut run_seen = false;
    let mut wicket_seen = false;
    for ball in overs.iter().rev().flat_map(|o| o.balls.iter().rev()) {
        run_seen |= ball.runs > 0;
        wicket_seen |= ball.wicket;
        if run_seen && wicket_seen {
            break;
        }
        dot_balls += !run_seen as i32;
        partnership_balls += (!wicket_seen && ball.faced()) as i32;
    }
    Pressure { dot_balls, partnership_balls, quick_wickets: quick_wickets_after(overs) }
}

/// `Pressure.quickWicketsAfter`.
pub fn quick_wickets_after(overs: &[Over]) -> i32 {
    let mut quick = 0;
    // The balls faced since the wicket last found, or since the end
    let mut gap = 0;
    for ball in overs.iter().rev().flat_map(|o| o.balls.iter().rev()) {
        if ball.wicket {
            quick += 1;
            gap = 0;
        } else {
            gap += ball.faced() as i32;
            if gap >= QUICK_BALLS {
                return quick;
            }
        }
    }
    quick
}

/// `Pressure.building`, which the Java judges by the men's tables whoever is playing.
pub fn is_building(pressure: Pressure, match_type: &MatchType) -> bool {
    pressure.dot_balls > BallOdds::of(match_type.tempo, Category::Men).usual_dot_balls
}

/// `Pressure.settledPartnership`, likewise.
pub fn settled_partnership(pressure: Pressure, match_type: &MatchType) -> bool {
    pressure.partnership_balls >= BallOdds::of(match_type.tempo, Category::Men).settled_balls
}

/// `StrikeFarming.decide`.
pub fn farming(
    striker: &Batting,
    balls_faced: i32,
    partner: Option<&Batting>,
    legal_balls: i32,
    runs_needed: Option<i32>,
) -> Farming {
    match partner {
        // Nobody turns down a run within a boundary of winning
        Some(partner) if runs_needed.is_none_or(|runs| runs > 6) => {
            crate::ball::farming(striker, balls_faced, partner, legal_balls)
        }
        _ => Farming::None,
    }
}

/// `RecentBalls`: four bits for each of a bowler's last twelve balls, the latest lowest.
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
pub struct RecentBalls {
    pub packed: u64,
}

impl RecentBalls {
    pub const NONE: RecentBalls = RecentBalls { packed: 0 };
    const REMEMBERED: u32 = 12;

    pub fn after(self, ball: &BallResult) -> RecentBalls {
        self.after_kind(ball.trajectory.map_or(VariationKind::Stock, |t| t.variation.kind))
    }

    pub fn after_kind(self, kind: VariationKind) -> RecentBalls {
        RecentBalls { packed: (self.packed << 4 | kind as u64) & ((1 << (4 * Self::REMEMBERED)) - 1) }
    }

    /// How many of them were of a kind other than the stock ball. As in the Java, only the stock balls bowled since
    /// the oldest variation would be counted for that one.
    pub fn count(self, kind: VariationKind) -> i32 {
        let mut count = 0;
        let mut left = self.packed;
        while left != 0 {
            count += (left & 15 == kind as u64) as i32;
            left >>= 4;
        }
        count
    }
}

/// `PlayerMind.NERVOUS_BOWLING`.
const NERVOUS_BOWLING: f64 = 10.0;

/// `PlayerMind`, less the pressure, which is `MatchMinds`'s, and whom they've got out before, which is the match's
/// history. The choices the Java puts on it are functions of the modules that make them, given these.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct PlayerMind {
    pub player: PlayerId,
    /// The side they're in, or `None` for a reserve who hasn't come on.
    pub side: Option<Side>,
    pub intent: Aggression,
    pub fatigue: f64,
    pub ground_edge: f64,
    pub nerves: f64,
    pub confidence: f64,
    pub lift: f64,
    pub batter_state: BatterState,
    pub role_fit: f64,
    pub bowled_lately: RecentBalls,
}

impl PlayerMind {
    /// `PlayerMind.bowlingRatingLost`.
    pub fn bowling_rating_lost(&self, cast: &Cast) -> f64 {
        if self.nerves == 0.0 {
            return self.fatigue - self.ground_edge;
        }
        let bowling = &cast[self.player].ratings.bowling;
        let calm = clamp(1.0 - (bowling.composure - bowling.overall) as f64 / 20.0, 0.0, 2.0);
        self.fatigue - self.ground_edge + self.nerves * NERVOUS_BOWLING * calm
    }

    /// `PlayerMind.facing`: the `Confidence` of this batter and the bowler.
    pub fn facing(&self, bowler: &PlayerMind) -> [f64; 2] {
        [self.confidence, bowler.confidence]
    }

    /// `PlayerMind.facingUnder`: the `Leadership` of this batter and the bowler.
    pub fn facing_under(&self, bowler: &PlayerMind) -> [f64; 2] {
        [self.lift, bowler.lift]
    }

    /// `PlayerMind.farm`.
    pub fn farm(&self, cast: &Cast, partner: Option<PlayerId>, legal_balls: i32, runs_needed: Option<i32>) -> Farming {
        farming(
            &cast[self.player].ratings.batting,
            self.batter_state.balls_faced,
            partner.map(|p| &cast[p].ratings.batting),
            legal_balls,
            runs_needed,
        )
    }

    /// `PlayerMind.observeBowled`.
    pub fn observe_bowled(&mut self, ball: &BallResult) {
        self.bowled_lately = self.bowled_lately.after(ball);
    }
}

/// A side as its captain's calls need it: whose it is and who leads it.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Led {
    pub id: i64,
    pub captain: Option<PlayerId>,
}

impl From<&Team> for Led {
    fn from(team: &Team) -> Led {
        Led { id: team.id, captain: team.captain }
    }
}

/// `MatchMinds`, by player id.
#[derive(Clone, Debug)]
pub struct MatchMinds {
    pub minds: Vec<PlayerMind>,
    /// The pressure on the batting side before the next ball, to which each player adds their own nerves.
    pub pressure: Pressure,
    pub batting: Led,
    pub bowling: Led,
}

impl MatchMinds {
    pub fn mind(&self, player: PlayerId) -> &PlayerMind {
        &self.minds[player.0 as usize]
    }

    pub fn mind_mut(&mut self, player: PlayerId) -> &mut PlayerMind {
        &mut self.minds[player.0 as usize]
    }

    /// `MatchMinds.sideOf`.
    pub fn side_of(&self, side: Side) -> Led {
        match side {
            Side::Batting => self.batting,
            Side::Bowling => self.bowling,
        }
    }

    /// Whether these are still the batting side's minds, which they aren't once a replacement has joined it.
    pub fn are_of(&self, batting: &Team) -> bool {
        batting.players.iter().all(|&p| self.mind(p).side == Some(Side::Batting))
    }

    /// `MatchMinds.observe`.
    pub fn observe(&mut self, ball: &BallResult) {
        self.pressure = self.pressure.after_result(ball);
        let batter = self.mind_mut(ball.batter);
        if batter.side.is_some() {
            batter.batter_state = batter.batter_state.after_result(ball);
        }
    }
}

/// `MatchMinds.homeEdge`.
pub fn home_edge(match_type: &MatchType) -> f64 {
    match match_type.tempo {
        Tempo::Long => 0.6,
        Tempo::OneDay => 1.2,
        Tempo::Twenty20 => 1.0,
    }
}

fn ground_edge(innings: &Innings, home_team: Option<i64>) -> f64 {
    let edge = home_edge(&innings.match_type);
    match home_team {
        Some(home) if innings.bowling_team.id == home => edge,
        Some(home) if innings.batting_team.id == home => -edge,
        _ => 0.0,
    }
}

/// What the scorecard says of each player after some of an innings, by player id.
#[derive(Clone, Debug, Default)]
struct Seen {
    batters: Vec<BatterState>,
    /// Where each batter came in, from 1 for the first opener, or 0 for one who hasn't.
    order: Vec<i32>,
    came_in: i32,
    bowled: Vec<RecentBalls>,
    pressure: Pressure,
}

impl Seen {
    fn fresh(players: usize) -> Seen {
        Seen {
            batters: vec![BatterState::default(); players],
            order: vec![0; players],
            came_in: 0,
            bowled: vec![RecentBalls::NONE; players],
            pressure: Pressure::default(),
        }
    }

    fn break_in_play(&mut self) {
        for state in &mut self.batters {
            *state = state.after_break();
        }
    }

    fn balls(&mut self, bowler: PlayerId, balls: &[BallResult]) {
        let mut lately = self.bowled[bowler.0 as usize];
        for ball in balls {
            let batter = &mut self.batters[ball.batter.0 as usize];
            *batter = batter.after_result(ball);
            self.pressure = self.pressure.after_result(ball);
            self.comes_in(Some(ball.batter));
            self.comes_in(ball.non_striker);
            lately = lately.after(ball);
        }
        self.bowled[bowler.0 as usize] = lately;
    }

    fn comes_in(&mut self, batter: Option<PlayerId>) {
        if let Some(p) = batter {
            let place = &mut self.order[p.0 as usize];
            if *place == 0 {
                self.came_in += 1;
                *place = self.came_in;
            }
        }
    }

    fn role_fit(&self, cast: &Cast, player: PlayerId) -> f64 {
        let Some(preference) = cast[player].ratings.preference else { return 0.0 };
        let place = self.order[player.0 as usize];
        preference.rating_points(if place == 0 { self.came_in + 1 } else { place })
    }
}

/// `MatchMinds.Following`. Whoever plays the match calls `start_innings` as each innings begins.
#[derive(Clone, Debug, Default)]
pub struct Following {
    seen: Seen,
    counted: usize,
    bowlers_tiredness: workload::Following,
    /// The changes of ball in the innings being followed, kept here as the Java keeps them.
    pub ball_changes: BallChangesFollowing,
}

impl Following {
    pub fn start_innings(&mut self) {
        self.counted = 0;
        self.seen = Seen::default();
        self.bowlers_tiredness.start_innings();
        self.ball_changes.start_innings();
    }

    /// `MatchMinds.of`, with the over in progress given, as the innings only learns of it once it has finished or
    /// stopped. `fitness` has the nerves, the confidence and who has got whom out before.
    #[allow(clippy::too_many_arguments)]
    pub fn minds(
        &mut self,
        cast: &Cast,
        innings: &Innings,
        current: Option<&PartOver>,
        workload: &Workload,
        home_team: Option<i64>,
        nerves: &[f64],
        confidence: &[f64],
    ) -> MatchMinds {
        self.catch_up(cast, innings, workload);
        self.bowlers_tiredness.catch_up(cast, workload, &innings.bowling_team.players, &innings.overs);
        let overs = innings.overs.len() as i32;
        let just_broken = overs > 0 && workload.overs_before_latest_break(overs) == overs;
        let with_current;
        let seen = if just_broken || current.is_some() {
            let mut now = self.seen.clone();
            // A break just before the over in progress counts, as the batters walk out after it
            if just_broken {
                now.break_in_play();
            }
            if let Some(over) = current {
                now.balls(over.bowler, &over.balls);
                now.comes_in(over.striker);
                now.comes_in(over.non_striker);
            }
            with_current = now;
            &with_current
        } else {
            &self.seen
        };

        let edge = ground_edge(innings, home_team);
        let by_player = |values: &[f64], p: PlayerId| values.get(p.0 as usize).copied().unwrap_or(0.0);
        // The side batting as it stands in the over in progress, with anyone concussed in it replaced
        let batting_team = innings.get_batting_team(cast);
        let bowling_team = &innings.bowling_team;
        let mut minds: Vec<PlayerMind> = (0..cast.players.len())
            .map(|p| PlayerMind {
                player: PlayerId(p as u8),
                side: None,
                intent: Aggression::Neutral,
                fatigue: 0.0,
                ground_edge: 0.0,
                nerves: 0.0,
                confidence: 0.0,
                lift: 0.0,
                batter_state: BatterState::default(),
                role_fit: 0.0,
                bowled_lately: RecentBalls::NONE,
            })
            .collect();
        for &p in &bowling_team.players {
            minds[p.0 as usize] = PlayerMind {
                player: p,
                side: Some(Side::Bowling),
                intent: innings.get_aggression(p),
                fatigue: workload::rating_cost(self.bowlers_tiredness.tiredness(p).total()),
                ground_edge: edge,
                nerves: by_player(nerves, p),
                confidence: by_player(confidence, p),
                lift: lift(cast, bowling_team, p),
                batter_state: seen.batters[p.0 as usize],
                role_fit: 0.0,
                bowled_lately: seen.bowled[p.0 as usize],
            };
        }
        for &p in &batting_team.players {
            minds[p.0 as usize] = PlayerMind {
                player: p,
                side: Some(Side::Batting),
                intent: innings.get_aggression(p),
                fatigue: 0.0,
                ground_edge: -edge,
                nerves: by_player(nerves, p),
                confidence: by_player(confidence, p),
                lift: lift(cast, &batting_team, p),
                batter_state: seen.batters[p.0 as usize],
                role_fit: seen.role_fit(cast, p),
                bowled_lately: RecentBalls::NONE,
            };
        }
        MatchMinds {
            minds,
            pressure: seen.pressure,
            batting: Led::from(&*batting_team),
            bowling: Led::from(bowling_team),
        }
    }

    fn catch_up(&mut self, cast: &Cast, innings: &Innings, workload: &Workload) {
        if self.seen.batters.len() != cast.players.len() || innings.overs.len() < self.counted {
            self.seen = Seen::fresh(cast.players.len());
            self.counted = 0;
        }
        for (i, over) in innings.overs.iter().enumerate().skip(self.counted) {
            // One before the first over is no break for the batters, who haven't faced a ball yet
            if i > 0 && workload.overs_before_latest_break(i as i32) == i as i32 {
                self.seen.break_in_play();
            }
            self.seen.balls(over.bowler, &over.balls);
        }
        self.counted = innings.overs.len();
    }
}

/// `Captaincy.Call`, in the Java's order, which seeds whether each is missed.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Call {
    Bowler,
    Batting,
    Field,
    Toss,
    Review,
    Declaration,
    NewBall,
    FollowOn,
    Roller,
}

const MANAGEMENT_POINTS: f64 = 3.0;
const BURDEN_POINTS: f64 = 4.0;
const COMPOSURE_POINTS: f64 = 20.0;
const MOST_LAPSES: f64 = 0.25;
const EASY_LAPSES: f64 = 0.4;
const EASY_SALT: i64 = 0x6A09_E667_F3BC_C909;
const CLOSING_OVERS: i32 = 6;
const RUNS_A_BALL_IN_DOUBT: i32 = 2;
const TAIL_EXPOSED: i32 = 7;

/// `Captaincy.Juncture`.
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
pub struct Juncture {
    pub critical: bool,
    pub situation: i64,
}

impl Juncture {
    pub fn after(self, balls: &[BallResult]) -> Juncture {
        Juncture { critical: self.critical, situation: with_balls(self.situation, balls) }
    }
}

/// `Captaincy.lift`.
pub fn lift(cast: &Cast, side: &Team, player: PlayerId) -> f64 {
    match side.captain {
        None => 0.0,
        Some(captain) if captain == player => {
            clamp(composure_gap(cast, captain) as f64 / COMPOSURE_POINTS, -1.0, 1.0) * BURDEN_POINTS
        }
        Some(captain) => (cast[captain].captaincy.management - 50) as f64 / 50.0 * MANAGEMENT_POINTS,
    }
}

/// `Captaincy.lapseChance`.
pub fn lapse_chance(cast: &Cast, captain: PlayerId, critical: bool) -> f64 {
    let chance = MOST_LAPSES * (100 - cast[captain].captaincy.tactics) as f64 / 100.0;
    if critical {
        chance * clamp(1.0 - composure_gap(cast, captain) as f64 / COMPOSURE_POINTS, 0.0, 2.0)
    } else {
        chance
    }
}

/// `Captaincy.lapses`.
pub fn lapses(cast: &Cast, side: Led, call: Call, critical: bool, situation: i64) -> bool {
    let Some(captain) = side.captain else { return false };
    let seed = call_seed(situation, call).wrapping_add(workload::java_hash(&cast[captain].ratings.name) as i64);
    SplittableRandom::new(seed).next_double() < lapse_chance(cast, captain, critical)
}

/// `Captaincy.easedOff`.
pub fn eased_off(side: Led, call: Call, situation: i64) -> bool {
    let seed = call_seed(situation, call).wrapping_add(side.id);
    SplittableRandom::new(seed ^ EASY_SALT).next_double() < EASY_LAPSES
}

fn call_seed(situation: i64, call: Call) -> i64 {
    situation.wrapping_mul(31).wrapping_add(call as i64).wrapping_mul(31)
}

fn composure_gap(cast: &Cast, captain: PlayerId) -> i32 {
    let batting = &cast[captain].ratings.batting;
    batting.composure - batting.overall
}

/// `Captaincy.juncture`, which goes by the finished overs and the balls of `current`, whatever part-over the innings
/// holds.
pub fn juncture(cast: &Cast, innings: &Innings, current: Option<&PartOver>) -> Juncture {
    let batting = innings.get_batting_team(cast);
    let captained = batting.captain.is_some() || innings.bowling_team.captain.is_some();
    let runs = innings.get_runs_in_finished_overs();
    let held = innings.part_over.as_ref().map_or(0, |part| part.balls.iter().filter(|b| b.wicket).count() as i32);
    let wickets = innings.get_wickets() - held;
    let critical = captained
        && critical(
            &innings.match_type,
            &innings.overs,
            runs,
            wickets,
            innings.runs_to_win,
            innings.get_max_overs(),
        );
    let situation = situation_after(batting.id, innings.bowling_team.id, innings.overs.len(), runs, wickets);
    let between = Juncture { critical, situation };
    current.map_or(between, |over| between.after(&over.balls))
}

/// `Captaincy.critical(Innings)`.
pub fn is_critical(innings: &Innings) -> bool {
    critical(
        &innings.match_type,
        &innings.overs,
        innings.get_runs(),
        innings.get_wickets(),
        innings.runs_to_win,
        innings.get_max_overs(),
    )
}

/// `Captaincy.critical`, for a call made on the overs of an innings.
pub fn critical(
    match_type: &MatchType,
    overs: &[Over],
    runs: i32,
    wickets: i32,
    runs_to_win: Option<i32>,
    max_overs: i32,
) -> bool {
    if is_collapsing(overs) {
        return true;
    }
    let Some(needed) = runs_to_win.map(|to_win| to_win - runs).filter(|&needed| needed > 0) else { return false };
    if match_type.is_multi_day() {
        return wickets >= TAIL_EXPOSED;
    }
    let overs_left = max_overs - overs.len() as i32;
    overs_left <= CLOSING_OVERS && needed <= RUNS_A_BALL_IN_DOUBT * match_type.balls_per_over * overs_left
}

/// `Captaincy.collapsing`.
pub fn is_collapsing(overs: &[Over]) -> bool {
    quick_wickets_after(overs) >= 2
}

/// `Captaincy.situation(Innings, PartOver)`, which goes by the innings' score, counting any part-over it holds.
pub fn situation(innings: &Innings, current: Option<&PartOver>) -> i64 {
    let seed = situation_after(
        innings.batting_team.id,
        innings.bowling_team.id,
        innings.overs.len(),
        innings.get_runs(),
        innings.get_wickets(),
    );
    current.or(innings.part_over.as_ref()).map_or(seed, |over| with_balls(seed, &over.balls))
}

/// `Captaincy.situation(Team, Team, int, int, int)`.
pub fn situation_after(batting: i64, bowling: i64, overs: usize, runs: i32, wickets: i32) -> i64 {
    [bowling, overs as i64, runs as i64, wickets as i64]
        .into_iter()
        .fold(batting, |seed, value| seed.wrapping_mul(31).wrapping_add(value))
}

fn with_balls(situation: i64, balls: &[BallResult]) -> i64 {
    balls.iter().fold(situation, |seed, ball| {
        seed.wrapping_mul(31).wrapping_add(ball.runs as i64).wrapping_add(if ball.wicket { 1000 } else { 0 })
    })
}
