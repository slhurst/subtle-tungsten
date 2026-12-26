//! Many innings at once: `InningsSimulator.massAnalysis`, a seed an innings, shared out over the machine's cores.
//!
//! An innings depends on nothing but its seed, so the threads share only a counter that hands out the next block
//! of seeds, and the results come back in seed order whatever the number of threads.

use crate::innings::{simulate, Fixture, InningsResult};
use std::sync::atomic::{AtomicUsize, Ordering};

/// Seeds handed to a thread at a time: enough that the counter is rarely touched, few enough that a thread left
/// with long innings doesn't hold the others up.
const BLOCK: usize = 16;

/// Plays the innings of seeds 1 to `count`, on `threads` threads (or one for each core, given 0).
pub fn simulate_many(fixture: &Fixture, count: usize, threads: usize) -> Vec<InningsResult> {
    in_seed_order(count, threads, |seed| simulate(fixture, seed))
}

/// What `play` makes of each seed from 1 to `count`, in order, on `threads` threads (or one for each core, given 0).
pub fn in_seed_order<T: Send>(count: usize, threads: usize, play: impl Fn(i32) -> T + Sync) -> Vec<T> {
    let threads = match threads {
        0 => std::thread::available_parallelism().map_or(1, |n| n.get()),
        n => n,
    }
    .min(count.max(1));
    if threads <= 1 {
        return (1..=count).map(|seed| play(seed as i32)).collect();
    }
    let next = AtomicUsize::new(0);
    let mut blocks: Vec<(usize, Vec<T>)> = std::thread::scope(|scope| {
        let workers: Vec<_> = (0..threads)
            .map(|_| {
                scope.spawn(|| {
                    let mut played = Vec::new();
                    loop {
                        let start = next.fetch_add(BLOCK, Ordering::Relaxed);
                        if start >= count {
                            return played;
                        }
                        let end = (start + BLOCK).min(count);
                        played.push((start, (start..end).map(|i| play(i as i32 + 1)).collect()));
                    }
                })
            })
            .collect();
        workers.into_iter().flat_map(|worker| worker.join().expect("a simulation thread panicked")).collect()
    });
    blocks.sort_unstable_by_key(|(start, _)| *start);
    blocks.into_iter().flat_map(|(_, results)| results).collect()
}

/// What `InningsSimulatorRunner` prints of a batch.
#[derive(Clone, Debug, PartialEq)]
pub struct Summary {
    pub innings: usize,
    pub balls: i64,
    pub average_runs: f64,
    pub average_overs: f64,
    pub max_runs: i32,
    pub max_overs: i32,
    pub min_runs: i32,
    pub min_overs: i32,
    pub seed_for_max: i32,
    pub seed_for_min: i32,
    /// Of every innings' checksum in seed order.
    pub checksum: i32,
}

impl Summary {
    pub fn of(results: &[InningsResult]) -> Summary {
        let runs = |r: &InningsResult| r.runs;
        let overs = |r: &InningsResult| r.overs;
        // The first seed with the most, and the first with the fewest, as the Java finds them
        let mut highest = &results[0];
        let mut lowest = &results[0];
        for result in results {
            if result.runs > highest.runs {
                highest = result;
            }
            if result.runs < lowest.runs {
                lowest = result;
            }
        }
        Summary {
            innings: results.len(),
            balls: results.iter().map(|r| r.balls).sum(),
            average_runs: results.iter().map(|r| r.runs as i64).sum::<i64>() as f64 / results.len() as f64,
            average_overs: results.iter().map(|r| r.overs as i64).sum::<i64>() as f64 / results.len() as f64,
            max_runs: results.iter().map(runs).max().unwrap(),
            max_overs: results.iter().map(overs).max().unwrap(),
            min_runs: results.iter().map(runs).min().unwrap(),
            min_overs: results.iter().map(overs).min().unwrap(),
            seed_for_max: highest.seed,
            seed_for_min: lowest.seed,
            checksum: results.iter().fold(0i32, |sum, r| sum.wrapping_mul(31).wrapping_add(r.checksum)),
        }
    }
}
