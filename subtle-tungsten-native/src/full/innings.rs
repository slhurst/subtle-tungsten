//! `engine.InningsCalculator`, for two captains who are both the computer's, so that an over never waits for anybody.

use super::captain::RulebookCaptain;
use super::delivery::{BallWear, GroundEffect};
use super::fielding::InTheField;
use super::fields::max_outside_circle;
use super::matches::{MatchFitness, OverRate};
use super::minds::{self, juncture, Led, MatchMinds};
use super::over::{Conditions, OnWicket, OverCalculator, OverResult, Reviews};
use super::scorebook::{Innings, InningsStatus};
use super::surface::PitchInPlay;
use super::types::*;
use super::workload::MatchStage;

/// What an over is bowled with, which the Java gives a calculator with its `with` methods.
pub struct OverSetting<'a> {
    pub cast: &'a Cast,
    pub pitch: &'a PitchInPlay<'a>,
    /// The match as the captains see it, whose workload and weather the over is bowled with too.
    pub stage: &'a MatchStage<'a>,
    pub ground: &'a MatchGround,
    pub fitness: &'a MatchFitness,
    /// The batting side's players who can still come on for a concussed batter.
    pub reserves: &'a [PlayerId],
}

/// `InningsCalculator`, as one that follows the innings being played.
#[derive(Clone, Debug)]
pub struct InningsCalculator {
    over_calculator: OverCalculator,
    following: minds::Following,
}

impl InningsCalculator {
    pub fn new(over_calculator: OverCalculator) -> InningsCalculator {
        InningsCalculator { over_calculator, following: minds::Following::default() }
    }

    /// Whoever plays the match calls this as each innings begins.
    pub fn start_innings(&mut self) {
        self.following.start_innings();
    }

    /// `calculateNextOver`. The Java's innings asks its captain whether to declare as the over is added to it, which is
    /// for the caller to do after this.
    pub fn calculate_next_over(
        &mut self,
        innings: &mut Innings,
        bowler: PlayerId,
        captain: &mut RulebookCaptain,
        setting: &OverSetting,
    ) {
        assert!(innings.status != InningsStatus::Complete, "no over is bowled in a complete innings");
        assert!(innings.part_over.is_none(), "an over between two computer sides never waits");
        assert!(innings.overs.last().is_none_or(|over| over.bowler != bowler), "nobody bowls two overs running");
        assert!(innings.bowling_team.contains(bowler), "a bowler is in the XI");
        assert!(innings.bowling_team.keeper != Some(bowler), "the wicketkeeper doesn't bowl");
        assert!(!innings.has_bowled_out_allowance(bowler), "a bowler has overs left");
        let start = PartOver::start(bowler, innings.next_striker(), innings.next_non_striker());
        self.bowl(innings, start, captain, setting);
    }

    /// `playOn`: the rest of an over stopped part way through, whatever it's waiting for, with the captain making any
    /// decision it needs first.
    pub fn play_on(&mut self, innings: &mut Innings, captain: &mut RulebookCaptain, setting: &OverSetting) {
        let cast = setting.cast;
        let part = innings.part_over.clone().expect("an over is part way through");
        if part.awaiting_review() {
            let appealed = part.balls[part.balls.len() - 1];
            let appeal = appealed.appeal.expect("a ball awaiting a review was appealed for");
            // The appeal's ball hasn't cost a review yet, and with nobody left to come in a wicket would end the innings
            let last_wicket = appealed.wicket && innings.yet_to_bat_in(&part, cast).is_empty();
            let left = innings.reviews_left(appeal.reviewer(), Some(&part));
            let side = match appeal.reviewer() {
                Side::Batting => Led::from(&*innings.get_batting_team(cast)),
                Side::Bowling => Led::from(&innings.bowling_team),
            };
            let at_stake = juncture(cast, innings, Some(&part));
            let decided =
                part.decide_review(captain.review(cast, side, appeal.doubt, left, last_wicket, at_stake));
            if !decided.needs_batter() {
                return self.bowl(innings, decided, captain, setting);
            }
            if let Some((from, _)) = after_stop(innings, decided, captain, setting) {
                self.bowl(innings, from, captain, setting);
            }
            return;
        }
        if part.awaiting_replacement().is_some() && !innings.bench(setting.reserves, &part, cast).is_empty() {
            if let Some((from, _)) = after_stop(innings, part, captain, setting) {
                self.bowl(innings, from, captain, setting);
            }
            return;
        }
        // Whoever stopped the over for a batter would have asked, so the captain is, even if it makes no difference
        let from = if part.needs_batter() {
            let batter = captain.next_batter(cast, innings, &part, setting.stage.workload);
            part.with_new_batter(batter)
        } else {
            part
        };
        self.bowl(innings, from, captain, setting);
    }

    fn minds(&mut self, innings: &Innings, state: &PartOver, setting: &OverSetting) -> MatchMinds {
        let OverSetting { cast, stage, ground, fitness, .. } = *setting;
        let (nerves, confidence) = (&fitness.nerves, &fitness.confidence);
        self.following.minds(cast, innings, Some(state), stage.workload, ground.home_team, nerves, confidence)
    }

    fn bowl(
        &mut self,
        innings: &mut Innings,
        start: PartOver,
        captain: &mut RulebookCaptain,
        setting: &OverSetting,
    ) {
        let OverSetting { cast, stage, .. } = *setting;
        let match_type = innings.match_type;
        let mut minds = self.minds(innings, &start, setting);
        let home = setting.ground.home_team;
        let knowing;
        let landing_on = if home == Some(innings.bowling_team.id) {
            knowing = setting.pitch.clone().knowing_every_patch();
            &knowing
        } else {
            setting.pitch
        };
        let pitch = setting.pitch.overall();
        let bowled = innings.overs.len();
        let runs_in_finished_overs = innings.get_runs_in_finished_overs();
        // Only a finished over can change the ball, so it's the same for the whole of this one
        let age = captain.take_new_ball(cast, innings).age;
        let ball_age = self.following.ball_changes.age_in_play(cast, &match_type, &innings.overs, age);
        let wear = BallWear::of(&match_type, ball_age);
        let behind_the_rate = OverRate::behind(innings, cast);
        // Breaks only come between overs, so the fielders are as tired for the whole of this one
        let in_the_field = InTheField::of(
            bowled as i32 - stage.workload.overs_before_latest_break(bowled as i32),
            if match_type.is_multi_day() { InTheField::SESSION_OVERS } else { innings.get_max_overs() },
            home == Some(innings.batting_team.id),
        )
        .with_yet_to_bat(innings.fielders_yet_to_bat);
        let ground = GroundEffect::of(setting.ground).judged_as(stage.category);
        let bowling_team = innings.get_fielding_team(cast).into_owned();
        let mut state = start;
        loop {
            if state.balls.last().is_none_or(|ball| ball.wicket) {
                captain.set_field(cast, innings, &state, stage);
                if behind_the_rate {
                    bring_one_in(cast, innings, &state);
                }
            }
            let runs_so_far = runs_in_finished_overs + state.balls.iter().map(|ball| ball.runs).sum::<i32>();
            let yet_to_bat = innings.yet_to_bat_in(&state, cast);
            let field = field_of(cast, innings, &state);
            let conditions = Conditions {
                cast,
                captain,
                history: &setting.fitness.history,
                match_type: &match_type,
                yet_to_bat: &yet_to_bat,
                bowling_team: &bowling_team,
                runs_needed: innings.runs_to_win.map(|needed| needed - runs_so_far),
                on_wicket: OnWicket::Stop,
                pitch,
                ball_age,
                weather: stage.weather,
                phase: innings.phase(),
                reviews: Reviews {
                    batting: innings.reviews_left(Side::Batting, Some(&state)),
                    bowling: innings.reviews_left(Side::Bowling, Some(&state)),
                    juncture: juncture(cast, innings, Some(&state)),
                },
                landing_on: Some(landing_on),
                // Overs alternate ends, and balls land at the end they're bowled towards
                end: End::of(bowled).opposite(),
                field: field.as_ref(),
                ground,
                category: stage.category,
                free_hits: true,
                knock_risk: setting.fitness.knock_risk,
                in_the_field,
                wear,
            };
            let stopped = match self.over_calculator.bowl(state, &conditions, &mut minds) {
                OverResult::Finished(over) => return innings.add_over(over, cast),
                OverResult::Stopped(stopped) => stopped,
            };
            let Some((from, replaced)) = after_stop(innings, stopped, captain, setting) else {
                return;
            };
            state = from;
            if replaced {
                // A replacement has joined the side, and needs a mind of their own
                minds = self.minds(innings, &state, setting);
            }
        }
    }
}

/// `afterStop`: a concussed batter is replaced first, if the side has anybody to bring on, and then the next batter goes
/// in. It gives the over to go on from and whether anyone was replaced, or nothing if nobody was left to come in, which
/// ends the innings.
fn after_stop(
    innings: &mut Innings,
    mut stopped: PartOver,
    captain: &RulebookCaptain,
    setting: &OverSetting,
) -> Option<(PartOver, bool)> {
    let OverSetting { cast, stage, .. } = *setting;
    let mut replaced = false;
    if stopped.awaiting_replacement().is_some() {
        let bench = innings.bench(setting.reserves, &stopped, cast);
        let coming = match bench[..] {
            [] => None,
            [only] => Some(only),
            _ => captain.replace_concussed(cast, innings, &stopped, &bench),
        };
        if let Some(coming) = coming {
            stopped = stopped.with_replacement(coming);
            // Kept as soon as it's made, as it changes who the side's players are
            innings.set_part_over(Some(stopped.clone()));
            replaced = true;
        }
    }
    let choices = innings.yet_to_bat_in(&stopped, cast);
    let Some(&next) = choices.first() else {
        let PartOver { bowler, balls, striker, non_striker } = stopped;
        innings.add_over(Over { bowler, balls, next_striker: striker, next_non_striker: non_striker }, cast);
        return None;
    };
    let last_ball_of_innings = stopped.legal_balls() == innings.match_type.balls_per_over
        && innings.overs.len() as i32 + 1 >= innings.get_max_overs();
    let batter = if choices.len() > 1 && !last_ball_of_innings {
        captain.next_batter(cast, innings, &stopped, stage.workload)
    } else {
        next
    };
    Some((stopped.with_new_batter(batter), replaced))
}

/// `InningsCalculator.fieldOf`: the field the next ball is bowled to, or none for the standard one of a full side.
fn field_of(cast: &Cast, innings: &Innings, current: &PartOver) -> Option<Field> {
    if innings.bowling_team.fielders() < Field::SIZE {
        return Some(innings.field_for(current, cast).into_owned());
    }
    innings.field_at(innings.balls_bowled(Some(current))).map(|setting| setting.field.clone())
}

/// `InningsCalculator.bringOneIn`: a side behind the over rate may have one fewer out in the deep.
fn bring_one_in(cast: &Cast, innings: &mut Innings, current: &PartOver) {
    let field = innings.field_for(current, cast);
    if field.count(Position::is_outside_circle) <= max_outside_circle(&innings.match_type, innings.phase(), true) {
        return;
    }
    let field = OverRate::brought_in(&field);
    let preset = match innings.field_at(innings.balls_bowled(Some(current))) {
        Some(setting) => setting.preset,
        None => Some(FieldPreset::Standard),
    };
    innings.set_field(FieldSetting { field, preset, adjusted: true }, Some(current));
}
