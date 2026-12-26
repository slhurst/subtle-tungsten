//! `PitchPreparation`, `PitchType`, `PitchSurface`, `PitchFeature`, `PitchWear` with its `Tracker`, `Footmarks`,
//! `RollerEffect` and `PitchInPlay`.

use super::climate::{Groundkeeping, TimeOfYear};
use super::scorebook::Innings;
use super::types::*;
use crate::java_random::JavaRandom;
use crate::model::Hand;

/// `Math.round(double)`, which goes up from a half. The sum `x + 0.5` can itself round up to the next whole number,
/// so the half is looked for in what's left of the floor instead.
pub fn round(x: f64) -> i64 {
    let floor = x.floor();
    if x - floor >= 0.5 {
        floor as i64 + 1
    } else {
        floor as i64
    }
}

/// `nextDouble(origin, bound)`.
fn next_double_in<R: JavaRandom>(random: &mut R, origin: f64, bound: f64) -> f64 {
    let r = random.next_double() * (bound - origin) + origin;
    if r >= bound {
        bound.next_down()
    } else {
        r
    }
}

/// `Groundkeeping.Features`: how many of each kind of feature a pitch gets.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Features {
    pub cracks: i32,
    pub low_patches: i32,
    pub high_spots: i32,
}

const fn pitch(seam_movement: i32, uneven_bounce: i32, spin: i32) -> Pitch {
    Pitch { seam_movement, uneven_bounce, spin }
}

impl PitchType {
    /// The pitch at the start of a match and at the end of it.
    fn wears(self) -> (Pitch, Pitch) {
        match self {
            PitchType::Balanced => (pitch(70, 10, 25), pitch(20, 60, 55)),
            PitchType::GreenSeamer => (pitch(90, 10, 16), pitch(45, 50, 39)),
            PitchType::Dustbowl => (pitch(50, 20, 54), pitch(10, 70, 81)),
            PitchType::Road => (pitch(45, 5, 19), pitch(20, 35, 36)),
        }
    }

    pub fn at(self, progress: f64, days: i32) -> Pitch {
        let (fresh, worn) = self.wears();
        Pitch::between(fresh, worn, progress, days)
    }

    /// Its `cracks()`, `lowPatches()` and `highSpots()`.
    pub fn features(self) -> Features {
        let (cracks, low_patches, high_spots) = match self {
            PitchType::Balanced => (1, 1, 1),
            PitchType::GreenSeamer => (0, 1, 1),
            PitchType::Dustbowl => (3, 2, 1),
            PitchType::Road => (1, 0, 0),
        };
        Features { cracks, low_patches, high_spots }
    }
}

/// What `PitchPreparation` asks of a `Groundsperson`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Groundsperson {
    pub skill: i32,
    pub specialism: Option<PitchType>,
}

/// `PitchPreparation`.
pub struct PitchPreparation;

impl PitchPreparation {
    const TRUE_TO_LEANING: f64 = 0.6;
    const BASE_CHANCE: f64 = 0.2;
    const SKILL_CHANCE: f64 = 0.6;
    const SPECIALISM_CHANCE: f64 = 0.15;
    const LEANING_CHANCE: f64 = 0.1;
    const MOST_CHANCE: f64 = 0.95;

    pub fn draw<R: JavaRandom>(
        leaning: PitchType,
        keeping: Groundkeeping,
        time: TimeOfYear,
        random: &mut R,
    ) -> PitchSurface {
        let kind = if random.next_double() < Self::TRUE_TO_LEANING + time.shift(leaning) {
            leaning
        } else {
            Self::kind(random.next_double(), time)
        };
        let counts = keeping.features(kind, random);
        Self::prepare(kind, counts, random)
    }

    /// The pitch of a ground with no leaning, at no time of year in particular.
    pub fn draw_anywhere<R: JavaRandom>(random: &mut R) -> PitchSurface {
        let kind = Self::kind(random.next_double(), TimeOfYear::Unknown);
        Self::prepare(kind, kind.features(), random)
    }

    /// The pitch of a home club that may have asked its groundsperson, if it has one, for one sort.
    pub fn draw_asked<R: JavaRandom>(
        leaning: PitchType,
        request: Option<PitchType>,
        groundsperson: Option<Groundsperson>,
        keeping: Groundkeeping,
        time: TimeOfYear,
        random: &mut R,
    ) -> PitchSurface {
        if let (Some(asked), Some(groundsperson)) = (request, groundsperson) {
            if random.next_double() < Self::chance(asked, leaning, groundsperson, time) {
                let counts = keeping.features(asked, random);
                return Self::prepare(asked, counts, random);
            }
        }
        Self::draw(leaning, keeping, time, random)
    }

    pub fn chance(asked: PitchType, leaning: PitchType, groundsperson: Groundsperson, time: TimeOfYear) -> f64 {
        let mut chance =
            time.shift(asked) + Self::BASE_CHANCE + Self::SKILL_CHANCE * groundsperson.skill as f64 / 100.0;
        if groundsperson.specialism == Some(asked) {
            chance += Self::SPECIALISM_CHANCE;
        }
        if asked == leaning {
            chance += Self::LEANING_CHANCE;
        }
        chance.min(Self::MOST_CHANCE)
    }

    fn prepare<R: JavaRandom>(kind: PitchType, counts: Features, random: &mut R) -> PitchSurface {
        let mut features = Vec::with_capacity((counts.cracks + counts.low_patches + counts.high_spots) as usize);
        let kinds = [
            (FeatureKind::Crack, counts.cracks, (0.5, 2.0), (3.0, 8.0)),
            (FeatureKind::LowPatch, counts.low_patches, (0.5, 1.5), (20.0, 40.0)),
            (FeatureKind::HighSpot, counts.high_spots, (0.5, 1.5), (20.0, 40.0)),
        ];
        for (kind, count, length, width) in kinds {
            for _ in 0..count {
                let end = if random.next_boolean() { End::A } else { End::B };
                let from_stumps_m = next_double_in(random, 2.0, 9.0);
                let line_cm = next_double_in(random, -35.0, 35.0);
                let length_m = next_double_in(random, length.0, length.1);
                let width_cm = next_double_in(random, width.0, width.1);
                let centre = PitchSpot { from_stumps_m, line_cm };
                features.push(PitchFeature { kind, end, area: PitchArea { centre, length_m, width_cm } });
            }
        }
        PitchSurface { kind, features }
    }

    fn kind(draw: f64, time: TimeOfYear) -> PitchType {
        let green_seamer = time.chance(PitchType::GreenSeamer);
        let dustbowl = green_seamer + time.chance(PitchType::Dustbowl);
        if draw < green_seamer {
            PitchType::GreenSeamer
        } else if draw < dustbowl {
            PitchType::Dustbowl
        } else if draw < dustbowl + time.chance(PitchType::Road) {
            PitchType::Road
        } else {
            PitchType::Balanced
        }
    }
}

impl PitchFeature {
    pub fn affect(&self, surface: Pitch, progress: f64) -> Pitch {
        let progress = progress.clamp(0.0, 1.0);
        match self.kind {
            FeatureKind::Crack => add(surface, 30.0 * progress, 20.0 * progress, 15.0 * progress),
            FeatureKind::LowPatch | FeatureKind::HighSpot => add(surface, 0.0, 15.0 + 15.0 * progress, 0.0),
        }
    }

    pub fn bounce_bias(&self) -> Bounce {
        match self.kind {
            FeatureKind::Crack => Bounce::True,
            FeatureKind::LowPatch => Bounce::KeptLow,
            FeatureKind::HighSpot => Bounce::Steep,
        }
    }
}

fn add(surface: Pitch, seam: f64, bounce: f64, spin: f64) -> Pitch {
    Pitch {
        seam_movement: rating(surface.seam_movement as f64 + seam),
        uneven_bounce: rating(surface.uneven_bounce as f64 + bounce),
        spin: rating(surface.spin as f64 + spin),
    }
}

fn rating(value: f64) -> i32 {
    round(value).clamp(0, 100) as i32
}

impl PitchSurface {
    /// What can be seen of it: its cracks.
    pub fn visible(&self) -> PitchSurface {
        let cracks = self.features.iter().filter(|f| f.kind == FeatureKind::Crack);
        PitchSurface { kind: self.kind, features: cracks.copied().collect() }
    }

    pub fn features_at(&self, end: End, spot: PitchSpot) -> impl Iterator<Item = &PitchFeature> {
        self.features.iter().filter(move |f| f.end == end && f.area.contains(spot))
    }

    pub fn at(&self, end: End, spot: PitchSpot, progress: f64, days: i32) -> Pitch {
        self.changed_at(self.kind.at(progress, days), end, spot, progress)
    }

    /// `at`, for a caller that knows how the pitch as a whole is playing.
    fn changed_at(&self, whole: Pitch, end: End, spot: PitchSpot, progress: f64) -> Pitch {
        self.features_at(end, spot).fold(whole, |surface, feature| feature.affect(surface, progress))
    }
}

impl Angle {
    pub fn of(over: bool, wide: bool) -> Angle {
        match (over, wide) {
            (true, true) => Angle::WideOverTheWicket,
            (true, false) => Angle::OverTheWicket,
            (false, true) => Angle::WideRoundTheWicket,
            (false, false) => Angle::RoundTheWicket,
        }
    }

    pub fn over(self) -> bool {
        matches!(self, Angle::OverTheWicket | Angle::WideOverTheWicket)
    }

    pub fn wide(self) -> bool {
        matches!(self, Angle::WideOverTheWicket | Angle::WideRoundTheWicket)
    }

    pub fn comes_in(self, arm: Hand, hand: Hand) -> bool {
        let from_their_left = (arm == Hand::Right) == self.over();
        from_their_left == (hand == Hand::Right)
    }
}

impl Rough {
    pub const VISIBLE_DEPTH: f64 = 0.1;
    pub const HALF_LENGTH_M: f64 = 1.5;
    pub const HALF_WIDTH_CM: f64 = 25.0;

    pub fn covers(&self, spot_end: End, spot: PitchSpot) -> bool {
        spot_end == self.end
            && (spot.from_stumps_m - self.centre.from_stumps_m).abs() <= Self::HALF_LENGTH_M
            && (spot.line_cm - self.centre.line_cm).abs() <= Self::HALF_WIDTH_CM
    }
}

impl Footmarks {
    pub const NONE: Footmarks = Footmarks { patches: Vec::new() };

    const MAX_EXTRA_SPIN: f64 = 40.0;
    const MAX_EXTRA_BOUNCE: f64 = 55.0;
    const FRESH_PITCH_SHARE: f64 = 0.4;

    pub fn apply(&self, surface: Pitch, end: End, spot: PitchSpot, progress: f64) -> Pitch {
        let Some(rough) = self.patches.iter().find(|r| r.covers(end, spot)) else {
            return surface;
        };
        let dryness = Self::FRESH_PITCH_SHARE + (1.0 - Self::FRESH_PITCH_SHARE) * progress.clamp(0.0, 1.0);
        let effect = rough.depth * dryness;
        let add = |rating: i32, extra: f64| (rating + round(extra) as i32).min(100);
        Pitch {
            seam_movement: surface.seam_movement,
            uneven_bounce: add(surface.uneven_bounce, effect * Self::MAX_EXTRA_BOUNCE),
            spin: add(surface.spin, effect * Self::MAX_EXTRA_SPIN),
        }
    }
}

/// `Footmarks.Wear`: a compensated sum of the wear on each side of each end, added as `DoubleStream.sum` adds.
#[derive(Clone, Copy, Debug, Default, PartialEq)]
pub struct Wear {
    sums: [f64; 4],
    lost: [f64; 4],
}

impl Wear {
    const CENTRE_FROM_STUMPS_M: f64 = 3.5;
    const CENTRE_LINE_CM: f64 = 40.0;
    const SPIN_WEAR: f64 = 1.0;
    const PACE_WEAR: f64 = 3.0;
    const HALF_DEPTH_WEAR: f64 = 900.0;

    pub fn add(&mut self, bowled_from: End, arm: Hand, angle: Angle, speed_in_mph: i32) {
        // A right-armer over the wicket scuffs the positive side, and changing the arm or the angle swaps sides
        let positive = (arm == Hand::Right) == angle.over();
        let index = bowled_from as usize * 2 + positive as usize;
        // From a spinner's lengths' speed to a fast bowler's, as `Length` has them
        let pace = ((speed_in_mph - 50) as f64 / 35.0).clamp(0.0, 1.0);
        let value = Self::SPIN_WEAR + (Self::PACE_WEAR - Self::SPIN_WEAR) * pace - self.lost[index];
        let sum = self.sums[index];
        let next = sum + value;
        self.lost[index] = (next - sum) - value;
        self.sums[index] = next;
    }

    pub fn footmarks(&self) -> Footmarks {
        let mut patches = Vec::with_capacity(4);
        for end in [End::A, End::B] {
            for side in 0..2 {
                let index = end as usize * 2 + side;
                let wear = self.sums[index] - self.lost[index];
                if wear > 0.0 {
                    let line_cm = if side == 0 { -Self::CENTRE_LINE_CM } else { Self::CENTRE_LINE_CM };
                    patches.push(Rough {
                        end,
                        centre: PitchSpot { from_stumps_m: Self::CENTRE_FROM_STUMPS_M, line_cm },
                        depth: wear / (wear + Self::HALF_DEPTH_WEAR),
                    });
                }
            }
        }
        Footmarks { patches }
    }

    fn add_follow_throughs(&mut self, bowled_from: End, bowler: PlayerId, balls: &[BallResult], cast: &Cast) {
        let bowling = &cast[bowler].ratings.bowling;
        for trajectory in balls.iter().filter_map(|b| b.trajectory.as_ref()) {
            self.add(bowled_from, bowling.arm, trajectory.angle, bowling.speed);
        }
    }
}

/// `PitchWear`: what the balls bowled so far have done to a pitch. `PitchWearTracker` gives the same for a match
/// followed over by over, and is what a simulator asks.
pub struct PitchWear;

impl PitchWear {
    const BALLS_TO_LEARN_A_PATCH: i32 = 2;

    pub fn footmarks(inningses: &[Innings], cast: &Cast) -> Footmarks {
        let mut wear = Wear::default();
        for innings in inningses {
            for (i, over) in innings.overs.iter().enumerate() {
                wear.add_follow_throughs(End::of(i), over.bowler, &over.balls, cast);
            }
            if let Some(part) = &innings.part_over {
                wear.add_follow_throughs(End::of(innings.overs.len()), part.bowler, &part.balls, cast);
            }
        }
        wear.footmarks()
    }

    pub fn learnt_patches(surface: &PitchSurface, inningses: &[Innings]) -> Vec<PitchFeature> {
        let hidden = hidden(surface);
        let mut shown = vec![0; hidden.len()];
        for innings in inningses {
            for (i, over) in innings.overs.iter().enumerate() {
                count_shown(&mut shown, &hidden, End::of(i).opposite(), &over.balls);
            }
            if let Some(part) = &innings.part_over {
                count_shown(&mut shown, &hidden, End::of(innings.overs.len()).opposite(), &part.balls);
            }
        }
        learnt(&hidden, &shown)
    }
}

/// The features that can't be seen, which are the ones there are to learn.
fn hidden(surface: &PitchSurface) -> Vec<PitchFeature> {
    surface.features.iter().filter(|f| f.kind != FeatureKind::Crack).copied().collect()
}

fn learnt(hidden: &[PitchFeature], shown: &[i32]) -> Vec<PitchFeature> {
    let known = hidden.iter().zip(shown).filter(|(_, &shown)| shown >= PitchWear::BALLS_TO_LEARN_A_PATCH);
    known.map(|(&feature, _)| feature).collect()
}

fn count_shown(shown: &mut [i32], hidden: &[PitchFeature], pitched_at: End, balls: &[BallResult]) {
    for trajectory in balls.iter().filter_map(|b| b.trajectory.as_ref()) {
        for (patch, shown) in hidden.iter().zip(shown.iter_mut()) {
            if patch.end == pitched_at
                && patch.bounce_bias() == trajectory.bounce
                && patch.area.contains(trajectory.landed)
            {
                *shown += 1;
            }
        }
    }
}

/// `PitchWear.Tracker`: follows one match's wear, reading only the overs bowled since it was last asked. It's for one
/// match alone, as unlike the Java's it can't tell another match's inningses from its own. Shown fewer inningses or
/// overs than it has counted, it starts again.
#[derive(Clone, Debug)]
pub struct PitchWearTracker {
    hidden: Vec<PitchFeature>,
    shown: Vec<i32>,
    wear: Wear,
    /// How many overs of each innings have been counted. Every innings but the last has been counted whole.
    counted: Vec<usize>,
}

impl PitchWearTracker {
    pub fn new(surface: &PitchSurface) -> PitchWearTracker {
        let hidden = hidden(surface);
        PitchWearTracker { shown: vec![0; hidden.len()], hidden, wear: Wear::default(), counted: Vec::new() }
    }

    pub fn footmarks(&mut self, inningses: &[Innings], cast: &Cast) -> Footmarks {
        self.catch_up(inningses, cast);
        let mut wear = self.wear;
        // A part-over may yet have balls added, so it's only counted for this answer
        if let Some(innings) = inningses.last() {
            if let Some(part) = &innings.part_over {
                wear.add_follow_throughs(End::of(innings.overs.len()), part.bowler, &part.balls, cast);
            }
        }
        wear.footmarks()
    }

    pub fn learnt_patches(&mut self, inningses: &[Innings], cast: &Cast) -> Vec<PitchFeature> {
        if self.hidden.is_empty() {
            return Vec::new();
        }
        self.catch_up(inningses, cast);
        match inningses.last().and_then(|innings| Some((innings, innings.part_over.as_ref()?))) {
            None => learnt(&self.hidden, &self.shown),
            Some((innings, part)) => {
                let mut shown = self.shown.clone();
                count_shown(&mut shown, &self.hidden, End::of(innings.overs.len()).opposite(), &part.balls);
                learnt(&self.hidden, &shown)
            }
        }
    }

    fn catch_up(&mut self, inningses: &[Innings], cast: &Cast) {
        if !self.follows(inningses) {
            self.wear = Wear::default();
            self.shown.fill(0);
            self.counted.clear();
        }
        for n in self.counted.len().saturating_sub(1)..inningses.len() {
            let innings = &inningses[n];
            let from = self.counted.get(n).copied().unwrap_or(0);
            for (i, over) in innings.overs.iter().enumerate().skip(from) {
                self.count(i, over.bowler, &over.balls, cast);
            }
            if n < inningses.len() - 1 {
                if let Some(part) = &innings.part_over {
                    self.count(innings.overs.len(), part.bowler, &part.balls, cast);
                }
            }
            if n < self.counted.len() {
                self.counted[n] = innings.overs.len();
            } else {
                self.counted.push(innings.overs.len());
            }
        }
    }

    fn count(&mut self, over: usize, bowler: PlayerId, balls: &[BallResult], cast: &Cast) {
        self.wear.add_follow_throughs(End::of(over), bowler, balls, cast);
        count_shown(&mut self.shown, &self.hidden, End::of(over).opposite(), balls);
    }

    fn follows(&self, inningses: &[Innings]) -> bool {
        let latest = self.counted.len();
        inningses.len() >= latest
            && self.counted.iter().zip(inningses).enumerate().all(|(n, (&counted, innings))| {
                if n == latest - 1 {
                    innings.overs.len() >= counted
                } else {
                    innings.overs.len() == counted
                }
            })
    }
}

impl Roller {
    pub fn weight(self) -> f64 {
        match self {
            Roller::None => 0.0,
            Roller::Light => 0.5,
            Roller::Heavy => 1.0,
        }
    }
}

/// `RollerEffect`.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct RollerEffect {
    pub latest: Roller,
    pub flattening: f64,
    pub moisture: f64,
    pub break_up: f64,
}

impl RollerEffect {
    pub const NONE: RollerEffect =
        RollerEffect { latest: Roller::None, flattening: 0.0, moisture: 0.0, break_up: 0.0 };
    pub const LASTS_OVERS: i32 = 20;

    const DRIED_OUT: f64 = 0.35;
    const BREAKS_FROM: f64 = 0.4;
    const UNCRACKED_SHARE: f64 = 0.25;
    const SHARE_PER_CRACK: f64 = 0.25;
    const MOST_BREAK_UP: f64 = 2.0;
    const BOUNCE_FLATTENED: f64 = 0.12;
    const SPIN_FLATTENED: f64 = 0.08;
    const SEAM_FROM_MOISTURE: f64 = 0.2;
    const BREAK_UP_BOUNCE: f64 = 5.0;
    const BREAK_UP_SPIN: f64 = 4.0;

    pub fn of<'a>(
        rollings: impl IntoIterator<Item = &'a Rolled>,
        surface: &PitchSurface,
        elapsed: i32,
        scheduled: i32,
    ) -> RollerEffect {
        let mut effect = Self::NONE;
        for rolled in rollings {
            let weight = rolled.roller.weight();
            if weight == 0.0 {
                continue;
            }
            let left = (1.0 - (elapsed - rolled.elapsed) as f64 / Self::LASTS_OVERS as f64).clamp(0.0, 1.0);
            let progress = rolled.elapsed as f64 / scheduled as f64;
            if left > 0.0 && weight * left >= effect.flattening {
                effect.flattening = weight * left;
                effect.latest = rolled.roller;
            }
            effect.moisture =
                effect.moisture.max(weight * left * (1.0 - progress / Self::DRIED_OUT).max(0.0));
            effect.break_up += weight * (1.0 - left) * Self::dryness(progress) * Self::cracked(surface);
        }
        if effect.latest == Roller::None && effect.break_up == 0.0 {
            return Self::NONE;
        }
        effect.break_up = effect.break_up.min(Self::MOST_BREAK_UP);
        effect
    }

    pub fn expected(roller: Roller, surface: &PitchSurface, progress: f64) -> RollerEffect {
        let weight = roller.weight();
        if weight == 0.0 {
            return Self::NONE;
        }
        RollerEffect {
            latest: roller,
            flattening: weight,
            moisture: weight * (1.0 - progress / Self::DRIED_OUT).max(0.0),
            break_up: weight * Self::dryness(progress) * Self::cracked(surface),
        }
    }

    fn dryness(progress: f64) -> f64 {
        ((progress - Self::BREAKS_FROM) / (1.0 - Self::BREAKS_FROM)).clamp(0.0, 1.0)
    }

    fn cracked(surface: &PitchSurface) -> f64 {
        let cracks = surface.features.iter().filter(|f| f.kind == FeatureKind::Crack).count();
        (Self::UNCRACKED_SHARE + Self::SHARE_PER_CRACK * cracks as f64).min(1.0)
    }

    pub fn apply(&self, unrolled: Pitch) -> Pitch {
        if self.flattening == 0.0 && self.break_up == 0.0 {
            return unrolled;
        }
        Pitch {
            seam_movement: rating(
                unrolled.seam_movement as f64 * (1.0 + Self::SEAM_FROM_MOISTURE * self.moisture),
            ),
            uneven_bounce: rating(
                (unrolled.uneven_bounce as f64 + Self::BREAK_UP_BOUNCE * self.break_up)
                    * (1.0 - Self::BOUNCE_FLATTENED * self.flattening),
            ),
            spin: rating(
                (unrolled.spin as f64 + Self::BREAK_UP_SPIN * self.break_up)
                    * (1.0 - Self::SPIN_FLATTENED * self.flattening),
            ),
        }
    }
}

/// `PitchInPlay`: the pitch as one over's balls are landed on it. Its fields are the Java's components, but that it
/// keeps how the pitch as a whole is playing, which every ball's landing starts from.
#[derive(Clone, Debug)]
pub struct PitchInPlay<'a> {
    pub surface: &'a PitchSurface,
    pub footmarks: Footmarks,
    pub progress: f64,
    pub learnt: Vec<PitchFeature>,
    pub rolled: RollerEffect,
    /// `surface.type().at(progress, days)`.
    whole: Pitch,
}

impl<'a> PitchInPlay<'a> {
    const CRACKS_OPEN: f64 = 0.25;

    pub fn new(
        surface: &'a PitchSurface,
        footmarks: Footmarks,
        progress: f64,
        days: i32,
        learnt: Vec<PitchFeature>,
        rolled: RollerEffect,
    ) -> PitchInPlay<'a> {
        let whole = surface.kind.at(progress, days);
        PitchInPlay { surface, footmarks, progress, learnt, rolled, whole }
    }

    pub fn knowing_every_patch(mut self) -> PitchInPlay<'a> {
        self.learnt = hidden(self.surface);
        self
    }

    pub fn overall(&self) -> Pitch {
        self.rolled.apply(self.whole)
    }

    /// `end` is the one the ball is bowled towards.
    pub fn at(&self, end: End, spot: PitchSpot) -> Pitch {
        let surface = self.surface.changed_at(self.whole, end, spot, self.progress);
        self.rolled.apply(self.footmarks.apply(surface, end, spot, self.progress))
    }

    pub fn bounce_bias_at(&self, end: End, spot: PitchSpot) -> Bounce {
        self.surface.features_at(end, spot).map(|f| f.bounce_bias()).find(|&b| b != Bounce::True).unwrap_or(Bounce::True)
    }

    pub fn patches_at(&self, end: End) -> Vec<PitchArea> {
        self.learnt.iter().filter(|f| f.end == end).map(|f| f.area).collect()
    }

    pub fn rough_at(&self, end: End) -> Vec<Rough> {
        self.footmarks.patches.iter().filter(|r| r.end == end).copied().collect()
    }

    pub fn cracks_at(&self, end: End) -> Vec<PitchArea> {
        if self.progress < Self::CRACKS_OPEN {
            return Vec::new();
        }
        let cracks = self.surface.features.iter().filter(|f| f.kind == FeatureKind::Crack && f.end == end);
        cracks.map(|f| f.area).collect()
    }
}
