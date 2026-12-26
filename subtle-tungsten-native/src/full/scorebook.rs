//! `Innings`, `Over`, `PartOver`, `BallResult`, `Appeal`, `RetiredHurt`, `FreeHit`, `InningsPhase` and `Team`'s rules.
//!
//! The signatures are what the other modules are written against, so change one only by adding to it. `InningsPhase` is
//! `Phase`, in `model`. What only a user's match or a super over needs is left out: kept fields, the user's own new-ball
//! calls, and limits on who may bat or bowl.

use std::borrow::Cow;

use super::matches::{DayNight, Match};
use super::types::*;

/// A set of the match's players, which is copied rather than allocated as these are asked for before every over.
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
pub struct PlayerSet([u64; 4]);

impl PlayerSet {
    pub const EMPTY: PlayerSet = PlayerSet([0; 4]);

    pub fn insert(&mut self, player: PlayerId) {
        self.0[(player.0 >> 6) as usize] |= 1 << (player.0 & 63);
    }

    pub fn remove(&mut self, player: PlayerId) {
        self.0[(player.0 >> 6) as usize] &= !(1 << (player.0 & 63));
    }

    pub fn contains(&self, player: PlayerId) -> bool {
        self.0[(player.0 >> 6) as usize] & 1 << (player.0 & 63) != 0
    }

    pub fn is_empty(&self) -> bool {
        self.0 == [0; 4]
    }

    pub fn len(&self) -> usize {
        self.0.iter().map(|word| word.count_ones() as usize).sum()
    }

    pub fn add_all(&mut self, others: &PlayerSet) {
        for (word, other) in self.0.iter_mut().zip(others.0) {
            *word |= other;
        }
    }

    /// The players in the order of their ids, where the Java's sets have no order to rely on.
    pub fn iter(&self) -> impl Iterator<Item = PlayerId> + '_ {
        (0..=u8::MAX).map(PlayerId).filter(|p| self.contains(*p))
    }
}

impl FromIterator<PlayerId> for PlayerSet {
    fn from_iter<I: IntoIterator<Item = PlayerId>>(players: I) -> PlayerSet {
        let mut set = PlayerSet::EMPTY;
        players.into_iter().for_each(|p| set.insert(p));
        set
    }
}

impl Extend<PlayerId> for PlayerSet {
    fn extend<I: IntoIterator<Item = PlayerId>>(&mut self, players: I) {
        players.into_iter().for_each(|p| self.insert(p));
    }
}

/// `InningsStatus`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum InningsStatus {
    New,
    InProgress,
    Complete,
}

impl Team {
    pub const FULL: usize = 11;
    pub const FEWEST: usize = 8;

    /// How many of the side a field places, being all but the bowler and the keeper.
    pub fn fielders(&self) -> usize {
        self.players.len() - 2
    }

    pub fn contains(&self, player: PlayerId) -> bool {
        self.players.contains(&player)
    }

    /// `players.indexOf(player)`.
    pub fn index_of(&self, player: PlayerId) -> Option<usize> {
        self.players.iter().position(|p| *p == player)
    }

    /// The side with `coming` in place of `out`, batting where they did.
    pub fn with_replacement(&self, out: PlayerId, coming: PlayerId, cast: &Cast) -> Team {
        let index = self.index_of(out).expect("only one of the side is replaced");
        assert!(!self.contains(coming), "nobody replaces a team-mate while already in the side");
        let mut players = self.players.clone();
        players[index] = coming;
        let keeper = if self.keeper == Some(out) {
            players.iter().copied().find(|p| cast[*p].ratings.keeper)
        } else {
            self.keeper
        };
        let captain = if self.captain == Some(out) {
            // The replacement has only just arrived, so the vice-captain is one of the others
            Team::best_captain(players.iter().copied().filter(|p| *p != coming), cast)
        } else {
            self.captain
        };
        Team { id: self.id, name: self.name.clone(), players, keeper, captain }
    }

    /// Who of the players would best captain them, the first of them between equals, or `None` if nobody is rated.
    pub fn best_captain(players: impl IntoIterator<Item = PlayerId>, cast: &Cast) -> Option<PlayerId> {
        let mut best = None;
        let mut best_score = i32::MIN;
        for id in players {
            let player = &cast[id];
            if !Team::captaincy_rated(player) {
                continue;
            }
            let score = Team::captaincy_score(player);
            if score > best_score {
                best = Some(id);
                best_score = score;
            }
        }
        best
    }

    pub fn captaincy_score(player: &Player) -> i32 {
        let batting = &player.ratings.batting;
        player.captaincy.management + player.captaincy.tactics + batting.composure - batting.overall
    }

    pub fn captaincy_rated(player: &Player) -> bool {
        let batting = &player.ratings.batting;
        player.captaincy != CaptaincyRatings::AVERAGE || batting.composure != batting.overall
    }
}

impl Appeal {
    /// An appeal the side that may review has yet to decide on.
    pub fn pending(kind: WicketType, fielder: Option<PlayerId>, given_out: bool, out: bool, doubt: i32) -> Appeal {
        Appeal { kind, fielder, given_out, out, doubt, status: AppealStatus::Pending }
    }

    /// The side that may ask for a review: the one the umpire's decision went against.
    pub fn reviewer(&self) -> Side {
        if self.given_out {
            Side::Batting
        } else {
            Side::Bowling
        }
    }

    pub fn stands_as_out(&self) -> bool {
        if self.status == AppealStatus::Overturned {
            !self.given_out
        } else {
            self.given_out
        }
    }

    pub fn with_status(self, status: AppealStatus) -> Appeal {
        Appeal { status, ..self }
    }

    /// How many reviews the side has lost: only those that find the umpire right are used up.
    pub fn reviews_lost(balls: &[BallResult], side: Side) -> i32 {
        balls
            .iter()
            .filter_map(|ball| ball.appeal)
            .filter(|appeal| appeal.status == AppealStatus::Upheld && appeal.reviewer() == side)
            .count() as i32
    }
}

impl Injury {
    /// Whether the batter may come back later in the innings.
    pub fn resumes(self) -> bool {
        self == Injury::Knock
    }
}

impl RetiredHurt {
    pub fn new(injury: Injury) -> RetiredHurt {
        RetiredHurt { injury, replacement: None }
    }

    pub fn awaiting_replacement(&self) -> bool {
        self.injury == Injury::Concussion && self.replacement.is_none()
    }

    pub fn with_replacement(self, replacement: PlayerId) -> RetiredHurt {
        debug_assert!(self.awaiting_replacement(), "somebody has to be waiting to be replaced");
        RetiredHurt { replacement: Some(replacement), ..self }
    }
}

impl Fumble {
    /// Whether the overthrows reached the rope, which counts four on top of what had been run.
    pub fn to_the_rope(&self) -> bool {
        self.kind == FumbleKind::Overthrow && self.runs == 4
    }
}

impl BallResult {
    pub fn new(
        runs: i32,
        wicket: bool,
        batter: PlayerId,
        wicket_type: Option<WicketType>,
        fielder: Option<PlayerId>,
        extra: Option<Extra>,
    ) -> BallResult {
        BallResult {
            runs,
            wicket,
            batter,
            wicket_type,
            fielder,
            extra,
            non_striker: None,
            non_striker_out: false,
            missed: None,
            appeal: None,
            trajectory: None,
            shot: None,
            retired: None,
            fumble: None,
            rare_call: None,
        }
    }

    /// `BallResult.runOut`: the runs are those completed before it.
    pub fn run_out(runs: i32, batter: PlayerId, non_striker_out: bool) -> BallResult {
        BallResult { non_striker_out, ..BallResult::new(runs, true, batter, Some(WicketType::RunOut), None, None) }
    }

    /// `BallResult.extra`: the runs are every one scored, a penalty included.
    pub fn extra(extra: Extra, runs: i32, batter: PlayerId) -> BallResult {
        BallResult::new(runs, false, batter, None, None, Some(extra))
    }

    /// `BallResult.missedChance`: a dot ball off which a chance went.
    pub fn missed_chance(batter: PlayerId, missed: MissedChance) -> BallResult {
        BallResult { missed: Some(missed), ..BallResult::new(0, false, batter, None, None, None) }
    }

    /// The ball as it is if its run out didn't happen, with the runs that stand.
    pub fn not_run_out(self, runs: i32) -> BallResult {
        debug_assert_eq!(self.wicket_type, Some(WicketType::RunOut));
        // With no dismissal there's no fielder in it, and a ball with a wicket had no missed chance, appeal or fumble
        BallResult {
            runs,
            wicket: false,
            wicket_type: None,
            fielder: None,
            non_striker_out: false,
            missed: None,
            appeal: None,
            fumble: None,
            rare_call: None,
            ..self
        }
    }

    pub fn with_fielder(self, fielder: Option<PlayerId>) -> BallResult {
        BallResult { fielder, ..self }
    }

    pub fn with_non_striker(self, non_striker: Option<PlayerId>) -> BallResult {
        BallResult { non_striker, ..self }
    }

    /// The delivery as the umpire's decision on the appeal leaves it: a wicket, or a dot ball.
    pub fn with_appeal(self, appeal: Appeal) -> BallResult {
        let out = appeal.stands_as_out();
        BallResult {
            runs: 0,
            wicket: out,
            wicket_type: if out { Some(appeal.kind) } else { None },
            fielder: if out { appeal.fielder } else { None },
            extra: None,
            non_striker_out: false,
            missed: None,
            appeal: Some(appeal),
            retired: None,
            fumble: None,
            rare_call: None,
            ..self
        }
    }

    pub fn with_trajectory(self, trajectory: Option<Trajectory>) -> BallResult {
        BallResult { trajectory, ..self }
    }

    pub fn with_shot(self, shot: Option<Shot>) -> BallResult {
        BallResult { shot, ..self }
    }

    pub fn with_retired(self, retired: Option<RetiredHurt>) -> BallResult {
        BallResult { retired, ..self }
    }

    /// The ball, with the runs the fielder's error gave away added to the batter's.
    pub fn with_fumble(self, fumble: Fumble) -> BallResult {
        BallResult { runs: self.runs + fumble.runs, fumble: Some(fumble), ..self }
    }

    /// The ball as the call leaves it: a run fewer for a short run, and only the penalty's with a penalty.
    pub fn with_rare_call(self, call: RareCall) -> BallResult {
        let runs = if call == RareCall::ShortRun { self.runs - 1 } else { call.to_batting_side() };
        BallResult { runs, rare_call: Some(call), ..self }
    }

    pub fn ran_short(&self) -> bool {
        self.rare_call == Some(RareCall::ShortRun)
    }

    pub fn penalty_runs(&self) -> i32 {
        self.rare_call.map_or(0, RareCall::to_batting_side)
    }

    pub fn awaiting_review(&self) -> bool {
        self.appeal.is_some_and(|appeal| appeal.status == AppealStatus::Pending)
    }

    /// Settles a ball awaiting a review, which shows what really happened if it's asked for.
    pub fn decide_review(self, review: bool) -> BallResult {
        let appeal = self.appeal.expect("there's an appeal to review");
        debug_assert_eq!(appeal.status, AppealStatus::Pending);
        self.with_appeal(appeal.with_status(if !review {
            AppealStatus::NotReviewed
        } else if appeal.out == appeal.given_out {
            AppealStatus::Upheld
        } else {
            AppealStatus::Overturned
        }))
    }

    /// Who is out, or `None` if there's no wicket.
    pub fn dismissed(&self) -> Option<PlayerId> {
        if !self.wicket {
            None
        } else if self.non_striker_out {
            debug_assert!(self.non_striker.is_some(), "the non-striker is out, but who they were isn't known");
            self.non_striker
        } else {
            Some(self.batter)
        }
    }

    pub fn is_legal(&self) -> bool {
        !self.extra.is_some_and(Extra::rebowled)
    }

    /// Whether it counts towards the balls the batter has faced, which every delivery but a wide does.
    pub fn faced(&self) -> bool {
        self.extra != Some(Extra::Wide)
    }

    /// The runs credited to the batter.
    pub fn batter_runs(&self) -> i32 {
        match self.extra {
            None => self.runs - self.penalty_runs(),
            Some(Extra::NoBall) => self.runs - 1,
            Some(_) => 0,
        }
    }

    pub fn extra_runs(&self) -> i32 {
        self.runs - self.batter_runs()
    }

    /// The runs charged to the bowler: everything but byes, leg-byes and penalty runs.
    pub fn bowler_runs(&self) -> i32 {
        if self.extra.is_none_or(Extra::rebowled) {
            self.runs - self.penalty_runs()
        } else {
            0
        }
    }

    /// The runs the batters ran, or scored as a boundary, counting one that was short; when odd, they've changed ends.
    pub fn runs_run(&self) -> i32 {
        (if self.is_legal() { self.runs } else { self.runs - 1 }) - self.penalty_runs() + self.ran_short() as i32
    }
}

/// `Over.legalBalls`.
pub fn legal_balls(balls: &[BallResult]) -> i32 {
    balls.iter().filter(|b| b.is_legal()).count() as i32
}

impl Over {
    pub fn legal_balls(&self) -> i32 {
        legal_balls(&self.balls)
    }
}

impl PartOver {
    pub fn start(bowler: PlayerId, striker: Option<PlayerId>, non_striker: Option<PlayerId>) -> PartOver {
        // Room for an over and a few extras, so that few overs need it grown
        PartOver { bowler, balls: Vec::with_capacity(8), striker, non_striker }
    }

    pub fn awaiting_review(&self) -> bool {
        self.balls.last().is_some_and(BallResult::awaiting_review)
    }

    /// Settles the review the over is waiting on. A batter reprieved goes back on strike; one now out leaves it empty.
    pub fn decide_review(mut self, review: bool) -> PartOver {
        let last = self.balls.last_mut().expect("there's a ball to review");
        let before = *last;
        let after = before.decide_review(review);
        *last = after;
        // An appealed ball scores nothing, so its batter was on strike and the batters haven't crossed
        if before.wicket != after.wicket {
            self.striker = if after.wicket { None } else { Some(after.batter) };
        }
        self
    }

    /// The batter concussed by the last ball, whose replacement has yet to be chosen.
    pub fn awaiting_replacement(&self) -> Option<PlayerId> {
        let last = self.balls.last()?;
        last.retired.is_some_and(|retired| retired.awaiting_replacement()).then_some(last.batter)
    }

    /// Brings on a replacement for the batter concussed by the last ball, whose end is still empty.
    pub fn with_replacement(mut self, replacement: PlayerId) -> PartOver {
        let last = self.balls.last_mut().expect("there's a ball that hurt somebody");
        last.retired = last.retired.map(|retired| retired.with_replacement(replacement));
        self
    }

    pub fn needs_batter(&self) -> bool {
        self.striker.is_none() || self.non_striker.is_none()
    }

    pub fn legal_balls(&self) -> i32 {
        legal_balls(&self.balls)
    }

    /// The part-over with the new batter at whichever end is empty.
    pub fn with_new_batter(mut self, batter: PlayerId) -> PartOver {
        debug_assert!(self.needs_batter(), "both batters are already in");
        if self.striker.is_none() {
            self.striker = Some(batter);
        } else {
            self.non_striker = Some(batter);
        }
        self
    }
}

/// `FreeHit`.
pub struct FreeHit;

impl FreeHit {
    /// Whether the next delivery is a free hit: the latest of these that wasn't a wide was a no-ball.
    pub fn is_next(match_type: &MatchType, over_so_far: &[BallResult]) -> bool {
        !match_type.is_multi_day()
            && over_so_far.iter().rev().map(|ball| ball.extra).find(|extra| *extra != Some(Extra::Wide))
                == Some(Some(Extra::NoBall))
    }
}

/// What the finished overs come to, counted as each is added, as the Java does. A part-over's balls are never in it.
#[derive(Clone, Debug, Default)]
struct Counts {
    runs: i32,
    wickets: i32,
    balls: i32,
    /// Everyone who has batted at either end.
    batted: PlayerSet,
    /// By player id, like `bowled` and `last_bowled`; anyone past the end has none.
    faced: Vec<i32>,
    bowled: Vec<i32>,
    /// How many overs had been bowled once the player's latest was.
    last_bowled: Vec<i32>,
    /// The reviews the batting side and the bowling side have lost.
    reviews_lost: [i32; 2],
    /// Those who retired with a knock and aren't back, with how many balls had been bowled when they did.
    resting: Vec<(PlayerId, i32)>,
    hurt: PlayerSet,
    replaced: PlayerSet,
}

fn get(counts: &[i32], player: PlayerId) -> i32 {
    counts.get(player.0 as usize).copied().unwrap_or(0)
}

fn at(counts: &mut Vec<i32>, player: PlayerId) -> &mut i32 {
    let index = player.0 as usize;
    if counts.len() <= index {
        counts.resize(index + 1, 0);
    }
    &mut counts[index]
}

/// `NewBallCalls`: after which overs a side chose to take a new ball, in order, and how many it has chosen for.
#[derive(Clone, Debug, Default, PartialEq, Eq)]
pub struct NewBallCalls {
    pub taken_after: Vec<i32>,
    pub through: i32,
}

/// `Innings`. Start one with `Innings::new`, and change its overs only through its methods, which keep the counts.
#[derive(Clone, Debug)]
pub struct Innings {
    pub match_type: MatchType,
    /// The side batting as it stood once the finished overs were bowled. `batting_side` has the part-over's too.
    pub batting_team: Team,
    pub starting_team: Team,
    pub bowling_team: Team,
    pub overs: Vec<Over>,
    pub part_over: Option<PartOver>,
    pub status: InningsStatus,
    pub declared: bool,
    pub runs_to_win: Option<i32>,
    pub max_overs: Option<i32>,
    /// By player id; anyone past its end, or never told, is `Neutral`.
    pub aggression: Vec<Aggression>,
    pub field_changes: Vec<FieldChange>,
    pub unfit: Vec<PlayerId>,
    pub rollings: Option<Vec<Rolled>>,
    pub opening_penalties: i32,
    pub fielders_yet_to_bat: bool,
    pub substitutes: Vec<PlayerId>,
    /// How many of the batting side may bat, in a super over, and who has bowled in an earlier one and so can't.
    pub batters_allowed: usize,
    pub barred: Vec<PlayerId>,
    /// The new balls the user took and left when their side was in the field, or `None` for a side that never chose.
    pub new_ball_calls: Option<NewBallCalls>,
    /// When the evenings of the day-night match it's part of are, or `None` in any other.
    pub day_night: Option<DayNight>,
    counts: Counts,
    runs: i32,
    wickets: i32,
}

impl Innings {
    /// How many balls a batter who has retired hurt with a knock sits out before they can resume.
    pub const RECOVERY_BALLS: i32 = 30;

    pub fn new(bowling_team: Team, batting_team: Team, match_type: MatchType) -> Innings {
        Innings {
            match_type,
            starting_team: batting_team.clone(),
            batting_team,
            bowling_team,
            overs: Vec::new(),
            part_over: None,
            status: InningsStatus::New,
            declared: false,
            runs_to_win: None,
            max_overs: None,
            aggression: Vec::new(),
            field_changes: Vec::new(),
            unfit: Vec::new(),
            rollings: None,
            opening_penalties: 0,
            fielders_yet_to_bat: false,
            substitutes: Vec::new(),
            batters_allowed: usize::MAX,
            barred: Vec::new(),
            new_ball_calls: None,
            day_night: None,
            counts: Counts::default(),
            runs: 0,
            wickets: 0,
        }
    }

    /// `withSubstitutes`: the bowling side's players outside its XI, in the order they'd come on to field.
    pub fn with_substitutes(mut self, substitutes: Vec<PlayerId>) -> Innings {
        self.substitutes = substitutes;
        self
    }

    /// `restore`: as it stands with these overs bowled, once everything else it's told of has been set.
    #[allow(clippy::too_many_arguments)]
    pub fn restored(
        mut self,
        overs: Vec<Over>,
        part_over: Option<PartOver>,
        status: InningsStatus,
        declared: bool,
        runs_to_win: Option<i32>,
        max_overs: i32,
        cast: &Cast,
    ) -> Innings {
        self.overs.reserve(overs.len());
        for over in overs {
            self.count(&over, cast);
            self.overs.push(over);
        }
        self.part_over = part_over;
        self.status = status;
        self.declared = declared;
        self.runs_to_win = runs_to_win;
        self.set_max_overs(max_overs);
        self.extract_runs_and_wickets();
        self
    }

    /// `limitedTo`: holds the innings to a super over's rules.
    pub fn limited_to(mut self, batters: usize, barred: Vec<PlayerId>) -> Innings {
        self.batters_allowed = batters;
        self.barred = barred;
        self
    }

    /// `offerRollers`: has the batting side's captain asked for a roller whenever they may have one.
    pub fn offer_rollers(mut self) -> Innings {
        self.rollings.get_or_insert_with(Vec::new);
        self
    }

    /// `comingAfter`: tells the innings where it comes in its match, which is `before` as it stands before it.
    pub fn coming_after(mut self, before: &Match) -> Innings {
        self.opening_penalties = before.penalties_owed_to(&self.starting_team);
        self.fielders_yet_to_bat = before.inningses.is_empty();
        self.extract_runs_and_wickets();
        self
    }

    /// Adds a finished over to what the finished overs come to. The last of `overs` is the one counted.
    fn count(&mut self, over: &Over, cast: &Cast) {
        let counts = &mut self.counts;
        *at(&mut counts.bowled, over.bowler) += 1;
        *at(&mut counts.last_bowled, over.bowler) = self.overs.len() as i32 + 1;
        for ball in &over.balls {
            counts.balls += 1;
            counts.runs += ball.runs;
            counts.wickets += ball.wicket as i32;
            counts.batted.insert(ball.batter);
            if ball.faced() {
                *at(&mut counts.faced, ball.batter) += 1;
            }
            if let Some(non_striker) = ball.non_striker {
                counts.batted.insert(non_striker);
            }
            if !counts.resting.is_empty() {
                // Back at the crease, so no longer resting
                counts.resting.retain(|(p, _)| *p != ball.batter && Some(*p) != ball.non_striker);
            }
            if let Some(retired) = ball.retired {
                if retired.injury.resumes() {
                    counts.resting.push((ball.batter, counts.balls));
                } else {
                    counts.hurt.insert(ball.batter);
                }
                if let Some(replacement) = retired.replacement {
                    counts.replaced.insert(ball.batter);
                    self.batting_team = self.batting_team.with_replacement(ball.batter, replacement, cast);
                }
            }
            if let Some(appeal) = ball.appeal {
                if appeal.status == AppealStatus::Upheld {
                    counts.reviews_lost[appeal.reviewer() as usize] += 1;
                }
            }
        }
    }

    fn extract_runs_and_wickets(&mut self) {
        self.runs = self.get_runs_in_finished_overs();
        self.wickets = self.counts.wickets;
        if let Some(part_over) = &self.part_over {
            for ball in &part_over.balls {
                self.runs += ball.runs;
                self.wickets += ball.wicket as i32;
            }
        }
    }

    pub fn get_runs(&self) -> i32 {
        self.runs
    }

    pub fn get_runs_in_finished_overs(&self) -> i32 {
        self.opening_penalties + self.counts.runs
    }

    pub fn get_wickets(&self) -> i32 {
        self.wickets
    }

    /// `getBattingTeam`: the side batting as it stands, with any replacement made in an over stopped part way.
    pub fn get_batting_team(&self, cast: &Cast) -> Cow<'_, Team> {
        self.batting_side(self.part_over.as_ref(), cast)
    }

    /// The side batting once `current`, which needn't have been stored yet, has been bowled.
    pub fn batting_side(&self, current: Option<&PartOver>, cast: &Cast) -> Cow<'_, Team> {
        let mut side = Cow::Borrowed(&self.batting_team);
        for ball in current.map_or(&[][..], |part| &part.balls) {
            if let Some(replacement) = ball.retired.and_then(|retired| retired.replacement) {
                side = Cow::Owned(side.with_replacement(ball.batter, replacement, cast));
            }
        }
        side
    }

    /// The batters hurt too badly to bat again in this innings, who bowl no more in the match either.
    pub fn get_hurt(&self) -> PlayerSet {
        let mut hurt = self.counts.hurt;
        for ball in self.part_over.iter().flat_map(|part| &part.balls) {
            if ball.retired.is_some_and(|retired| !retired.injury.resumes()) {
                hurt.insert(ball.batter);
            }
        }
        hurt
    }

    /// The concussed batters replaced in this innings, who take no further part in the match.
    pub fn get_replaced(&self) -> PlayerSet {
        let mut replaced = self.counts.replaced;
        for ball in self.part_over.iter().flat_map(|part| &part.balls) {
            if ball.retired.is_some_and(|retired| retired.replacement.is_some()) {
                replaced.insert(ball.batter);
            }
        }
        replaced
    }

    /// `copyAt`: a copy as it stood after some of its overs and the balls of the next, to be played on by itself.
    pub fn copy_at(&self, over_count: usize, part: Option<PartOver>, cast: &Cast) -> Innings {
        let exact = over_count == self.overs.len() && part == self.part_over;
        let mut copy = Innings::new(self.bowling_team.clone(), self.starting_team.clone(), self.match_type);
        copy.overs.reserve(over_count);
        for over in &self.overs[..over_count] {
            copy.count(over, cast);
            copy.overs.push(over.clone());
        }
        let balls = copy.balls_bowled(part.as_ref());
        copy.status = if exact {
            self.status
        } else if over_count == 0 && part.is_none() {
            InningsStatus::New
        } else {
            InningsStatus::InProgress
        };
        copy.declared = exact && self.declared;
        copy.runs_to_win = self.runs_to_win;
        copy.max_overs = Some(self.get_max_overs());
        copy.aggression.clone_from(&self.aggression);
        copy.field_changes = self.field_changes.iter().filter(|c| exact || c.ball <= balls).cloned().collect();
        copy.unfit.clone_from(&self.unfit);
        // A roller chosen for an over that hasn't begun is left for whoever plays the copy on to choose again
        let rolled_to = over_count as i32;
        copy.rollings = self.rollings.as_ref().map(|rollings| {
            let begun = |r: &&Rolled| r.over < rolled_to || (part.is_some() && r.over == rolled_to);
            rollings.iter().filter(begun).copied().collect()
        });
        copy.part_over = part;
        copy.substitutes.clone_from(&self.substitutes);
        copy.batters_allowed = self.batters_allowed;
        copy.barred.clone_from(&self.barred);
        copy.new_ball_calls = self.new_ball_calls.as_ref().map(|calls| NewBallCalls {
            taken_after: calls.taken_after.iter().copied().filter(|&over| over <= rolled_to).collect(),
            through: calls.through.min(rolled_to),
        });
        copy.opening_penalties = self.opening_penalties;
        copy.fielders_yet_to_bat = self.fielders_yet_to_bat;
        copy.day_night.clone_from(&self.day_night);
        copy.extract_runs_and_wickets();
        copy
    }

    /// Those of the reserves who could still replace a concussed batter.
    pub fn bench(&self, reserves: &[PlayerId], current: &PartOver, cast: &Cast) -> Vec<PlayerId> {
        let side = self.batting_side(Some(current), cast);
        let mut played = self.counts.batted;
        played.extend(current.balls.iter().map(|ball| ball.batter));
        reserves.iter().copied().filter(|p| !side.contains(*p) && !played.contains(*p)).collect()
    }

    /// `getFieldingTeam`: the side in the field for the next over.
    pub fn get_fielding_team(&self, cast: &Cast) -> Cow<'_, Team> {
        self.fielding_side(self.overs.len(), cast)
    }

    /// The side as it fields the over after `overs` of them, with substitutes in place of those hurt and gone.
    pub fn fielding_side(&self, overs: usize, cast: &Cast) -> Cow<'_, Team> {
        let bowling = &self.bowling_team;
        if self.unfit.is_empty() || self.substitutes.is_empty() {
            return Cow::Borrowed(bowling);
        }
        let mut leaving: Vec<(i32, usize, PlayerId)> = Vec::new();
        for &player in &self.unfit {
            let Some(index) = bowling.index_of(player).filter(|_| bowling.keeper != Some(player)) else {
                continue;
            };
            // Hurt bowling, so after the last over they bowled, or before the innings began
            let since = get(&self.counts.last_bowled, player);
            if since <= overs as i32 {
                leaving.push((since, index, player));
            }
        }
        leaving.sort_unstable();
        let mut fielding = Cow::Borrowed(bowling);
        let coming = self.substitutes.iter().filter(|p| !bowling.contains(**p));
        for ((_, _, player), &substitute) in leaving.iter().zip(coming) {
            fielding = Cow::Owned(fielding.with_replacement(*player, substitute, cast));
        }
        fielding
    }

    /// Adds a finished over. The Java then asks its captain whether to declare: do that after this, with
    /// `if innings.can_declare() && …`, which is false of an innings the over has ended.
    pub fn add_over(&mut self, over: Over, cast: &Cast) {
        assert!(self.status != InningsStatus::Complete, "no over is added to a complete innings");
        self.status = InningsStatus::InProgress;
        self.part_over = None;
        self.count(&over, cast);
        self.overs.push(over);
        self.extract_runs_and_wickets();
        if self.last_over_left_nobody()
            || self.overs.len() as i32 >= self.get_max_overs()
            || self.runs_to_win.is_some_and(|needed| self.runs >= needed)
        {
            self.status = InningsStatus::Complete;
        }
    }

    pub fn is_all_out(&self) -> bool {
        self.wickets >= self.get_wickets_to_lose()
            || (self.status == InningsStatus::Complete && self.part_over.is_none() && self.last_over_left_nobody())
    }

    /// `allOut` of the last over, which left an end that nobody could fill.
    fn last_over_left_nobody(&self) -> bool {
        self.overs.last().is_some_and(|over| over.next_striker.is_none() || over.next_non_striker.is_none())
    }

    pub fn set_runs_to_win(&mut self, runs_to_win: Option<i32>) {
        self.runs_to_win = runs_to_win;
    }

    pub fn get_max_overs(&self) -> i32 {
        self.max_overs.unwrap_or(self.match_type.max_overs)
    }

    pub fn set_max_overs(&mut self, max_overs: i32) {
        self.max_overs = Some(max_overs.min(self.match_type.max_overs));
    }

    /// Takes away overs the innings no longer has time for, ending it if it has bowled all it now can.
    pub fn cut_short(&mut self, max_overs: i32) {
        if self.status == InningsStatus::Complete || self.part_over.is_some() {
            return;
        }
        self.set_max_overs(self.get_max_overs().min(max_overs));
        if self.overs.len() as i32 >= self.get_max_overs() {
            self.status = InningsStatus::Complete;
        }
    }

    pub fn get_max_overs_per_bowler(&self) -> i32 {
        if self.match_type.is_multi_day() {
            i32::MAX
        } else {
            // Math.ceilDiv(overs, 5)
            (self.get_max_overs() + 4) / 5
        }
    }

    pub fn has_bowled_out_allowance(&self, bowler: PlayerId) -> bool {
        self.barred.contains(&bowler) || self.overs_bowled_by(bowler) >= self.get_max_overs_per_bowler()
    }

    /// `getCannotBowl`: the bowling side's players who are unfit, or barred from bowling.
    pub fn cannot_bowl(&self) -> Cow<'_, [PlayerId]> {
        if self.barred.is_empty() {
            Cow::Borrowed(&self.unfit)
        } else {
            Cow::Owned(self.unfit.iter().chain(&self.barred).copied().collect())
        }
    }

    /// How many finished overs the bowler has bowled in the innings.
    pub fn overs_bowled_by(&self, bowler: PlayerId) -> i32 {
        get(&self.counts.bowled, bowler)
    }

    pub fn get_wickets_to_lose(&self) -> i32 {
        self.batters_allowed.min(self.batting_team.players.len()) as i32 - 1
    }

    pub fn set_part_over(&mut self, part_over: Option<PartOver>) {
        if part_over.is_some() {
            assert!(self.status != InningsStatus::Complete, "nothing is bowled in a complete innings");
            self.status = InningsStatus::InProgress;
        }
        self.part_over = part_over;
        self.extract_runs_and_wickets();
    }

    pub fn next_striker(&self) -> Option<PlayerId> {
        match (&self.part_over, self.overs.last()) {
            (Some(part_over), _) => part_over.striker,
            (None, Some(over)) => over.next_striker,
            (None, None) => self.batting_team.players.first().copied(),
        }
    }

    pub fn next_non_striker(&self) -> Option<PlayerId> {
        match (&self.part_over, self.overs.last()) {
            (Some(part_over), _) => part_over.non_striker,
            (None, Some(over)) => over.next_non_striker,
            (None, None) => self.batting_team.players.get(1).copied(),
        }
    }

    /// The batters at the crease for the next ball, striker first, leaving out an empty end.
    pub fn batters_at_the_crease(&self) -> impl Iterator<Item = PlayerId> {
        [self.next_striker(), self.next_non_striker()].into_iter().flatten()
    }

    /// `yetToBat()`: the batters who are yet to come in, in batting order.
    pub fn yet_to_bat(&self, cast: &Cast) -> Vec<PlayerId> {
        match &self.part_over {
            Some(part_over) => self.yet_to_bat_in(part_over, cast),
            None => self.yet_to_bat_after(&[], self.next_striker(), self.next_non_striker(), &self.batting_team),
        }
    }

    /// `yetToBat(current)`, whose over needn't have been stored yet.
    pub fn yet_to_bat_in(&self, current: &PartOver, cast: &Cast) -> Vec<PlayerId> {
        let side = self.batting_side(Some(current), cast);
        self.yet_to_bat_after(&current.balls, current.striker, current.non_striker, &side)
    }

    fn yet_to_bat_after(
        &self,
        balls: &[BallResult],
        striker: Option<PlayerId>,
        non_striker: Option<PlayerId>,
        side: &Team,
    ) -> Vec<PlayerId> {
        let mut batted = self.counts.batted;
        for ball in balls {
            batted.insert(ball.batter);
            batted.extend(ball.non_striker);
        }
        batted.extend(striker);
        batted.extend(non_striker);
        let resting = self.resting(balls);
        let bowled = self.counts.balls + balls.len() as i32;
        let recovered = |player: PlayerId| {
            Some(player) != striker
                && Some(player) != non_striker
                && resting.iter().any(|(p, since)| *p == player && bowled - since >= Self::RECOVERY_BALLS)
        };
        let batters = side.players.iter().copied().take(self.batters_allowed);
        batters.filter(|p| !batted.contains(*p) || recovered(*p)).collect()
    }

    /// Those retired with a knock and not back once these balls have been bowled, with when they went.
    fn resting(&self, balls: &[BallResult]) -> Cow<'_, [(PlayerId, i32)]> {
        let mut resting = Cow::Borrowed(&self.counts.resting[..]);
        for (i, played) in balls.iter().enumerate() {
            if resting.is_empty() && played.retired.is_none() {
                continue;
            }
            let resting = resting.to_mut();
            resting.retain(|(p, _)| *p != played.batter && Some(*p) != played.non_striker);
            if played.retired.is_some_and(|retired| retired.injury.resumes()) {
                resting.push((played.batter, self.counts.balls + i as i32 + 1));
            }
        }
        resting
    }

    /// How many reviews the side has left, once `current`, or no part-over at all, has been bowled.
    pub fn reviews_left(&self, side: Side, current: Option<&PartOver>) -> i32 {
        let lost = self.counts.reviews_lost[side as usize]
            + current.map_or(0, |part| Appeal::reviews_lost(&part.balls, side));
        (self.match_type.reviews_per_innings() - lost).max(0)
    }

    /// How many balls the batter has faced, in the finished overs and `current`, not counting wides.
    pub fn balls_faced(&self, batter: PlayerId, current: Option<&PartOver>) -> i32 {
        let in_current =
            |part: &PartOver| part.balls.iter().filter(|ball| ball.faced() && ball.batter == batter).count() as i32;
        get(&self.counts.faced, batter) + current.map_or(0, in_current)
    }

    pub fn can_declare(&self) -> bool {
        self.status != InningsStatus::Complete
            && self.part_over.is_none()
            && self.match_type.max_inningses_per_team > 1
            && self.runs_to_win.is_none()
    }

    /// Ends the innings by the batting side's choice.
    pub fn declare(&mut self) {
        assert!(self.can_declare(), "only an innings that can be declared is");
        if self.get_roller_for_next_over().is_some() {
            // The over it was for won't be bowled, and the next side's captain has their own choice to make
            self.rollings.as_mut().and_then(Vec::pop);
        }
        self.declared = true;
        self.status = InningsStatus::Complete;
    }

    /// Gives the innings up without batting.
    pub fn forfeit(&mut self) {
        assert!(self.status == InningsStatus::New, "only an innings that hasn't begun is forfeited");
        self.declare();
    }

    pub fn is_forfeited(&self) -> bool {
        self.declared && self.overs.is_empty()
    }

    pub fn get_aggression(&self, batter: PlayerId) -> Aggression {
        self.aggression.get(batter.0 as usize).copied().unwrap_or(Aggression::Neutral)
    }

    pub fn set_aggression(&mut self, batter: PlayerId, aggression: Aggression) {
        let index = batter.0 as usize;
        if self.aggression.len() <= index {
            self.aggression.resize(index + 1, Aggression::Neutral);
        }
        self.aggression[index] = aggression;
    }

    /// The phase of the next over, or of the one in progress if one is.
    pub fn phase(&self) -> Phase {
        Phase::of(&self.match_type, self.get_max_overs(), self.overs.len() as i32)
    }

    /// How many balls have been bowled in the innings, wides and no-balls included.
    pub fn balls_bowled(&self, current: Option<&PartOver>) -> i32 {
        self.counts.balls + current.map_or(0, |part| part.balls.len() as i32)
    }

    /// The field set for the next ball, or `None` if it's the standard one of the moment.
    pub fn get_field(&self) -> Option<&FieldSetting> {
        self.field_at(self.balls_bowled(self.part_over.as_ref()))
    }

    /// The field set for the ball at this index, or `None` if none had been set by then.
    pub fn field_at(&self, ball: i32) -> Option<&FieldSetting> {
        self.field_changes.iter().rev().find(|change| change.ball <= ball).map(|change| &change.setting)
    }

    /// Where the fielders stand for `current`'s next ball: the field set, or else the standard one.
    pub fn field_for(&self, current: &PartOver, cast: &Cast) -> Cow<'_, Field> {
        if let Some(setting) = self.field_at(self.balls_bowled(Some(current))) {
            return Cow::Borrowed(&setting.field);
        }
        let standard = FieldPreset::Standard.field(self.phase(), cast[current.bowler].style());
        let fielders = self.bowling_team.fielders();
        if fielders < Field::SIZE {
            Cow::Owned(standard.thinned_to(fielders))
        } else {
            Cow::Borrowed(standard)
        }
    }

    /// Sets the field from the next ball of `current`, or between overs. Any change for that ball or later goes.
    pub fn set_field(&mut self, setting: FieldSetting, current: Option<&PartOver>) {
        let ball = self.balls_bowled(current);
        while self.field_changes.last().is_some_and(|change| change.ball >= ball) {
            self.field_changes.pop();
        }
        if self.field_changes.last().is_none_or(|change| change.setting != setting) {
            self.field_changes.push(FieldChange { ball, setting });
        }
    }

    pub fn is_rollable(&self) -> bool {
        self.rollings.is_some()
    }

    pub fn get_rollings(&self) -> &[Rolled] {
        self.rollings.as_deref().unwrap_or(&[])
    }

    /// The roller chosen for the over about to begin, which may still be changed.
    pub fn get_roller_for_next_over(&self) -> Option<Roller> {
        let last = self.get_rollings().last()?;
        let waiting = self.part_over.is_none()
            && self.status != InningsStatus::Complete
            && last.over == self.overs.len() as i32;
        waiting.then_some(last.roller)
    }

    /// Rolls the pitch before the next over, in place of any roller already chosen for it.
    pub fn roll(&mut self, roller: Roller, elapsed: i32) {
        assert!(self.part_over.is_none() && self.status != InningsStatus::Complete, "it's rolled only before an over");
        let chosen = self.get_roller_for_next_over().is_some();
        let rolled = Rolled { over: self.overs.len() as i32, elapsed, roller };
        let rollings = self.rollings.as_mut().expect("the pitch is rolled in this innings");
        if chosen {
            rollings.pop();
        }
        rollings.push(rolled);
    }

    /// `getUnfit`.
    pub fn is_unfit(&self, player: PlayerId) -> bool {
        self.unfit.contains(&player)
    }

    /// Stops a fielder bowling again in the innings, as they're hurt.
    pub fn injure(&mut self, bowler: PlayerId) {
        if !self.is_unfit(bowler) {
            self.unfit.push(bowler);
        }
    }
}
