//! `Strokeplay`, `Improvising` and `UnorthodoxShots`. `ShotZones` is in `delivery`, as the field's odds go by it.

use super::bowling::{Length, Line};
use super::delivery::{shots, unorthodox_ability, wind_aimed, Delivery};
use super::fielding::FieldPlacement;
use super::fields::{Depth, FieldReading};
use super::types::*;
use crate::java_random::{JavaRandom, SplittableRandom};
use crate::model::{Batting, Bowling};

/// How often shots go to each zone, relative to each other.
type Weights = [i32; Zone::ALL.len()];

/// A number from `from` to `to`, both included.
fn between<R: JavaRandom>(random: &mut R, from: i32, to: i32) -> i32 {
    from + random.next_below(to + 1 - from)
}

fn angle_in<R: JavaRandom>(random: &mut R, zone: Zone) -> i32 {
    between(random, zone.from(), zone.to())
}

fn orthodox(angle: i32, reach: i32, aerial: bool, fielder: Option<Position>) -> Shot {
    Shot { angle, reach, aerial, fielder, kind: ShotKind::Orthodox }
}

/// `Strokeplay`.
#[derive(Clone, Debug)]
pub struct Strokeplay {
    random: SplittableRandom,
}

impl Strokeplay {
    const BOUNDARY: i32 = 100;
    const PAST_A_FIELDER: i32 = 6;
    const GAP_PULL: i32 = 2;

    pub fn seeded(random: SplittableRandom) -> Strokeplay {
        Strokeplay { random }
    }

    /// The generator as the draws so far have left it.
    pub fn into_random(self) -> SplittableRandom {
        self.random
    }

    /// `aim(Trajectory, Field, Delivery)`: the zone the batter hits this ball into if they hit it cleanly.
    pub fn aim(&mut self, trajectory: &Trajectory, field: &Field, delivery: &Delivery) -> Zone {
        let hand = delivery.batter.ratings.batting.hand;
        let weights = *shots(Some(trajectory), hand, delivery.bowler.ratings.bowling.speed);
        let weights = Self::gaps(weights, field, delivery.reading);
        Self::pick(&mut self.random, &wind_aimed(weights, delivery))
    }

    pub fn gaps(mut weights: Weights, field: &Field, reading: FieldReading) -> Weights {
        let gap = |zone: Zone| match reading {
            FieldReading::WorkSingles => field.count_in(zone, Depth::Ring) == 0,
            FieldReading::TakeOn => field.count_in(zone, Depth::Deep) == 0,
            FieldReading::IntoTheOffSide => zone.from() > 0,
            FieldReading::IntoTheLegSide => zone.to() < 0,
            FieldReading::None | FieldReading::SoftHands | FieldReading::Hook | FieldReading::Duck => false,
        };
        for zone in Zone::ALL {
            if gap(zone) {
                weights[zone as usize] *= Self::GAP_PULL;
            }
        }
        weights
    }

    /// `aim(RandomGenerator, int[])`: one of the zones by its weight, which can't all be nothing.
    pub fn pick<R: JavaRandom>(random: &mut R, weights: &Weights) -> Zone {
        let mut pick = random.next_below(weights.iter().sum());
        let mut i = 0;
        while pick >= weights[i] {
            pick -= weights[i];
            i += 1;
        }
        Zone::ALL[i]
    }

    /// Where the ball went, now that it's decided. A wide was never played at, so keeps no kind of shot.
    pub fn place(
        &mut self,
        ball: &BallResult,
        towards: Zone,
        kind: ShotKind,
        placement: &FieldPlacement,
        bowler: PlayerId,
        keeper: Option<PlayerId>,
    ) -> Shot {
        let shot = Self::placed(&mut self.random, ball, towards, kind, placement, bowler, keeper);
        if ball.extra == Some(Extra::Wide) {
            shot
        } else {
            Shot { kind, ..shot }
        }
    }

    fn placed<R: JavaRandom>(
        random: &mut R,
        ball: &BallResult,
        towards: Zone,
        kind: ShotKind,
        placement: &FieldPlacement,
        bowler: PlayerId,
        keeper: Option<PlayerId>,
    ) -> Shot {
        if ball.wicket {
            return match ball.wicket_type {
                Some(WicketType::Caught) => {
                    Self::caught(random, ball.fielder, towards, placement, bowler, keeper)
                }
                Some(WicketType::RunOut) => {
                    if let Some(at) = ball.fielder.and_then(|f| placement.position_of(f)) {
                        return Self::to_fielder(random, at, false);
                    }
                    let angle = angle_in(random, towards);
                    let (from, to) = if ball.runs == 0 { (15, 42) } else { (45, 80) };
                    orthodox(angle, between(random, from, to), false, None)
                }
                _ => Shot::NOWHERE,
            };
        }
        if let Some(missed) = ball.missed {
            return if missed.kind == WicketType::Caught {
                Self::caught(random, Some(missed.fielder), towards, placement, bowler, keeper)
            } else {
                Shot::NOWHERE
            };
        }
        if ball.appeal.is_some() {
            return Shot::NOWHERE;
        }
        match ball.extra {
            Some(Extra::Wide | Extra::Bye) => {
                let angle = between(random, 150, 178) * if random.next_boolean() { 1 } else { -1 };
                let reach = match ball.runs_run() {
                    4.. => Self::BOUNDARY,
                    0 => 18,
                    _ => between(random, 28, 45),
                };
                orthodox(angle, reach, false, None)
            }
            Some(Extra::LegBye) => {
                let reach = if ball.runs >= 4 { Self::BOUNDARY } else { between(random, 20, 50) };
                orthodox(between(random, -160, -95), reach, false, None)
            }
            Some(Extra::NoBall) => Self::off_the_bat(random, ball.batter_runs(), true, towards, kind, placement),
            None => Self::off_the_bat(random, ball.batter_runs(), false, towards, kind, placement),
        }
    }

    fn off_the_bat<R: JavaRandom>(
        random: &mut R,
        runs: i32,
        no_ball: bool,
        towards: Zone,
        kind: ShotKind,
        placement: &FieldPlacement,
    ) -> Shot {
        if runs == 0 && (no_ball || random.next_boolean()) {
            return Shot::NOWHERE;
        }
        if runs >= 6 {
            let angle = angle_in(random, towards);
            return orthodox(angle, between(random, 112, 125), true, None);
        }
        if runs <= 1 {
            let not = if runs == 0 { Depth::Deep } else { Depth::Close };
            let positions = placement.positions().iter().copied();
            let mut there = positions.filter(|p| p.zone() == towards && p.depth() != not);
            let count = there.clone().count() as i32;
            if count > 0 {
                let chosen = random.next_below(count) as usize;
                if let Some(position) = there.nth(chosen) {
                    return Self::to_fielder(random, position, false);
                }
            }
        }
        if runs == 4 {
            let angle = Self::past_the_rope(random, towards, placement);
            return orthodox(angle, Self::BOUNDARY, random.next_below(6) < Self::lofted_fours(kind), None);
        }
        let (from, to) = match runs {
            0 => (8, 40),
            1 => (35, 72),
            2 => (58, 85),
            _ => (72, 95),
        };
        // The Java draws how far it went before which way
        let reach = between(random, from, to);
        orthodox(angle_in(random, towards), reach, false, None)
    }

    fn lofted_fours(kind: ShotKind) -> i32 {
        match kind {
            ShotKind::Orthodox => 1,
            ShotKind::Ramp => 6,
            ShotKind::ReverseSweep => 2,
            ShotKind::SwitchHit => 3,
        }
    }

    fn caught<R: JavaRandom>(
        random: &mut R,
        fielder: Option<PlayerId>,
        towards: Zone,
        placement: &FieldPlacement,
        bowler: PlayerId,
        keeper: Option<PlayerId>,
    ) -> Shot {
        if keeper.is_some() && keeper == fielder {
            let side = if random.next_below(5) == 0 { -1 } else { 1 };
            let angle = side * between(random, 166, 178);
            return orthodox(angle, between(random, 16, 22), true, None);
        }
        if fielder == Some(bowler) {
            let angle = between(random, -6, 6);
            return orthodox(angle, between(random, 15, 22), true, None);
        }
        if let Some(at) = fielder.and_then(|f| placement.position_of(f)) {
            return Self::to_fielder(random, at, true);
        }
        let angle = angle_in(random, towards);
        let (from, to) = if angle > 130 { (24, 34) } else { (38, 88) };
        orthodox(angle, between(random, from, to), true, None)
    }

    fn to_fielder<R: JavaRandom>(random: &mut R, position: Position, aerial: bool) -> Shot {
        let zone = position.zone();
        let angle = (position.angle() + between(random, -2, 2)).clamp(zone.from(), zone.to());
        orthodox(angle, Self::reach(position) - between(random, 0, 3), aerial, Some(position))
    }

    fn past_the_rope<R: JavaRandom>(random: &mut R, towards: Zone, placement: &FieldPlacement) -> i32 {
        let positions = placement.positions();
        let mut clear = (towards.from()..=towards.to()).filter(|&angle| {
            positions.iter().all(|p| {
                p.zone() != towards
                    || p.depth() != Depth::Deep
                    || (p.angle() - angle).abs() > Self::PAST_A_FIELDER
            })
        });
        let found = clear.clone().count() as i32;
        if found == 0 {
            return angle_in(random, towards);
        }
        let chosen = random.next_below(found) as usize;
        clear.nth(chosen).unwrap_or(towards.to())
    }

    /// How far from the bat a fielder there stands, as a percentage of the way to the boundary.
    pub fn reach(position: Position) -> i32 {
        match (position.depth(), position) {
            (Depth::Ring, _) => 40,
            (Depth::Deep, _) => 90,
            (
                Depth::Close,
                Position::FirstSlip
                | Position::SecondSlip
                | Position::ThirdSlip
                | Position::FourthSlip
                | Position::Gully,
            ) => 28,
            (Depth::Close, Position::LegSlip | Position::LegGully) => 23,
            (Depth::Close, _) => 13,
        }
    }
}

/// `UnorthodoxShots.Option`.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct UnorthodoxOption {
    pub shot: ShotKind,
    pub towards: Zone,
    pub chance: f64,
}

/// The few shots a batter may play at a ball, read as a slice, and kept without allocating as they're asked for on
/// every ball.
#[derive(Clone, Copy, Debug)]
pub struct UnorthodoxOptions {
    options: [UnorthodoxOption; 4],
    count: usize,
}

impl UnorthodoxOptions {
    const NONE: UnorthodoxOptions = UnorthodoxOptions {
        options: [UnorthodoxOption { shot: ShotKind::Orthodox, towards: Zone::Straight, chance: 0.0 }; 4],
        count: 0,
    };
}

impl std::ops::Deref for UnorthodoxOptions {
    type Target = [UnorthodoxOption];

    fn deref(&self) -> &[UnorthodoxOption] {
        &self.options[..self.count]
    }
}

/// `Improvising`.
#[derive(Clone, Debug)]
pub struct Improvising {
    random: SplittableRandom,
}

impl Improvising {
    const SALT: i64 = 0x52414D50;

    pub fn seeded(random: SplittableRandom) -> Improvising {
        Improvising { random }
    }

    /// The generator as the draws so far have left it.
    pub fn into_random(self) -> SplittableRandom {
        self.random
    }

    pub fn for_match(seed: i64) -> Improvising {
        Self::seeded(SplittableRandom::new(seed ^ Self::SALT))
    }

    pub fn choose(&mut self, options: &[UnorthodoxOption]) -> Option<UnorthodoxOption> {
        if options.is_empty() {
            return None;
        }
        let mut draw = self.random.next_double();
        options.iter().copied().find(|option| {
            draw -= option.chance;
            draw < 0.0
        })
    }
}

/// `UnorthodoxShots.Ball`.
#[derive(Clone, Copy, Debug)]
pub struct UnorthodoxBall<'a> {
    pub trajectory: &'a Trajectory,
    pub bowling: &'a Bowling,
    pub category: Category,
    pub field: &'a Field,
    pub match_type: &'a MatchType,
    pub phase: Phase,
    pub free_hit: bool,
}

/// `UnorthodoxShots`.
pub struct UnorthodoxShots;

impl UnorthodoxShots {
    const RAMP: f64 = 0.2;
    const REVERSE_SWEEP: f64 = 0.14;
    const SWITCH_HIT: f64 = 0.025;
    pub const QUICK_ENOUGH_TO_RAMP_MPH: i32 = 70;
    const NOVICE: i32 = 35;
    const PRACTICE: i32 = 40;
    const HAVING_A_LOOK: i32 = 6;
    const MOST: f64 = 0.3;

    pub fn options(
        ball: &UnorthodoxBall,
        batting: &Batting,
        instruction: Aggression,
        balls_faced: i32,
    ) -> UnorthodoxOptions {
        let mut options = UnorthodoxOptions::NONE;
        let mut occasion = Self::occasion(ball, instruction);
        if occasion == 0.0 {
            return options;
        }
        if balls_faced < Self::HAVING_A_LOOK && *ball.match_type != MatchType::SUPER_OVER {
            occasion /= 2.0;
        }
        let bowling = ball.bowling;
        let length = Length::of(ball.trajectory.landed, bowling.speed);
        let line = Line::of(ball.trajectory.landed, batting.hand);
        let mut add = |shot: ShotKind, towards: Zone, chance: f64| {
            let tempted = chance * Self::temptation(ball.field, towards);
            if tempted > 0.0 {
                options.options[options.count] = UnorthodoxOption { shot, towards, chance: tempted };
                options.count += 1;
            }
        };
        if bowling.style.is_spin() {
            let sweepable = Self::sweepable(length) * Self::reachable(line);
            let reverse =
                occasion * sweepable * Self::REVERSE_SWEEP * Self::liking(ShotKind::ReverseSweep, batting);
            add(ShotKind::ReverseSweep, Zone::ThirdMan, reverse * 0.6);
            add(ShotKind::ReverseSweep, Zone::Point, reverse * 0.4);
            let switched = occasion * sweepable * Self::SWITCH_HIT * Self::liking(ShotKind::SwitchHit, batting);
            add(ShotKind::SwitchHit, Zone::Point, switched * 0.5);
            add(ShotKind::SwitchHit, Zone::Cover, switched * 0.5);
        } else if bowling.speed_as_mens(ball.category) >= Self::QUICK_ENOUGH_TO_RAMP_MPH {
            let ramp = occasion * Self::rampable(length) * Self::RAMP * Self::liking(ShotKind::Ramp, batting);
            add(ShotKind::Ramp, Zone::FineLeg, ramp * Self::fine_leg(line, length));
            add(ShotKind::Ramp, Zone::ThirdMan, ramp * Self::third(line));
        }
        let mut total = 0.0;
        for option in options.iter() {
            total += option.chance;
        }
        if total > Self::MOST {
            let share = Self::MOST / total;
            for option in &mut options.options[..options.count] {
                option.chance *= share;
            }
        }
        options
    }

    fn occasion(ball: &UnorthodoxBall, instruction: Aggression) -> f64 {
        let attacking = ball.free_hit || instruction == Aggression::Attack;
        if !attacking && (instruction == Aggression::Defend || ball.match_type.is_multi_day()) {
            return 0.0;
        }
        let format = match ball.match_type.tempo {
            Tempo::Twenty20 => 1.0,
            Tempo::OneDay => 0.7,
            Tempo::Long => 0.6,
        };
        let stage = match ball.phase {
            Phase::DeathOvers => 1.0,
            Phase::MiddleOvers => 0.6,
            Phase::Powerplay => 0.4,
            Phase::None => 0.3,
        };
        format * stage * if attacking { 1.0 } else { 0.4 }
    }

    pub fn liking(shot: ShotKind, batting: &Batting) -> f64 {
        let skill =
            ((unorthodox_ability(shot, batting) - Self::NOVICE) as f64 / Self::PRACTICE as f64).clamp(0.0, 1.4);
        let daring = (1.0 + (batting.aggressive - batting.defensive) as f64 / 40.0).clamp(0.3, 2.0);
        let hitting = (batting.power - batting.overall) as f64 / 40.0;
        let touch = if shot == ShotKind::SwitchHit { 1.0 + hitting } else { 1.0 - hitting }.clamp(0.5, 1.5);
        skill * daring * touch
    }

    fn rampable(length: Length) -> f64 {
        match length {
            Length::Full => 1.2,
            Length::Good => 1.0,
            Length::BackOfLength => 0.8,
            Length::FullToss | Length::Short => 0.5,
            Length::Yorker => 0.3,
        }
    }

    fn fine_leg(line: Line, length: Length) -> f64 {
        match line {
            _ if length == Length::Short => 0.0,
            Line::Leg => 0.9,
            Line::Stumps => 0.7,
            Line::OffChannel => 0.35,
            Line::WideDownLeg | Line::WideOutsideOff => 0.0,
        }
    }

    fn third(line: Line) -> f64 {
        match line {
            Line::OffChannel => 0.65,
            Line::WideOutsideOff => 0.5,
            Line::Stumps => 0.3,
            Line::Leg | Line::WideDownLeg => 0.0,
        }
    }

    fn sweepable(length: Length) -> f64 {
        match length {
            Length::Full | Length::Good => 1.0,
            Length::FullToss => 0.5,
            Length::Yorker | Length::BackOfLength => 0.3,
            Length::Short => 0.0,
        }
    }

    fn reachable(line: Line) -> f64 {
        match line {
            Line::Stumps | Line::OffChannel => 1.0,
            Line::Leg => 0.8,
            Line::WideOutsideOff => 0.5,
            Line::WideDownLeg => 0.0,
        }
    }

    fn temptation(field: &Field, zone: Zone) -> f64 {
        let ring = field.count_in(zone, Depth::Ring) > 0;
        let deep = field.count_in(zone, Depth::Deep) > 0;
        match (deep, ring) {
            (true, true) => 0.1,
            (true, false) => 0.25,
            (false, true) => 0.8,
            (false, false) => 1.5,
        }
    }
}
