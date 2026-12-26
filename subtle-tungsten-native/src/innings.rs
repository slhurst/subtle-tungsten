//! One innings, as the Java simulator's neutral mode plays it (`InningsSimulator.massAnalysis`): the over and
//! innings calculators, the computer captain's rules (who bowls, how to bat, who goes in next, reviews, the new
//! ball and the declaration), the bowlers' tiredness, the fielders and the umpire.
//!
//! Where the Java rebuilds what it needs from the whole innings before each over (the minds, the tiredness, the
//! ball in use), this carries it from over to over, which gives the same numbers.

use crate::ball::{
    ball_age_rating, ball_wear, clamp, farming, movement_factor, short_ball_edge, swing_factor, weather_rating, Ball,
    BallOdds, BatterState, Farming, Matchup, OverConditions, OverOdds, Pressure, NEW_BALL_OVERS,
};
use crate::java_random::{JavaRandom, L32X64MixRandom, SplittableRandom};
use crate::landing::{end_of, Aim, Aimed, Breeze, Feature, Wear, Wind, MOST_FEATURES};
use crate::model::*;

/// A bowler's tiredness (`Workload.Tiredness`): from the spell they're in, and from all they've bowled.
#[derive(Clone, Copy, Debug, Default)]
pub struct Tiredness {
    pub spell: f64,
    pub workload: f64,
}

const RECOVERY_PER_OVER: f64 = 0.4;
const OVERS_RESTED_PER_BREAK: f64 = 10.0;
pub const SESSIONS_PER_DAY: i32 = 3;

impl Tiredness {
    #[inline]
    pub fn total(&self) -> f64 {
        self.spell + 0.06 * self.workload
    }

    #[inline]
    pub fn rested(self, overs: f64) -> Tiredness {
        Tiredness { spell: (self.spell - overs * RECOVERY_PER_OVER).max(0.0), workload: self.workload }
    }

    /// `Workload.after`: an over bowled or rested, and the break that follows it if a session ends there.
    #[inline]
    pub fn after(self, effort: f64, elapsed: i32, overs_per_session: i32) -> Tiredness {
        let after = if effort > 0.0 {
            Tiredness { spell: self.spell + effort, workload: self.workload + effort }
        } else {
            self.rested(1.0)
        };
        if overs_per_session == 0 || elapsed % overs_per_session != 0 {
            return after;
        }
        if elapsed % (overs_per_session * SESSIONS_PER_DAY) == 0 {
            Tiredness { spell: 0.0, workload: after.workload * 0.6 }
        } else {
            after.rested(OVERS_RESTED_PER_BREAK)
        }
    }
}

/// `Workload.ratingCost`.
#[inline]
fn rating_cost(tiredness: f64) -> f64 {
    (tiredness - 1.8).max(0.0) * 6.0
}

/// `Workload.effort(Player)`.
fn effort(bowling: &Bowling) -> f64 {
    let style = match bowling.style {
        Style::Fast => 1.0,
        Style::FastMedium => 0.95,
        Style::MediumFast => 0.9,
        Style::Medium => 0.85,
        Style::FingerSpin | Style::WristSpin => 0.6,
    };
    style * clamp(1.0 - (bowling.stamina - bowling.overall) as f64 / 32.0, 0.5, 1.5)
}

/// `Form.draw`.
fn draw_form(random: &mut SplittableRandom) -> i32 {
    let x = random.next_gaussian() * 6.0;
    // Math.round: the nearest whole number, with halves rounded up
    let floor = x.floor();
    let rounded = if x - floor >= 0.5 { floor + 1.0 } else { floor };
    (rounded as i64).clamp(-15, 15) as i32
}

/// Java's `DoubleStream.sum()`, which compensates for rounding as it adds (`Collectors.sumWithCompensation`).
struct CompensatedSum {
    sum: f64,
    compensation: f64,
}

impl CompensatedSum {
    fn new() -> Self {
        CompensatedSum { sum: 0.0, compensation: 0.0 }
    }

    #[inline]
    fn add(&mut self, value: f64) {
        let tmp = value - self.compensation;
        let velvel = self.sum + tmp;
        self.compensation = (velvel - self.sum) - tmp;
        self.sum = velvel;
    }

    #[inline]
    fn total(&self) -> f64 {
        self.sum - self.compensation
    }
}

/// An appeal the umpire has answered (`Appeal`), which the side it went against may review.
#[derive(Clone, Copy)]
struct Appeal {
    wicket: WicketType,
    given_out: bool,
    out: bool,
    doubt: i32,
}

/// What became of an appeal (`Appeal.Status`, less the one that waits for an answer).
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum AppealStatus {
    NotReviewed,
    Upheld,
    Overturned,
}

/// An appeal as the scorebook keeps it.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct AppealRecord {
    pub wicket: WicketType,
    pub given_out: bool,
    pub out: bool,
    pub doubt: i32,
    pub status: AppealStatus,
}

/// A ball as the scorebook keeps it (`BallResult`), with players by their place in their side.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct BallRecord {
    pub runs: i32,
    pub striker: u8,
    pub non_striker: u8,
    pub wicket: Option<WicketType>,
    /// Who caught, stumped or ran the batter out.
    pub fielder: Option<u8>,
    pub extra: Option<Extra>,
    pub non_striker_out: bool,
    /// The chance that went down, and who put it down.
    pub missed: Option<(WicketType, u8)>,
    pub appeal: Option<AppealRecord>,
}

/// An over as the scorebook keeps it (`Over`).
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct OverRecord {
    pub bowler: u8,
    pub balls: Vec<BallRecord>,
    /// Who faces the next over and who is at the other end, either of whom is nobody once the side is all out.
    pub next_striker: Option<u8>,
    pub next_non_striker: Option<u8>,
}

/// How one batter's innings went.
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
pub struct BatterScore {
    pub batted: bool,
    pub runs: i32,
    pub balls: i32,
    pub dismissal: Option<WicketType>,
}

/// A finished innings.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct InningsResult {
    pub seed: i32,
    pub runs: i32,
    pub wickets: i32,
    pub overs: i32,
    pub balls: i64,
    pub declared: bool,
    /// Of every ball's runs and wicket in order, as the Java `FixtureBenchmark` sums a match's.
    pub checksum: i32,
    /// By place in the batting order.
    pub batters: [BatterScore; TEAM_SIZE],
}

/// The two sides of an innings and what it's played as.
pub struct Fixture<'a> {
    pub bowling: &'a Team,
    pub batting: &'a Team,
    pub match_type: MatchType,
    pub category: Category,
}

/// Plays the innings a seed gives, as `InningsSimulator.calculateParticularSeed` does without a pitch: each player's
/// form is drawn for it, then the generators for the fielding and the umpiring are split off the form's.
pub fn simulate(fixture: &Fixture, seed: i32) -> InningsResult {
    play(fixture, seed, false).0
}

/// Plays the innings as `simulate` does, and keeps every ball of it, for whoever wants the scorebook and not only
/// the score.
pub fn simulate_recorded(fixture: &Fixture, seed: i32) -> (InningsResult, Vec<OverRecord>) {
    play(fixture, seed, true)
}

fn play(fixture: &Fixture, seed: i32, record: bool) -> (InningsResult, Vec<OverRecord>) {
    let mut form = SplittableRandom::new(seed as i64);
    let mut bowling_form = [0; TEAM_SIZE];
    let mut batting_form = [0; TEAM_SIZE];
    for slot in bowling_form.iter_mut() {
        *slot = draw_form(&mut form);
    }
    for slot in batting_form.iter_mut() {
        *slot = draw_form(&mut form);
    }
    let fielding = form.split();
    let umpiring = form.split();
    let mut play = Play::new(fixture, seed, bowling_form, batting_form, fielding, umpiring);
    play.record = record;
    play.play()
}

/// What an innings of a match is played in, which the neutral simulation's isn't: a match that has a time, a pitch that
/// wears, a side with something to chase and the ground. `playout` plays matches of them.
#[derive(Clone, Debug)]
pub struct InMatch {
    /// The most overs the innings may have, which in a multi-day match is all the time there is.
    pub max_overs: i32,
    /// What the side has to make to win, in the match's last innings.
    pub target: Option<i32>,
    /// The match's overs, lost ones and all, before the innings began.
    pub start_elapsed: i32,
    pub scheduled: i32,
    /// Counting from 1.
    pub innings_of_match: i32,
    /// How far ahead the batting side was before the innings.
    pub lead_before: i32,
    pub fresh: Pitch,
    pub worn: Pitch,
    pub dustbowl: bool,
    pub weather: Weather,
    /// The rating points the bowlers are up for playing at home, or down for bowling to the home side.
    pub home_edge: f64,
    /// The pitch's cracks and patches, of which only the first `features` are there.
    pub pitch: [Feature; MOST_FEATURES],
    pub features: usize,
    /// Whether the bowlers are at home, where they know every patch.
    pub at_home: bool,
    pub batting_moods: [Mood; TEAM_SIZE],
    pub bowling_moods: [Mood; TEAM_SIZE],
    /// How well each bowler varies the ball.
    pub variation: [i32; TEAM_SIZE],
    pub wind: Wind,
    /// What the ground, and all the detail the neutral odds leave out, multiply the odds by.
    pub tuning: Tuning,
}

/// What a player brings to a match beyond their ability and form.
#[derive(Clone, Copy, Debug, Default, PartialEq)]
pub struct Mood {
    /// The rating points they bat above themselves, or below, for their captain (`Captaincy.lift`).
    pub batting: f64,
    /// The same with the ball, less what their nerves cost them (`PlayerMind.nervousBowling`).
    pub bowling: f64,
    /// How much likelier the occasion makes them to get out (`MatchFitness.nerves`).
    pub nerves: f64,
    /// From -1 to 1 (`MatchFitness.confidence`).
    pub confidence: f64,
}

/// Factors on the neutral odds, all of them 1 at the reference ground of a match played as the simulator's are.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Tuning {
    pub wicket: f64,
    pub scoring: f64,
    pub boundary: f64,
    pub six: f64,
}

impl Tuning {
    pub const NONE: Tuning = Tuning { wicket: 1.0, scoring: 1.0, boundary: 1.0, six: 1.0 };
}

impl InMatch {
    fn progress(&self, overs: i32) -> f64 {
        (self.start_elapsed + overs) as f64 / self.scheduled as f64
    }
}

/// How far an over has got.
#[derive(Clone, Copy, Debug, Default)]
pub struct OverSoFar {
    pub legal_balls: i32,
    pub wickets: u8,
    pub runs: i32,
    pub bowler_wicket: bool,
}

/// What the bowling side's captain keeps about a bowler, none of which changes during an innings.
#[derive(Clone)]
struct BowlerNotes {
    effort: f64,
    can_bowl: bool,
}

#[derive(Clone)]
pub struct Play<'a> {
    seed: i32,
    /// The match the innings is in, or nothing for the neutral simulation's.
    in_match: Option<InMatch>,
    /// Where a match's balls land, which the neutral simulation's don't, and what they've done to the pitch.
    landings: SplittableRandom,
    wear: Wear,
    mt: MatchType,
    category: Category,
    odds: &'static BallOdds,
    /// The men's tables, which the captain reads the pressure by whoever is playing.
    mens_odds: &'static BallOdds,
    bowling: &'a [Player],
    batting: &'a [Player],
    bowling_form: [i32; TEAM_SIZE],
    batting_form: [i32; TEAM_SIZE],
    keeper: Option<usize>,
    batting_keeper: Option<usize>,
    balls: L32X64MixRandom,
    fielding: SplittableRandom,
    umpiring: SplittableRandom,
    overs_per_session: i32,
    notes: [BowlerNotes; TEAM_SIZE],

    // The innings so far
    over_bowlers: Vec<u8>,
    over_wickets: Vec<u8>,
    /// The runs of each over and whether its bowler took a wicket, kept only in a match, whose captain asks how the
    /// spinners are doing before taking a new ball.
    over_scores: Vec<(i32, bool)>,
    runs: i32,
    wickets: i32,
    ball_count: i64,
    checksum: i32,
    declared: bool,
    states: [BatterState; TEAM_SIZE],
    scores: [BatterScore; TEAM_SIZE],
    /// Where each batter came in, from 1 for the first opener, and 0 for one who hasn't.
    came_in: [i32; TEAM_SIZE],
    /// How many have come in.
    in_so_far: i32,
    pressure: Pressure,
    tiredness: [Tiredness; TEAM_SIZE],
    overs_by: [i32; TEAM_SIZE],
    reviews_lost: [i32; 2],
    striker: Option<usize>,
    non_striker: Option<usize>,
    aggression: Aggression,

    // NewBallRule.Following
    ball_taken_after: i32,
    last_wicket_over: i32,

    /// Whether to keep every ball, and the overs kept.
    record: bool,
    recorded: Vec<OverRecord>,
}

const BATTING_SIDE: usize = 0;
const BOWLING_SIDE: usize = 1;

impl<'a> Play<'a> {
    fn new(
        fixture: &Fixture<'a>,
        seed: i32,
        bowling_form: [i32; TEAM_SIZE],
        batting_form: [i32; TEAM_SIZE],
        fielding: SplittableRandom,
        umpiring: SplittableRandom,
    ) -> Self {
        let mt = fixture.match_type;
        let bowling = &fixture.bowling.players[..];
        let keeper = fixture.bowling.keeper;
        let notes = std::array::from_fn(|i| BowlerNotes {
            effort: effort(&bowling[i].bowling),
            can_bowl: Some(i) != keeper,
        });
        let mut scores = [BatterScore::default(); TEAM_SIZE];
        scores[0].batted = true;
        scores[1].batted = true;
        let mut came_in = [0; TEAM_SIZE];
        came_in[0] = 1;
        came_in[1] = 2;
        Play {
            seed,
            in_match: None,
            landings: SplittableRandom::new(0),
            wear: Wear::default(),
            mt,
            category: fixture.category,
            odds: BallOdds::of(mt.tempo, fixture.category),
            mens_odds: BallOdds::of(mt.tempo, Category::Men),
            bowling,
            batting: &fixture.batting.players[..],
            bowling_form,
            batting_form,
            keeper,
            batting_keeper: fixture.batting.keeper,
            balls: L32X64MixRandom::new(seed as i64),
            fielding,
            umpiring,
            overs_per_session: if mt.is_multi_day() { mt.overs_per_day / SESSIONS_PER_DAY } else { 0 },
            notes,
            over_bowlers: Vec::with_capacity(128),
            over_wickets: Vec::with_capacity(128),
            over_scores: Vec::new(),
            runs: 0,
            wickets: 0,
            ball_count: 0,
            checksum: 0,
            declared: false,
            states: [BatterState::default(); TEAM_SIZE],
            scores,
            came_in,
            in_so_far: 2,
            pressure: Pressure::default(),
            tiredness: [Tiredness::default(); TEAM_SIZE],
            overs_by: [0; TEAM_SIZE],
            reviews_lost: [0; 2],
            striker: Some(0),
            non_striker: Some(1),
            aggression: Aggression::Neutral,
            ball_taken_after: 0,
            last_wicket_over: 0,
            record: false,
            recorded: Vec::new(),
        }
    }

    fn overs(&self) -> i32 {
        self.over_bowlers.len() as i32
    }

    /// An innings of a match that hasn't had a ball yet.
    pub fn in_match(
        fixture: &Fixture<'a>,
        in_match: InMatch,
        bowling_form: [i32; TEAM_SIZE],
        batting_form: [i32; TEAM_SIZE],
        tiredness: [Tiredness; TEAM_SIZE],
        wear: Wear,
        random: &mut SplittableRandom,
    ) -> Self {
        let mut play = Play::new(fixture, 0, bowling_form, batting_form, random.split(), random.split());
        play.balls = L32X64MixRandom::new(random.next_long());
        play.tiredness = tiredness;
        play.wear = wear;
        play.landings = random.split();
        play.in_match = Some(in_match);
        play
    }

    /// The same innings, to be played on with other luck.
    pub fn with_luck(&self, random: &mut SplittableRandom) -> Self {
        let mut play = self.clone();
        play.fielding = random.split();
        play.umpiring = random.split();
        play.balls = L32X64MixRandom::new(random.next_long());
        play.landings = random.split();
        play
    }

    /// What the innings' balls have left of the pitch.
    pub fn wear(&self) -> &Wear {
        &self.wear
    }

    /// Puts a ball that has been bowled into the book, without its part in the over.
    pub fn bowled(&mut self, striker: usize, non_striker: usize, ball: &Ball) {
        self.comes_in(striker);
        self.comes_in(non_striker);
        self.pressure = self.pressure.after(ball);
        let faced = ball.faced() as i32;
        let state = &mut self.states[striker];
        state.balls_faced += faced;
        state.balls_since_break += faced;
        state.runs += ball.batter_runs();
        self.ball_count += 1;
    }

    /// Puts a finished over's bowler and figures into the book, once its balls are there. The tiredness isn't touched,
    /// as a match taken up part way through is given it as it stands.
    pub fn over_finished(&mut self, bowler: usize, over: OverSoFar) {
        self.over_bowlers.push(bowler as u8);
        self.over_wickets.push(over.wickets);
        self.over_scores.push((over.runs, over.bowler_wicket));
        self.overs_by[bowler] += 1;
        self.runs += over.runs;
        self.wickets += over.wickets as i32;
        let bowled = self.overs();
        if self.mt.is_multi_day() {
            self.count_for_new_ball(bowled, over.bowler_wicket);
        }
        if self.overs_per_session != 0 && (self.start_elapsed() + bowled) % self.overs_per_session == 0 {
            for state in self.states.iter_mut() {
                state.balls_since_break = 0;
            }
        }
    }

    /// Who is in, where nobody is a batter still to be chosen, and the reviews each side has lost.
    pub fn at_the_crease(&mut self, striker: Option<usize>, non_striker: Option<usize>, reviews_lost: [i32; 2]) {
        for batter in [striker, non_striker].into_iter().flatten() {
            self.comes_in(batter);
        }
        self.striker = striker;
        self.non_striker = non_striker;
        self.reviews_lost = reviews_lost;
    }

    /// Plays the innings to its end, from the middle of an over if one is under way.
    pub fn play_on(&mut self, part: Option<(usize, OverSoFar)>) {
        if let Some((bowler, so_far)) = part {
            // An innings can be all out only once a wicket has fallen, which a stopped over has had
            if self.striker.is_none() || self.non_striker.is_none() {
                let survivor = self.striker.or(self.non_striker).expect("a batter who isn't out");
                let incoming = self.bring_in(so_far.legal_balls, survivor, so_far.runs, so_far.wickets);
                if self.striker.is_none() {
                    self.striker = incoming;
                } else {
                    self.non_striker = incoming;
                }
            }
            self.aggression = self.choose_approach();
            if self.bowl_over(bowler, so_far) {
                return;
            }
        }
        while self.overs() < self.max_overs() {
            let bowler = self.choose_bowler();
            self.aggression = self.choose_approach();
            if self.bowl_over(bowler, OverSoFar::default()) {
                return;
            }
        }
    }

    pub fn runs(&self) -> i32 {
        self.runs
    }

    pub fn wickets(&self) -> i32 {
        self.wickets
    }

    pub fn overs_bowled(&self) -> i32 {
        self.overs()
    }

    pub fn balls_bowled(&self) -> i64 {
        self.ball_count
    }

    pub fn is_all_out(&self) -> bool {
        self.wickets >= TEAM_SIZE as i32 - 1
    }

    pub fn is_declared(&self) -> bool {
        self.declared
    }

    pub fn tiredness(&self) -> &[Tiredness; TEAM_SIZE] {
        &self.tiredness
    }

    fn play(mut self) -> (InningsResult, Vec<OverRecord>) {
        loop {
            let bowler = self.choose_bowler();
            self.aggression = self.choose_approach();
            if self.bowl_over(bowler, OverSoFar::default()) {
                break;
            }
        }
        let result = InningsResult {
            seed: self.seed,
            runs: self.runs,
            wickets: self.wickets,
            overs: self.overs(),
            balls: self.ball_count,
            declared: self.declared,
            checksum: self.checksum,
            batters: self.scores,
        };
        (result, self.recorded)
    }

    /// The overs the innings may have.
    fn max_overs(&self) -> i32 {
        self.in_match.as_ref().map_or(self.mt.max_overs, |m| m.max_overs)
    }

    /// The match's overs before the innings.
    fn start_elapsed(&self) -> i32 {
        self.in_match.as_ref().map_or(0, |m| m.start_elapsed)
    }

    /// `SituationalBattingApproachChooser.choose` for the side of a match, or nothing where it chooses as a side with
    /// no match to win does.
    fn approach_in_match(&self, m: &InMatch) -> Option<Aggression> {
        let mt = &self.mt;
        let wickets_in_hand = TEAM_SIZE as i32 - 1 - self.wickets;
        let overs_left = m.max_overs - self.overs();
        if let Some(target) = m.target {
            let share = (target - self.runs) as f64 / overs_left.max(1) as f64 / par_rate(mt);
            if mt.is_multi_day() {
                return Some(if saving_the_match(share, wickets_in_hand) {
                    Aggression::Defend
                } else if share > BEHIND {
                    Aggression::Attack
                } else {
                    Aggression::Neutral
                });
            }
            if share > 1.6 {
                return Some(Aggression::Attack);
            }
            if share < AHEAD {
                return Some(if wickets_in_hand <= 3 { Aggression::Defend } else { Aggression::Neutral });
            }
        }
        if mt.is_multi_day() {
            let behind = (-(m.lead_before + self.runs)).max(0) as f64;
            return Some(if (overs_left as f64) < 50.0 + behind / par_rate(mt) {
                Aggression::Defend
            } else {
                Aggression::Neutral
            });
        }
        None
    }

    /// `SituationalBattingApproachChooser.choose`.
    fn choose_approach(&self) -> Aggression {
        let mt = &self.mt;
        if let Some(approach) = self.in_match.as_ref().and_then(|m| self.approach_in_match(m)) {
            return approach;
        }
        if mt.is_multi_day() {
            // An innings with no limit is never out of time
            return Aggression::Neutral;
        }
        let wickets_in_hand = TEAM_SIZE as i32 - 1 - self.wickets;
        const TAIL: i32 = 3;
        if mt.max_balls() <= 72 && wickets_in_hand > TAIL {
            return Aggression::Attack;
        }
        let phase = Phase::of(mt, self.max_overs(), self.overs());
        if phase == Phase::DeathOvers {
            return Aggression::Attack;
        }
        if phase == Phase::Powerplay && mt.tempo == Tempo::Twenty20 && self.wickets == 0 {
            return Aggression::Attack;
        }
        if wickets_in_hand <= TAIL {
            Aggression::Defend
        } else {
            Aggression::Neutral
        }
    }

    /// The age of the ball in use (`NewBallRule`): in a multi-day match, since the captain last took a new one.
    fn ball_age(&self) -> i32 {
        if self.mt.is_multi_day() {
            self.overs() - self.ball_taken_after
        } else {
            self.mt.ball_age(self.overs())
        }
    }

    /// `BasedOnPreviousSpellBowlerChooser.choose`. Outside a match that's on a balanced pitch half way through its
    /// life, in neutral weather, with nothing known of the batters. The rough outside a batter's stump isn't
    /// modelled, in a match or out of one.
    fn choose_bowler(&self) -> usize {
        let size = self.over_bowlers.len();
        let other_end = size.checked_sub(1).map(|i| self.over_bowlers[i] as usize);
        let this_end = size.checked_sub(2).map(|i| self.over_bowlers[i] as usize);
        let this_end_before = size.checked_sub(3).map(|i| self.over_bowlers[i] as usize);
        let most = match &self.in_match {
            Some(m) if !self.mt.is_multi_day() => (m.max_overs + 4) / 5,
            _ => self.mt.max_overs_per_bowler(),
        };
        let eligible =
            |p: usize| self.notes[p].can_bowl && Some(p) != other_end && self.overs_by[p] < most;

        if let Some(last) = this_end {
            if eligible(last) {
                let tired = &self.tiredness[last];
                if tired.spell < 1.5 || tired.total() < 2.8 + 0.6 * self.wickets_in_spell(last) as f64 {
                    return last;
                }
            }
        }

        let ball_age = self.ball_age();
        let build_pressure = (self.pressure.dot_balls - self.mens_odds.usual_dot_balls).clamp(0, 5) > 0
            || self.pressure.partnership_balls >= self.mens_odds.settled_balls;
        let batters = [self.striker, self.non_striker];
        let batters = batters.iter().flatten().map(|&b| &self.batting[b].batting);

        // Sorted by rating as the Java sorts them: best first, and those level in batting order
        let mut sorted = [0usize; TEAM_SIZE];
        let mut ratings = [0.0f64; TEAM_SIZE];
        let mut placed = 0;
        for p in 0..TEAM_SIZE {
            if !eligible(p) {
                continue;
            }
            let bowling = &self.bowling[p].bowling;
            // Outside a match the Java adds nothing for the new ball, the death overs, the phase, the rough or
            // the bowler's history with the batters
            let (pitch, stage) = self.in_match.as_ref().map_or((0.0, 0.0), |m| {
                let (pitch, mut stage) = self.stage_preference(m, bowling, ball_age);
                let end = end_of(self.overs());
                stage += Breeze::of(m.wind, end).end_preference(bowling, ball_age);
                if bowling.style.is_spin() {
                    stage += self.wear.rough_preference(end, batters.clone(), self.mt.tempo);
                }
                (pitch, stage)
            });
            let strengths = self.conditions_preference(bowling, ball_age, build_pressure, pitch) + stage;
            let rating = self.expected_rating(bowling, batters.clone(), pitch) + strengths
                - rating_cost(self.tiredness[p].total());
            let mut at = placed;
            while at > 0 && rating.total_cmp(&ratings[at - 1]) == std::cmp::Ordering::Greater {
                sorted[at] = sorted[at - 1];
                ratings[at] = ratings[at - 1];
                at -= 1;
            }
            sorted[at] = p;
            ratings[at] = rating;
            placed += 1;
        }
        let available = &sorted[..placed];

        let mut best_not_just_off = None;
        for &p in available {
            if Some(p) == this_end || Some(p) == this_end_before {
                continue;
            }
            if self.tiredness[p].spell <= 1.0 {
                return p;
            }
            if best_not_just_off.is_none() {
                best_not_just_off = Some(p);
            }
        }
        best_not_just_off
            .or_else(|| available.first().copied())
            .expect("Nobody can bowl the next over")
    }

    /// What the pitch makes a bowler worth to their captain (`pitchPreference`), and what the new ball and the stage of
    /// a limited-overs innings do (`newBallPreference`, `phasePreference` and `deathPreference`).
    fn stage_preference(&self, m: &InMatch, bowling: &Bowling, ball_age: i32) -> (f64, f64) {
        let spin = bowling.style.is_spin();
        let multi_day = self.mt.is_multi_day();
        let overs = self.overs();
        let favours_spin = (m.progress(overs).clamp(0.0, 1.0) - 0.5) * 10.0 * if multi_day { 1.0 } else { 0.2 };
        let morning = multi_day && (m.start_elapsed + overs) % self.mt.overs_per_day < self.overs_per_session;
        let pitch = if spin { favours_spin } else { -favours_spin + if morning { 5.0 } else { 0.0 } };
        let mut stage = if !spin && ball_age < 2 && !m.dustbowl { 30.0 } else { 0.0 };
        if !multi_day {
            let phase = Phase::of(&self.mt, self.mt.max_overs, overs);
            if phase == Phase::DeathOvers {
                stage += (bowling.death - bowling.overall) as f64 * 0.5;
            }
            if spin {
                stage += match phase {
                    Phase::MiddleOvers => 30.0,
                    Phase::DeathOvers => -30.0,
                    _ => 0.0,
                };
            }
        }
        (pitch, stage)
    }

    fn weather(&self) -> Weather {
        self.in_match.as_ref().map_or(Weather::NEUTRAL, |m| m.weather)
    }

    /// `BowlerStrengths.preference`.
    fn conditions_preference(&self, bowling: &Bowling, ball_age: i32, build_pressure: bool, pitch: f64) -> f64 {
        let extra_movement = movement_factor(bowling) - 1.0;
        let weather = self.weather();
        let mut preference = weather_rating(bowling, weather) + extra_movement * pitch;
        if !bowling.style.is_spin() {
            let newness = clamp(1.0 - ball_age as f64 / NEW_BALL_OVERS as f64, 0.0, 1.0);
            let extra_swing = swing_factor(bowling) - 1.0;
            let swinging = if weather.sky == Sky::Overcast { 1.0 } else { newness };
            preference += extra_swing * ball_age_rating(bowling.style, ball_age)
                + swinging * (bowling.swing - bowling.overall) as f64 * 0.5;
        }
        if build_pressure {
            preference += (bowling.accuracy - bowling.overall) as f64 * 0.5;
        }
        preference
    }

    /// `BasedOnPreviousSpellBowlerChooser.expectedRating`.
    fn expected_rating<'b>(
        &self,
        bowling: &Bowling,
        batters: impl Iterator<Item = &'b Batting> + Clone,
        pitch: f64,
    ) -> f64 {
        let spin = bowling.style.is_spin();
        let mut style = CompensatedSum::new();
        for batting in batters.clone() {
            let against = if spin { batting.spin } else { batting.seam };
            style.add((batting.overall - against).max(0) as f64 / 2.0 * 0.5);
        }
        let rating = bowling.overall as f64 + pitch;
        if spin {
            let turned_away_from = batters.filter(|b| bowling.turns_away_from(b.hand)).count();
            return rating + turned_away_from as f64 * 5.0 / 2.0 + style.total();
        }
        let mut short_ball = CompensatedSum::new();
        for batting in batters {
            short_ball.add((-short_ball_edge(batting, bowling, self.category)).max(0.0) * 0.5);
        }
        rating + short_ball.total() + style.total()
    }

    /// The wickets in the spell the bowler is in, from this end.
    fn wickets_in_spell(&self, bowler: usize) -> i64 {
        let mut wickets = 0;
        let mut i = self.over_bowlers.len() as i64 - 2;
        while i >= 0 && self.over_bowlers[i as usize] as usize == bowler {
            wickets += self.over_wickets[i as usize] as i64;
            i -= 2;
        }
        wickets
    }

    /// Who hasn't yet batted, in batting order.
    fn yet_to_bat(&self) -> impl Iterator<Item = usize> + '_ {
        (0..TEAM_SIZE).filter(|&p| !self.scores[p].batted)
    }

    /// `BattingOrderCaptain.nextBatter`, once `runs_in_over` have come off the over being bowled.
    fn next_batter(&self, legal_balls: i32, survivor: usize, runs_in_over: i32, wickets_in_over: u8) -> usize {
        let next = self.yet_to_bat().next().expect("somebody is waiting");
        let mt = &self.mt;
        let overs_per_day = self.overs_per_session * SESSIONS_PER_DAY;
        if mt.is_multi_day() && overs_per_day != 0 {
            let elapsed = self.start_elapsed() + self.overs();
            let left_today = overs_per_day - elapsed % overs_per_day;
            let last_ball_of_day = left_today == 1 && legal_balls == mt.balls_per_over;
            if elapsed / overs_per_day < mt.days - 1 && left_today <= 8 && !last_ball_of_day {
                return self.nightwatchman(next, survivor);
            }
        }
        if Phase::of(mt, self.max_overs(), self.overs()) == Phase::DeathOvers
            || self.chase_needs_a_hitter(legal_balls, runs_in_over, wickets_in_over)
        {
            return self.hitter(next);
        }
        next
    }

    /// Whether the side is behind in a chase it hasn't given up on.
    fn chase_needs_a_hitter(&self, legal_balls: i32, runs_in_over: i32, wickets_in_over: u8) -> bool {
        let Some(m) = &self.in_match else { return false };
        let Some(target) = m.target else { return false };
        let per_over = self.mt.balls_per_over;
        let balls_left = (m.max_overs - self.overs()) * per_over - legal_balls;
        let needed = target - self.runs - runs_in_over;
        let share = needed as f64 * per_over as f64 / balls_left.max(1) as f64 / par_rate(&self.mt);
        let wickets_in_hand = TEAM_SIZE as i32 - 1 - self.wickets - wickets_in_over as i32;
        share > BEHIND && !(self.mt.is_multi_day() && saving_the_match(share, wickets_in_hand))
    }

    fn nightwatchman(&self, next: usize, survivor: usize) -> usize {
        let specialist = |p: usize| self.batting[p].batting.overall >= 60;
        if !specialist(next) || !specialist(survivor) {
            return next;
        }
        let mut best: Option<usize> = None;
        for p in self.yet_to_bat() {
            let defence = self.batting[p].batting.defensive;
            if specialist(p) || Some(p) == self.batting_keeper || defence < 30 {
                continue;
            }
            // The first of those level, as Stream.max keeps it
            if best.is_none_or(|b| defence > self.batting[b].batting.defensive) {
                best = Some(p);
            }
        }
        best.unwrap_or(next)
    }

    fn hitter(&self, next: usize) -> usize {
        let next_in = &self.batting[next].batting;
        let mut best: Option<usize> = None;
        for p in self.yet_to_bat() {
            let batting = &self.batting[p].batting;
            if batting.power > batting.overall
                && batting.power >= next_in.power + 5
                && batting.overall >= next_in.overall - 20
                && best.is_none_or(|b| batting.power > self.batting[b].batting.power)
            {
                best = Some(p);
            }
        }
        best.unwrap_or(next)
    }

    /// `Fielding.field`, to the standard field: who takes the chance, and whether they hold it.
    ///
    /// Returns the ball as it stands, whether it's a catch behind, which the umpire has to give, and who the
    /// fielder was.
    fn field(&mut self, ball: Ball, bowler: usize) -> (Ball, bool, Option<u8>) {
        let wicket = match ball.wicket {
            Some(wicket) if wicket.fielder_required() => wicket,
            _ => return (ball, false, None),
        };
        let random = &mut self.fielding;
        let keeper_takes = self.keeper.is_some()
            && (wicket == WicketType::Stumped || (wicket == WicketType::Caught && random.next_below(4) == 0));
        let (who, rating) = if keeper_takes {
            let keeper = self.keeper.unwrap();
            (keeper, self.bowling[keeper].fielding.keeping)
        } else {
            let candidate = |p: usize| {
                (wicket != WicketType::Stumped || p != bowler)
                    && (wicket != WicketType::Caught || Some(p) != self.keeper)
            };
            let weight = |p: usize| {
                let fielding = self.bowling[p].fielding.fielding as f64;
                1.0 + fielding * fielding
            };
            let mut total = CompensatedSum::new();
            let mut last = 0;
            for p in (0..TEAM_SIZE).filter(|&p| candidate(p)) {
                total.add(weight(p));
                last = p;
            }
            let mut draw = random.next_double() * total.total();
            let mut fielder = last;
            for p in (0..TEAM_SIZE).filter(|&p| candidate(p)) {
                draw -= weight(p);
                if draw < 0.0 {
                    fielder = p;
                    break;
                }
            }
            (fielder, self.bowling[fielder].fielding.fielding)
        };
        let who = Some(who as u8);
        let average_miss = match wicket {
            WicketType::Caught => 0.12,
            WicketType::Stumped => 0.15,
            _ => 0.0,
        };
        if average_miss > 0.0 {
            let miss_chance =
                average_miss * (100.0 - rating.clamp(0, 100) as f64) / (100 - AVERAGE_FIELDING) as f64;
            if random.next_double() < miss_chance {
                return (Ball { missed: true, ..Ball::DOT }, false, who);
            }
        }
        (ball, keeper_takes && wicket == WicketType::Caught, who)
    }

    /// `FallibleUmpiring.umpire`: the umpire's answer to an LBW or a catch behind, real or imagined.
    fn umpire(&mut self, ball: &Ball, behind: bool) -> Option<Appeal> {
        let random = &mut self.umpiring;
        if let Some(wicket) = ball.wicket {
            if !behind && wicket != WicketType::Lbw {
                return None;
            }
            let given_out = random.next_double() >= 0.1;
            let doubt = doubt(random, !given_out);
            return Some(Appeal { wicket, given_out, out: true, doubt });
        }
        if ball.runs != 0 || ball.extra.is_some() || ball.missed {
            return None;
        }
        let draw = random.next_double();
        let wrong_out = match self.mt.tempo {
            Tempo::Long => 0.0007,
            Tempo::OneDay => 0.0015,
            Tempo::Twenty20 => 0.0035,
        };
        if draw >= wrong_out * 9.0 {
            return None;
        }
        let given_out = draw < wrong_out;
        let behind = self.keeper.is_some() && random.next_boolean();
        let wicket = if behind { WicketType::Caught } else { WicketType::Lbw };
        Some(Appeal { wicket, given_out, out: false, doubt: doubt(random, given_out) })
    }

    /// The ball once the side the umpire went against has decided whether to review (`OverCalculator.review`, with
    /// `ReviewRule` deciding for both captains).
    fn settle(&mut self, appeal: Appeal, last_wicket: bool) -> (Ball, AppealStatus) {
        let side = if appeal.given_out { BATTING_SIDE } else { BOWLING_SIDE };
        let left = self.mt.reviews_per_innings() - self.reviews_lost[side];
        let mut stands_as_out = appeal.given_out;
        let mut status = AppealStatus::NotReviewed;
        if left > 0 {
            let reviews = (appeal.given_out && last_wicket) || appeal.doubt >= if left == 1 { 75 } else { 60 };
            if reviews {
                if appeal.out == appeal.given_out {
                    self.reviews_lost[side] += 1;
                    status = AppealStatus::Upheld;
                } else {
                    stands_as_out = !appeal.given_out;
                    status = AppealStatus::Overturned;
                }
            }
        }
        (if stands_as_out { Ball::out(appeal.wicket) } else { Ball::DOT }, status)
    }

    /// Bowls an over, bringing in a batter at each wicket.
    ///
    /// `so_far` is where the over has got to, which is nowhere unless a match is taken up part way through one.
    ///
    /// Returns whether the innings is over.
    fn bowl_over(&mut self, bowler: usize, so_far: OverSoFar) -> bool {
        let over = self.overs();
        let mt = self.mt;
        let max_overs = self.max_overs();
        let elapsed = self.start_elapsed() + over;
        if over > 0 && so_far.legal_balls == 0 && self.overs_per_session != 0 && elapsed % self.overs_per_session == 0 {
            // A session has just ended, so everyone who has batted starts again after the break
            for state in self.states.iter_mut() {
                state.balls_since_break = 0;
            }
        }
        let phase = Phase::of(&mt, max_overs, over);
        let target = self.in_match.as_ref().and_then(|m| m.target);
        let ball_age = self.ball_age();
        let mut pitch = Pitch::MIDWAY;
        let mut fatigue = rating_cost(self.tiredness[bowler].total());
        let mut tuning = Tuning::NONE;
        if let Some(m) = &self.in_match {
            pitch = Pitch::between(m.fresh, m.worn, m.progress(over), mt.days.max(1));
            tuning = m.tuning;
            let mood = &m.bowling_moods[bowler];
            fatigue -= m.home_edge + mood.bowling;
            fatigue -= Breeze::of(m.wind, end_of(over)).rating(&self.bowling[bowler].bowling, ball_age);
            tuning.wicket *= 1.0 + 0.05 * mood.confidence;
            if mt.is_multi_day() {
                let (spin_rating, boundaries) = ball_wear(ball_age);
                let bowling = &self.bowling[bowler].bowling;
                if bowling.style.is_spin() {
                    fatigue -= spin_rating * movement_factor(bowling);
                }
                tuning.boundary *= boundaries;
            }
        }
        let keeping = self.keeper.map_or(AVERAGE_FIELDING, |k| self.bowling[k].fielding.keeping);
        let bowling = self.bowling;
        let batting = self.batting;
        let over_odds = OverOdds::of(
            self.odds,
            OverConditions {
                bowler: &bowling[bowler],
                bowler_form: self.bowling_form[bowler],
                tempo: mt.tempo,
                category: self.category,
                aggression: self.aggression,
                pitch,
                ball_age,
                fatigue,
                keeping,
                weather: self.weather(),
                phase,
                arm: self.arm(bowler),
            },
        );
        let in_match = self.in_match.clone();
        let aim = in_match.as_ref().map(|m| {
            let bowling = &self.bowling[bowler].bowling;
            Aim::new(
                bowling,
                m.variation[bowler],
                self.bowling_form[bowler] as f64 - rating_cost(self.tiredness[bowler].total()) + m.home_edge,
                self.category,
                mt.tempo,
                phase,
                m.weather,
                ball_age,
                &m.pitch[..m.features],
                m.at_home,
                over,
                m.progress(over),
                pitch,
            )
        });
        let mut bouncers = 0;
        let mut aimed = (self.striker, Aimed::default());
        // The Java's minds are settled before the over, so whoever comes in during it is judged as the next in was
        // then, even the second of two
        let next_in = self.in_so_far + 1;
        let role_fits: [f64; TEAM_SIZE] = std::array::from_fn(|p| {
            let position = if self.came_in[p] == 0 { next_in } else { self.came_in[p] };
            batting[p].preference.map_or(0.0, |preference| preference.rating_points(position))
        });
        // Each batter's match-up with the bowler, kept while their partner is the same
        let mut matchups: [Option<(usize, Matchup)>; TEAM_SIZE] = std::array::from_fn(|_| None);

        let mut over_record = Vec::new();
        let OverSoFar { mut legal_balls, wickets: mut wickets_in_over, runs: mut runs_in_over, mut bowler_wicket } = so_far;
        let mut all_out = false;
        let mut won = false;
        while legal_balls < mt.balls_per_over {
            let striker = self.striker.expect("a batter on strike");
            let non_striker = self.non_striker.expect("a batter at the other end");
            let state = self.states[striker];
            let batter = &batting[striker];
            let partner = &batting[non_striker];
            if !matches!(&matchups[striker], Some((with, _)) if *with == non_striker) {
                let mood = self.in_match.as_ref().map_or(Mood::default(), |m| m.batting_moods[striker]);
                matchups[striker] = Some((
                    non_striker,
                    over_odds
                        .matchup(batter, self.batting_form[striker], role_fits[striker] + mood.batting, partner)
                        .tuned(&tuning, &mood),
                ));
            }
            let matchup = &matchups[striker].as_ref().expect("just worked out").1;
            let every_run_counts = target.is_some_and(|target| target - self.runs - runs_in_over <= 6);
            let farming = if every_run_counts {
                Farming::None
            } else {
                farming(&batter.batting, state.balls_faced, &partner.batting, legal_balls)
            };
            let landed = aim.as_ref().map(|aim| {
                if aimed.0 != self.striker {
                    aimed = (self.striker, Aimed::default());
                }
                let landings = &mut self.landings;
                aim.bowl(&batter.batting, state.balls_faced, &mut aimed.1, &mut self.wear, bouncers, landings)
            });
            bouncers += landed.as_ref().is_some_and(|landed| landed.bouncer) as i32;
            let ball =
                over_odds.landed_ball(matchup, &state, &self.pressure, farming, landed.as_ref(), &mut self.balls);
            let drawn = ball.wicket;
            let (thought, behind, fielder) = self.field(ball, bowler);
            let (ball, appeal) = match self.umpire(&thought, behind) {
                Some(appeal) => {
                    let nobody_waiting = self.yet_to_bat().next().is_none();
                    let (settled, status) = self.settle(appeal, nobody_waiting);
                    (settled, Some((appeal, status)))
                }
                None => (thought, None),
            };
            if self.record {
                let keeper = self.keeper.map(|k| k as u8);
                over_record.push(BallRecord {
                    runs: ball.runs,
                    striker: striker as u8,
                    non_striker: non_striker as u8,
                    wicket: ball.wicket,
                    fielder: match (ball.wicket, appeal) {
                        (None, _) => None,
                        // An appeal for a catch is always for one behind
                        (Some(_), Some((appeal, _))) => keeper.filter(|_| appeal.wicket == WicketType::Caught),
                        (Some(_), None) => fielder,
                    },
                    extra: ball.extra,
                    non_striker_out: ball.non_striker_out,
                    missed: if ball.missed { drawn.zip(fielder) } else { None },
                    appeal: appeal.map(|(appeal, status)| AppealRecord {
                        wicket: appeal.wicket,
                        given_out: appeal.given_out,
                        out: appeal.out,
                        doubt: appeal.doubt,
                        status,
                    }),
                });
            }

            // The scorebook, and what the minds make of the ball
            self.ball_count += 1;
            self.checksum = self
                .checksum
                .wrapping_mul(31)
                .wrapping_add(ball.runs)
                .wrapping_mul(31)
                .wrapping_add(ball.wicket.is_some() as i32);
            self.pressure = self.pressure.after(&ball);
            let faced = ball.faced() as i32;
            let state = &mut self.states[striker];
            state.balls_faced += faced;
            state.balls_since_break += faced;
            state.runs += ball.batter_runs();
            self.scores[striker].runs = state.runs;
            self.scores[striker].balls = state.balls_faced;
            if ball.is_legal() {
                legal_balls += 1;
            }
            runs_in_over += ball.runs;

            let out = ball.wicket.map(|_| if ball.non_striker_out { non_striker } else { striker });
            if ball.runs_run() % 2 != 0 {
                std::mem::swap(&mut self.striker, &mut self.non_striker);
            }
            if let (Some(out), Some(wicket)) = (out, ball.wicket) {
                wickets_in_over += 1;
                bowler_wicket |= wicket.bowler_credit();
                self.scores[out].dismissal = Some(wicket);
                let survivor = if self.striker == Some(out) { self.non_striker } else { self.striker }
                    .expect("the batter who isn't out");
                let incoming = self.bring_in(legal_balls, survivor, runs_in_over, wickets_in_over);
                if self.striker == Some(out) {
                    self.striker = incoming;
                } else {
                    self.non_striker = incoming;
                }
                if incoming.is_none() {
                    all_out = true;
                    break;
                }
            }
            if target.is_some_and(|target| self.runs + runs_in_over >= target) {
                won = true;
                break;
            }
        }
        if !all_out {
            // The batters change ends between overs
            std::mem::swap(&mut self.striker, &mut self.non_striker);
        }

        // The over goes into the book
        if self.record {
            self.recorded.push(OverRecord {
                bowler: bowler as u8,
                balls: over_record,
                next_striker: self.striker.map(|p| p as u8),
                next_non_striker: self.non_striker.map(|p| p as u8),
            });
        }
        self.over_bowlers.push(bowler as u8);
        self.over_wickets.push(wickets_in_over);
        self.overs_by[bowler] += 1;
        self.runs += runs_in_over;
        self.wickets += wickets_in_over as i32;
        if self.in_match.is_some() {
            self.over_scores.push((runs_in_over, bowler_wicket));
        }
        let bowled = self.overs();
        let into_the_wind = in_match
            .as_ref()
            .map_or(1.0, |m| Breeze::of(m.wind, end_of(over)).effort(bowling[bowler].bowling.style));
        for (p, tired) in self.tiredness.iter_mut().enumerate() {
            let effort = if p == bowler { self.notes[p].effort * into_the_wind } else { 0.0 };
            *tired = tired.after(effort, elapsed + 1, self.overs_per_session);
        }
        if mt.is_multi_day() {
            self.count_for_new_ball(bowled, bowler_wicket);
        }

        if all_out || won || bowled >= max_overs {
            return true;
        }
        if mt.max_inningses_per_team > 1 && self.should_declare() {
            self.declared = true;
            return true;
        }
        false
    }

    /// `NewBallRule.Following.count`: whether the captain takes a new ball after this over.
    fn count_for_new_ball(&mut self, bowled: i32, bowler_wicket: bool) {
        if bowler_wicket {
            self.last_wicket_over = bowled;
        }
        let age = bowled - self.ball_taken_after;
        let still_working = self.last_wicket_over > 0 && bowled - self.last_wicket_over < 6;
        let due = age >= OVERS_PER_TEST_BALL;
        if due && (self.wickets >= 7 || age >= 100 || !still_working && !self.spinners_on_top(bowled)) {
            self.ball_taken_after = bowled;
        }
    }

    /// `NewBallRule.spinnersOnTop`, which only a match's captain asks.
    fn spinners_on_top(&self, bowled: i32) -> bool {
        if self.in_match.is_none() {
            return false;
        }
        let bowled = bowled as usize;
        let (mut overs, mut runs) = (0, 0);
        for i in (bowled.saturating_sub(12)..bowled).rev() {
            if !self.bowling[self.over_bowlers[i] as usize].bowling.style.is_spin() {
                continue;
            }
            let (over_runs, wicket) = self.over_scores[i];
            if wicket {
                return true;
            }
            if i + 6 >= bowled {
                overs += 1;
                runs += over_runs;
            }
        }
        overs >= 4 && runs as f64 <= 2.5 * overs as f64
    }

    /// The next batter in, now that `survivor` has lost their partner, or nobody if the side is all out.
    fn bring_in(&mut self, legal_balls: i32, survivor: usize, runs_in_over: i32, wickets_in_over: u8) -> Option<usize> {
        let (first, choice) = {
            let mut waiting = self.yet_to_bat();
            let first = waiting.next()?;
            (first, waiting.next().is_some())
        };
        let last_ball_of_innings = legal_balls == self.mt.balls_per_over && self.overs() + 1 >= self.max_overs();
        let incoming = if choice && !last_ball_of_innings {
            self.next_batter(legal_balls, survivor, runs_in_over, wickets_in_over)
        } else {
            first
        };
        self.comes_in(incoming);
        Some(incoming)
    }

    fn comes_in(&mut self, batter: usize) {
        if !self.scores[batter].batted {
            self.scores[batter].batted = true;
            self.in_so_far += 1;
            self.came_in[batter] = self.in_so_far;
        }
    }

    /// `DeclarationRule.forNextInnings`, away from a day-night match's evenings.
    fn should_declare_in(&self, m: &InMatch) -> bool {
        let overs_left = m.max_overs - self.overs();
        let progress = m.progress(self.overs());
        let lead = m.lead_before + self.runs;
        let big_total = 400.0_f64.max(650.0 - 400.0 * progress);
        let short_of_time = (20..=180).contains(&overs_left);
        match m.innings_of_match {
            1 => self.runs as f64 >= big_total || (short_of_time && self.runs >= 300),
            2 => lead >= 150 && (self.runs as f64 >= big_total || short_of_time),
            3 => overs_left >= 20 && lead as f64 >= lead_to_declare(&self.mt, overs_left as f64, progress),
            _ => false,
        }
    }

    /// `DeclarationRule.forSingleInnings`: the first innings of a match played from the start of its first day.
    fn should_declare(&self) -> bool {
        if let Some(m) = &self.in_match {
            return self.should_declare_in(m);
        }
        let scheduled = self.mt.days * self.mt.overs_per_day;
        let overs = self.overs();
        let overs_left = scheduled - overs;
        let progress = overs as f64 / scheduled as f64;
        let big_total = 400.0_f64.max(650.0 - 400.0 * progress);
        self.runs as f64 >= big_total || ((20..=180).contains(&overs_left) && self.runs >= 300)
    }

    /// `OverCalculator.arm`: how much stronger the side's arms are than its speed.
    fn arm(&self, bowler: usize) -> f64 {
        let mut gap = 0;
        let mut fielders = 0;
        for (p, player) in self.bowling.iter().enumerate() {
            if Some(p) == self.keeper || p == bowler {
                continue;
            }
            gap += player.fielding.throwing - player.fielding.speed;
            fielders += 1;
        }
        if fielders == 0 {
            0.0
        } else {
            gap as f64 / fielders as f64
        }
    }
}

const BEHIND: f64 = 1.2;
const AHEAD: f64 = 0.75;

/// `SituationalBattingApproachChooser.parRate`.
fn par_rate(mt: &MatchType) -> f64 {
    let rate = match mt.tempo {
        Tempo::Long => 3.0,
        Tempo::OneDay => 5.5,
        Tempo::Twenty20 => 7.5,
    };
    rate * mt.balls_per_over as f64 / 6.0
}

/// `SituationalBattingApproachChooser.isSavingTheMatch`.
fn saving_the_match(share: f64, wickets_in_hand: i32) -> bool {
    let reach = 1.5 + 0.5 * (wickets_in_hand - 5).clamp(0, 3) as f64 / 3.0;
    share > reach || (share > BEHIND && wickets_in_hand < 5) || (share > AHEAD && wickets_in_hand <= 3)
}

/// `DeclarationRule.leadToDeclare`.
pub fn lead_to_declare(mt: &MatchType, overs_left: f64, progress: f64) -> f64 {
    let (rate, fall) = if *mt == MatchType::FOUR_DAY { (5.0, 0.5) } else { (4.5, 1.0) };
    450.0_f64.min(overs_left * (rate - fall * progress))
}

/// How much doubt there is about a decision: the worst of three draws for a wrong one, the best for a right one.
fn doubt(random: &mut SplittableRandom, wrong: bool) -> i32 {
    let mut doubt = random.next_below(101);
    for _ in 1..3 {
        let next = random.next_below(101);
        doubt = if wrong { doubt.max(next) } else { doubt.min(next) };
    }
    doubt
}
