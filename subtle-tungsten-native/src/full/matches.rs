//! `Match`, `MatchClock`, `MatchOutcome`, `MatchResult`, `RainRule`, `RainAllotment`, `DayNight`, `Stoppage`,
//! `MatchWeather`'s lookups and `OverRate`.
//!
//! `Match` is the Java's record, but changed in place rather than copied. What only a super over or the match page asks
//! is left out: the breaks in play, the required rate and where the match stands in words.

use std::borrow::Cow;

use super::fields::{is_legal, Depth};
use super::scorebook::{Innings, InningsStatus, PlayerSet};
use super::surface::RollerEffect;
use super::types::*;
use crate::model::{Sky, Style};

/// `MatchFitness`, by player id, with 0 for anyone it doesn't list.
#[derive(Clone, Debug, Default, PartialEq)]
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

impl Stoppage {
    /// The time at which play can start again.
    pub fn end(&self) -> i32 {
        self.from + self.overs
    }

    /// When play can go on once `time` has gone: `time` itself, unless the weather has the players off then.
    pub fn play_resumes(stoppages: &[Stoppage], time: i32) -> i32 {
        stoppages.iter().fold(time, |resumes, stoppage| {
            if stoppage.from <= resumes && resumes < stoppage.end() {
                stoppage.end()
            } else {
                resumes
            }
        })
    }

    /// How many overs can be bowled from `elapsed` before any stoppage that hasn't ended could hold one up.
    pub fn quiet_overs(stoppages: &[Stoppage], elapsed: i32) -> i32 {
        stoppages
            .iter()
            .filter(|stoppage| stoppage.end() > elapsed)
            .map(|stoppage| stoppage.from - elapsed - 1)
            .min()
            .unwrap_or(i32::MAX)
            .max(0)
    }

    /// The time gone once `overs` more have been bowled, each waiting for any stoppage it ran into.
    pub fn elapsed_after(stoppages: &[Stoppage], mut elapsed: i32, overs: i32) -> i32 {
        let mut bowled = 0;
        while bowled < overs {
            let quiet = (overs - bowled).min(Stoppage::quiet_overs(stoppages, elapsed));
            if quiet > 0 {
                elapsed += quiet;
                bowled += quiet;
            } else {
                elapsed = Stoppage::play_resumes(stoppages, elapsed + 1);
                bowled += 1;
            }
        }
        elapsed
    }
}

impl MatchWeather {
    /// The wind on a day counted from 1, or 0 in a match that isn't split into days.
    pub fn wind_on(&self, day: i32) -> Wind {
        on_day(&self.winds, day).unwrap_or(Wind::CALM)
    }

    /// The wind once `elapsed` overs of the match have gone, whose days last `overs_per_day`, or 0 if it has none.
    pub fn wind_after(&self, elapsed: i32, overs_per_day: i32) -> Wind {
        self.wind_on(if overs_per_day == 0 { 1 } else { elapsed / overs_per_day + 1 })
    }

    pub fn sky_on(&self, day: i32) -> Sky {
        on_day(&self.skies, day).expect("a match has the sky for at least one day")
    }

    /// The weather for a delivery bowled on that day, late enough for any dew to have settled or not.
    pub fn at(&self, day: i32, dew_time: bool) -> Weather {
        Weather {
            sky: self.sky_on(day),
            dew: self.dew && dew_time,
            light: PlayingLight::Ordinary,
            wind: self.wind_on(day),
        }
    }
}

/// The day's, or the nearest listed, as a match can run past the days it was drawn for.
fn on_day<T: Copy>(days: &[T], day: i32) -> Option<T> {
    let last = days.len().checked_sub(1)?;
    Some(days[(day - 1).clamp(0, last as i32) as usize])
}

/// `DayNight`: the evenings of a day-night match, as one of its inningses meets them.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct DayNight {
    pub start_elapsed: i32,
    pub overs_per_day: i32,
    pub stoppages: Vec<Stoppage>,
}

impl DayNight {
    const TWILIGHT_FROM: f64 = 5.0 / 9.0;
    const DARK_FROM: f64 = 7.0 / 9.0;

    /// The evenings as the match's next innings will meet them.
    fn of_next_innings(game: &Match) -> DayNight {
        DayNight {
            start_elapsed: game.overs_elapsed(),
            overs_per_day: game.match_type.overs_per_day,
            stoppages: game.weather.stoppages.clone(),
        }
    }

    /// The weather for a day-night match, whose lights are on, so that bad light never stops play.
    pub fn under_lights(mut weather: MatchWeather) -> MatchWeather {
        weather.stoppages.retain(|stoppage| stoppage.cause != StoppageCause::BadLight);
        weather.bad_light = 0.0;
        weather
    }

    /// The light the next over is bowled in once `elapsed` overs of the match have gone.
    pub fn light_at(elapsed: i32, overs_per_day: i32) -> PlayingLight {
        let today = elapsed % overs_per_day;
        if today < DayNight::twilight_from(overs_per_day) {
            PlayingLight::Afternoon
        } else if today < java_round(overs_per_day as f64 * DayNight::DARK_FROM) {
            PlayingLight::Twilight
        } else {
            PlayingLight::Floodlit
        }
    }

    fn twilight_from(overs_per_day: i32) -> i32 {
        java_round(overs_per_day as f64 * DayNight::TWILIGHT_FROM)
    }

    /// The light the innings' next over is bowled in, after `overs` of its overs.
    pub fn light_after(&self, overs: i32) -> PlayingLight {
        DayNight::light_at(self.elapsed_after(overs), self.overs_per_day)
    }

    /// How many overs will be bowled before the next one at twilight, or 0 if play is under the lights now.
    pub fn overs_until_lights(&self, overs: i32) -> i32 {
        (DayNight::twilight_from(self.overs_per_day) - self.elapsed_after(overs) % self.overs_per_day).max(0)
    }

    /// How many of the overs left today will be bowled under the lights.
    pub fn overs_left_under_lights(elapsed: i32, overs_per_day: i32) -> i32 {
        overs_per_day - DayNight::twilight_from(overs_per_day).max(elapsed % overs_per_day)
    }

    fn elapsed_after(&self, overs: i32) -> i32 {
        Stoppage::elapsed_after(&self.stoppages, self.start_elapsed, overs)
    }
}

/// Java's `Math.round`, of a number that fits an `int`.
fn java_round(x: f64) -> i32 {
    (x + 0.5).floor() as i32
}

/// Where a multi-day match's clock stands (`MatchClock.Clock`): the time the latest over or change of innings took it
/// to, the time once any stoppage then has passed, and all the overs the weather has cost.
#[derive(Clone, Copy)]
struct Clock {
    due: i32,
    elapsed: i32,
    lost: i32,
}

impl Clock {
    fn to(self, time: i32, stoppages: &[Stoppage]) -> Clock {
        // A stoppage already under way carries on past anything that happens during it
        let resumes = self.elapsed.max(Stoppage::play_resumes(stoppages, time));
        Clock { due: time, elapsed: resumes, lost: self.lost + resumes - self.elapsed.max(time) }
    }

    fn quietly(self, overs: i32) -> Clock {
        Clock { due: self.elapsed + overs, elapsed: self.elapsed + overs, lost: self.lost }
    }
}

impl Match {
    /// The time lost to changing innings in a multi-day match, in overs.
    pub const CHANGEOVER_OVERS: i32 = 2;

    /// `withDayNight`, which leaves no bad light in the weather of a match under lights.
    pub fn with_day_night(mut self, day_night: bool) -> Match {
        if day_night {
            assert!(self.match_type.is_multi_day(), "only a multi-day match is a day-night one");
            self.weather = DayNight::under_lights(self.weather);
        }
        self.day_night = day_night;
        self
    }

    pub fn get_latest_innings(&self) -> Option<&Innings> {
        self.inningses.last()
    }

    /// `withInnings`: adds the next innings, telling it when its evenings are in a day-night match.
    pub fn add_innings(&mut self, mut innings: Innings) {
        if self.day_night {
            innings.day_night = Some(DayNight::of_next_innings(self));
        }
        self.inningses.push(innings);
    }

    /// Everyone hurt so far in the match, who bat on if they can but bowl no more in it.
    pub fn injured(&self) -> PlayerSet {
        let mut injured = PlayerSet::EMPTY;
        for innings in &self.inningses {
            injured.extend(innings.unfit.iter().copied());
            injured.add_all(&innings.get_hurt());
        }
        injured
    }

    /// The side as it stands, with every concussed batter replaced so far.
    pub fn as_it_stands<'a>(&'a self, team: &'a Team, cast: &Cast) -> Cow<'a, Team> {
        for innings in self.inningses.iter().rev() {
            if innings.batting_team == *team {
                return innings.get_batting_team(cast);
            }
            if innings.bowling_team == *team {
                return Cow::Borrowed(&innings.bowling_team);
            }
        }
        Cow::Borrowed(team)
    }

    /// `reservesLeft(team)`: the side's reserves who can still replace a concussed batter.
    pub fn reserves_left(&self, team: &Team, cast: &Cast) -> Vec<PlayerId> {
        let reserves = &self.reserves[(*team != self.home) as usize];
        if reserves.is_empty() {
            return Vec::new();
        }
        let mut used: PlayerSet = self.as_it_stands(team, cast).players.iter().copied().collect();
        for innings in &self.inningses {
            used.add_all(&innings.get_replaced());
        }
        reserves.iter().copied().filter(|p| !used.contains(*p)).collect()
    }

    /// The weather for the next delivery.
    pub fn weather_now(&self) -> Weather {
        let now = self.weather.at(self.day(), self.is_dew_time());
        if self.day_night {
            Weather { light: DayNight::light_at(self.overs_elapsed(), self.match_type.overs_per_day), ..now }
        } else {
            now
        }
    }

    /// The wind an over of the match was bowled in, or will be, by its place in its innings, both counted from 0.
    pub fn wind_for(&self, innings_index: usize, over: i32) -> Wind {
        if self.weather.winds.len() < 2 || !self.match_type.is_multi_day() {
            return self.weather.wind_on(1);
        }
        let elapsed =
            Stoppage::elapsed_after(&self.weather.stoppages, self.overs_elapsed_before(innings_index), over);
        self.weather.wind_after(elapsed, self.match_type.overs_per_day)
    }

    /// Whether dew will settle later in the match, once the second innings is under way.
    pub fn is_dew_to_come(&self) -> bool {
        self.weather.dew && !self.match_type.is_multi_day() && !self.is_dew_time()
    }

    /// The weather for anything played once the match is over, such as a super over.
    pub fn weather_after_play(&self) -> Weather {
        self.weather.at(self.day(), !self.match_type.is_multi_day())
    }

    fn is_dew_time(&self) -> bool {
        // A super over follows a whole match, so the dew is down from its start
        !self.match_type.is_multi_day() && (self.match_type == MatchType::SUPER_OVER || self.inningses.len() > 1)
    }

    /// Whether the side that batted first may make the other follow on.
    pub fn is_follow_on_available(&self) -> bool {
        let lead = self.match_type.follow_on_lead;
        if lead == 0 || self.inningses.len() != 2 || self.is_complete() {
            return false;
        }
        let second = &self.inningses[1];
        second.status == InningsStatus::Complete && self.inningses[0].get_runs() - second.get_runs() >= lead
    }

    /// `nextBattingTeam`, once an innings has been played, or `None` when a side can enforce the follow-on.
    pub fn next_batting_team(&self) -> Option<&Team> {
        let latest = self.get_latest_innings()?;
        (!self.is_follow_on_available()).then(|| self.opponent_of(&latest.batting_team))
    }

    pub fn runs_for(&self, team: &Team) -> i32 {
        self.inningses.iter().filter(|innings| innings.batting_team == *team).map(Innings::get_runs).sum()
    }

    /// The penalty runs a side about to bat was given while the other batted, which its innings opens with.
    pub fn penalties_owed_to(&self, team: &Team) -> i32 {
        match &self.inningses[..] {
            [only] if only.bowling_team == *team => only
                .overs
                .iter()
                .flat_map(|over| &over.balls)
                .filter_map(|ball| ball.rare_call)
                .map(RareCall::to_fielding_side)
                .sum(),
            _ => 0,
        }
    }

    /// Whether a side may give up its next innings without batting.
    pub fn can_forfeit(&self, team: &Team) -> bool {
        let Some(latest) = self.get_latest_innings() else {
            return false;
        };
        self.match_type.is_multi_day()
            && self.inningses.len() < self.total_inningses() - 1
            && !self.is_complete()
            && latest.status == InningsStatus::Complete
            && self.next_batting_team() == Some(team)
            && (self.inningses.len() == 1 || self.lead_of(team) > 0)
    }

    pub fn lead_of(&self, team: &Team) -> i32 {
        self.runs_for(team) - self.runs_for(self.opponent_of(team))
    }

    pub fn is_final_innings_next(&self) -> bool {
        self.inningses.len() == self.total_inningses() - 1
    }

    pub fn overs_bowled(&self) -> i32 {
        self.inningses.iter().map(|innings| innings.overs.len() as i32).sum()
    }

    pub fn overs_elapsed(&self) -> i32 {
        self.overs_elapsed_before(self.inningses.len())
    }

    /// How much of the match's time had gone when an innings, counted from 0, started.
    pub fn overs_elapsed_before(&self, innings_index: usize) -> i32 {
        if !self.match_type.is_multi_day() {
            return self.inningses[..innings_index].iter().map(|innings| innings.overs.len() as i32).sum();
        }
        self.clock_before(innings_index).elapsed
    }

    pub fn overs_lost_to_weather(&self) -> i32 {
        if self.match_type.is_multi_day() {
            return self.clock_before(self.inningses.len()).lost;
        }
        self.match_type.max_overs - self.overs_available_to_latest_innings()
    }

    /// The most overs an innings can last in this match, less any a delayed start has cost.
    pub fn overs_per_innings(&self) -> i32 {
        if self.match_type.is_multi_day() {
            self.match_type.max_overs
        } else {
            RainAllotment::of(self).first
        }
    }

    pub fn max_overs_for_next_innings(&self) -> i32 {
        if self.match_type.is_multi_day() {
            return self.match_type.max_overs.min(self.overs_left());
        }
        let allotment = RainAllotment::of(self);
        if self.inningses.is_empty() {
            allotment.first
        } else {
            allotment.second
        }
    }

    /// The most overs the latest innings can now last, counting those it has bowled.
    pub fn overs_available_to_latest_innings(&self) -> i32 {
        if self.match_type.is_multi_day() {
            return self.get_latest_innings().map_or(0, |latest| latest.overs.len() as i32) + self.overs_left();
        }
        let allotment = RainAllotment::of(self);
        if self.inningses.len() > 1 {
            allotment.second
        } else {
            allotment.first
        }
    }

    /// Whether the captain of the side batting may have the pitch rolled before the next over.
    pub fn is_roller_on_offer(&self) -> bool {
        let Some(latest) = self.get_latest_innings() else {
            return false;
        };
        if !self.match_type.is_multi_day()
            || !latest.is_rollable()
            || latest.status == InningsStatus::Complete
            || latest.part_over.is_some()
        {
            return false;
        }
        if latest.overs.is_empty() {
            self.inningses.len() > 1
        } else {
            self.is_day_starting()
        }
    }

    /// How the pitch is playing now, on the whole: `pitch` is the surface, and `pitch()` is what the match has made of it.
    pub fn pitch(&self) -> Pitch {
        self.rolled().apply(self.unrolled_pitch())
    }

    /// How the pitch would be playing now had no roller been used on it, which says how worn it is.
    pub fn unrolled_pitch(&self) -> Pitch {
        self.pitch.kind.at(self.progress(), self.pitch_days())
    }

    /// What the rollers used so far are doing to the pitch now.
    pub fn rolled(&self) -> RollerEffect {
        let mut rollings = self.inningses.iter().flat_map(Innings::get_rollings).peekable();
        if rollings.peek().is_none() {
            return RollerEffect::NONE;
        }
        RollerEffect::of(rollings, &self.pitch, self.overs_elapsed(), self.scheduled_overs())
    }

    /// How the pitch is playing now at a spot at this end, with any features there.
    pub fn pitch_at(&self, end: End, spot: PitchSpot) -> Pitch {
        self.rolled().apply(self.pitch.at(end, spot, self.progress(), self.pitch_days()))
    }

    /// How many days the pitch's wear is spread over.
    pub fn pitch_days(&self) -> i32 {
        if self.match_type.is_multi_day() {
            self.match_type.days
        } else {
            1
        }
    }

    /// How far through its scheduled time the match is, from 0 to 1.
    pub fn progress(&self) -> f64 {
        if self.match_type == MatchType::SUPER_OVER {
            return 1.0;
        }
        self.progress_after(self.overs_elapsed())
    }

    pub fn progress_after(&self, elapsed: i32) -> f64 {
        elapsed as f64 / self.scheduled_overs() as f64
    }

    /// The runs the side batting second in a limited-overs match needs to win, as the rain so far leaves it.
    pub fn target(&self) -> i32 {
        let allotment = RainAllotment::of(self);
        RainRule::of(&self.match_type, Category::Men).target(
            self.inningses[0].get_runs(),
            allotment.first_resources,
            allotment.second_resources,
        )
    }

    /// The score that would tie the chase if it were stopped now, if a limited-overs chase is in progress.
    pub fn par_score(&self) -> Option<i32> {
        let latest = self.get_latest_innings()?;
        if self.match_type.is_multi_day()
            || self.inningses.len() != self.total_inningses()
            || latest.status == InningsStatus::Complete
        {
            return None;
        }
        let allotment = RainAllotment::of(self);
        Some(RainRule::of(&self.match_type, Category::Men).par_score(
            self.inningses[0].get_runs(),
            allotment.first_resources,
            allotment.second_resources,
            (allotment.second - latest.overs.len() as i32).max(0),
            latest.get_wickets(),
        ))
    }

    /// Has the latest innings of a limited-overs match take what rain has cost it, at the end of an over.
    pub fn apply_rain(&mut self) {
        // With no stoppages there's nothing to take, and most matches have none
        if self.match_type.is_multi_day() || self.weather.stoppages.is_empty() {
            return;
        }
        let allotment = RainAllotment::of(self);
        let full = self.match_type.max_overs;
        let chase = self.inningses.len() == self.total_inningses();
        let too_short = allotment.second < self.match_type.fewest_overs;
        if self.inningses.last().is_none_or(|latest| latest.status == InningsStatus::Complete)
            || allotment.first == full && allotment.second == full
        {
            return;
        }
        let target = if chase { self.target() } else { 0 };
        let Some(latest) = self.inningses.last_mut() else {
            return;
        };
        let bowled = latest.overs.len() as i32;
        if chase {
            latest.set_runs_to_win(Some(target));
            // A revised target can be one the side has already passed
            latest.cut_short(if latest.get_runs() >= target { bowled } else { allotment.second });
        } else {
            // With too little left for the chase to count, there's no more to play
            latest.cut_short(if too_short { bowled } else { allotment.first });
        }
    }

    /// The day on which the next over will be bowled, counting from 1, or 0 if the match isn't split into days.
    pub fn day(&self) -> i32 {
        if !self.match_type.is_multi_day() {
            return 0;
        }
        (self.overs_elapsed() / self.match_type.overs_per_day + 1).min(self.match_type.days)
    }

    /// Whether the next over will be bowled in the morning, when there's still moisture in the pitch.
    pub fn is_first_session_of_day(&self) -> bool {
        !self.day_night
            && self.match_type.is_multi_day()
            && self.overs_elapsed() % self.match_type.overs_per_day < self.overs_per_session()
    }

    /// How many overs of play are left before the next break, or 0 if there are no days or the match is over.
    pub fn overs_until_break(&self) -> i32 {
        if !self.match_type.is_multi_day() || self.is_complete() {
            return 0;
        }
        let session = self.overs_per_session();
        let overs = self.overs_elapsed();
        (overs / session + 1) * session - overs
    }

    pub fn overs_per_session(&self) -> i32 {
        // Lunch, tea and stumps
        self.match_type.overs_per_day / 3
    }

    pub fn total_inningses(&self) -> usize {
        self.match_type.max_inningses_per_team as usize * 2
    }

    pub fn opponent_of(&self, team: &Team) -> &Team {
        if *team == self.home {
            &self.away
        } else {
            &self.home
        }
    }

    /// `MatchClock.scheduledOvers`.
    pub fn scheduled_overs(&self) -> i32 {
        if self.match_type.is_multi_day() {
            self.match_type.days * self.match_type.overs_per_day
        } else {
            self.total_inningses() as i32 * self.match_type.max_overs
        }
    }

    /// `MatchClock.oversLeft`: how much of the match's scheduled time is still to come, in overs.
    pub fn overs_left(&self) -> i32 {
        (self.scheduled_overs() - self.overs_elapsed()).max(0)
    }

    fn is_day_starting(&self) -> bool {
        let clock = self.clock_before(self.inningses.len());
        let per_day = self.match_type.overs_per_day;
        // The last over bowled ran up to the time due, and the weather may have taken play into a later day since
        clock.elapsed < self.scheduled_overs() && clock.elapsed / per_day > (clock.due - 1) / per_day
    }

    /// `MatchClock.clockBefore`.
    fn clock_before(&self, innings_index: usize) -> Clock {
        let stoppages = &self.weather.stoppages[..];
        let session = self.overs_per_session();
        // The weather can delay the start
        let mut clock = Clock { due: 0, elapsed: 0, lost: 0 }.to(0, stoppages);
        for (i, innings) in self.inningses[..innings_index].iter().enumerate() {
            if innings.is_forfeited() {
                // Given up in the interval before it, which the next innings then follows
                continue;
            }
            let overs = innings.overs.len() as i32;
            // They come in order without overlapping, so those that have ended are the first of them
            let ahead = &stoppages[stoppages.partition_point(|stoppage| stoppage.end() <= clock.elapsed)..];
            if ahead.is_empty() && overs > 0 {
                clock = clock.quietly(overs);
            } else {
                let mut over = 0;
                while over < overs {
                    let quiet = (overs - over).min(Stoppage::quiet_overs(ahead, clock.elapsed));
                    if quiet > 0 {
                        clock = clock.quietly(quiet);
                        over += quiet;
                    } else {
                        clock = clock.to(clock.elapsed + 1, ahead);
                        over += 1;
                    }
                }
            }
            // When the last ball was bowled, which is before any stoppage that followed it
            let played = if overs == 0 { clock.elapsed } else { clock.due };
            let another_innings_follows = innings.status == InningsStatus::Complete
                && (i < self.inningses.len() - 1 || !self.is_decided());
            if another_innings_follows && played % session != 0 {
                let next_break = (played / session + 1) * session;
                clock = clock.to((played + Match::CHANGEOVER_OVERS).min(next_break), stoppages);
            }
        }
        clock
    }

    pub fn is_complete(&self) -> bool {
        self.is_rained_off() || self.is_decided() || self.is_out_of_time()
    }

    /// `MatchOutcome.isDecided`: whether the match has been won or tied, rather than drawn.
    pub fn is_decided(&self) -> bool {
        if self.is_innings_victory() {
            return true;
        }
        if self.inningses.len() < self.total_inningses() {
            return false;
        }
        let last = &self.inningses[self.inningses.len() - 1];
        if last.status != InningsStatus::Complete {
            return false;
        }
        // The final innings can also end because time ran out, which only decides the match if the chase was finished
        !self.match_type.is_multi_day() || last.is_all_out() || self.lead_of(&last.batting_team) > 0
    }

    fn is_rained_off(&self) -> bool {
        // Without a stoppage each side has the format's overs, which are always enough
        if self.match_type.is_multi_day()
            || self.weather.stoppages.is_empty()
            || RainAllotment::of(self).second >= self.match_type.fewest_overs
        {
            return false;
        }
        let Some(latest) = self.get_latest_innings() else {
            return true;
        };
        if latest.status != InningsStatus::Complete {
            return false;
        }
        let chase_settled = self.inningses.len() == self.total_inningses()
            && (latest.is_all_out() || latest.runs_to_win.is_some_and(|needed| latest.get_runs() >= needed));
        !chase_settled
    }

    fn is_out_of_time(&self) -> bool {
        self.match_type.is_multi_day() && self.overs_left() == 0
    }

    fn is_innings_victory(&self) -> bool {
        if !self.is_final_innings_next() {
            return false;
        }
        // An innings that ended because time ran out doesn't count: the side wasn't beaten. One it declared does
        self.get_latest_innings().is_some_and(|latest| {
            latest.status == InningsStatus::Complete
                && (latest.is_all_out() || latest.declared)
                && self.lead_of(&latest.batting_team) < 0
        })
    }

    /// The result, or `None` while the match is still in progress.
    pub fn result(&self, cast: &Cast) -> Option<MatchResult> {
        if !self.is_complete() {
            return None;
        }
        let level = MatchResult {
            winner: None,
            loser: None,
            winner_runs: self.runs_for(&self.home),
            loser_runs: self.runs_for(&self.away),
            margin: String::new(),
            drawn: false,
            balls_remaining: 0,
            no_result: false,
        };
        if self.is_rained_off() {
            return Some(MatchResult { no_result: true, ..level });
        }
        let latest = match self.get_latest_innings() {
            Some(latest) if self.is_decided() => latest,
            _ => return Some(MatchResult { drawn: true, ..level }),
        };
        // How far the side batting last finished ahead of level: against its target if it had one, which rain may have
        // revised, and otherwise against the other side's total
        let last_batting = latest.get_batting_team(cast);
        let other = self.opponent_of(&last_batting);
        let chase_target = latest.runs_to_win.filter(|_| self.inningses.len() == self.total_inningses());
        let lead = match chase_target {
            None => self.lead_of(&last_batting),
            Some(target) => latest.get_runs() - (target - 1),
        };
        // Only rain gives a limited-overs chase a target other than one more than the first innings
        let revised = !self.match_type.is_multi_day()
            && chase_target.is_some_and(|target| target != self.runs_for(other) + 1);
        if lead == 0 {
            return Some(level);
        }
        let batting_side_won = lead > 0;
        let winner = if batting_side_won { &*last_batting } else { other };
        let loser = self.opponent_of(winner);
        let mut balls_remaining = 0;
        let mut margin = if self.inningses.len() < self.total_inningses() {
            format!("by an innings and {}", plural(lead.abs(), "run"))
        } else if batting_side_won {
            // The side batting last won by passing the target, so count the wickets it had left
            if !self.match_type.is_multi_day() {
                balls_remaining = balls_left_in(latest);
            }
            format!("by {}", plural(winner.players.len() as i32 - 1 - latest.get_wickets(), "wicket"))
        } else {
            format!("by {}", plural(lead.abs(), "run"))
        };
        if revised {
            margin.push_str(" (DLS method)");
        }
        Some(MatchResult {
            winner_runs: self.runs_for(winner),
            loser_runs: self.runs_for(loser),
            winner: Some(winner.clone()),
            loser: Some(loser.clone()),
            margin,
            balls_remaining,
            ..level
        })
    }
}

fn plural(count: i32, noun: &str) -> String {
    format!("{count} {noun}{}", if count == 1 { "" } else { "s" })
}

/// The legal balls an innings could still have had, of the overs it was allowed.
fn balls_left_in(innings: &Innings) -> i32 {
    let bowled = innings.overs.iter().map(Over::legal_balls).sum::<i32>()
        + innings.part_over.as_ref().map_or(0, PartOver::legal_balls);
    (innings.get_max_overs() * innings.match_type.balls_per_over - bowled).max(0)
}

/// `MatchResult`, whose runs are the home side's and then the away side's when nobody won.
#[derive(Clone, Debug, PartialEq)]
pub struct MatchResult {
    pub winner: Option<Team>,
    pub loser: Option<Team>,
    pub winner_runs: i32,
    pub loser_runs: i32,
    pub margin: String,
    pub drawn: bool,
    pub balls_remaining: i32,
    pub no_result: bool,
}

impl MatchResult {
    pub fn is_tie(&self) -> bool {
        self.winner.is_none() && !self.drawn && !self.no_result
    }

    /// The result in a line, e.g. `England won by 3 wickets (with 12 balls remaining)`.
    pub fn summary(&self) -> String {
        if self.no_result {
            return "No result".to_string();
        }
        if self.drawn {
            return "Match drawn".to_string();
        }
        let Some(winner) = &self.winner else {
            return "Match tied".to_string();
        };
        let remaining = match self.balls_remaining {
            0 => String::new(),
            balls => format!(" (with {} remaining)", plural(balls, "ball")),
        };
        format!("{} won {}{remaining}", winner.name, self.margin)
    }
}

/// `RainAllotment`: the overs and resources each side of a limited-overs match has, as the stoppages so far leave them.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct RainAllotment {
    pub first: i32,
    pub second: i32,
    pub first_resources: f64,
    pub second_resources: f64,
}

impl RainAllotment {
    pub fn of(game: &Match) -> RainAllotment {
        let full = game.match_type.max_overs;
        let mut allotment =
            RainAllotment { first: full, second: full, first_resources: 1.0, second_resources: 1.0 };
        if game.weather.stoppages.is_empty() {
            return allotment;
        }
        // The men's rule for everyone, as the Java asks for it without the match's category
        let rule = RainRule::of(&game.match_type, Category::Men);
        let bowled = game.overs_bowled();
        let opening = game.inningses.first();
        let opening_overs = opening.map_or(0, |innings| innings.overs.len() as i32);
        for stoppage in &game.weather.stoppages {
            let (from, lost) = (stoppage.from, stoppage.overs);
            // Stoppages come in order, so none after this one has been reached either
            if from > 0 && from > bowled {
                break;
            }
            let RainAllotment { first, second, .. } = allotment;
            let mut first_after = first;
            let second_after;
            let faced_first = from.min(opening_overs);
            let mut faced_second = (from - opening_overs).max(0);
            if from == 0 {
                first_after = (first - lost).max(0);
                second_after = (second - lost).max(0);
            } else if from < opening_overs
                || from == opening_overs
                    && from < first
                    && !opening.is_some_and(|innings| innings.is_all_out() || innings.declared)
            {
                // Math.ceilDiv(lost, 2), of overs that are never negative
                let from_first = ((lost + 1) / 2).min(first - from);
                first_after = first - from_first;
                second_after = (second - from_first.max(lost - from_first)).max(0);
                faced_second = 0;
            } else {
                second_after = faced_second.max(second - lost);
            }
            if first_after < first {
                allotment.first_resources -= rule.resources_lost(
                    first - faced_first,
                    first_after - faced_first,
                    wickets_after(game, 0, faced_first),
                );
            }
            allotment.second_resources -= rule.resources_lost(
                second - faced_second,
                second_after - faced_second,
                wickets_after(game, 1, faced_second),
            );
            allotment.first = first_after;
            allotment.second = second_after;
        }
        allotment
    }
}

/// The wickets the innings at that index had lost after that many overs, or 0 if it hasn't started.
fn wickets_after(game: &Match, innings_index: usize, overs: i32) -> i32 {
    game.inningses.get(innings_index).map_or(0, |innings| {
        innings
            .overs
            .iter()
            .take(overs as usize)
            .flat_map(|over| &over.balls)
            .filter(|ball| ball.wicket)
            .count() as i32
    })
}

/// The curves fitted to a tempo and category, by wickets lost, from none to nine.
struct Fitted {
    overs: i32,
    average_score: f64,
    z0: [f64; 10],
    b: [f64; 10],
}

static FIFTY_OVER: Fitted = Fitted {
    overs: 50,
    average_score: 254.0,
    z0: [410.8, 340.2, 270.1, 211.2, 161.4, 121.2, 97.3, 60.4, 40.8, 23.1],
    b: [0.0199, 0.0239, 0.0301, 0.0378, 0.0485, 0.0560, 0.0598, 0.0896, 0.1104, 0.1191],
};
static TWENTY_OVER: Fitted = Fitted {
    overs: 20,
    average_score: 147.0,
    z0: [349.7, 302.7, 226.7, 161.5, 124.1, 88.8, 69.7, 44.5, 23.6, 13.6],
    b: [0.0277, 0.0304, 0.0405, 0.0568, 0.0706, 0.0905, 0.1025, 0.1429, 0.2554, 0.2853],
};
static WOMENS_FIFTY_OVER: Fitted = Fitted {
    overs: 50,
    average_score: 201.0,
    z0: [302.7, 257.5, 212.4, 163.8, 128.0, 96.2, 82.4, 57.9, 41.9, 23.0],
    b: [0.0227, 0.0259, 0.0312, 0.0404, 0.0490, 0.0553, 0.0536, 0.0616, 0.0681, 0.0788],
};
static WOMENS_TWENTY_OVER: Fitted = Fitted {
    overs: 20,
    average_score: 119.0,
    z0: [232.3, 187.4, 147.4, 114.5, 87.8, 73.9, 55.7, 43.6, 24.4, 14.1],
    b: [0.0370, 0.0450, 0.0562, 0.0708, 0.0883, 0.0862, 0.1077, 0.1103, 0.1856, 0.2088],
};

/// `RainRule`: the DLS-style rule that revises a limited-overs target when rain takes overs away.
pub struct RainRule {
    fitted: &'static Fitted,
    overs: i32,
    /// How much of a six-ball over each of the format's overs is.
    over_size: f64,
    average_score: f64,
}

impl RainRule {
    const WICKETS: i32 = 10;
    /// Lets a whole number of runs that floating point has put a whisker short still count as that number.
    const ROUNDING: f64 = 1e-9;

    /// The rule for a limited-overs format of the category's game.
    pub fn of(match_type: &MatchType, category: Category) -> RainRule {
        let women = category == Category::Women;
        let fitted = match match_type.tempo {
            Tempo::OneDay if women => &WOMENS_FIFTY_OVER,
            Tempo::OneDay => &FIFTY_OVER,
            Tempo::Twenty20 if women => &WOMENS_TWENTY_OVER,
            Tempo::Twenty20 => &TWENTY_OVER,
            Tempo::Long => panic!("multi-day matches have no rain rule"),
        };
        let rule =
            RainRule { fitted, overs: fitted.overs, over_size: 1.0, average_score: fitted.average_score };
        rule.for_innings_of(match_type.max_overs, match_type.balls_per_over)
    }

    fn for_innings_of(self, innings_overs: i32, balls_per_over: i32) -> RainRule {
        let size = balls_per_over as f64 / 6.0;
        if innings_overs == self.overs && balls_per_over == 6 {
            return self;
        }
        let average = self.average_score * self.runs_to_come(innings_overs as f64 * size, 0)
            / self.runs_to_come(self.overs as f64, 0);
        RainRule { fitted: self.fitted, overs: innings_overs, over_size: size, average_score: average }
    }

    /// The share of an innings' scoring still to come, from 1 for a full one with no wickets down.
    pub fn resources(&self, overs_left: i32, wickets_lost: i32) -> f64 {
        assert!((0..=self.overs).contains(&overs_left), "a side has from none to all of its overs left");
        if wickets_lost == Self::WICKETS {
            0.0
        } else {
            self.runs_to_come(overs_left as f64, wickets_lost) / self.runs_to_come(self.overs as f64, 0)
        }
    }

    fn runs_to_come(&self, overs_left: f64, wickets_lost: i32) -> f64 {
        let wickets = wickets_lost as usize;
        self.fitted.z0[wickets] * -(-self.fitted.b[wickets] * overs_left * self.over_size).exp_m1()
    }

    /// The resources one stoppage takes from the innings it interrupts.
    pub fn resources_lost(&self, overs_left_before: i32, overs_left_after: i32, wickets_lost: i32) -> f64 {
        self.resources(overs_left_before, wickets_lost) - self.resources(overs_left_after, wickets_lost)
    }

    /// The runs the side batting second needs to win.
    pub fn target(&self, first_innings_runs: i32, first_resources: f64, second_resources: f64) -> i32 {
        let runs = first_innings_runs as f64;
        let to_tie = if second_resources <= first_resources {
            runs * second_resources / first_resources
        } else {
            runs + self.average_score * (second_resources - first_resources)
        };
        (to_tie + Self::ROUNDING).floor() as i32 + 1
    }

    /// The score that ties a chase stopped where it stands.
    pub fn par_score(
        &self,
        first_innings_runs: i32,
        first_resources: f64,
        second_resources: f64,
        overs_left: i32,
        wickets_lost: i32,
    ) -> i32 {
        let used = (second_resources - self.resources(overs_left, wickets_lost)).max(0.0);
        self.target(first_innings_runs, first_resources, used) - 1
    }

    pub fn average_score(&self) -> f64 {
        self.average_score
    }
}

/// `OverRate`.
pub struct OverRate;

impl OverRate {
    pub const T20_MINUTES_PER_OVER: f64 = 85.0 / 20.0;
    pub const CHAMPIONSHIP_OVERS_AN_HOUR: i32 = 16;
    const EXTRA_BALL_MINUTES: f64 = 0.4;
    const BOUNDARY_MINUTES: f64 = 0.25;
    const RED_BALL_SAVING: f64 = 0.55;

    fn minutes_for(style: Style, match_type: &MatchType) -> f64 {
        let white = match style {
            Style::Fast => 4.5,
            Style::FastMedium => 4.3,
            Style::MediumFast => 4.1,
            Style::Medium => 3.9,
            Style::FingerSpin | Style::WristSpin => 3.3,
        };
        if match_type.is_multi_day() {
            white - Self::RED_BALL_SAVING
        } else {
            white
        }
    }

    /// The minutes the over took that count against the fielding side.
    pub fn minutes(over: &Over, match_type: &MatchType, cast: &Cast) -> f64 {
        let mut minutes =
            Self::minutes_for(cast[over.bowler].style(), match_type) * (match_type.balls_per_over as f64 / 6.0);
        for ball in &over.balls {
            if !ball.is_legal() {
                minutes += Self::EXTRA_BALL_MINUTES;
            }
            let boundary = if ball.extra == Some(Extra::Wide) { ball.runs - 1 } else { ball.batter_runs() };
            if boundary == 4 || boundary == 6 {
                minutes += Self::BOUNDARY_MINUTES;
            }
        }
        minutes
    }

    /// Whether the fielding side is behind the over rate for the over to come, which only a T20's can be.
    pub fn behind(innings: &Innings, cast: &Cast) -> bool {
        Self::behind_after(&innings.match_type, innings.get_max_overs(), &innings.overs, cast)
    }

    /// `behind(type, maxOvers, overs)`.
    pub fn behind_after(match_type: &MatchType, max_overs: i32, overs: &[Over], cast: &Cast) -> bool {
        if match_type.tempo != Tempo::Twenty20 {
            return false;
        }
        let scheduled = max_overs as f64 * Self::T20_MINUTES_PER_OVER * (match_type.balls_per_over as f64 / 6.0);
        let mut taken = 0.0;
        for over in overs {
            taken += Self::minutes(over, match_type, cast);
        }
        taken > scheduled
    }

    /// How many whole overs short of the Championship's rate the side was over all it bowled in a match.
    pub fn overs_short<'a>(bowled: impl IntoIterator<Item = &'a Over>, cast: &Cast) -> i32 {
        let mut minutes = 0.0;
        let mut overs = 0;
        for over in bowled {
            minutes += Self::minutes(over, &MatchType::FOUR_DAY, cast);
            overs += 1;
        }
        let due = minutes / 60.0 * Self::CHAMPIONSHIP_OVERS_AN_HOUR as f64;
        ((due - overs as f64).floor() as i32).max(0)
    }

    /// `broughtIn`: the field with its nearest fielder brought in from the deep to the ring, or as it is if there's
    /// nobody out there.
    pub fn brought_in(field: &Field) -> Field {
        let mut best = None;
        let mut nearest = i32::MAX;
        for &deep in field.positions.iter().filter(|p| p.is_outside_circle()) {
            for ring in Position::ALL {
                if ring.depth() != Depth::Ring || field.has(ring) {
                    continue;
                }
                let alike = ring.is_leg_side() == deep.is_leg_side()
                    && ring.is_behind_square_on_leg_side() == deep.is_behind_square_on_leg_side();
                // Any move to the same side and of square beats any other, however far
                let apart = (ring.angle() - deep.angle()).abs();
                let distance = apart.min(360 - apart) + if alike { 0 } else { 1000 };
                if distance < nearest {
                    let moved = field.moved(deep, ring);
                    if is_legal(&moved, &MatchType::TWENTY_OVER, Phase::None, false) {
                        best = Some(moved);
                        nearest = distance;
                    }
                }
            }
        }
        best.unwrap_or_else(|| field.clone())
    }
}
