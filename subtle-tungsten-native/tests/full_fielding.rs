//! `full::fielding` against what `NativeFieldingHarness` wrote of the Java's: 400,000 made-up balls fielded, umpired,
//! fumbled, called and struck by, each generator being asked for one more number after every ball to see that it was
//! left as the Java's was.

mod fuzz;

use fuzz::*;
use subtle_tungsten_native::ball::BatterState;
use subtle_tungsten_native::full::fielding::*;
use subtle_tungsten_native::full::types::*;
use subtle_tungsten_native::java_random::{JavaRandom, SplittableRandom};

const BALLS: usize = 200;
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

/// A ball as the calculator leaves it.
fn ball(batting: &Team, random: &mut SplittableRandom) -> BallResult {
    let batter = any(&batting.players, random);
    match random.next_below(4) {
        0 => BallResult::new(0, true, batter, Some(any(&WICKETS, random)), None, None),
        1 => {
            let runs = random.next_below(3);
            BallResult::run_out(runs, batter, random.next_boolean())
        }
        2 => {
            let extra = any(&EXTRAS, random);
            BallResult::new(1 + random.next_below(4), false, batter, None, None, Some(extra))
        }
        _ => BallResult::new(random.next_below(7), false, batter, None, None, None),
    }
}

fn shot(field: &Field, kind: ShotKind, random: &mut SplittableRandom) -> Shot {
    if random.next_below(4) == 0 {
        return Shot::NOWHERE;
    }
    let angle = random.next_below(361) - 180;
    let reach = 1 + random.next_below(90);
    let aerial = random.next_boolean();
    let fielder = random.next_boolean().then(|| any(&field.positions, random));
    Shot { angle, reach, aerial, fielder, kind }
}

fn batch(batch: i64) -> String {
    let mut random = SplittableRandom::new(batch);
    let random = &mut random;
    let mut cast = Cast { players: Vec::new() };
    let batting = team(&mut cast, random);
    let side = team(&mut cast, random);
    let cast = &cast;
    let mut fielding = Fielding::seeded(random.split());
    let mut umpiring = Umpiring::seeded(random.split());
    let mut fumbling = Fumbling::seeded(random.split());
    let mut rare_laws = RareLaws::seeded(random.split(), if batch % 2 == 0 { 1.0 } else { 1000.0 });
    let often = if batch % 2 == 0 { 1.0 } else { 20.0 };
    let mut knocks = Knocks::seeded(random.split());
    let mut placements = Hash::new();
    let mut hashes: [Hash; 5] = std::array::from_fn(|_| Hash::new());
    let mut counts = [0; 6];
    let mut state = BatterState::default();
    for i in 0..BALLS {
        let bowler = any(&side.players, random);
        let match_type = any(&TYPES, random);
        let category = any(&CATEGORIES, random);
        let ground = ground(category, random);
        let wind = wind(random);
        let field = field(side.players.len() - 2, random);
        let placement = FieldPlacement::of(&field, &side, bowler, cast);
        assert_eq!(placement.positions(), field.positions);
        for (&position, &player) in placement.positions().iter().zip(placement.players()) {
            assert_eq!(placement.player_at(position), Some(player));
            assert_eq!(placement.position_of(player), Some(position));
            placements.int(player.0 as i32);
        }
        let set = random.next_boolean();
        let trajectory = random.next_boolean().then(|| trajectory(random));
        let towards = random.next_boolean().then(|| any(&Zone::ALL, random));
        let kind = any(&SHOTS, random);
        let overs = random.next_below(40);
        let in_the_field =
            InTheField::of(overs, 30, random.next_boolean()).with_yet_to_bat(random.next_boolean());
        let errors = in_the_field.errors() * often;
        let mut ball = ball(&batting, random);
        let struck = Struck {
            cast,
            side: &side,
            bowler,
            placement: set.then_some(&placement),
            trajectory: trajectory.as_ref(),
            towards,
            shot: kind,
            ground: &ground,
            errors: in_the_field.errors(),
            wind: &wind,
        };
        ball = fielding.field(ball, &struck);
        hashes[0].ball(&ball);
        hashes[0].long(fielding.random().next_long());
        counts[0] += ball.wicket as i32;
        counts[1] += ball.missed.is_some() as i32;
        let home_captain = in_the_field.home_batting && batting.captain == Some(ball.batter);
        ball = umpiring.umpire(ball, &side, &match_type, home_captain);
        hashes[1].ball(&ball);
        hashes[1].long(umpiring.random().unwrap().next_long());
        counts[2] += ball.appeal.is_some() as i32;
        if random.next_below(3) > 0 {
            ball = ball.with_shot(Some(shot(&field, kind, random)));
        }
        let placed = (random.next_below(4) > 0).then_some(&placement);
        ball = fumbling.fumble(ball, cast, &side, bowler, placed, errors);
        hashes[2].ball(&ball);
        hashes[2].long(fumbling.random().unwrap().next_long());
        counts[3] += ball.fumble.is_some() as i32;
        ball = rare_laws.call(ball, &cast[bowler], in_the_field.yet_to_bat);
        hashes[3].ball(&ball);
        hashes[3].long(rare_laws.random().unwrap().next_long());
        counts[4] += ball.rare_call.is_some() as i32;
        let risk = match random.next_below(3) {
            0 => 0.0,
            1 => Knocks::CAREER_RISK,
            _ => random.next_double(),
        };
        let batter = &cast[ball.batter];
        ball = knocks.strike(ball, risk, &cast[bowler], batter, random.next_below(8) == 0);
        hashes[4].double(Knocks::chance(risk, &cast[bowler], batter));
        hashes[4].int(stance(&cast[bowler], &cast[bowler], &match_type) as i32);
        hashes[4].ball(&ball);
        hashes[4].long(knocks.random().next_long());
        state = if i % 50 == 0 { state.after_break() } else { state.after(&ball) };
        for part in [state.balls_faced, state.balls_since_break, state.runs] {
            hashes[4].int(part);
        }
        counts[5] += ball.retired.is_some() as i32;
    }
    let hashes: Vec<String> = std::iter::once(&placements).chain(&hashes).map(Hash::hex).collect();
    format!("{} {}", hashes.join(" "), counts.map(|count| count.to_string()).join(" "))
}


#[test]
fn made_up_balls_are_fielded_and_umpired_as_in_the_java() {
    let lines = golden("fielding_batches.txt");
    assert_eq!(lines.len(), 2000);
    for (i, line) in lines.iter().enumerate() {
        assert_eq!(&batch(i as i64), line, "batch {i}");
    }
}
