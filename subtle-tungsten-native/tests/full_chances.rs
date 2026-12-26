//! Matches played out from where they stand against `WinSimulator`'s playing them out, which `NativePositions` writes to
//! `tests/golden/full/positions.txt` as they cross, so that reading them is checked as well. Far more are compared by
//! `NativeWinSimulatorTest`.

use subtle_tungsten_native::ffi::positions::st_exact_chances;

const GOLDEN: &str = include_str!("golden/full/positions.txt");

fn bits(number: &str) -> u64 {
    u64::from_str_radix(number, 16).expect("a number in hex")
}

/// A whole number, or the bits of any other after an x.
fn double(number: &str) -> f64 {
    match number.strip_prefix('x') {
        Some(number) => f64::from_bits(bits(number)),
        None => number.parse::<i32>().expect("a whole number") as f64,
    }
}

fn play_out(players: &[f64], row: &[i64], runs: usize, threads: usize) -> Option<[i64; 6]> {
    let mut tally = [0; 6];
    // Safe because every length given is the slice's own
    let failed = unsafe {
        st_exact_chances(players.as_ptr(), players.len(), row.as_ptr(), row.len(), runs, threads, tally.as_mut_ptr())
    };
    (failed == 0).then_some(tally)
}

struct Position {
    what: &'static str,
    players: Vec<f64>,
    row: Vec<i64>,
    /// How many times it was played out, and what came of that.
    runs: usize,
    expected: Vec<i64>,
}

fn positions() -> Vec<Position> {
    let lines: Vec<&str> = GOLDEN.lines().collect();
    lines
        .chunks(4)
        .map(|lines| {
            let of = |i: usize, kind: &str| lines[i].strip_prefix(kind).expect("a line of each kind in turn");
            let expected: Vec<i64> = of(3, "T ").split(' ').map(|number| number.parse().unwrap()).collect();
            Position {
                what: of(0, "# "),
                players: of(1, "P ").split(' ').map(double).collect(),
                row: of(2, "R ").split(' ').map(|number| bits(number) as i64).collect(),
                runs: expected[0] as usize,
                expected: expected[1..].to_vec(),
            }
        })
        .collect()
}

#[test]
fn positions_are_played_out_as_the_java_plays_them() {
    let positions = positions();
    assert!(positions.len() > 10);
    for Position { what, players, row, runs, expected } in positions {
        for threads in [1, 3] {
            let played = play_out(&players, &row, runs, threads);
            assert_eq!(played.map(|tally| tally.to_vec()), Some(expected.clone()), "{what}, on {threads} threads");
        }
    }
}

#[test]
fn what_is_not_a_position_is_refused() {
    let Position { players, row, runs, .. } = positions().swap_remove(1);
    assert!(play_out(&players, &row, runs, 1).is_some());
    assert_eq!(play_out(&players, &row, 0, 1), None);
    assert_eq!(play_out(&players, &row[..row.len() - 1], runs, 1), None);
    assert_eq!(play_out(&players[..players.len() - 1], &row, runs, 1), None);
    // One long too many means the two sides don't agree about what's in it
    let longer: Vec<i64> = row.iter().copied().chain([0]).collect();
    assert_eq!(play_out(&players, &longer, runs, 1), None);
}
