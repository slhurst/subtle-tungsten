//! `OverCalculator`, with its `Conditions`, `Reviews` and `Result`: an over bowled ball by ball.
//!
//! The Java's `Result.UnderReview` isn't here, as only a captain the user plays for ever has to be asked for a review.

use super::bowling::{
    Bouncer, BowlingSituation, Breeze, Delivering, SetUp, SetUpKind, SetUpReader, TargetChooser,
    VariationReader, Variations, Variety, WideLines,
};
use super::captain::RulebookCaptain;
use super::delivery::{BallWear, Delivery, GroundEffect, Pitched};
use super::fielding::{stance, FieldPlacement, Fielding, Fumbling, InTheField, Knocks, RareLaws, Struck, Umpiring};
use super::fields::{read_field, FieldReading};
use super::minds::{Juncture, MatchMinds};
use super::scorebook::{legal_balls, FreeHit};
use super::strokes::{Improvising, Strokeplay, UnorthodoxBall, UnorthodoxShots};
use super::surface::PitchInPlay;
use super::types::*;
use crate::ball::KeeperStance;
use crate::java_random::L32X64MixRandom;
use crate::model::AVERAGE_FIELDING;

/// `OverCalculator.Reviews`: how many each side has left as the over starts, and where the match stands then.
#[derive(Clone, Copy, Debug, Default, PartialEq)]
pub struct Reviews {
    pub batting: i32,
    pub bowling: i32,
    pub juncture: Juncture,
}

impl Reviews {
    fn left(&self, side: Side) -> i32 {
        match side {
            Side::Batting => self.batting,
            Side::Bowling => self.bowling,
        }
    }
}

/// `OverCalculator.OnWicket`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum OnWicket {
    SendInNext,
    Stop,
}

/// `OverCalculator.Conditions`, less the minds, which the over changes and so are passed beside it, and with what the
/// Java's minds hold that these don't: who has got whom out before, and the captain who decides on reviews.
#[derive(Clone, Copy, Debug)]
pub struct Conditions<'a> {
    pub cast: &'a Cast,
    pub captain: &'a RulebookCaptain,
    pub history: &'a HeadToHead,
    pub match_type: &'a MatchType,
    pub yet_to_bat: &'a [PlayerId],
    /// Whoever is in the field (`Innings.fielding_side`), the bowler among them.
    pub bowling_team: &'a Team,
    pub runs_needed: Option<i32>,
    pub on_wicket: OnWicket,
    pub pitch: Pitch,
    pub ball_age: i32,
    pub weather: Weather,
    pub phase: Phase,
    pub reviews: Reviews,
    /// The pitch each ball lands on, or none for balls that aren't landed.
    pub landing_on: Option<&'a PitchInPlay<'a>>,
    /// The end the over is bowled towards, which `ground` is turned to.
    pub end: End,
    /// The field that's set, or none for the standard one.
    pub field: Option<&'a Field>,
    pub ground: GroundEffect,
    pub category: Category,
    pub free_hits: bool,
    pub knock_risk: f64,
    pub in_the_field: InTheField,
    pub wear: BallWear,
}

impl<'a> Conditions<'a> {
    /// `Conditions.of`: an over with nothing else going on, to be changed with struct update syntax.
    pub fn of(
        cast: &'a Cast,
        captain: &'a RulebookCaptain,
        history: &'a HeadToHead,
        match_type: &'a MatchType,
        bowling_team: &'a Team,
    ) -> Conditions<'a> {
        Conditions {
            cast,
            captain,
            history,
            match_type,
            yet_to_bat: &[],
            bowling_team,
            runs_needed: None,
            on_wicket: OnWicket::SendInNext,
            pitch: Pitch::MIDWAY,
            ball_age: 0,
            weather: Weather::NEUTRAL,
            phase: Phase::None,
            reviews: Reviews::default(),
            landing_on: None,
            end: End::B,
            field: None,
            ground: GroundEffect::new(Boundary::REFERENCE),
            category: Category::Men,
            free_hits: false,
            knock_risk: 0.0,
            in_the_field: InTheField::AS_CALIBRATED,
            wear: BallWear::NEUTRAL,
        }
    }
}

/// `OverCalculator.Result`.
#[derive(Clone, Debug, PartialEq)]
pub enum OverResult {
    Finished(Over),
    /// Stopped for a batter to be sent in, or a concussed one replaced.
    Stopped(PartOver),
}

/// `OverCalculator`, with the generators it draws from as a match goes on.
#[derive(Clone, Debug)]
pub struct OverCalculator {
    /// `AttributeBasedBallCalculator`'s generator.
    pub ball_calculator: L32X64MixRandom,
    pub fielding: Fielding,
    pub umpiring: Umpiring,
    pub delivering: Delivering,
    pub strokeplay: Strokeplay,
    pub knocks: Knocks,
    pub fumbling: Fumbling,
    pub variations: Variations,
    pub improvising: Improvising,
    pub rare_laws: RareLaws,
}

impl OverCalculator {
    /// `OverCalculator.bowl`: the rest of an over, from where `start` leaves it.
    pub fn bowl(&mut self, start: PartOver, conditions: &Conditions, minds: &mut MatchMinds) -> OverResult {
        let Conditions { cast, match_type, bowling_team, landing_on, end, weather, in_the_field, .. } = *conditions;
        let PartOver { bowler, mut balls, striker, non_striker } = start;
        let mut striker = striker.expect("a batter is needed on strike");
        let mut non_striker = non_striker;
        let bowled_before = balls.len();
        let mut waiting = conditions.yet_to_bat.iter().copied();
        let bowling = &cast[bowler];
        let attributes = &bowling.ratings.bowling;
        let keeper = bowling_team.keeper;
        let ground = conditions.ground.bowled_towards(end);
        let field = conditions.field;
        let standard = FieldPreset::Standard.field(conditions.phase, bowling.style());
        let fielders = field.unwrap_or(standard);
        // Who stands where is the same all over, as the field and the bowler are
        let placement = (field.is_some() || landing_on.is_some())
            .then(|| FieldPlacement::of(fielders, bowling_team, bowler, cast));
        let breeze = Breeze::of(weather.wind, end);
        let in_view = landing_on.map(|pitch| (pitch.rough_at(end), pitch.cracks_at(end), pitch.patches_at(end)));
        let wide_lines = WideLines::of(match_type);
        let keeping = keeper.map_or(AVERAGE_FIELDING, |keeper| cast[keeper].ratings.fielding.keeping);
        let arm = arm(cast, bowling_team, bowler);
        let keeper_stance = match keeper {
            Some(keeper) if in_the_field.keeper_chooses => stance(&cast[keeper], bowling, match_type),
            _ => KeeperStance::Usual,
        };
        let mut aimed_at = Vec::new();
        let mut runs_in_over = 0;
        let mut legal = legal_balls(&balls);
        let mut bouncers = Bouncer::in_over(&balls, attributes);
        while legal < match_type.balls_per_over {
            let still_needed = conditions.runs_needed.map(|needed| needed - runs_in_over);
            let free_hit = conditions.free_hits && FreeHit::is_next(match_type, &balls);
            let batter = &cast[striker];
            let batting = &batter.ratings.batting;
            let strikers_mind = *minds.mind(striker);
            let bowlers_mind = *minds.mind(bowler);
            let faced = strikers_mind.batter_state.balls_faced;
            let mut delivery = Delivery {
                bowler: bowling,
                batter,
                match_type,
                // Only a run out can get them out off a free hit, so the batter has a swing
                aggression: if free_hit { Aggression::Attack } else { strikers_mind.intent },
                pitch: conditions.pitch,
                batter_state: strikers_mind.batter_state,
                ball_age: conditions.ball_age,
                fatigue: bowlers_mind.bowling_rating_lost(cast),
                keeping,
                pressure: minds.pressure,
                nerves: strikers_mind.nerves,
                weather,
                phase: conditions.phase,
                non_striker: non_striker.map(|partner| &cast[partner]),
                landing: None,
                field,
                towards: None,
                ground,
                reading: field.map_or(FieldReading::None, |field| {
                    read_field(field, standard, match_type, strikers_mind.intent, faced, batting, attributes.speed)
                }),
                category: conditions.category,
                arm,
                farming: strikers_mind.farm(cast, non_striker, legal, still_needed),
                free_hit,
                keeper_stance,
                set_up: SetUp::NONE,
                bouncers_bowled: bouncers,
                confidence: strikers_mind.facing(&bowlers_mind),
                leadership: strikers_mind.facing_under(&bowlers_mind),
                wear: conditions.wear,
                role_fit: strikers_mind.role_fit,
                shot: ShotKind::Orthodox,
            };
            let mut trajectory = None;
            if let (Some(pitch), Some((rough, cracks, patches))) = (landing_on, &in_view) {
                aim_so_far(&mut aimed_at, &balls, striker);
                let whim = self.variations.whim(bowling);
                let situation = BowlingSituation {
                    bowler: bowling,
                    batter,
                    phase: conditions.phase,
                    ball_age: conditions.ball_age,
                    fatigue: delivery.fatigue,
                    weather,
                    rough,
                    cracks,
                    patches,
                    field,
                    wide_lines,
                    category: conditions.category,
                    aimed_at: &aimed_at,
                    bouncers_left: (Bouncer::per_over(match_type) - bouncers).max(0),
                    history: before(conditions.history, striker, bowler),
                    variety: Variety { tempo: match_type.tempo, recent: bowlers_mind.bowled_lately, whim },
                    breeze,
                };
                let plan = TargetChooser::choose(&situation);
                let mut bowled = self.delivering.bowl(&situation, &plan, pitch, end);
                bowled.variation = self.variations.faced(plan.variation, || {
                    VariationReader::chance(plan.variation, batting, faced, bowling, bowlers_mind.bowled_lately)
                });
                if plan.set_up != SetUpKind::None {
                    delivery.set_up = SetUpReader::read(plan.set_up, batting, faced, bowling);
                }
                delivery.towards = Some(self.strokeplay.aim(&bowled, fielders, &delivery));
                let ball = UnorthodoxBall {
                    trajectory: &bowled,
                    bowling: attributes,
                    category: conditions.category,
                    field: fielders,
                    match_type,
                    phase: conditions.phase,
                    free_hit,
                };
                let options = UnorthodoxShots::options(&ball, batting, strikers_mind.intent, faced);
                if let Some(unorthodox) = self.improvising.choose(&options) {
                    // Aimed all the same, so that the shots after it are aimed as they would have been
                    delivery.towards = Some(unorthodox.towards);
                    delivery.shot = unorthodox.shot;
                }
                delivery.landing = Some(Pitched { trajectory: bowled, surface: pitch.at(end, bowled.landed) });
                bouncers += Bouncer::is(Some(&bowled), attributes) as i32;
                trajectory = Some(bowled);
            }
            let calculated = delivery.calculate_ball(&mut self.ball_calculator);
            let mut ball = BallResult {
                non_striker_out: calculated.non_striker_out,
                ..BallResult::new(
                    calculated.runs,
                    calculated.wicket.is_some(),
                    striker,
                    calculated.wicket,
                    None,
                    calculated.extra,
                )
            };
            if free_hit {
                ball = off_a_free_hit(ball);
            }
            let struck = Struck {
                cast,
                side: bowling_team,
                bowler,
                placement: placement.as_ref().filter(|_| field.is_some()),
                trajectory: trajectory.as_ref(),
                towards: delivery.towards,
                shot: delivery.shot,
                ground: &ground,
                errors: in_the_field.errors(),
                wind: &weather.wind,
            };
            ball = self.fielding.field(ball, &struck);
            // The umpire is only asked about LBWs and catches behind, neither of which is out off a free hit
            if !free_hit {
                let home_captain = in_the_field.home_batting && minds.batting.captain == Some(striker);
                ball = self.umpiring.umpire(ball, bowling_team, match_type, home_captain);
            }
            ball = ball.with_non_striker(non_striker).with_trajectory(trajectory);
            // Balls that aren't landed aren't placed either, so whoever fumbles one could be anybody
            let placed = placement.as_ref().filter(|_| landing_on.is_some());
            if let (Some(towards), Some(placement)) = (delivery.towards, placed) {
                let shot = self.strokeplay.place(&ball, towards, delivery.shot, placement, bowler, keeper);
                ball = ball.with_shot(Some(shot));
            }
            if in_the_field.fumbles {
                ball = self.fumbling.fumble(ball, cast, bowling_team, bowler, placed, in_the_field.errors());
                ball = self.rare_laws.call(ball, bowling, in_the_field.yet_to_bat);
            }
            // Once everything has been drawn for it, so that a seeded match draws as it always has
            if let Some(needed) = still_needed {
                ball = no_run_out_once_won(ball, needed);
            }
            if ball.awaiting_review() {
                ball = review(ball, conditions, minds, &balls[bowled_before..], waiting.len() == 0);
            }
            let wins = still_needed.is_some_and(|needed| ball.runs >= needed);
            ball = self.knocks.strike(ball, conditions.knock_risk, bowling, batter, wins);
            balls.push(ball);
            // After fielding, so a dropped catch counts as the dot ball it is, and only once any review is decided
            minds.observe(&ball);
            minds.mind_mut(bowler).observe_bowled(&ball);
            legal += ball.is_legal() as i32;
            runs_in_over += ball.runs;
            let won = conditions.runs_needed.is_some_and(|needed| runs_in_over >= needed);
            // The batters end up where the runs they completed leave them, even if one is then run out, and the new
            // batter takes the end of whoever is out
            let out = if ball.retired.is_some() {
                Some(striker)
            } else if !ball.wicket {
                None
            } else if ball.non_striker_out {
                non_striker
            } else {
                Some(striker)
            };
            let mut ends = [Some(striker), non_striker];
            if ball.runs_run() % 2 != 0 {
                ends.swap(0, 1);
            }
            if out.is_some() {
                // A concussed batter's side may have someone to bring on, so the over always stops for that
                let concussed = ball.retired.is_some_and(|retired| retired.awaiting_replacement());
                let nobody_waiting = waiting.len() == 0;
                let stop = concussed || nobody_waiting || (conditions.on_wicket == OnWicket::Stop && !won);
                let new_batter = if stop { None } else { waiting.next() };
                ends[(out != ends[0]) as usize] = new_batter;
                if new_batter.is_none() {
                    let [striker, non_striker] = ends;
                    return if nobody_waiting && !concussed {
                        // All out, so there's nobody left to change ends at the end of the over
                        OverResult::Finished(Over {
                            bowler,
                            balls,
                            next_striker: striker,
                            next_non_striker: non_striker,
                        })
                    } else {
                        OverResult::Stopped(PartOver { bowler, balls, striker, non_striker })
                    };
                }
            }
            striker = ends[0].expect("an end is only left empty when the over stops");
            non_striker = ends[1];
            if won {
                break;
            }
        }
        OverResult::Finished(Over { bowler, balls, next_striker: non_striker, next_non_striker: Some(striker) })
    }
}

/// `OverCalculator.offAFreeHit`: a wicket that would be the bowler's isn't one.
fn off_a_free_hit(ball: BallResult) -> BallResult {
    match ball.wicket_type {
        Some(
            WicketType::Bowled
            | WicketType::Caught
            | WicketType::Lbw
            | WicketType::Stumped
            | WicketType::HitWicket,
        ) => BallResult::new(0, false, ball.batter, None, None, None),
        _ => ball,
    }
}

/// `OverCalculator.noRunOutOnceWon`.
fn no_run_out_once_won(ball: BallResult, needed: i32) -> BallResult {
    if ball.wicket_type != Some(WicketType::RunOut) || ball.runs < needed {
        return ball;
    }
    // Penalty runs can pass a tiny target before a ball is bowled, and then what was run on the first still counts
    ball.not_run_out(if needed > 0 { needed } else { ball.runs })
}

/// `OverCalculator.aimedAt`: where the latest balls to the batter, one after another, were aimed.
fn aim_so_far(aimed: &mut Vec<PitchSpot>, over_so_far: &[BallResult], batter: PlayerId) {
    aimed.clear();
    let latest = over_so_far.iter().rev().take_while(|ball| ball.batter == batter);
    aimed.extend(latest.map_while(|ball| ball.trajectory).map(|trajectory| trajectory.target));
    aimed.reverse();
}

/// What `PlayerMind.plan` recalls of the batter.
fn before(history: &HeadToHead, batter: PlayerId, bowler: PlayerId) -> Dismissals {
    let known = history.dismissals.iter().find(|known| known.0 == batter && known.1 == bowler);
    known.map_or(Dismissals::NONE, |known| known.2)
}

/// `OverCalculator.review`.
fn review(
    ball: BallResult,
    conditions: &Conditions,
    minds: &MatchMinds,
    bowled_since_start: &[BallResult],
    nobody_waiting: bool,
) -> BallResult {
    let appeal = ball.appeal.expect("only an appeal is reviewed");
    let side = appeal.reviewer();
    let left = conditions.reviews.left(side) - Appeal::reviews_lost(bowled_since_start, side);
    if left <= 0 {
        return ball.decide_review(false);
    }
    // Where the innings stands with the appeal's ball bowled
    let mut bowled = bowled_since_start.to_vec();
    bowled.push(ball);
    let juncture = conditions.reviews.juncture.after(&bowled);
    let last_wicket = ball.wicket && nobody_waiting;
    let captain = conditions.captain;
    ball.decide_review(captain.review(
        conditions.cast,
        minds.side_of(side),
        appeal.doubt,
        left,
        last_wicket,
        juncture,
    ))
}

/// `OverCalculator.arm`: how much better the fielders throw than they run, on average.
fn arm(cast: &Cast, side: &Team, bowler: PlayerId) -> f64 {
    let (mut gap, mut fielders) = (0, 0);
    for &player in &side.players {
        if Some(player) != side.keeper && player != bowler {
            let ratings = &cast[player].ratings.fielding;
            gap += ratings.throwing - ratings.speed;
            fielders += 1;
        }
    }
    if fielders == 0 {
        0.0
    } else {
        gap as f64 / fielders as f64
    }
}
