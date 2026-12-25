//! One innings, as the Java simulator's neutral mode plays it (`InningsSimulator.massAnalysis`): the over and
//! innings calculators, the computer captain's rules (who bowls, how to bat, who goes in next, reviews, the new
//! ball and the declaration), the bowlers' tiredness, the fielders and the umpire.
//!
//! Where the Java rebuilds what it needs from the whole innings before each over (the minds, the tiredness, the
//! ball in use), this carries it from over to over, which gives the same numbers.

use crate::ball::{
    ball_age_rating, clamp, farming, movement_factor, short_ball_edge, swing_factor, weather_rating, Ball, BallOdds, BatterState,
    Matchup, OverConditions, OverOdds, Pressure, NEW_BALL_OVERS,
};
use crate::java_random::{JavaRandom, L32X64MixRandom, SplittableRandom};
use crate::model::*;

/// A bowler's tiredness (`Workload.Tiredness`): from the spell they're in, and from all they've bowled.
#[derive(Clone, Copy, Debug, Default)]
struct Tiredness {
    spell: f64,
    workload: f64,
}

const RECOVERY_PER_OVER: f64 = 0.4;
const OVERS_RESTED_PER_BREAK: f64 = 10.0;
const SESSIONS_PER_DAY: i32 = 3;

impl Tiredness {
    #[inline]
    fn total(&self) -> f64 {
        self.spell + 0.06 * self.workload
    }

    #[inline]
    fn rested(self, overs: f64) -> Tiredness {
        Tiredness { spell: (self.spell - overs * RECOVERY_PER_OVER).max(0.0), workload: self.workload }
    }

    /// `Workload.after`: an over bowled or rested, and the break that follows it if a session ends there.
    #[inline]
    fn after(self, effort: f64, elapsed: i32, overs_per_session: i32) -> Tiredness {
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

/// What the bowling side's captain keeps about a bowler, none of which changes during an innings.
struct BowlerNotes {
    effort: f64,
    can_bowl: bool,
}

struct Play<'a> {
    seed: i32,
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

    fn play(mut self) -> (InningsResult, Vec<OverRecord>) {
        loop {
            let bowler = self.choose_bowler();
            self.aggression = self.choose_approach();
            if self.bowl_over(bowler) {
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

    /// `SituationalBattingApproachChooser.choose`, for a side that isn't chasing.
    fn choose_approach(&self) -> Aggression {
        let mt = &self.mt;
        if mt.is_multi_day() {
            // An innings with no limit is never out of time
            return Aggression::Neutral;
        }
        let wickets_in_hand = TEAM_SIZE as i32 - 1 - self.wickets;
        const TAIL: i32 = 3;
        if mt.max_balls() <= 72 && wickets_in_hand > TAIL {
            return Aggression::Attack;
        }
        let phase = Phase::of(mt, mt.max_overs, self.overs());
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

    /// `BasedOnPreviousSpellBowlerChooser.choose`, outside a match: on a balanced pitch half way through its life,
    /// in neutral weather, with no rough to aim at and nothing known of the batters.
    fn choose_bowler(&self) -> usize {
        let size = self.over_bowlers.len();
        let other_end = size.checked_sub(1).map(|i| self.over_bowlers[i] as usize);
        let this_end = size.checked_sub(2).map(|i| self.over_bowlers[i] as usize);
        let this_end_before = size.checked_sub(3).map(|i| self.over_bowlers[i] as usize);
        let most = self.mt.max_overs_per_bowler();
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
            let strengths = self.conditions_preference(bowling, ball_age, build_pressure);
            let rating = self.expected_rating(bowling, batters.clone()) + strengths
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

    /// `BowlerStrengths.preference`, in neutral weather on a pitch that favours nobody.
    fn conditions_preference(&self, bowling: &Bowling, ball_age: i32, build_pressure: bool) -> f64 {
        const PITCH_PREFERENCE: f64 = 0.0;
        let extra_movement = movement_factor(bowling) - 1.0;
        let mut preference = weather_rating(bowling, Weather::NEUTRAL) + extra_movement * PITCH_PREFERENCE;
        if !bowling.style.is_spin() {
            let newness = clamp(1.0 - ball_age as f64 / NEW_BALL_OVERS as f64, 0.0, 1.0);
            let extra_swing = swing_factor(bowling) - 1.0;
            preference += extra_swing * ball_age_rating(bowling.style, ball_age)
                + newness * (bowling.swing - bowling.overall) as f64 * 0.5;
        }
        if build_pressure {
            preference += (bowling.accuracy - bowling.overall) as f64 * 0.5;
        }
        preference
    }

    /// `BasedOnPreviousSpellBowlerChooser.expectedRating`.
    fn expected_rating<'b>(&self, bowling: &Bowling, batters: impl Iterator<Item = &'b Batting> + Clone) -> f64 {
        const PITCH_PREFERENCE: f64 = 0.0;
        let spin = bowling.style.is_spin();
        let mut style = CompensatedSum::new();
        for batting in batters.clone() {
            let against = if spin { batting.spin } else { batting.seam };
            style.add((batting.overall - against).max(0) as f64 / 2.0 * 0.5);
        }
        let rating = bowling.overall as f64 + PITCH_PREFERENCE;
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

    /// `BattingOrderCaptain.nextBatter`, for a side that isn't chasing.
    fn next_batter(&self, legal_balls: i32, survivor: usize) -> usize {
        let next = self.yet_to_bat().next().expect("somebody is waiting");
        let mt = &self.mt;
        let overs_per_day = self.overs_per_session * SESSIONS_PER_DAY;
        if mt.is_multi_day() && overs_per_day != 0 {
            let elapsed = self.overs();
            let left_today = overs_per_day - elapsed % overs_per_day;
            let last_ball_of_day = left_today == 1 && legal_balls == mt.balls_per_over;
            if elapsed / overs_per_day < mt.days - 1 && left_today <= 8 && !last_ball_of_day {
                return self.nightwatchman(next, survivor);
            }
        }
        if Phase::of(mt, mt.max_overs, self.overs()) == Phase::DeathOvers {
            return self.hitter(next);
        }
        next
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
    /// Returns whether the innings is over.
    fn bowl_over(&mut self, bowler: usize) -> bool {
        let over = self.overs();
        let mt = self.mt;
        if over > 0 && self.overs_per_session != 0 && over % self.overs_per_session == 0 {
            // A session has just ended, so everyone who has batted starts again after the break
            for state in self.states.iter_mut() {
                state.balls_since_break = 0;
            }
        }
        let phase = Phase::of(&mt, mt.max_overs, over);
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
                pitch: Pitch::MIDWAY,
                ball_age: self.ball_age(),
                fatigue: rating_cost(self.tiredness[bowler].total()),
                keeping,
                weather: Weather::NEUTRAL,
                phase,
                arm: self.arm(bowler),
            },
        );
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
        let mut legal_balls = 0;
        let mut wickets_in_over = 0u8;
        let mut runs_in_over = 0;
        let mut bowler_wicket = false;
        let mut all_out = false;
        while legal_balls < mt.balls_per_over {
            let striker = self.striker.expect("a batter on strike");
            let non_striker = self.non_striker.expect("a batter at the other end");
            let state = self.states[striker];
            let batter = &batting[striker];
            let partner = &batting[non_striker];
            if !matches!(&matchups[striker], Some((with, _)) if *with == non_striker) {
                matchups[striker] = Some((
                    non_striker,
                    over_odds.matchup(batter, self.batting_form[striker], role_fits[striker], partner),
                ));
            }
            let matchup = &matchups[striker].as_ref().expect("just worked out").1;
            let farming = farming(&batter.batting, state.balls_faced, &partner.batting, legal_balls);
            let ball = over_odds.ball(matchup, &state, &self.pressure, farming, &mut self.balls);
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
                let (first, choice) = {
                    let mut waiting = self.yet_to_bat();
                    let first = waiting.next();
                    (first, first.is_some() && waiting.next().is_some())
                };
                let incoming = match first {
                    None => None,
                    Some(next) => {
                        let last_ball_of_innings = legal_balls == mt.balls_per_over && over + 1 >= mt.max_overs;
                        Some(if choice && !last_ball_of_innings { self.next_batter(legal_balls, survivor) } else { next })
                    }
                };
                if let Some(incoming) = incoming {
                    self.scores[incoming].batted = true;
                    self.in_so_far += 1;
                    self.came_in[incoming] = self.in_so_far;
                }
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
        let bowled = self.overs();
        for (p, tired) in self.tiredness.iter_mut().enumerate() {
            let effort = if p == bowler { self.notes[p].effort } else { 0.0 };
            *tired = tired.after(effort, bowled, self.overs_per_session);
        }
        if mt.is_multi_day() {
            self.count_for_new_ball(bowled, bowler_wicket);
        }

        if all_out || bowled >= mt.max_overs {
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
        if due && (!still_working || self.wickets >= 7 || age >= 100) {
            self.ball_taken_after = bowled;
        }
    }

    /// `DeclarationRule.forSingleInnings`: the first innings of a match played from the start of its first day.
    fn should_declare(&self) -> bool {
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

/// How much doubt there is about a decision: the worst of three draws for a wrong one, the best for a right one.
fn doubt(random: &mut SplittableRandom, wrong: bool) -> i32 {
    let mut doubt = random.next_below(101);
    for _ in 1..3 {
        let next = random.next_below(101);
        doubt = if wrong { doubt.max(next) } else { doubt.min(next) };
    }
    doubt
}
