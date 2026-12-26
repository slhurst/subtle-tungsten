//! `Innings`, `Over`, `PartOver`, `BallResult`, `Appeal`, `RetiredHurt`, `FreeHit`, `InningsPhase` and `Team`'s rules.
//!
//! The signatures are what the other modules are written against, so change one only by adding to it.

use super::types::*;

/// `InningsStatus`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum InningsStatus {
    New,
    InProgress,
    Complete,
}

/// `Innings`. The counts the Java keeps of finished overs (`count`) are for its owner to add as private fields.
#[derive(Clone, Debug)]
pub struct Innings {
    pub match_type: MatchType,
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
}

impl BallResult {
    pub fn is_legal(&self) -> bool {
        !self.extra.is_some_and(Extra::rebowled)
    }
}

/// `Over.legalBalls`.
pub fn legal_balls(balls: &[BallResult]) -> i32 {
    balls.iter().filter(|b| b.is_legal()).count() as i32
}
