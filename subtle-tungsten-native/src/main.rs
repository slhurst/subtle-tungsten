//! Runs the innings simulator from the command line.
//!
//! ```text
//! innings-sim run   [--format TEST] [--innings 1000] [--threads N] [--women] [--bowling FILE --batting FILE] [--dump]
//! innings-sim bench [--innings 2000] [--rounds 5] [--threads N] [--formats TEST,FIFTY_OVER,...]
//! innings-sim balls [the options of run]
//! ```
//!
//! `run` prints what the Java `InningsSimulatorRunner` prints of the neutral mode, and with `--dump` a line for
//! each seed (`seed runs wickets overs balls checksum`) to compare with the Java engine's. `bench` times each
//! format on one thread and on all of them. `balls` prints every ball of the innings `run` plays.

use std::process::exit;
use std::time::Instant;
use subtle_tungsten_native::batch::{in_seed_order, simulate_many, Summary};
use subtle_tungsten_native::innings::{simulate_recorded, AppealStatus, Fixture};
use subtle_tungsten_native::model::{Category, Extra, MatchType, Team, WicketType};
use subtle_tungsten_native::squads;

struct Args {
    format: MatchType,
    formats: Vec<MatchType>,
    innings: Option<usize>,
    rounds: usize,
    threads: usize,
    category: Category,
    bowling: Team,
    batting: Team,
    dump: bool,
}

fn fail(message: &str) -> ! {
    eprintln!("{message}");
    exit(2)
}

fn format_named(name: &str) -> MatchType {
    MatchType::named(name).unwrap_or_else(|| fail(&format!("No match type {name}")))
}

fn team_from(path: &str) -> Team {
    let text = std::fs::read_to_string(path).unwrap_or_else(|e| fail(&format!("Can't read {path}: {e}")));
    Team::parse(path, &text).unwrap_or_else(|e| fail(&e))
}

fn parse(args: &[String]) -> Args {
    let mut parsed = Args {
        format: MatchType::TEST,
        formats: vec![MatchType::TEST, MatchType::FIFTY_OVER, MatchType::TWENTY_OVER],
        innings: None,
        rounds: 5,
        threads: 0,
        category: Category::Men,
        bowling: squads::south_africa_2016(),
        batting: squads::england_2016(),
        dump: false,
    };
    let mut i = 0;
    let value = |i: &mut usize| -> &str {
        *i += 1;
        args.get(*i).unwrap_or_else(|| fail(&format!("{} needs a value", args[*i - 1])))
    };
    let number = |text: &str| text.parse::<usize>().unwrap_or_else(|_| fail(&format!("Not a number: {text}")));
    while i < args.len() {
        match args[i].as_str() {
            "--format" => parsed.format = format_named(value(&mut i)),
            "--formats" => parsed.formats = value(&mut i).split(',').map(format_named).collect(),
            "--innings" => parsed.innings = Some(number(value(&mut i))),
            "--rounds" => parsed.rounds = number(value(&mut i)).max(1),
            "--threads" => parsed.threads = number(value(&mut i)),
            "--women" => parsed.category = Category::Women,
            "--bowling" => parsed.bowling = team_from(value(&mut i)),
            "--batting" => parsed.batting = team_from(value(&mut i)),
            "--dump" => parsed.dump = true,
            other => fail(&format!("Unknown option {other}")),
        }
        i += 1;
    }
    parsed
}

fn run(args: &Args) {
    let fixture = Fixture {
        bowling: &args.bowling,
        batting: &args.batting,
        match_type: args.format,
        category: args.category,
    };
    let count = args.innings.unwrap_or(1000);
    let start = Instant::now();
    let results = simulate_many(&fixture, count, args.threads);
    let took = start.elapsed();
    if args.dump {
        let mut out = String::new();
        for r in &results {
            out.push_str(&format!("{} {} {} {} {} {}\n", r.seed, r.runs, r.wickets, r.overs, r.balls, r.checksum));
        }
        print!("{out}");
        return;
    }
    let summary = Summary::of(&results);
    println!("Took {}ms to run {} innings", took.as_millis(), count);
    println!("Average runs: {}", summary.average_runs);
    println!("Average overs: {}", summary.average_overs);
    println!("Max runs: {}", summary.max_runs);
    println!("Max overs: {}", summary.max_overs);
    println!("Min runs: {}", summary.min_runs);
    println!("Min overs: {}", summary.min_overs);
    println!("Seed for max: {}", summary.seed_for_max);
    println!("Seed for min: {}", summary.seed_for_min);
    println!("Checksum: {:08x}", summary.checksum);
}

/// Every ball of every innings, for the Java engine's `NativeEngine` to rebuild its scorebooks from. A line of
/// fields each, with -1 for nobody and - for nothing:
///
/// ```text
/// I seed declared overs
/// O bowler next-striker next-non-striker balls
/// runs striker non-striker wicket fielder extra non-striker-out missed missed-by appeal given-out out doubt status
/// ```
fn balls(args: &Args) {
    use std::fmt::Write as _;
    use std::io::Write as _;
    let fixture = Fixture {
        bowling: &args.bowling,
        batting: &args.batting,
        match_type: args.format,
        category: args.category,
    };
    let player = |p: Option<u8>| p.map_or(-1, i32::from);
    // Written on the threads that play them, as the writing takes longer than the playing
    let written = in_seed_order(args.innings.unwrap_or(1000), args.threads, |seed| {
        let (result, overs) = simulate_recorded(&fixture, seed);
        let mut out = String::new();
        writeln!(out, "I {} {} {}", result.seed, result.declared as u8, overs.len()).unwrap();
        for over in overs {
            writeln!(
                out,
                "O {} {} {} {}",
                over.bowler,
                player(over.next_striker),
                player(over.next_non_striker),
                over.balls.len()
            )
            .unwrap();
            for ball in over.balls {
                let (missed, missed_by) = ball.missed.map_or(("-", -1), |(kind, by)| (kind.java_name(), by as i32));
                write!(
                    out,
                    "{} {} {} {} {} {} {} {} {}",
                    ball.runs,
                    ball.striker,
                    ball.non_striker,
                    ball.wicket.map_or("-", WicketType::java_name),
                    player(ball.fielder),
                    ball.extra.map_or("-", Extra::java_name),
                    ball.non_striker_out as u8,
                    missed,
                    missed_by
                )
                .unwrap();
                match ball.appeal {
                    None => out.push_str(" - 0 0 0 -\n"),
                    Some(appeal) => writeln!(
                        out,
                        " {} {} {} {} {}",
                        appeal.wicket.java_name(),
                        appeal.given_out as u8,
                        appeal.out as u8,
                        appeal.doubt,
                        match appeal.status {
                            AppealStatus::NotReviewed => "NOT_REVIEWED",
                            AppealStatus::Upheld => "UPHELD",
                            AppealStatus::Overturned => "OVERTURNED",
                        }
                    )
                    .unwrap(),
                }
            }
        }
        out
    });
    let mut stdout = std::io::stdout().lock();
    for innings in written {
        stdout.write_all(innings.as_bytes()).unwrap_or_else(|e| fail(&format!("Can't write: {e}")));
    }
}

fn bench(args: &Args) {
    let count = args.innings.unwrap_or(2000);
    let cores = match args.threads {
        0 => std::thread::available_parallelism().map_or(1, |n| n.get()),
        n => n,
    };
    println!(
        "{:<12} {:>8} {:>12} {:>10} {:>14} {:>9} {:>16}  checksum",
        "format", "innings", "balls/inns", "ns/ball", "innings/s (1)", "threads", "innings/s (all)"
    );
    for format in &args.formats {
        let fixture = Fixture {
            bowling: &args.bowling,
            batting: &args.batting,
            match_type: *format,
            category: args.category,
        };
        // A round's time is its fastest, as anything else the machine is doing only ever makes one slower
        let mut single = f64::MAX;
        let mut parallel = f64::MAX;
        let mut summary = None;
        for _ in 0..args.rounds {
            let start = Instant::now();
            let results = simulate_many(&fixture, count, 1);
            single = single.min(start.elapsed().as_secs_f64());
            let start = Instant::now();
            let again = simulate_many(&fixture, count, cores);
            parallel = parallel.min(start.elapsed().as_secs_f64());
            if again != results {
                fail("The threads played different innings from one thread");
            }
            summary = Some(Summary::of(&results));
        }
        let summary = summary.expect("at least one round");
        println!(
            "{:<12} {:>8} {:>12.0} {:>10.1} {:>14.0} {:>9} {:>16.0}  {:08x}",
            format.name,
            count,
            summary.balls as f64 / count as f64,
            single * 1e9 / summary.balls as f64,
            count as f64 / single,
            cores,
            count as f64 / parallel,
            summary.checksum
        );
    }
}

fn main() {
    let args: Vec<String> = std::env::args().skip(1).collect();
    match args.first().map(String::as_str) {
        Some("run") => run(&parse(&args[1..])),
        Some("bench") => bench(&parse(&args[1..])),
        Some("balls") => balls(&parse(&args[1..])),
        _ => fail("Usage: innings-sim run|bench|balls [options]. See the top of src/main.rs for the options"),
    }
}
