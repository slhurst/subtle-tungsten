//! `WeatherForecast`, `RainForecast`, `WindForecast`, `TimeOfYear` and `Groundkeeping`, with the rules of `MatchWeather`,
//! `Stoppage`, `Wind`, `Weather` and `PlayingLight`.

use super::surface::{round, Features};
use super::types::*;
use crate::java_random::{JavaRandom, SplittableRandom};
use crate::model::Sky;

/// `WeatherForecast.CLEAR`.
const CLEAR: f64 = 0.4;
/// `WeatherForecast.OVERCAST`.
const OVERCAST: f64 = 0.2;
const SETTLED: f64 = 0.5;

/// `RainForecast.MOST_LOST_TO_LIGHT`.
const MOST_LOST_TO_LIGHT: i32 = 15;

/// `PitchPreparation.UNUSUAL`.
const UNUSUAL: f64 = 0.15;

/// `TimeOfYear`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum TimeOfYear {
    Unknown,
    April,
    May,
    June,
    July,
    August,
    September,
}

/// What a `TimeOfYear` holds, its small records laid out flat.
struct Month {
    clear: f64,
    overcast: f64,
    dew_factor: f64,
    light_factor: f64,
    light_most: i32,
    green_seamer: f64,
    dustbowl: f64,
    road: f64,
    seam_lean: f64,
}

const fn month(
    (clear, overcast): (f64, f64),
    dew_factor: f64,
    (light_factor, light_most): (f64, i32),
    (green_seamer, dustbowl, road): (f64, f64, f64),
    seam_lean: f64,
) -> Month {
    Month { clear, overcast, dew_factor, light_factor, light_most, green_seamer, dustbowl, road, seam_lean }
}

const MONTHS: [Month; 7] = [
    month((CLEAR, OVERCAST), 1.0, (1.0, MOST_LOST_TO_LIGHT), (UNUSUAL, UNUSUAL, UNUSUAL), 0.0),
    month((0.26, 0.30), 0.9, (1.3, 17), (0.38, 0.04, 0.06), 4.0),
    month((0.36, 0.22), 0.9, (0.8, 14), (0.22, 0.07, 0.13), 2.0),
    month((0.44, 0.16), 0.8, (0.5, 10), (0.10, 0.11, 0.21), 0.0),
    month((0.50, 0.12), 0.9, (0.5, 10), (0.05, 0.17, 0.24), -1.0),
    month((0.48, 0.14), 1.15, (0.9, 14), (0.05, 0.24, 0.18), -2.5),
    month((0.36, 0.26), 1.35, (1.5, 20), (0.10, 0.27, 0.08), -2.5),
];

const WEEKS_A_MONTH: i32 = 4;

impl TimeOfYear {
    pub const ALL: [TimeOfYear; 7] = [
        TimeOfYear::Unknown,
        TimeOfYear::April,
        TimeOfYear::May,
        TimeOfYear::June,
        TimeOfYear::July,
        TimeOfYear::August,
        TimeOfYear::September,
    ];

    /// The week of the season counts from 1. There's no time of year outside its weeks, where the Java throws.
    pub fn of_week(week: i32) -> Option<TimeOfYear> {
        if week < 1 {
            return None;
        }
        Self::ALL[1..].get(((week - 1) / WEEKS_A_MONTH) as usize).copied()
    }

    fn month(self) -> &'static Month {
        &MONTHS[self as usize]
    }

    pub fn clear(self) -> f64 {
        self.month().clear
    }

    pub fn overcast(self) -> f64 {
        self.month().overcast
    }

    pub fn dew_factor(self) -> f64 {
        self.month().dew_factor
    }

    pub fn bad_light_factor(self) -> f64 {
        self.month().light_factor
    }

    pub fn most_lost_to_light(self) -> i32 {
        self.month().light_most
    }

    pub fn bad_light_cost(self) -> f64 {
        self.month().light_factor * self.month().light_most as f64 / MOST_LOST_TO_LIGHT as f64
    }

    pub fn chance(self, kind: PitchType) -> f64 {
        let month = self.month();
        match kind {
            PitchType::GreenSeamer => month.green_seamer,
            PitchType::Dustbowl => month.dustbowl,
            PitchType::Road => month.road,
            PitchType::Balanced => 1.0 - month.green_seamer - month.dustbowl - month.road,
        }
    }

    pub fn shift(self, kind: PitchType) -> f64 {
        if self == TimeOfYear::Unknown {
            0.0
        } else {
            self.chance(kind) - TimeOfYear::Unknown.chance(kind)
        }
    }

    pub fn seam_lean(self) -> f64 {
        self.month().seam_lean
    }
}

/// `WeatherForecast`.
pub struct WeatherForecast;

impl WeatherForecast {
    pub fn dew_chance(match_type: &MatchType) -> f64 {
        match match_type.tempo {
            Tempo::Twenty20 => 0.4,
            Tempo::OneDay => 0.3,
            Tempo::Long => 0.0,
        }
    }

    pub fn draw<R: JavaRandom>(match_type: &MatchType, time: TimeOfYear, random: &mut R) -> MatchWeather {
        let days = if match_type.is_multi_day() { match_type.days } else { 1 };
        let mut skies: Vec<Sky> = Vec::with_capacity(days as usize);
        for _ in 0..days {
            let sky = match skies.last() {
                Some(&yesterdays) if random.next_double() < SETTLED => yesterdays,
                _ => Self::sky(time, random),
            };
            skies.push(sky);
        }
        let dew = random.next_double() < Self::dew_chance(match_type) * time.dew_factor();
        MatchWeather { skies, dew, stoppages: Vec::new(), bad_light: time.bad_light_cost(), winds: Vec::new() }
    }

    fn sky<R: JavaRandom>(time: TimeOfYear, random: &mut R) -> Sky {
        let draw = random.next_double();
        if draw < time.clear() {
            Sky::Clear
        } else if draw < time.clear() + time.overcast() {
            Sky::Overcast
        } else {
            Sky::Cloudy
        }
    }
}

/// `RainForecast`.
pub struct RainForecast;

impl RainForecast {
    const CLOUDY_RAIN: f64 = 0.2;
    const OVERCAST_RAIN: f64 = 0.5;
    const CLOUDY_BAD_LIGHT: f64 = 0.1;
    const OVERCAST_BAD_LIGHT: f64 = 0.25;
    const CLOUDY_DELAY: f64 = 0.1;
    const OVERCAST_DELAY: f64 = 0.3;
    const CLOUDY_END: f64 = 0.04;
    const OVERCAST_END: f64 = 0.15;
    const WASHOUT: f64 = 0.3;
    const CLOUDY_INTERRUPTION: f64 = 0.06;
    const OVERCAST_INTERRUPTION: f64 = 0.2;

    /// The rain that stops a limited-overs fixture once it's under way, on top of what `add_to` drew.
    pub fn add_in_play<R: JavaRandom>(
        mut weather: MatchWeather,
        match_type: &MatchType,
        random: &mut R,
    ) -> MatchWeather {
        let sky = weather.sky_on(1);
        if match_type.is_multi_day() || sky == Sky::Clear {
            return weather;
        }
        let overcast = sky == Sky::Overcast;
        let delayed: i32 = weather.stoppages.iter().map(|s| s.overs).sum();
        let overs = match_type.max_overs - delayed;
        let end = if overcast { Self::OVERCAST_END } else { Self::CLOUDY_END };
        let interruption = if overcast { Self::OVERCAST_INTERRUPTION } else { Self::CLOUDY_INTERRUPTION };
        if random.next_double() < end {
            if random.next_double() < Self::WASHOUT {
                weather.stoppages = vec![Stoppage::rain(0, match_type.max_overs)];
                return weather;
            }
            let from = delayed.max(1 + random.next_below(2 * overs - 1));
            weather.stoppages.push(Stoppage::rain(from, 2 * match_type.max_overs));
        } else if random.next_double() < interruption {
            let from = delayed.max(1 + random.next_below(2 * overs - 1));
            let length = random.next_double();
            weather.stoppages.push(Stoppage::rain(from, 1 + (length * length * overs as f64) as i32));
        }
        weather
    }

    pub fn expected_loss(sky: Sky, overs_per_day: i32, bad_light: f64) -> f64 {
        let rain = overs_per_day as f64 / 4.0;
        let light = bad_light * MOST_LOST_TO_LIGHT as f64 / 2.0;
        match sky {
            Sky::Clear => 0.0,
            Sky::Cloudy => Self::CLOUDY_RAIN * rain + Self::CLOUDY_BAD_LIGHT * light,
            Sky::Overcast => Self::OVERCAST_RAIN * rain + Self::OVERCAST_BAD_LIGHT * light,
        }
    }

    pub fn add_to<R: JavaRandom>(
        mut weather: MatchWeather,
        match_type: &MatchType,
        time: TimeOfYear,
        random: &mut R,
    ) -> MatchWeather {
        weather.stoppages = if match_type.is_multi_day() {
            Self::over_days(&weather, match_type, time, random)
        } else {
            Self::delayed_start(weather.sky_on(1), match_type, random)
        };
        weather
    }

    fn over_days<R: JavaRandom>(
        weather: &MatchWeather,
        match_type: &MatchType,
        time: TimeOfYear,
        random: &mut R,
    ) -> Vec<Stoppage> {
        let mut stoppages = Vec::new();
        for day in 1..=match_type.days {
            let sky = weather.sky_on(day);
            if sky == Sky::Clear {
                continue;
            }
            let overcast = sky == Sky::Overcast;
            let end = day * match_type.overs_per_day;
            let start = end - match_type.overs_per_day;
            let mut dry_from = start;
            if random.next_double() < (if overcast { Self::OVERCAST_RAIN } else { Self::CLOUDY_RAIN }) {
                let from = start + random.next_below(match_type.overs_per_day);
                let rain = Stoppage::rain(from, 1 + random.next_below(end - from));
                stoppages.push(rain);
                dry_from = rain.end();
            }
            let bad_light = if overcast { Self::OVERCAST_BAD_LIGHT } else { Self::CLOUDY_BAD_LIGHT };
            if random.next_double() < bad_light * time.bad_light_factor() {
                let from = dry_from.max(end - 1 - random.next_below(time.most_lost_to_light()));
                if from < end {
                    stoppages.push(Stoppage { cause: StoppageCause::BadLight, from, overs: end - from });
                }
            }
        }
        stoppages
    }

    fn delayed_start<R: JavaRandom>(sky: Sky, match_type: &MatchType, random: &mut R) -> Vec<Stoppage> {
        let chance = match sky {
            Sky::Clear => 0.0,
            Sky::Cloudy => Self::CLOUDY_DELAY,
            Sky::Overcast => Self::OVERCAST_DELAY,
        };
        if random.next_double() >= chance {
            return Vec::new();
        }
        let length = random.next_double();
        let most = (match_type.max_overs - match_type.fewest_overs) as f64;
        vec![Stoppage::rain(0, 1 + (length * length * most) as i32)]
    }
}

/// `WindForecast`.
pub struct WindForecast;

impl WindForecast {
    const CALM: f64 = 0.3;
    const MEAN_MPH: f64 = 12.0;
    const LEAST_MPH: f64 = 4.0;
    const MOST_MPH: f64 = 28.0;
    const SPREAD_MPH: f64 = 5.0;
    const SHIFT_DEGREES: f64 = 25.0;
    const SHIFT_MPH: f64 = 3.0;
    const SALT: i64 = 0x57494E4453;

    pub fn for_match(match_type: &MatchType, seed: i64) -> Vec<Wind> {
        let mut random = SplittableRandom::new(seed ^ Self::SALT);
        if random.next_double() < Self::CALM {
            return Vec::new();
        }
        let days = if match_type.is_multi_day() { match_type.days } else { 1 } as usize;
        let mut mph = Self::strength(Self::MEAN_MPH + Self::SPREAD_MPH * random.next_gaussian());
        let mut towards = random.next_below(360) as f64;
        let mut winds = Vec::with_capacity(days);
        winds.push(Wind::new(mph, towards as i32));
        while winds.len() < days {
            mph = Self::strength(mph + Self::SHIFT_MPH * random.next_gaussian());
            towards += Self::SHIFT_DEGREES * random.next_gaussian();
            winds.push(Wind::new(mph, round(towards) as i32));
        }
        winds
    }

    /// For a match played again on another day, whose attempts count from 0.
    pub fn for_attempt(match_type: &MatchType, seed: i64, attempt: i32) -> Vec<Wind> {
        let seed = match attempt {
            0 => seed,
            _ => SplittableRandom::new(seed.wrapping_add(attempt as i64)).next_long(),
        };
        Self::for_match(match_type, seed)
    }

    fn strength(mph: f64) -> f64 {
        round(mph.clamp(Self::LEAST_MPH, Self::MOST_MPH)) as f64
    }
}

/// `Groundkeeping`, by its reliability.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Groundkeeping {
    reliability: f64,
}

impl Groundkeeping {
    pub const MOST: f64 = 2.0;
    pub const STANDARD: Groundkeeping = Groundkeeping { reliability: 1.0 };
    const RAIN_PER_RELIABILITY: f64 = 0.3;

    pub fn of(spending: f64) -> Groundkeeping {
        Groundkeeping { reliability: spending.clamp(0.0, Self::MOST) }
    }

    pub fn is_standard(self) -> bool {
        self.reliability == 1.0
    }

    pub fn rain_factor(self) -> f64 {
        1.0 - Self::RAIN_PER_RELIABILITY * (self.reliability - 1.0)
    }

    pub fn weather(self, mut drawn: MatchWeather) -> MatchWeather {
        if self.is_standard() {
            return drawn;
        }
        for i in 0..drawn.stoppages.len() {
            let stoppage = drawn.stoppages[i];
            if stoppage.cause != StoppageCause::Rain {
                continue;
            }
            let mut overs = (round(stoppage.overs as f64 * self.rain_factor()) as i32).max(1);
            if overs > stoppage.overs {
                // The next one starts where it was drawn to, as only a stoppage's length is changed
                if let Some(next) = drawn.stoppages.get(i + 1) {
                    overs = overs.min(next.from - stoppage.from);
                }
            }
            drawn.stoppages[i].overs = overs;
        }
        drawn
    }

    pub fn features<R: JavaRandom>(self, kind: PitchType, random: &mut R) -> Features {
        let mut features = kind.features();
        if self.is_standard() {
            return features;
        }
        let draw = random.next_double();
        if self.reliability < 1.0 {
            let chance = 1.0 - self.reliability;
            if draw >= chance {
                return features;
            }
            if draw < chance / 2.0 {
                features.cracks += 1;
            } else {
                features.low_patches += 1;
            }
            return features;
        }
        if draw >= self.reliability - 1.0 {
            return features;
        }
        if features.cracks > 0 {
            features.cracks -= 1;
        } else if features.low_patches > 0 {
            features.low_patches -= 1;
        } else if features.high_spots > 0 {
            features.high_spots -= 1;
        }
        features
    }
}

impl MatchWeather {
    /// This weather with these winds, a calm being kept one way only.
    pub fn with_winds(mut self, winds: Vec<Wind>) -> MatchWeather {
        self.winds = if winds.iter().all(|w| w.calm()) { Vec::new() } else { winds };
        self
    }

    /// Counting days from 1, or 0 for a match that isn't split into days.
    pub fn sky_on(&self, day: i32) -> Sky {
        self.skies[(day - 1).clamp(0, self.skies.len() as i32 - 1) as usize]
    }

    pub fn wind_on(&self, day: i32) -> Wind {
        if self.winds.is_empty() {
            return Wind::CALM;
        }
        self.winds[(day - 1).clamp(0, self.winds.len() as i32 - 1) as usize]
    }

    pub fn wind_after(&self, elapsed: i32, overs_per_day: i32) -> Wind {
        self.wind_on(if overs_per_day == 0 { 1 } else { elapsed / overs_per_day + 1 })
    }

    pub fn at(&self, day: i32, dew_time: bool) -> Weather {
        Weather {
            sky: self.sky_on(day),
            dew: self.dew && dew_time,
            light: PlayingLight::Ordinary,
            wind: self.wind_on(day),
        }
    }
}

impl Stoppage {
    fn rain(from: i32, overs: i32) -> Stoppage {
        Stoppage { cause: StoppageCause::Rain, from, overs }
    }

    pub fn end(&self) -> i32 {
        self.from + self.overs
    }

    pub fn play_resumes(stoppages: &[Stoppage], time: i32) -> i32 {
        let mut resumes = time;
        for stoppage in stoppages {
            if stoppage.from <= resumes && resumes < stoppage.end() {
                resumes = stoppage.end();
            }
        }
        resumes
    }

    pub fn quiet_overs(stoppages: &[Stoppage], elapsed: i32) -> i32 {
        let mut quiet = i32::MAX;
        for stoppage in stoppages {
            if stoppage.end() > elapsed {
                quiet = quiet.min(stoppage.from - elapsed - 1);
            }
        }
        quiet.max(0)
    }

    pub fn elapsed_after(stoppages: &[Stoppage], mut elapsed: i32, overs: i32) -> i32 {
        let mut bowled = 0;
        while bowled < overs {
            let quiet = (overs - bowled).min(Self::quiet_overs(stoppages, elapsed));
            if quiet > 0 {
                elapsed += quiet;
                bowled += quiet;
            } else {
                elapsed = Self::play_resumes(stoppages, elapsed + 1);
                bowled += 1;
            }
        }
        elapsed
    }
}

impl Wind {
    /// Bearings are kept from 0 to 359, and a calm's is 0.
    pub fn new(mph: f64, towards: i32) -> Wind {
        Wind { mph, towards: if mph == 0.0 { 0 } else { towards.rem_euclid(360) } }
    }

    pub fn calm(&self) -> bool {
        self.mph == 0.0
    }

    /// How hard it blows towards a bearing of the ground, in degrees.
    pub fn along(&self, bearing: f64) -> f64 {
        if self.calm() {
            0.0
        } else {
            self.mph * (self.towards as f64 - bearing).to_radians().cos()
        }
    }
}

impl Weather {
    pub fn in_light(self, light: PlayingLight) -> Weather {
        Weather { light, ..self }
    }
}

impl PlayingLight {
    pub fn pink_ball(self) -> bool {
        self != PlayingLight::Ordinary
    }

    pub fn under_lights(self) -> bool {
        matches!(self, PlayingLight::Twilight | PlayingLight::Floodlit)
    }
}
