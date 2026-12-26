//! The players, sides and formats an innings is played with: what the Java engine's `model` package holds, cut down
//! to what the neutral simulation reads.

/// How long a format's innings are, which is what its tables go by (`MatchType.Tempo`).
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Tempo {
    Long,
    OneDay,
    Twenty20,
}

/// A match format (`MatchType`), which is data and not an enum.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct MatchType {
    pub name: &'static str,
    pub tempo: Tempo,
    /// `i32::MAX` in a multi-day match, whose innings have no limit.
    pub max_overs: i32,
    pub balls_per_over: i32,
    pub powerplay_overs: i32,
    pub max_inningses_per_team: i32,
    pub days: i32,
    pub overs_per_day: i32,
    /// The overs an innings needs for a result when rain shortens it.
    pub fewest_overs: i32,
    pub follow_on_lead: i32,
}

/// The overs a Test ball lasts before another may be taken.
pub const OVERS_PER_TEST_BALL: i32 = 80;

/// The longest match of a set number of overs that's played as a T20.
const LONGEST_TWENTY20: i32 = 25;

const fn multi_day(name: &'static str, days: i32, overs_per_day: i32, follow_on_lead: i32) -> MatchType {
    MatchType {
        name,
        tempo: Tempo::Long,
        max_overs: i32::MAX,
        balls_per_over: 6,
        powerplay_overs: 0,
        max_inningses_per_team: 2,
        days,
        overs_per_day,
        fewest_overs: 0,
        follow_on_lead,
    }
}

const fn limited(
    name: &'static str,
    tempo: Tempo,
    overs: i32,
    balls_per_over: i32,
    powerplay: i32,
    fewest_overs: i32,
) -> MatchType {
    MatchType {
        name,
        tempo,
        max_overs: overs,
        balls_per_over,
        powerplay_overs: powerplay,
        max_inningses_per_team: 1,
        days: 0,
        overs_per_day: 0,
        fewest_overs,
        follow_on_lead: 0,
    }
}

impl MatchType {
    pub const TEST: MatchType = multi_day("TEST", 5, 90, 200);
    pub const FOUR_DAY: MatchType = multi_day("FOUR_DAY", 4, 96, 150);
    pub const FIFTY_OVER: MatchType = limited("FIFTY_OVER", Tempo::OneDay, 50, 6, 10, 20);
    pub const TWENTY_OVER: MatchType = limited("TWENTY_OVER", Tempo::Twenty20, 20, 6, 6, 5);
    pub const T10: MatchType = limited("T10", Tempo::Twenty20, 10, 6, 3, 5);
    pub const HUNDRED: MatchType = limited("HUNDRED", Tempo::Twenty20, 20, 5, 5, 5);
    pub const SUPER_OVER: MatchType = limited("SUPER_OVER", Tempo::Twenty20, 1, 6, 0, 1);

    /// Every format but the super over, which only settles a match of another.
    pub const ALL: [MatchType; 6] =
        [Self::TEST, Self::FOUR_DAY, Self::FIFTY_OVER, Self::TWENTY_OVER, Self::T10, Self::HUNDRED];

    /// `limitedOvers`: an innings a side of any number of overs from 5 to 50, by the format it's nearest to.
    pub fn limited_overs(overs: i32) -> MatchType {
        assert!((5..=50).contains(&overs), "a match of {overs} overs");
        if overs == Self::TWENTY_OVER.max_overs {
            return Self::TWENTY_OVER;
        }
        if overs == Self::FIFTY_OVER.max_overs {
            return Self::FIFTY_OVER;
        }
        let like = if overs <= LONGEST_TWENTY20 { Self::TWENTY_OVER } else { Self::FIFTY_OVER };
        let powerplay = overs * like.powerplay_overs / like.max_overs;
        limited("OVERS", like.tempo, overs, 6, powerplay, like.fewest_overs.min(overs))
    }

    pub fn named(name: &str) -> Option<MatchType> {
        Self::ALL.into_iter().find(|t| t.name.eq_ignore_ascii_case(name))
    }

    pub fn is_multi_day(&self) -> bool {
        self.days > 0
    }

    pub fn max_balls(&self) -> i32 {
        if self.is_multi_day() {
            i32::MAX
        } else {
            self.max_overs * self.balls_per_over
        }
    }

    pub fn max_overs_per_bowler(&self) -> i32 {
        if self.is_multi_day() {
            i32::MAX
        } else {
            // Math.ceilDiv(overs, 5)
            (self.max_overs + 4) / 5
        }
    }

    /// How many overs old the ball is with no new one taken, which a multi-day match's captain decides instead.
    pub fn ball_age(&self, overs_bowled: i32) -> i32 {
        match self.tempo {
            Tempo::Long => overs_bowled % OVERS_PER_TEST_BALL,
            Tempo::OneDay => overs_bowled / 2,
            Tempo::Twenty20 => overs_bowled,
        }
    }

    pub fn reviews_per_innings(&self) -> i32 {
        if self.is_multi_day() {
            3
        } else if *self == Self::SUPER_OVER {
            1
        } else {
            2
        }
    }
}

/// Whose game a match is (`Category`).
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Category {
    Men,
    Women,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Phase {
    Powerplay,
    MiddleOvers,
    DeathOvers,
    None,
}

impl Phase {
    /// `InningsPhase.of`.
    pub fn of(mt: &MatchType, max_overs: i32, overs_bowled: i32) -> Phase {
        if mt.is_multi_day() {
            return Phase::None;
        }
        let powerplay = if mt.powerplay_overs == 0 {
            0
        } else {
            (max_overs as i64 * mt.powerplay_overs as i64 / mt.max_overs as i64) as i32
        };
        if overs_bowled < powerplay {
            return Phase::Powerplay;
        }
        if max_overs - overs_bowled <= (max_overs / 5).max(1) {
            Phase::DeathOvers
        } else {
            Phase::MiddleOvers
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Aggression {
    Attack,
    Neutral,
    Defend,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Hand {
    Left,
    Right,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Style {
    Fast,
    FastMedium,
    MediumFast,
    Medium,
    FingerSpin,
    WristSpin,
}

impl Style {
    pub fn is_spin(self) -> bool {
        matches!(self, Style::FingerSpin | Style::WristSpin)
    }

    pub fn typical_speed(self, category: Category) -> i32 {
        match (self, category) {
            (Style::Fast, Category::Men) => 90,
            (Style::FastMedium, Category::Men) => 85,
            (Style::MediumFast, Category::Men) => 80,
            (Style::Medium, Category::Men) => 75,
            (Style::FingerSpin, Category::Men) => 52,
            (Style::WristSpin, Category::Men) => 50,
            (Style::Fast, Category::Women) => 73,
            (Style::FastMedium, Category::Women) => 69,
            (Style::MediumFast, Category::Women) => 65,
            (Style::Medium, Category::Women) => 61,
            (Style::FingerSpin, Category::Women) => 46,
            (Style::WristSpin, Category::Women) => 44,
        }
    }

    pub fn named(name: &str) -> Option<Style> {
        Some(match name {
            "FAST" => Style::Fast,
            "FAST_MEDIUM" => Style::FastMedium,
            "MEDIUM_FAST" => Style::MediumFast,
            "MEDIUM" => Style::Medium,
            "FINGER_SPIN" => Style::FingerSpin,
            "WRIST_SPIN" => Style::WristSpin,
            _ => return None,
        })
    }
}

/// `BattingAttributes`.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Batting {
    pub overall: i32,
    pub seam: i32,
    pub spin: i32,
    pub aggressive: i32,
    pub defensive: i32,
    pub hand: Hand,
    pub running: i32,
    pub power: i32,
    pub short_ball: i32,
    pub composure: i32,
}

impl Batting {
    /// A batter whose every ability is their overall rating.
    pub fn flat(overall: i32, hand: Hand) -> Batting {
        Batting {
            overall,
            seam: overall,
            spin: overall,
            aggressive: overall,
            defensive: overall,
            hand,
            running: overall,
            power: overall,
            short_ball: overall,
            composure: overall,
        }
    }

    /// Whether any ability differs from the overall rating. Composure isn't counted, as in the Java.
    pub fn rated(&self) -> bool {
        let o = self.overall;
        self.seam != o
            || self.spin != o
            || self.aggressive != o
            || self.defensive != o
            || self.running != o
            || self.power != o
            || self.short_ball != o
    }
}

/// `BowlingAttributes`, with the finer detail (`BowlingDetail`) as the ratings it comes to.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Bowling {
    pub overall: i32,
    pub arm: Hand,
    pub style: Style,
    pub speed: i32,
    pub accuracy: i32,
    pub movement: i32,
    pub stamina: i32,
    pub death: i32,
    /// A seamer's, or a spinner's movement.
    pub swing: i32,
    /// A seamer's, or a spinner's movement.
    pub seam: i32,
    /// A seamer's, or a spinner's overall rating.
    pub bounce: i32,
    /// A spinner's, or a seamer's overall rating.
    pub flight: i32,
    pub composure: i32,
}

impl Bowling {
    /// A bowler at their style's typical men's speed, whose every trait is their overall rating.
    pub fn flat(overall: i32, arm: Hand, style: Style) -> Bowling {
        Bowling {
            overall,
            arm,
            style,
            speed: style.typical_speed(Category::Men),
            accuracy: overall,
            movement: overall,
            stamina: overall,
            death: overall,
            swing: overall,
            seam: overall,
            bounce: overall,
            flight: overall,
            composure: overall,
        }
    }

    pub fn turns_away_from(&self, hand: Hand) -> bool {
        let same_side = (self.arm == Hand::Left) == (hand == Hand::Left);
        match self.style {
            Style::FingerSpin => !same_side,
            Style::WristSpin => same_side,
            _ => false,
        }
    }

    /// The speed a man would need to trouble a batter as this bowler does in their own category.
    pub fn speed_as_mens(&self, category: Category) -> i32 {
        self.speed + self.style.typical_speed(Category::Men) - self.style.typical_speed(category)
    }
}

/// `FieldingAttributes`.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Fielding {
    pub fielding: i32,
    pub keeping: i32,
    pub speed: i32,
    pub close_catching: i32,
    pub throwing: i32,
}

pub const AVERAGE_FIELDING: i32 = 70;

impl Fielding {
    pub const AVERAGE: Fielding = Fielding {
        fielding: AVERAGE_FIELDING,
        keeping: AVERAGE_FIELDING,
        speed: AVERAGE_FIELDING,
        close_catching: AVERAGE_FIELDING,
        throwing: AVERAGE_FIELDING,
    };
}

/// Where a batter likes to bat (`BattingPreference`).
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Preference {
    /// The role's place in `BattingRole`, from the openers to the lower order.
    pub role: i32,
    /// From 1 to 100.
    pub strength: i32,
}

impl Preference {
    /// The rating points the batter is up or down at `position` in the order, counting from 1.
    pub fn rating_points(&self, position: i32) -> f64 {
        let there = match position {
            ..=2 => 0,
            3..=4 => 1,
            5..=7 => 2,
            _ => 3,
        };
        let steps = (self.role - there).abs();
        let share = self.strength as f64 / 100.0;
        if steps == 0 {
            1.0 * share
        } else {
            -1.5 * steps as f64 * share
        }
    }
}

#[derive(Clone, Debug, PartialEq)]
pub struct Player {
    pub name: String,
    pub batting: Batting,
    pub bowling: Bowling,
    pub keeper: bool,
    pub fielding: Fielding,
    pub preference: Option<Preference>,
}

pub const TEAM_SIZE: usize = 11;

/// An eleven in batting order, kept for by the first wicketkeeper in it, and captained by nobody, as every side
/// outside a career is.
#[derive(Clone, Debug, PartialEq)]
pub struct Team {
    pub name: String,
    pub players: Vec<Player>,
    pub keeper: Option<usize>,
}

impl Team {
    pub fn new(name: &str, players: Vec<Player>) -> Team {
        assert_eq!(players.len(), TEAM_SIZE, "Teams have 11 players");
        let keeper = players.iter().position(|p| p.keeper);
        Team { name: name.to_string(), players, keeper }
    }

    /// Reads a side from lines of tab-separated fields, a player a line in batting order:
    /// `name, keeper (0/1), batting ×10, bowling ×13, fielding ×5, role, strength`, each group in the order of
    /// the Java record's components, with a bowler's detail as the ratings it comes to, and a role of `-` for a batter
    /// who doesn't mind where they bat. Blank lines and lines starting with `#` are skipped.
    pub fn parse(name: &str, text: &str) -> Result<Team, String> {
        let mut players = Vec::new();
        for line in text.lines() {
            let line = line.trim_end();
            if line.is_empty() || line.starts_with('#') {
                continue;
            }
            players.push(parse_player(line)?);
        }
        if players.len() != TEAM_SIZE {
            return Err(format!("{name} has {} players, not 11", players.len()));
        }
        Ok(Team::new(name, players))
    }
}

fn parse_player(line: &str) -> Result<Player, String> {
    let fields: Vec<&str> = line.split('\t').collect();
    if fields.len() != 32 {
        return Err(format!("A player has 32 fields, not {}: {line}", fields.len()));
    }
    let int = |i: usize| fields[i].parse::<i32>().map_err(|_| format!("Not a number: {} in {line}", fields[i]));
    let hand = |i: usize| match fields[i] {
        "LEFT" => Ok(Hand::Left),
        "RIGHT" => Ok(Hand::Right),
        other => Err(format!("Not a hand: {other}")),
    };
    Ok(Player {
        name: fields[0].to_string(),
        keeper: fields[1] == "1",
        batting: Batting {
            overall: int(2)?,
            seam: int(3)?,
            spin: int(4)?,
            aggressive: int(5)?,
            defensive: int(6)?,
            hand: hand(7)?,
            running: int(8)?,
            power: int(9)?,
            short_ball: int(10)?,
            composure: int(11)?,
        },
        bowling: Bowling {
            overall: int(12)?,
            arm: hand(13)?,
            style: Style::named(fields[14]).ok_or_else(|| format!("Not a style: {}", fields[14]))?,
            speed: int(15)?,
            accuracy: int(16)?,
            movement: int(17)?,
            stamina: int(18)?,
            death: int(19)?,
            swing: int(20)?,
            seam: int(21)?,
            bounce: int(22)?,
            flight: int(23)?,
            composure: int(24)?,
        },
        fielding: Fielding {
            fielding: int(25)?,
            keeping: int(26)?,
            speed: int(27)?,
            close_catching: int(28)?,
            throwing: int(29)?,
        },
        preference: match fields[30] {
            "-" => None,
            name => Some(Preference {
                role: ["OPENER", "TOP_ORDER", "MIDDLE_ORDER", "LOWER_ORDER"]
                    .iter()
                    .position(|role| *role == name)
                    .ok_or_else(|| format!("Not a role: {name}"))? as i32,
                strength: int(31)?,
            }),
        },
    })
}

/// How the pitch is playing (`PitchAttributes`).
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Pitch {
    pub seam_movement: i32,
    pub uneven_bounce: i32,
    pub spin: i32,
}

impl Pitch {
    /// A balanced pitch half way through a match, which is what the neutral simulation plays on.
    pub const MIDWAY: Pitch = Pitch { seam_movement: 45, uneven_bounce: 35, spin: 40 };

    /// `PitchAttributes.between`: a pitch `progress` of the way through a match of so many days.
    pub fn between(fresh: Pitch, worn: Pitch, progress: f64, days: i32) -> Pitch {
        let mut p = progress.clamp(0.0, 1.0);
        if days == 1 {
            p = 0.5 + (p - 0.5) * 0.2;
        }
        let round = |x: f64| (x + 0.5).floor() as i32;
        let interpolate = |from: i32, to: i32| round(from as f64 + (to - from) as f64 * p);
        let day = ((p * days as f64) as i32).min(days - 1);
        let through_day = p * days as f64 - day as f64;
        let daily_fall = (fresh.seam_movement - worn.seam_movement) as f64 / (days as f64 - (days - 1) as f64 * 0.5);
        Pitch {
            seam_movement: round(fresh.seam_movement as f64 - daily_fall * (day as f64 * 0.5 + through_day)),
            uneven_bounce: interpolate(fresh.uneven_bounce, worn.uneven_bounce),
            spin: interpolate(fresh.spin, worn.spin),
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Sky {
    Clear,
    Cloudy,
    Overcast,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Weather {
    pub sky: Sky,
    pub dew: bool,
}

impl Weather {
    pub const NEUTRAL: Weather = Weather { sky: Sky::Cloudy, dew: false };
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum WicketType {
    Bowled,
    Caught,
    Lbw,
    RunOut,
    Stumped,
    RetiredOut,
    HitTheBallTwice,
    HitWicket,
    ObstructingTheField,
    TimedOut,
}

impl WicketType {
    /// The Java constant's name.
    pub fn java_name(self) -> &'static str {
        match self {
            WicketType::Bowled => "BOWLED",
            WicketType::Caught => "CAUGHT",
            WicketType::Lbw => "LBW",
            WicketType::RunOut => "RUN_OUT",
            WicketType::Stumped => "STUMPED",
            WicketType::RetiredOut => "RETIRED_OUT",
            WicketType::HitTheBallTwice => "HIT_THE_BALL_TWICE",
            WicketType::HitWicket => "HIT_WICKET",
            WicketType::ObstructingTheField => "OBSTRUCTING_THE_FIELD",
            WicketType::TimedOut => "TIMED_OUT",
        }
    }

    pub fn bowler_credit(self) -> bool {
        matches!(
            self,
            WicketType::Bowled | WicketType::Caught | WicketType::Lbw | WicketType::Stumped | WicketType::HitWicket
        )
    }

    pub fn fielder_required(self) -> bool {
        matches!(self, WicketType::Caught | WicketType::RunOut | WicketType::Stumped)
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Extra {
    Wide,
    NoBall,
    Bye,
    LegBye,
}

impl Extra {
    /// The Java constant's name.
    pub fn java_name(self) -> &'static str {
        match self {
            Extra::Wide => "WIDE",
            Extra::NoBall => "NO_BALL",
            Extra::Bye => "BYE",
            Extra::LegBye => "LEG_BYE",
        }
    }

    pub fn rebowled(self) -> bool {
        matches!(self, Extra::Wide | Extra::NoBall)
    }
}
