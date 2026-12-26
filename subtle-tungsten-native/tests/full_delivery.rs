//! `full::delivery` against what `NativeDeliveryHarness` wrote of the Java's: every factor of 200,000 made-up
//! deliveries, and the balls they come to.

mod fuzz;

use fuzz::*;
use subtle_tungsten_native::full::delivery::*;
use subtle_tungsten_native::full::types::*;
use subtle_tungsten_native::java_random::{L32X64MixRandom, SplittableRandom};

const DELIVERIES: usize = 100;

#[test]
fn made_up_deliveries_are_decided_as_the_java_decides_them() {
    let lines = golden("delivery_batches.txt");
    assert_eq!(lines.len(), 2000);
    for (batch, line) in lines.iter().enumerate() {
        let mut random = SplittableRandom::new(batch as i64);
        let players: Vec<Player> = (0..6).map(|i| player(i, false, &mut random)).collect();
        let mut calculator = L32X64MixRandom::new(batch as i64);
        let mut hashes: [Hash; 5] = std::array::from_fn(|_| Hash::new());
        for _ in 0..DELIVERIES {
            let [landings, fields, grounds, rest, balls] = &mut hashes;
            let mut set = None;
            let delivery = delivery(&players, &mut set, &mut random);
            let d = delivery.full();
            landings.int(d.surface.seam_movement);
            landings.int(d.surface.uneven_bounce);
            landings.int(d.surface.spin);
            landings.doubles(&[d.landing_survival_edge, d.landing_scoring_edge, d.landing_boundary_factor]);
            landings.int(d.wide as i32);
            landings.doubles(&[d.bowled_factor, d.lbw_factor, d.stumped_factor]);
            landings.int(d.no_ball_called as i32);
            fields.doubles(&d.field);
            grounds.doubles(&d.ground);
            grounds.double(d.caught_in_the_deep);
            rest.int(d.keeping);
            rest.doubles(&[d.set_up_survival_edge, d.set_up_scoring_edge]);
            rest.doubles(&d.reading);
            rest.double(1.0);
            rest.doubles(&[d.conditions_ratings[0], d.conditions_ratings[2]]);
            rest.doubles(&[delivery.wear.spin_rating, delivery.wear.boundary_factor]);
            rest.doubles(&d.variation);
            if let Some(shot) = &d.unorthodox {
                rest.doubles(&shot.scoring);
                rest.doubles(&[shot.wickets, shot.bowled, shot.lbw, shot.stumped]);
            }
            for weight in wind_aimed(USUAL_SHOTS, &delivery) {
                rest.int(weight);
            }
            let ball = delivery.calculate_ball(&mut calculator);
            balls.int(ball.runs);
            balls.int(ball.wicket.map_or(-1, |wicket| wicket as i32));
            balls.int(ball.extra.map_or(-1, |extra| extra as i32));
            balls.int(ball.non_striker_out as i32);
        }
        for ((hash, expected), what) in
            hashes.iter().zip(line.split(' ')).zip(["landings", "fields", "grounds", "rest", "balls"])
        {
            assert_eq!(hash.hex(), expected, "the {what} of batch {batch}");
        }
    }
}

/// Java's cosine and Rust's may differ in the last place in general, but every bearing the engine asks a wind about is a
/// whole degree or half way between two, and for all of those they're the same.
#[test]
fn a_winds_part_along_every_bearing_is_the_javas() {
    let lines = golden("delivery_cosines.txt");
    assert_eq!(lines.len(), 3601);
    let wind = Wind::new(1.0, 0);
    let differing: Vec<String> = lines
        .iter()
        .enumerate()
        .map(|(i, line)| ((i as f64 - 1800.0) / 2.0, f64::from_bits(u64::from_str_radix(line, 16).unwrap())))
        .filter(|&(bearing, java)| wind.along(bearing) != java)
        .map(|(bearing, java)| format!("{bearing}: {} for {java}", wind.along(bearing)))
        .collect();
    assert!(differing.is_empty(), "{differing:?}");
}
