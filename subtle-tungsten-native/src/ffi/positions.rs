//! A match's win chances from where it stands, played out by the whole engine, for the Java's `NativeWinSimulator`.
//!
//! The players cross as a row of doubles, as a fixture's do, and everything else as a row of longs, whose numbers are
//! packed as the match a fixture comes to is (`fixtures::Pack`), but the other way: the Java's `NativePosition` puts them
//! in and `Unpack` takes them out. The two change together. A panic never crosses: it comes back as `FAILED`.

use super::fixtures::{cast, PITCH_TYPES};
use super::{Fields, FAILED};
use crate::full::chances::{chances, Position as Standing, SuperOverSide, SUPER_OVER_BATTERS};
use crate::full::matches::{Match, MatchFitness};
use crate::full::scorebook::{Innings, InningsStatus, NewBallCalls};
use crate::full::types::*;
use crate::model::Sky;
use std::panic::{catch_unwind, AssertUnwindSafe};

/// Takes numbers out of the longs the Java packed them in, from the lowest bits up. One that wouldn't have fitted in what
/// was left of a long is in the next, as a double always is.
struct Unpack<'a> {
    row: &'a [i64],
    next: usize,
    current: u64,
    left: u32,
    /// How many players there are, so that one who isn't there is refused.
    players: usize,
}

/// One of an enum's values, by its place.
fn one_of<T: Copy>(values: &[T], place: u64) -> T {
    values[place as usize]
}

impl Unpack<'_> {
    fn take(&mut self, bits: u32) -> u64 {
        if bits > self.left {
            self.current = self.row[self.next] as u64;
            self.next += 1;
            self.left = 64;
        }
        let value = self.current & (u64::MAX >> (64 - bits));
        self.current = self.current.checked_shr(bits).unwrap_or(0);
        self.left -= bits;
        value
    }

    fn flag(&mut self) -> bool {
        self.take(1) != 0
    }

    fn int(&mut self) -> i32 {
        self.take(32) as u32 as i32
    }

    fn long(&mut self) -> i64 {
        self.take(64) as i64
    }

    fn double(&mut self) -> f64 {
        f64::from_bits(self.take(64))
    }

    fn maybe<T: Copy>(&mut self, values: &[T], bits: u32) -> Option<T> {
        match self.take(bits) {
            0 => None,
            place => Some(one_of(values, place - 1)),
        }
    }

    fn known(&self, place: u64) -> PlayerId {
        assert!((place as usize) < self.players, "a player who isn't there");
        PlayerId(place as u8)
    }

    fn player(&mut self) -> PlayerId {
        let place = self.take(8);
        self.known(place)
    }

    fn maybe_player(&mut self) -> Option<PlayerId> {
        match self.take(8) {
            0 => None,
            place => Some(self.known(place - 1)),
        }
    }

    fn players(&mut self) -> Vec<PlayerId> {
        self.many(8, Self::player)
    }

    fn many<T>(&mut self, bits: u32, mut one: impl FnMut(&mut Self) -> T) -> Vec<T> {
        (0..self.take(bits)).map(|_| one(self)).collect()
    }

    fn spot(&mut self) -> PitchSpot {
        PitchSpot { from_stumps_m: self.double(), line_cm: self.double() }
    }

    fn weather(&mut self) -> MatchWeather {
        MatchWeather {
            skies: self.many(8, |row| one_of(&[Sky::Clear, Sky::Cloudy, Sky::Overcast], row.take(2))),
            dew: self.flag(),
            stoppages: self.many(16, |row| Stoppage {
                cause: one_of(&[StoppageCause::Rain, StoppageCause::BadLight], row.take(1)),
                from: row.int(),
                overs: row.int(),
            }),
            bad_light: self.double(),
            winds: self.many(8, |row| Wind { mph: row.double(), towards: row.int() }),
        }
    }

    fn surface(&mut self) -> PitchSurface {
        PitchSurface {
            kind: one_of(&PITCH_TYPES, self.take(2)),
            features: self.many(8, |row| PitchFeature {
                kind: one_of(&[FeatureKind::Crack, FeatureKind::LowPatch, FeatureKind::HighSpot], row.take(2)),
                end: one_of(&[End::A, End::B], row.take(1)),
                area: PitchArea { centre: row.spot(), length_m: row.double(), width_cm: row.double() },
            }),
        }
    }

    fn team(&mut self) -> Team {
        // The name is only for a scorecard, and the Java has it
        let team = Team {
            id: self.long(),
            name: String::new(),
            players: self.players(),
            keeper: self.maybe_player(),
            captain: self.maybe_player(),
        };
        assert!((Team::FEWEST..=Team::FULL).contains(&team.players.len()), "a side of eight to eleven");
        team
    }

    fn super_over_side(&mut self) -> SuperOverSide {
        let side = SuperOverSide {
            batters: self.players(),
            hurt: self.players().into_iter().collect(),
            have_bowled: self.players(),
        };
        assert_eq!(side.batters.len(), SUPER_OVER_BATTERS, "a super over's batters");
        side
    }

    fn innings(&mut self, match_type: MatchType, cast: &Cast) -> Innings {
        let (bowling, starting) = (self.team(), self.team());
        let mut innings = Innings::new(bowling, starting, match_type);
        innings.substitutes = self.players();
        let status = one_of(&[InningsStatus::New, InningsStatus::InProgress, InningsStatus::Complete], self.take(2));
        let declared = self.flag();
        let runs_to_win = self.flag().then(|| self.int());
        let max_overs = self.int();
        innings.aggression =
            self.many(8, |row| one_of(&[Aggression::Attack, Aggression::Neutral, Aggression::Defend], row.take(2)));
        innings.unfit = self.players();
        if self.flag() {
            innings.batters_allowed = SUPER_OVER_BATTERS;
        }
        innings.barred = self.players();
        innings.opening_penalties = self.int();
        innings.fielders_yet_to_bat = self.flag();
        innings.rollings = self.flag().then(|| {
            self.many(16, |row| Rolled {
                over: row.int(),
                elapsed: row.int(),
                roller: one_of(&[Roller::None, Roller::Light, Roller::Heavy], row.take(2)),
            })
        });
        innings.new_ball_calls = self
            .flag()
            .then(|| NewBallCalls { taken_after: self.many(16, |row| row.int()), through: self.int() });
        innings.field_changes = self.many(16, |row| FieldChange { ball: row.int(), setting: row.field() });
        let overs = self.many(16, Self::over);
        let part_over = self.flag().then(|| PartOver {
            bowler: self.player(),
            striker: self.maybe_player(),
            non_striker: self.maybe_player(),
            balls: self.many(8, Self::ball),
        });
        innings.restored(overs, part_over, status, declared, runs_to_win, max_overs, cast)
    }

    fn field(&mut self) -> FieldSetting {
        let places = self.take(30);
        let positions = Position::ALL.into_iter().filter(|&at| places >> at as u64 & 1 != 0).collect();
        FieldSetting {
            field: Field { positions },
            preset: self.maybe(&FieldPreset::ALL, 4),
            adjusted: self.flag(),
        }
    }

    fn over(&mut self) -> Over {
        Over {
            bowler: self.player(),
            next_striker: self.maybe_player(),
            next_non_striker: self.maybe_player(),
            balls: self.many(8, Self::ball),
        }
    }

    fn ball(&mut self) -> BallResult {
        // In the order they're packed, which struct fields are evaluated in
        BallResult {
            runs: self.take(8) as i32,
            wicket: self.flag(),
            wicket_type: self.maybe(&WICKETS, 4),
            extra: self.maybe(&[Extra::Wide, Extra::NoBall, Extra::Bye, Extra::LegBye], 3),
            rare_call: self.maybe(&RARE_CALLS, 3),
            non_striker_out: self.flag(),
            batter: self.player(),
            non_striker: self.maybe_player(),
            fielder: self.maybe_player(),
            missed: self
                .flag()
                .then(|| MissedChance { kind: one_of(&WICKETS, self.take(4)), fielder: self.player() }),
            appeal: self.flag().then(|| Appeal {
                kind: one_of(&WICKETS, self.take(4)),
                fielder: self.maybe_player(),
                given_out: self.flag(),
                out: self.flag(),
                doubt: self.take(7) as i32,
                status: one_of(&APPEALS, self.take(2)),
            }),
            retired: self.flag().then(|| RetiredHurt {
                injury: one_of(&[Injury::Knock, Injury::Serious, Injury::Concussion], self.take(2)),
                replacement: self.maybe_player(),
            }),
            fumble: self.flag().then(|| Fumble {
                kind: one_of(&[FumbleKind::Misfield, FumbleKind::Overthrow], self.take(1)),
                fielder: self.player(),
                runs: self.take(4) as i32,
            }),
            shot: self.flag().then(|| Shot {
                angle: self.take(9) as i32 - 180,
                reach: self.take(16) as i32,
                aerial: self.flag(),
                fielder: self.maybe(&Position::ALL, 5),
                kind: one_of(&SHOTS, self.take(2)),
            }),
            trajectory: self.flag().then(|| Trajectory {
                angle: one_of(&ANGLES, self.take(2)),
                bounce: one_of(&[Bounce::KeptLow, Bounce::True, Bounce::Steep], self.take(2)),
                variation: Variation { kind: one_of(&VARIATIONS, self.take(3)), picked: self.flag() },
                target: self.spot(),
                landed: self.spot(),
                swing_cm: self.double(),
                deviation_cm: self.double(),
            }),
        }
    }
}

const WICKETS: [WicketType; 10] = [
    WicketType::Bowled,
    WicketType::Caught,
    WicketType::Lbw,
    WicketType::RunOut,
    WicketType::Stumped,
    WicketType::RetiredOut,
    WicketType::HitTheBallTwice,
    WicketType::HitWicket,
    WicketType::ObstructingTheField,
    WicketType::TimedOut,
];
const RARE_CALLS: [RareCall; 5] = [
    RareCall::ShortRun,
    RareCall::HelmetStruck,
    RareCall::FielderOnPitch,
    RareCall::DeliberateShortRun,
    RareCall::BatterOnPitch,
];
const APPEALS: [AppealStatus; 4] =
    [AppealStatus::Pending, AppealStatus::NotReviewed, AppealStatus::Upheld, AppealStatus::Overturned];
const SHOTS: [ShotKind; 4] = [ShotKind::Orthodox, ShotKind::Ramp, ShotKind::ReverseSweep, ShotKind::SwitchHit];
const ANGLES: [Angle; 4] =
    [Angle::OverTheWicket, Angle::RoundTheWicket, Angle::WideOverTheWicket, Angle::WideRoundTheWicket];
const VARIATIONS: [VariationKind; 6] = [
    VariationKind::Stock,
    VariationKind::Googly,
    VariationKind::TopSpinner,
    VariationKind::ArmBall,
    VariationKind::SlowerBall,
    VariationKind::Cutter,
];

/// What stands for a match of a set number of overs, which follows, where a format's place would be.
const SET_OVERS: u64 = 7;

/// Reads a position as `NativePosition` writes one. It panics if the numbers aren't one.
fn position(players: &[f64], row: &[i64]) -> Standing {
    let mut f = Fields { fields: players, next: 0 };
    let mut fitness = MatchFitness::default();
    let everybody = f.count();
    let cast = cast(&mut f, everybody, &mut fitness);
    assert_eq!(f.next, players.len(), "a position's players were all read");

    let mut row = Unpack { row, next: 0, current: 0, left: 0, players: everybody };
    let id = row.long();
    let match_type = match row.take(3) {
        SET_OVERS => MatchType::limited_overs(row.int()),
        6 => MatchType::SUPER_OVER,
        place => one_of(&MatchType::ALL, place),
    };
    let category = one_of(&[Category::Men, Category::Women], row.take(1));
    let day_night = row.flag();
    let radii_m = std::array::from_fn(|_| row.double());
    let home_team = row.flag().then(|| row.long());
    let weather = row.weather();
    let pitch = row.surface();
    let (home, away) = (row.team(), row.team());
    assert!(home.id != away.id, "a match is between two sides");
    let reserves = [row.players(), row.players()];
    let super_over = row.flag().then(|| [row.super_over_side(), row.super_over_side()]);
    assert_eq!(super_over.is_some(), match_type == MatchType::SUPER_OVER, "a super over's rules are for one alone");
    let inningses = row.many(3, |row| row.innings(match_type, &cast));
    assert!(!inningses.is_empty(), "a match being played out has started");
    assert_eq!(row.next, row.row.len(), "a position's longs were all read");
    let ground = MatchGround { boundary: Boundary { radii_m }, home_team };
    let game = Match {
        inningses,
        home,
        away,
        match_type,
        weather,
        pitch,
        ground,
        reserves,
        fitness,
        category,
        day_night,
    };
    Standing { id, cast, game, super_over }
}

/// Plays a match out `runs` times from where it stands, as `WinSimulator` would draw them, and puts in `tally` how many
/// the home side (the Java's player team) won, how many nobody did, how many it lost, and the runs,
/// wickets and balls of the finished matches.
///
/// # Safety
/// `players` must point at `player_fields` doubles, `row` at `length` longs and `tally` at room for 6.
#[no_mangle]
pub unsafe extern "C" fn st_exact_chances(
    players: *const f64,
    player_fields: usize,
    row: *const i64,
    length: usize,
    runs: usize,
    threads: usize,
    tally: *mut i64,
) -> i64 {
    if players.is_null() || row.is_null() || tally.is_null() || runs == 0 {
        return FAILED;
    }
    let players = std::slice::from_raw_parts(players, player_fields);
    let row = std::slice::from_raw_parts(row, length);
    let tally = std::slice::from_raw_parts_mut(tally, 6);
    catch_unwind(AssertUnwindSafe(|| {
        let found = chances(&position(players, row), runs, super::threads_for(threads));
        tally.copy_from_slice(&[found.won, found.level, found.lost, found.runs, found.wickets, found.balls]);
        0
    }))
    .unwrap_or(FAILED)
}
