//! `Fielding`, `FieldPlacement`, `Fumbling`, `Umpiring` with `FallibleUmpiring`, `Knocks`, `RareLaws`, `InTheField` and
//! `StandingUp`: what the fielders, the umpire and the batter's body make of a ball once it's calculated.
//!
//! Each has a generator of its own, as in the Java, and draws from it only where the Java's does.

use super::delivery::{
    catching_weights, compensated_sum, mishits, shots, wind_deep_catch_factor, wind_dropped, GroundEffect,
    CAUGHT_AND_BOWLED_ONE_IN, KEEPER_CATCHES_ONE_IN,
};
use super::fields::Depth;
use super::types::*;
use crate::ball::KeeperStance;
use crate::java_random::{JavaRandom, SplittableRandom};
use crate::model::{self, Style, AVERAGE_FIELDING};

const CATCH_DROPPED: f64 = 0.12;
const STUMPING_MISSED: f64 = 0.15;

/// `FieldPlacement`: who stands where, by the field's order of positions.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct FieldPlacement {
    positions: [Position; Field::SIZE],
    players: [PlayerId; Field::SIZE],
    count: usize,
}

impl FieldPlacement {
    /// `FieldPlacement.of`. The side must have as many to field, besides its bowler and keeper, as the field has places.
    pub fn of(field: &Field, side: &Team, bowler: PlayerId, cast: &Cast) -> FieldPlacement {
        let ratings = |player: PlayerId| &cast[player].ratings.fielding;
        // Sorted by catching, equals staying in the order of the side
        let mut by_catching = [bowler; 11];
        let mut fielders = 0;
        for &player in &side.players {
            if player == bowler || Some(player) == side.keeper {
                continue;
            }
            let mut at = fielders;
            fielders += 1;
            while at > 0 && ratings(by_catching[at - 1]).fielding < ratings(player).fielding {
                by_catching[at] = by_catching[at - 1];
                at -= 1;
            }
            by_catching[at] = player;
        }
        let count = field.positions.len();
        assert!(fielders >= count, "{fielders} fielders can't fill {count} places");
        let at_depth = |depth| field.positions.iter().filter(|at| at.depth() == depth).count();
        let (close, deep) = (at_depth(Depth::Close), at_depth(Depth::Deep));
        // The best close catchers come first, the earlier in the catching order between equals
        for place in 0..close {
            let mut best = place;
            for i in place + 1..fielders {
                if ratings(by_catching[i]).close_catching > ratings(by_catching[best]).close_catching {
                    best = i;
                }
            }
            by_catching[place..=best].rotate_right(1);
        }
        // The quickest of the rest go to the deep, the later in the catching order between equals
        let rest = &by_catching[close..count];
        let mut in_the_deep = [false; Field::SIZE];
        for _ in 0..deep {
            let mut quickest = None;
            for (i, &player) in rest.iter().enumerate() {
                let speed = ratings(player).speed;
                if !in_the_deep[i] && quickest.is_none_or(|(_, most)| speed >= most) {
                    quickest = Some((i, speed));
                }
            }
            in_the_deep[quickest.expect("there are as many fielders as places").0] = true;
        }
        // Within each depth, positions are filled in the field's order by fielders in their catching order
        let mut positions = [Position::FirstSlip; Field::SIZE];
        let mut players = [bowler; Field::SIZE];
        let (mut next_close, mut next_ring, mut next_deep) = (0, 0, 0);
        for (i, &position) in field.positions.iter().enumerate() {
            positions[i] = position;
            players[i] = match position.depth() {
                Depth::Close => {
                    next_close += 1;
                    by_catching[next_close - 1]
                }
                Depth::Ring => {
                    while in_the_deep[next_ring] {
                        next_ring += 1;
                    }
                    next_ring += 1;
                    rest[next_ring - 1]
                }
                Depth::Deep => {
                    while !in_the_deep[next_deep] {
                        next_deep += 1;
                    }
                    next_deep += 1;
                    rest[next_deep - 1]
                }
            };
        }
        FieldPlacement { positions, players, count }
    }

    /// The positions filled, in the enum's order.
    #[inline]
    pub fn positions(&self) -> &[Position] {
        &self.positions[..self.count]
    }

    /// Who fills each of `positions`.
    #[inline]
    pub fn players(&self) -> &[PlayerId] {
        &self.players[..self.count]
    }

    /// `positionOf`.
    pub fn position_of(&self, player: PlayerId) -> Option<Position> {
        self.players().iter().position(|&at| at == player).map(|i| self.positions[i])
    }

    /// `players().get(position)`.
    pub fn player_at(&self, position: Position) -> Option<PlayerId> {
        self.positions().iter().position(|&at| at == position).map(|i| self.players[i])
    }

    /// The position's place and whoever fills it, for each in the zone (`Strokeplay.in`).
    pub fn in_zone(&self, zone: Zone) -> impl Iterator<Item = (Position, PlayerId)> + Clone + '_ {
        self.positions().iter().copied().zip(self.players().iter().copied()).filter(move |(at, _)| at.zone() == zone)
    }
}

/// `InTheField`.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct InTheField {
    pub tiredness: f64,
    pub fumbles: bool,
    pub keeper_chooses: bool,
    pub home_batting: bool,
    pub yet_to_bat: bool,
}

impl InTheField {
    pub const AS_CALIBRATED: InTheField = InTheField {
        tiredness: 0.5,
        fumbles: false,
        keeper_chooses: false,
        home_batting: false,
        yet_to_bat: false,
    };
    pub const SESSION_OVERS: i32 = 30;

    /// `InTheField.of`.
    pub fn of(overs_into_session: i32, session_overs: i32, home_batting: bool) -> InTheField {
        InTheField {
            tiredness: (overs_into_session as f64 / session_overs as f64).clamp(0.0, 1.0),
            fumbles: true,
            keeper_chooses: true,
            home_batting,
            yet_to_bat: false,
        }
    }

    pub fn with_yet_to_bat(self, yet_to_bat: bool) -> InTheField {
        InTheField { yet_to_bat, ..self }
    }

    /// How many times as many errors as usual the fielders make.
    pub fn errors(&self) -> f64 {
        1.0 + 2.0 * 0.2 * (self.tiredness - InTheField::AS_CALIBRATED.tiredness)
    }
}

/// `StandingUp.stance`.
pub fn stance(keeper: &Player, bowler: &Player, match_type: &MatchType) -> KeeperStance {
    let style = bowler.style();
    if style.is_spin() {
        KeeperStance::Usual
    } else if style == Style::Medium && (!match_type.is_multi_day() || keeper.ratings.fielding.keeping >= 80) {
        KeeperStance::Up
    } else {
        KeeperStance::Back
    }
}

/// `Fielding.missChance`.
fn miss_chance(average_chance: f64, rating: i32) -> f64 {
    average_chance * (100.0 - rating.clamp(0, 100) as f64) / (100 - AVERAGE_FIELDING) as f64
}

/// `Fielding.weight`.
fn weight(fielding: i32) -> f64 {
    1.0 + fielding as f64 * fielding as f64
}

/// What `Fielding.field` is told about a ball besides its result.
#[derive(Clone, Copy, Debug)]
pub struct Struck<'a> {
    pub cast: &'a Cast,
    pub side: &'a Team,
    pub bowler: PlayerId,
    /// Where the fielders stand in the field that's set (`FieldEffect.Placed`), or none for the standard one.
    pub placement: Option<&'a FieldPlacement>,
    pub trajectory: Option<&'a Trajectory>,
    pub towards: Option<Zone>,
    pub shot: ShotKind,
    pub ground: &'a GroundEffect,
    pub errors: f64,
    pub wind: &'a Wind,
}

/// `Fielding`.
#[derive(Clone, Debug)]
pub struct Fielding {
    random: SplittableRandom,
}

impl Fielding {
    pub fn seeded(random: SplittableRandom) -> Fielding {
        Fielding { random }
    }

    /// `Fielding.field`: who takes the wicket, or misses it.
    pub fn field(&mut self, ball: BallResult, struck: &Struck) -> BallResult {
        let kind = match ball.wicket_type {
            Some(kind @ (WicketType::Caught | WicketType::RunOut | WicketType::Stumped)) if ball.wicket => kind,
            _ => return ball,
        };
        let random = &mut self.random;
        let Struck { cast, side, bowler, .. } = *struck;
        let keeper = side.keeper.filter(|_| {
            kind == WicketType::Stumped
                || (kind == WicketType::Caught && random.next_below(KEEPER_CATCHES_ONE_IN) == 0)
        });
        let mut swirl = 1.0;
        let (fielder, rating) = if let Some(keeper) = keeper {
            (keeper, cast[keeper].ratings.fielding.keeping)
        } else if let Some(placement) = struck.placement {
            let fielder = in_the_field(random, &ball, kind, placement, struck);
            let depth = placement.position_of(fielder).map(Position::depth);
            if depth == Some(Depth::Deep) {
                swirl = wind_dropped(struck.wind);
            }
            let ratings = &cast[fielder].ratings.fielding;
            (fielder, if depth == Some(Depth::Close) { ratings.close_catching } else { ratings.fielding })
        } else {
            // The bowler can catch but not stump, and the keeper's catches were decided above
            let candidates = side.players.iter().copied().filter(|&player| match kind {
                WicketType::Stumped => player != bowler,
                WicketType::Caught => Some(player) != side.keeper,
                _ => true,
            });
            let fielder = pick(random, cast, candidates, |ratings| ratings.fielding);
            (fielder, cast[fielder].ratings.fielding.fielding)
        };
        let average_miss = match kind {
            WicketType::Caught => CATCH_DROPPED,
            WicketType::Stumped => STUMPING_MISSED,
            // A run out is either made or not attempted, so it's never missed
            _ => return ball.with_fielder(Some(fielder)),
        };
        if random.next_double() < miss_chance(average_miss, rating) * struck.errors * swirl {
            BallResult::missed_chance(ball.batter, MissedChance { kind, fielder })
        } else {
            ball.with_fielder(Some(fielder))
        }
    }

    /// The generator, for a test to see that it's been left as the Java's is.
    pub fn random(&mut self) -> &mut SplittableRandom {
        &mut self.random
    }
}

/// `Fielding.inTheField`.
fn in_the_field(
    random: &mut SplittableRandom,
    ball: &BallResult,
    kind: WicketType,
    placement: &FieldPlacement,
    struck: &Struck,
) -> PlayerId {
    let Struck { cast, side, bowler, ground, wind, .. } = *struck;
    let speed = |ratings: &model::Fielding| ratings.speed;
    if kind != WicketType::Caught {
        // Whoever stands in the ring or the deep where it was hit, or anybody but a close catcher
        if let Some(towards) = struck.towards {
            let there =
                placement.in_zone(towards).filter(|(at, _)| at.depth() != Depth::Close).map(|(_, player)| player);
            if there.clone().next().is_some() {
                return pick(random, cast, there, speed);
            }
        }
        let quick = side
            .players
            .iter()
            .copied()
            .filter(|&player| placement.position_of(player).is_none_or(|at| at.depth() != Depth::Close));
        return pick(random, cast, quick, speed);
    }
    if random.next_below(CAUGHT_AND_BOWLED_ONE_IN) == 0 {
        return bowler;
    }
    let hand = cast[ball.batter].ratings.batting.hand;
    let shots = mishits(struck.shot)
        .unwrap_or_else(|| shots(struck.trajectory, hand, cast[bowler].ratings.bowling.speed));
    let positions = placement.positions();
    let weights = catching_weights(positions, shots, struck.towards, |zone| {
        ground.deep_catch_factor(zone, hand) * wind_deep_catch_factor(wind, ground, zone, hand)
    });
    let weights = &weights[..positions.len()];
    let mut draw = random.next_double() * compensated_sum(weights.iter().copied());
    let mut i = 0;
    while i < weights.len() - 1 && draw >= weights[i] {
        draw -= weights[i];
        i += 1;
    }
    placement.players()[i]
}

/// `Fielding.pick`.
fn pick(
    random: &mut SplittableRandom,
    cast: &Cast,
    candidates: impl Iterator<Item = PlayerId> + Clone,
    rating: impl Fn(&model::Fielding) -> i32,
) -> PlayerId {
    let weigh = |player: PlayerId| weight(rating(&cast[player].ratings.fielding));
    let total = compensated_sum(candidates.clone().map(weigh));
    let mut draw = random.next_double() * total;
    let mut last = None;
    for candidate in candidates {
        draw -= weigh(candidate);
        if draw < 0.0 {
            return candidate;
        }
        last = Some(candidate);
    }
    // Only reached if rounding leaves a sliver at the end
    last.expect("somebody is always in the field")
}

/// `Umpiring`: `FallibleUmpiring`, or one that's never wrong and draws nothing.
#[derive(Clone, Debug)]
pub struct Umpiring {
    random: Option<SplittableRandom>,
}

impl Umpiring {
    pub fn perfect() -> Umpiring {
        Umpiring { random: None }
    }

    pub fn seeded(random: SplittableRandom) -> Umpiring {
        Umpiring { random: Some(random) }
    }

    /// `FallibleUmpiring.umpire`.
    pub fn umpire(
        &mut self,
        ball: BallResult,
        side: &Team,
        match_type: &MatchType,
        home_captain: bool,
    ) -> BallResult {
        const TURNED_DOWN_PER_WRONG_OUT: i32 = 8;
        let Some(random) = &mut self.random else {
            return ball;
        };
        let keeper = side.keeper;
        if ball.wicket {
            let behind = ball.wicket_type == Some(WicketType::Caught) && keeper.is_some() && keeper == ball.fielder;
            if !behind && ball.wicket_type != Some(WicketType::Lbw) {
                return ball;
            }
            let given_out = random.next_double() >= 0.1 + if home_captain { 0.03 } else { 0.0 };
            let kind = if behind { WicketType::Caught } else { WicketType::Lbw };
            let doubt = doubt(random, !given_out);
            return ball.with_appeal(Appeal::pending(kind, keeper.filter(|_| behind), given_out, true, doubt));
        }
        // Only a ball nothing came of could have been given the other way
        if ball.runs != 0 || ball.extra.is_some() || ball.missed.is_some() {
            return ball;
        }
        let draw = random.next_double();
        let wrong_out = match match_type.tempo {
            Tempo::Long => 0.0007,
            Tempo::OneDay => 0.0015,
            Tempo::Twenty20 => 0.0035,
        };
        if draw >= wrong_out * (1 + TURNED_DOWN_PER_WRONG_OUT) as f64 {
            return ball;
        }
        let given_out = draw < if home_captain { wrong_out * 0.7 } else { wrong_out };
        let behind = keeper.is_some() && random.next_boolean();
        let kind = if behind { WicketType::Caught } else { WicketType::Lbw };
        let doubt = doubt(random, given_out);
        ball.with_appeal(Appeal::pending(kind, keeper.filter(|_| behind), given_out, false, doubt))
    }

    /// The generator, for a test to see that it's been left as the Java's is.
    pub fn random(&mut self) -> Option<&mut SplittableRandom> {
        self.random.as_mut()
    }
}

/// `FallibleUmpiring.doubt`.
fn doubt(random: &mut SplittableRandom, wrong: bool) -> i32 {
    let mut doubt = random.next_below(101);
    for _ in 1..3 {
        let next = random.next_below(101);
        doubt = if wrong { doubt.max(next) } else { doubt.min(next) };
    }
    doubt
}

/// `Fumbling`.
#[derive(Clone, Debug)]
pub struct Fumbling {
    random: Option<SplittableRandom>,
}

impl Fumbling {
    pub fn never() -> Fumbling {
        Fumbling { random: None }
    }

    pub fn seeded(random: SplittableRandom) -> Fumbling {
        Fumbling { random: Some(random) }
    }

    pub fn for_match(seed: i64) -> Fumbling {
        Fumbling::seeded(SplittableRandom::new(seed ^ 0x0046_554D_424C_4553))
    }

    /// `Fumbling.fumble`.
    pub fn fumble(
        &mut self,
        ball: BallResult,
        cast: &Cast,
        side: &Team,
        bowler: PlayerId,
        placement: Option<&FieldPlacement>,
        errors: f64,
    ) -> BallResult {
        let Some(random) = &mut self.random else {
            return ball;
        };
        if ball.wicket
            || ball.appeal.is_some()
            || ball.missed.is_some()
            || ball.extra.is_some()
            || ball.runs > 2
            // Without a shot to say so, a ball not run on may have been left alone
            || ball.shot.map_or(ball.runs == 0, |shot| shot.reach == 0)
        {
            return ball;
        }
        let fielder = match (ball.shot.and_then(|shot| shot.fielder), placement) {
            (Some(position), Some(placement)) => placement.player_at(position),
            _ => outfielder(random, side, bowler, placement),
        };
        let Some(fielder) = fielder else {
            return ball;
        };
        let ratings = &cast[fielder].ratings.fielding;
        // Only a ball that went along the ground to a fielder is misfielded, and only one they'd run a single off
        let ground_fielded = ball.shot.is_none_or(|shot| shot.fielder.is_some() && !shot.aerial);
        let misfield =
            if ball.runs <= 1 && ground_fielded { miss_chance(0.01, ratings.fielding) * errors } else { 0.0 };
        let overthrow = if ball.runs >= 1 { miss_chance(0.004, ratings.throwing) * errors } else { 0.0 };
        let draw = random.next_double();
        if draw < misfield {
            return ball.with_fumble(Fumble { kind: FumbleKind::Misfield, fielder, runs: 1 });
        }
        if draw < misfield + overthrow {
            let rope = ball.runs == 1 && random.next_double() < 0.3;
            let runs = if rope { 4 } else { 1 };
            return ball.with_fumble(Fumble { kind: FumbleKind::Overthrow, fielder, runs });
        }
        ball
    }

    /// The generator, for a test to see that it's been left as the Java's is.
    pub fn random(&mut self) -> Option<&mut SplittableRandom> {
        self.random.as_mut()
    }
}

/// `Fumbling.outfielder`.
fn outfielder(
    random: &mut SplittableRandom,
    side: &Team,
    bowler: PlayerId,
    placement: Option<&FieldPlacement>,
) -> Option<PlayerId> {
    let outfield = |player: PlayerId| {
        placement.is_none_or(|placement| placement.position_of(player).is_some_and(|at| at.depth() != Depth::Close))
    };
    let mut candidates = [bowler; 11];
    let mut count = 0;
    for &player in &side.players {
        if Some(player) != side.keeper && player != bowler && outfield(player) {
            candidates[count] = player;
            count += 1;
        }
    }
    (count > 0).then(|| candidates[random.next_below(count as i32) as usize])
}

/// `Knocks`.
#[derive(Clone, Debug)]
pub struct Knocks {
    random: SplittableRandom,
}

impl Knocks {
    pub const CAREER_RISK: f64 = 0.00009;

    pub fn seeded(random: SplittableRandom) -> Knocks {
        Knocks { random }
    }

    /// `Knocks.strike`.
    pub fn strike(
        &mut self,
        ball: BallResult,
        risk: f64,
        bowler: &Player,
        batter: &Player,
        wins: bool,
    ) -> BallResult {
        if risk <= 0.0 || ball.wicket || ball.appeal.is_some() || !ball.faced() || wins {
            return ball;
        }
        if self.random.next_double() >= Knocks::chance(risk, bowler, batter) {
            return ball;
        }
        let how = self.random.next_double();
        let injury = if how >= 0.45 {
            Injury::Knock
        } else if how < 0.45 * 0.4 {
            Injury::Concussion
        } else {
            Injury::Serious
        };
        ball.with_retired(Some(RetiredHurt::new(injury)))
    }

    /// `Knocks.chance`.
    pub fn chance(risk: f64, bowler: &Player, batter: &Player) -> f64 {
        let speed = (bowler.ratings.bowling.speed as f64 / 80.0).powf(4.0);
        let exposed = 1.5 - batter.ratings.batting.short_ball as f64 / 100.0;
        risk * speed * exposed
    }

    /// The generator, for a test to see that it's been left as the Java's is.
    pub fn random(&mut self) -> &mut SplittableRandom {
        &mut self.random
    }
}

/// `RareLaws`.
#[derive(Clone, Debug)]
pub struct RareLaws {
    random: Option<SplittableRandom>,
    often: f64,
}

impl RareLaws {
    pub fn never() -> RareLaws {
        RareLaws { random: None, often: 0.0 }
    }

    pub fn for_match(seed: i64) -> RareLaws {
        RareLaws::seeded(SplittableRandom::new(seed ^ 0x5241_5245_4C41_5753), 1.0)
    }

    /// With calls so many times as often as usual, which only a test asks for.
    pub fn seeded(random: SplittableRandom, often: f64) -> RareLaws {
        RareLaws { random: Some(random), often }
    }

    /// `RareLaws.call`.
    pub fn call(&mut self, ball: BallResult, bowler: &Player, fielders_yet_to_bat: bool) -> BallResult {
        let Some(random) = &mut self.random else {
            return ball;
        };
        if ball.wicket
            || ball.appeal.is_some()
            || ball.missed.is_some()
            || ball.extra.is_some()
            || ball.fumble.is_some()
            // Only a two or a three has a turn in it to fall short at
            || !matches!(ball.runs, 0 | 2 | 3)
        {
            return ball;
        }
        let often = self.often;
        let dot = ball.runs == 0;
        let mut draw = random.next_double();
        let deliberate = if fielders_yet_to_bat { often * if dot { 0.00001 } else { 0.00002 } } else { 0.0 };
        if draw < deliberate {
            return ball.with_rare_call(if dot { RareCall::BatterOnPitch } else { RareCall::DeliberateShortRun });
        }
        draw -= deliberate;
        if !dot {
            return if draw < often * 0.0015 { ball.with_rare_call(RareCall::ShortRun) } else { ball };
        }
        if draw < often * 0.000003 {
            return ball.with_rare_call(RareCall::FielderOnPitch);
        }
        draw -= often * 0.000003;
        let past_the_bat = ball.shot.is_some_and(|shot| shot.reach == 0);
        if past_the_bat && bowler.style().is_spin() && draw < often * 0.0001 {
            ball.with_rare_call(RareCall::HelmetStruck)
        } else {
            ball
        }
    }

    /// The generator, for a test to see that it's been left as the Java's is.
    pub fn random(&mut self) -> Option<&mut SplittableRandom> {
        self.random.as_mut()
    }
}
