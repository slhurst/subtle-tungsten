//! `Match`, `MatchClock`, `MatchOutcome`, `MatchSituation`, `RainRule`, `RainAllotment`, `DayNight` and `OverRate`.

use super::scorebook::Innings;
use super::types::*;

/// `MatchFitness`, by player id, with 0 for anyone it doesn't list.
#[derive(Clone, Debug, PartialEq)]
pub struct MatchFitness {
    pub carried: Vec<f64>,
    pub over_risk: Vec<f64>,
    pub nerves: Vec<f64>,
    pub confidence: Vec<f64>,
    pub knock_risk: f64,
    pub history: HeadToHead,
}

/// `Match`, as a computer's fixture has it: `home` is the Java's `playerTeam`.
#[derive(Clone, Debug)]
pub struct Match {
    pub inningses: Vec<Innings>,
    pub home: Team,
    pub away: Team,
    pub match_type: MatchType,
    pub weather: MatchWeather,
    pub pitch: PitchSurface,
    pub ground: MatchGround,
    /// Who each side can bring on for a concussed batter: the home side's, then the away side's.
    pub reserves: [Vec<PlayerId>; 2],
    pub fitness: MatchFitness,
    pub category: Category,
    pub day_night: bool,
}
