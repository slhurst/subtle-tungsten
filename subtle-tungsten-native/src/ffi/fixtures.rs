//! Whole fixtures as a C library, for the Java's `NativeFixtureSimulator`.
//!
//! A fixture's setup crosses as a row of doubles, as a delivery does, and the match it comes to crosses back as a row of
//! longs with every ball packed into a few of them (`Pack`). The order both are written in is the Java's too, so the two
//! change together. An enum crosses as its place in `enums`, whose names the Java checks against its own as it loads
//! the library.
//!
//! A game belongs to the caller from `st_fixture_new` until it's given to `st_fixture_free`, and it owns the row of the
//! match it played last. A panic never crosses: it comes back as no game, or as `FAILED`.

use super::{Fields, FAILED};
use crate::full::captain::Difficulty;
use crate::full::climate::{Groundkeeping, TimeOfYear};
use crate::full::fixture::{FixtureSetup, FixtureSide, Game, Influences, Played};
use crate::full::matches::MatchFitness;
use crate::full::scorebook::{Innings, InningsStatus, PlayerSet};
use crate::full::surface::Groundsperson;
use crate::full::types::*;
use crate::model::{self, Fielding, Preference, Sky};
use std::panic::{catch_unwind, AssertUnwindSafe};

pub(super) const PITCH_TYPES: [PitchType; 4] =
    [PitchType::Balanced, PitchType::GreenSeamer, PitchType::Dustbowl, PitchType::Road];
const DIFFICULTIES: [Difficulty; 3] = [Difficulty::Easy, Difficulty::Normal, Difficulty::Hard];

/// Every enum whose place crosses, by its name in the Java and its values as their places have them.
fn enums() -> String {
    /// A line of an enum's name and its values' names as the Java writes them, checking each is where it's listed.
    macro_rules! places {
        ($($java:literal: $rust:ident [$($value:ident)+],)+) => {
            [$({
                let mut line = String::from($java);
                for (place, value) in [$($rust::$value),+].into_iter().enumerate() {
                    assert_eq!(value as usize, place, "{} are listed in their order", $java);
                    line.push(' ');
                    for (i, letter) in format!("{value:?}").chars().enumerate() {
                        if i > 0 && letter.is_ascii_uppercase() {
                            line.push('_');
                        }
                        line.push(letter.to_ascii_uppercase());
                    }
                }
                line + "\n"
            }),+].concat()
        };
    }
    places! {
        "PitchType": PitchType [Balanced GreenSeamer Dustbowl Road],
        "TimeOfYear": TimeOfYear [Unknown April May June July August September],
        "Difficulty": Difficulty [Easy Normal Hard],
        "Sky": Sky [Clear Cloudy Overcast],
        "Cause": StoppageCause [Rain BadLight],
        "End": End [A B],
        "InningsStatus": InningsStatus [New InProgress Complete],
        "BattingAggression": Aggression [Attack Neutral Defend],
        "Roller": Roller [None Light Heavy],
        "Position": Position [
            FirstSlip SecondSlip ThirdSlip FourthSlip Gully LegSlip LegGully ShortLeg SillyPoint SillyMidOff SillyMidOn
            Point CoverPoint Cover ExtraCover MidOff MidOn Midwicket SquareLeg ShortFineLeg ShortThirdMan LongLeg
            DeepThirdMan DeepPoint DeepCover LongOff LongOn CowCorner DeepMidwicket DeepSquareLeg
        ],
        "FieldPreset": FieldPreset [
            Attacking Standard Defensive ShortBallTrap SpinAttacking SpinDefensive Powerplay Death SaveTheSingle
        ],
        "WicketType": WicketType [
            Bowled Caught Lbw RunOut Stumped RetiredOut HitTheBallTwice HitWicket ObstructingTheField TimedOut
        ],
        "Extra": Extra [Wide NoBall Bye LegBye],
        "Appeal.Status": AppealStatus [Pending NotReviewed Upheld Overturned],
        "Angle": Angle [OverTheWicket RoundTheWicket WideOverTheWicket WideRoundTheWicket],
        "Bounce": Bounce [KeptLow True Steep],
        "Variation.Kind": VariationKind [Stock Googly TopSpinner ArmBall SlowerBall Cutter],
        "ShotKind": ShotKind [Orthodox Ramp ReverseSweep SwitchHit],
        "Injury": Injury [Knock Serious Concussion],
        "Fumble.Kind": FumbleKind [Misfield Overthrow],
        "RareCall": RareCall [ShortRun HelmetStruck FielderOnPitch DeliberateShortRun BatterOnPitch],
    }
}

impl Fields<'_> {
    /// One of `choices`, or none for a place below 0.
    fn maybe_one_of<T: Copy>(&mut self, choices: &[T]) -> Option<T> {
        self.maybe().map(|place| choices[place as usize])
    }

    /// How many of something follow, which can't be more than there are numbers left.
    pub(super) fn count(&mut self) -> usize {
        let count = self.double();
        assert!(count >= 0.0 && count <= (self.fields.len() - self.next) as f64, "a count of {count}");
        count as usize
    }
}

/// A side as it's first told: its club, how well it's captained, and how many of its players come next.
struct SideFields {
    id: i64,
    captaincy: Difficulty,
    keeper: Option<i32>,
    captain: Option<i32>,
    size: usize,
    reserves: usize,
}

impl SideFields {
    fn read(f: &mut Fields) -> SideFields {
        SideFields {
            id: f.double() as i64,
            captaincy: f.one_of(&DIFFICULTIES),
            keeper: f.maybe(),
            captain: f.maybe(),
            size: f.count(),
            reserves: f.count(),
        }
    }

    /// The side, whose XI starts at one place in the cast and its reserves at another.
    fn side(&self, players: usize, reserves: usize) -> FixtureSide {
        let id = |place: usize| PlayerId(place as u8);
        let one = |place: Option<i32>| {
            place.map(|place| {
                assert!((place as usize) < self.size, "a keeper or captain is in the side");
                id(players + place as usize)
            })
        };
        FixtureSide {
            // The name is only for a scorecard, and the Java has it
            team: Team {
                id: self.id,
                name: String::new(),
                players: (players..players + self.size).map(id).collect(),
                keeper: one(self.keeper),
                captain: one(self.captain),
            },
            reserves: (reserves..reserves + self.reserves).map(id).collect(),
            captaincy: self.captaincy,
        }
    }
}

fn player(f: &mut Fields, fitness: &mut MatchFitness) -> Player {
    let batting = f.batting();
    let bowling = f.bowling();
    let variation = f.int();
    let fielding = Fielding {
        fielding: f.int(),
        keeping: f.int(),
        speed: f.int(),
        close_catching: f.int(),
        throwing: f.int(),
    };
    let form = f.int();
    let keeper = f.flag();
    let role = f.maybe();
    let strength = f.int();
    let captaincy = CaptaincyRatings { management: f.int(), tactics: f.int() };
    fitness.carried.push(f.double());
    fitness.over_risk.push(f.double());
    fitness.nerves.push(f.double());
    fitness.confidence.push(f.double());
    let letters = f.count();
    // Some generators are seeded from a hash of the name's UTF-16, so a name that isn't valid is refused
    let name: Vec<u16> = (0..letters).map(|_| f.double() as u16).collect();
    let name = String::from_utf16(&name).expect("a name is text");
    let preference = role.map(|role| Preference { role, strength });
    Player {
        ratings: model::Player { name, batting, bowling, keeper, fielding, preference },
        form,
        captaincy,
        variation,
    }
}

/// Everybody in a match, then who of them has got whom out, which goes into their fitness with the rest of what's theirs.
pub(super) fn cast(f: &mut Fields, everybody: usize, fitness: &mut MatchFitness) -> Cast {
    assert!(everybody < u8::MAX as usize, "a match of {everybody} players");
    let cast = Cast { players: (0..everybody).map(|_| player(f, fitness)).collect() };
    // The Java tells players apart by name, so two of one name would be the same player there and not here
    for (i, player) in cast.players.iter().enumerate() {
        assert!(cast.players[..i].iter().all(|other| other.ratings.name != player.ratings.name), "a name twice");
    }
    for _ in 0..f.count() {
        let mut known = || {
            let player = f.int() as usize;
            assert!(player < everybody, "a player who isn't there");
            PlayerId(player as u8)
        };
        let (batter, bowler) = (known(), known());
        let dismissals = Dismissals { times: f.int(), at_stumps: f.int() };
        fitness.history.dismissals.push((batter, bowler, dismissals));
    }
    cast
}

/// Reads a setup as `NativeFixtureSimulator.Game` writes one. It panics if the numbers aren't one.
pub fn setup(fields: &[f64]) -> FixtureSetup {
    let mut f = Fields { fields, next: 0 };
    let id = f.double() as i64;
    let match_type = f.one_of(&MatchType::ALL);
    let category = f.one_of(&[Category::Men, Category::Women]);
    let seed = f.double() as i64;
    let influences = Influences { toss: f.flag(), weather: f.flag(), pitch: f.flag(), follow_on: f.flag() };
    let pitch_leaning = f.one_of(&PITCH_TYPES);
    let pitch_request = f.maybe_one_of(&PITCH_TYPES);
    let skill = f.maybe();
    let specialism = f.maybe_one_of(&PITCH_TYPES);
    let groundkeeping = Groundkeeping::of(f.double());
    let time = f.one_of(&TimeOfYear::ALL);
    let day_night = f.flag();
    let radii_m = f.doubles();
    let (at_home, home_team) = (f.flag(), f.double() as i64);
    let injuries = f.flag();
    let mut fitness = MatchFitness { knock_risk: f.double(), ..MatchFitness::default() };
    let sides = [SideFields::read(&mut f), SideFields::read(&mut f)];
    let elevens = sides[0].size + sides[1].size;
    let everybody = elevens + sides[0].reserves + sides[1].reserves;
    assert!(sides.iter().all(|side| (Team::FEWEST..=Team::FULL).contains(&side.size)), "a side of eight to eleven");
    assert!(sides[0].id != sides[1].id, "a fixture is between two clubs");
    let cast = cast(&mut f, everybody, &mut fitness);
    assert_eq!(f.next, fields.len(), "a setup's fields were all read");
    FixtureSetup {
        id,
        match_type,
        category,
        seed,
        influences,
        cast,
        home: sides[0].side(0, elevens),
        away: sides[1].side(sides[0].size, elevens + sides[0].reserves),
        pitch_leaning,
        pitch_request,
        groundsperson: skill.map(|skill| Groundsperson { skill, specialism }),
        groundkeeping,
        ground: MatchGround { boundary: Boundary { radii_m }, home_team: at_home.then_some(home_team) },
        time,
        day_night,
        injuries,
        fitness,
    }
}

/// Numbers packed into longs, from the lowest bits up. One that doesn't fit in what's left of a long starts the next, as
/// a double always does. The Java's `NativeFixtureSimulator.Unpack` takes them out the same way.
struct Pack {
    row: Vec<i64>,
    used: u32,
}

impl Pack {
    fn new() -> Pack {
        Pack { row: Vec::new(), used: 64 }
    }

    /// A number that has to fit in so many bits, so that nothing is ever lost without saying so.
    #[inline]
    fn put(&mut self, value: u64, bits: u32) {
        assert!(value >> bits == 0, "{value} takes more than {bits} bits");
        if self.used + bits > 64 {
            self.row.push(0);
            self.used = 0;
        }
        *self.row.last_mut().expect("a long was just started") |= (value << self.used) as i64;
        self.used += bits;
    }

    fn flag(&mut self, flag: bool) {
        self.put(flag as u64, 1);
    }

    fn int(&mut self, value: i32) {
        self.put(value as u32 as u64, 32);
    }

    fn double(&mut self, value: f64) {
        self.row.push(value.to_bits() as i64);
        self.used = 64;
    }

    fn player(&mut self, player: PlayerId) {
        self.put(player.0 as u64, 8);
    }

    /// A player's place counting from 1, or 0 for nobody.
    fn maybe_player(&mut self, player: Option<PlayerId>) {
        self.maybe(player.map(|player| player.0 as u64), 8);
    }

    /// A place counting from 1, or 0 for none.
    fn maybe(&mut self, place: Option<u64>, bits: u32) {
        self.put(place.map_or(0, |place| place + 1), bits);
    }

    fn spot(&mut self, spot: &PitchSpot) {
        self.double(spot.from_stumps_m);
        self.double(spot.line_cm);
    }

    fn weather(&mut self, weather: &MatchWeather) {
        self.put(weather.skies.len() as u64, 8);
        for &sky in &weather.skies {
            self.put(sky as u64, 2);
        }
        self.flag(weather.dew);
        self.put(weather.stoppages.len() as u64, 16);
        for stoppage in &weather.stoppages {
            self.put(stoppage.cause as u64, 1);
            self.int(stoppage.from);
            self.int(stoppage.overs);
        }
        self.double(weather.bad_light);
        self.put(weather.winds.len() as u64, 8);
        for wind in &weather.winds {
            self.double(wind.mph);
            self.int(wind.towards);
        }
    }

    fn surface(&mut self, surface: &PitchSurface) {
        self.put(surface.kind as u64, 2);
        self.put(surface.features.len() as u64, 8);
        for feature in &surface.features {
            let kind = match feature.kind {
                FeatureKind::Crack => 0,
                FeatureKind::LowPatch => 1,
                FeatureKind::HighSpot => 2,
            };
            self.put(kind, 2);
            self.put(feature.end as u64, 1);
            self.spot(&feature.area.centre);
            self.double(feature.area.length_m);
            self.double(feature.area.width_cm);
        }
    }

    fn innings(&mut self, innings: &Innings, home_bats: bool) {
        assert!(innings.part_over.is_none(), "an over between two computer sides is never left waiting");
        self.flag(home_bats);
        self.put(innings.status as u64, 2);
        self.flag(innings.declared);
        self.flag(innings.runs_to_win.is_some());
        self.int(innings.runs_to_win.unwrap_or(0));
        self.int(innings.get_max_overs());
        self.put(innings.aggression.len() as u64, 8);
        for &aggression in &innings.aggression {
            self.put(aggression as u64, 2);
        }
        self.put(innings.unfit.len() as u64, 8);
        innings.unfit.iter().for_each(|&player| self.player(player));
        let rollings = innings.get_rollings();
        self.put(rollings.len() as u64, 16);
        for rolled in rollings {
            self.int(rolled.over);
            self.int(rolled.elapsed);
            self.put(rolled.roller as u64, 2);
        }
        self.put(innings.field_changes.len() as u64, 16);
        for change in &innings.field_changes {
            self.int(change.ball);
            self.put(change.setting.field.positions.iter().fold(0, |field, &at| field | 1 << at as u64), 30);
            self.maybe(change.setting.preset.map(|preset| preset as u64), 4);
            self.flag(change.setting.adjusted);
        }
        self.put(innings.overs.len() as u64, 16);
        for over in &innings.overs {
            self.player(over.bowler);
            self.maybe_player(over.next_striker);
            self.maybe_player(over.next_non_striker);
            self.put(over.balls.len() as u64, 8);
            over.balls.iter().for_each(|ball| self.ball(ball));
        }
    }

    /// The parts most balls are without are each a flag, or a place of 0.
    fn ball(&mut self, ball: &BallResult) {
        self.put(ball.runs as u64, 8);
        self.flag(ball.wicket);
        self.maybe(ball.wicket_type.map(|wicket| wicket as u64), 4);
        self.maybe(ball.extra.map(|extra| extra as u64), 3);
        self.maybe(ball.rare_call.map(|call| call as u64), 3);
        self.flag(ball.non_striker_out);
        self.player(ball.batter);
        self.maybe_player(ball.non_striker);
        self.maybe_player(ball.fielder);
        self.flag(ball.missed.is_some());
        if let Some(missed) = ball.missed {
            self.put(missed.kind as u64, 4);
            self.player(missed.fielder);
        }
        self.flag(ball.appeal.is_some());
        if let Some(appeal) = ball.appeal {
            self.put(appeal.kind as u64, 4);
            self.maybe_player(appeal.fielder);
            self.flag(appeal.given_out);
            self.flag(appeal.out);
            self.put(appeal.doubt as u64, 7);
            self.put(appeal.status as u64, 2);
        }
        self.flag(ball.retired.is_some());
        if let Some(retired) = ball.retired {
            self.put(retired.injury as u64, 2);
            self.maybe_player(retired.replacement);
        }
        self.flag(ball.fumble.is_some());
        if let Some(fumble) = ball.fumble {
            self.put(fumble.kind as u64, 1);
            self.player(fumble.fielder);
            self.put(fumble.runs as u64, 4);
        }
        self.flag(ball.shot.is_some());
        if let Some(shot) = ball.shot {
            self.put((shot.angle + 180) as u64, 9);
            self.put(shot.reach as u64, 16);
            self.flag(shot.aerial);
            self.maybe(shot.fielder.map(|fielder| fielder as u64), 5);
            self.put(shot.kind as u64, 2);
        }
        self.flag(ball.trajectory.is_some());
        if let Some(trajectory) = ball.trajectory {
            self.put(trajectory.angle as u64, 2);
            self.put(trajectory.bounce as u64, 2);
            self.put(trajectory.variation.kind as u64, 3);
            self.flag(trajectory.variation.picked);
            self.spot(&trajectory.target);
            self.spot(&trajectory.landed);
            self.double(trajectory.swing_cm);
            self.double(trajectory.deviation_cm);
        }
    }

    fn played(&mut self, played: &Played, unfit: &PlayerSet) {
        let Played { game, toss } = played;
        self.weather(&game.weather);
        self.surface(&game.pitch);
        self.flag(toss.is_some());
        if let Some(toss) = toss {
            self.flag(toss.heads);
            self.flag(toss.home_won);
            self.flag(toss.home_bats);
        }
        self.put(game.inningses.len() as u64, 3);
        for innings in &game.inningses {
            self.innings(innings, innings.batting_team == game.home);
        }
        self.put(unfit.len() as u64, 8);
        unfit.iter().for_each(|player| self.player(player));
    }
}

/// A fixture being played, and the match it played last as the Java reads it.
pub struct NativeFixture {
    game: Game,
    row: Vec<i64>,
}

/// Every enum a fixture crosses with, a line each. It's `length` bytes of text, the library's own and never freed, or
/// null if the library has them out of order.
///
/// # Safety
/// `length` must point at room for a long.
#[no_mangle]
pub unsafe extern "C" fn st_fixture_enums(length: *mut i64) -> *const u8 {
    static ENUMS: std::sync::OnceLock<String> = std::sync::OnceLock::new();
    if length.is_null() {
        return std::ptr::null();
    }
    catch_unwind(|| ENUMS.get_or_init(enums)).map_or(std::ptr::null(), |text| {
        *length = text.len() as i64;
        text.as_ptr()
    })
}

/// A fixture ready to play, or null if this can't make one of the setup. It's the caller's until it's given to
/// `st_fixture_free`.
///
/// # Safety
/// `fields` must point at `count` doubles.
#[no_mangle]
pub unsafe extern "C" fn st_fixture_new(fields: *const f64, count: usize) -> *mut NativeFixture {
    if fields.is_null() {
        return std::ptr::null_mut();
    }
    let fields = std::slice::from_raw_parts(fields, count);
    catch_unwind(|| NativeFixture { game: Game::new(setup(fields)), row: Vec::new() })
        .map_or(std::ptr::null_mut(), |fixture| Box::into_raw(Box::new(fixture)))
}

/// Plays the fixture's match, a cup tie's reserve day the second time, and puts where its row starts in `row`. The row is
/// the fixture's own, and good until the fixture is played again or freed. After a failure the fixture is only fit to be
/// freed.
///
/// Returns how many longs the row is, or `FAILED`.
///
/// # Safety
/// `fixture` must be a live one from `st_fixture_new` that no other thread is using, and `row` must point at room for an
/// address.
#[no_mangle]
pub unsafe extern "C" fn st_fixture_play(fixture: *mut NativeFixture, row: *mut *const i64) -> i64 {
    if fixture.is_null() || row.is_null() {
        return FAILED;
    }
    let NativeFixture { game, row: kept } = &mut *fixture;
    catch_unwind(AssertUnwindSafe(|| {
        let played = game.play();
        let mut pack = Pack::new();
        pack.played(&played, game.unfit());
        *kept = pack.row;
        *row = kept.as_ptr();
        kept.len() as i64
    }))
    .unwrap_or(FAILED)
}

/// # Safety
/// `fixture` must have come from `st_fixture_new` and not have been freed, and neither it nor its row may be used again.
#[no_mangle]
pub unsafe extern "C" fn st_fixture_free(fixture: *mut NativeFixture) {
    if !fixture.is_null() {
        drop(Box::from_raw(fixture));
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::ptr;

    fn golden() -> Vec<f64> {
        let golden = include_str!("../../tests/golden/full/fixtures_t20.txt");
        let bits = golden.lines().next().expect("a setup").split(' ').skip(1);
        bits.map(|bits| f64::from_bits(u64::from_str_radix(bits, 16).expect("a number's bits"))).collect()
    }

    /// A row of the wrong length would otherwise be read past its end, or leave a fixture that isn't the caller's.
    #[test]
    fn a_setup_of_any_other_length_is_refused() {
        let mut fields = golden();
        fields.push(0.0);
        for length in (0..fields.len() - 1).step_by(7).chain([fields.len() - 2, fields.len()]) {
            assert!(unsafe { st_fixture_new(fields.as_ptr(), length) }.is_null(), "{length} fields");
        }
        assert!(unsafe { st_fixture_new(ptr::null(), 5) }.is_null());
    }

    #[test]
    fn a_fixture_is_played_again_and_freed() {
        let fields = golden();
        let fixture = unsafe { st_fixture_new(fields.as_ptr(), fields.len()) };
        assert!(!fixture.is_null());
        let mut row = ptr::null();
        assert!(unsafe { st_fixture_play(fixture, &mut row) } > 0);
        assert!(!row.is_null());
        assert!(unsafe { st_fixture_play(fixture, &mut row) } > 0);
        unsafe { st_fixture_free(fixture) };
        unsafe { st_fixture_free(ptr::null_mut()) };
        assert_eq!(unsafe { st_fixture_play(ptr::null_mut(), &mut row) }, -1);
    }
}
