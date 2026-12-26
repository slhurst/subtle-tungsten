//! The innings here are the Java engine's: its determinism test's pinned results, and the results its
//! `NativeEngineHarness` wrote to `tests/golden` for sides of every kind in every format.

use std::fs;
use std::path::Path;
use subtle_tungsten_native::batch::{simulate_many, Summary};
use subtle_tungsten_native::innings::{simulate, Fixture};
use subtle_tungsten_native::model::{Category, MatchType, Team};
use subtle_tungsten_native::squads;

fn summary(match_type: MatchType) -> Summary {
    let (bowling, batting) = (squads::south_africa_2016(), squads::england_2016());
    let fixture = Fixture { bowling: &bowling, batting: &batting, match_type, category: Category::Men };
    Summary::of(&simulate_many(&fixture, 100, 0))
}

/// The numbers `InningsSimulatorDeterminismTest` pins, which change here when they change there.
#[test]
fn plays_the_java_determinism_tests_innings() {
    let test = summary(MatchType::TEST);
    assert_eq!((test.average_runs, test.average_overs), (347.92, 105.59));
    assert_eq!((test.max_runs, test.max_overs, test.min_runs, test.min_overs), (535, 169, 110, 39));

    let fifty = summary(MatchType::FIFTY_OVER);
    assert_eq!((fifty.average_runs, fifty.average_overs), (307.86, 48.14));
    assert_eq!((fifty.max_runs, fifty.max_overs, fifty.min_runs, fifty.min_overs), (383, 50, 96, 25));

    let twenty = summary(MatchType::TWENTY_OVER);
    assert_eq!((twenty.average_runs, twenty.average_overs), (168.98, 19.59));
    assert_eq!((twenty.max_runs, twenty.max_overs, twenty.min_runs, twenty.min_overs), (236, 20, 85, 13));
}

#[test]
fn threads_play_what_one_thread_plays() {
    let (bowling, batting) = (squads::south_africa_2016(), squads::england_2016());
    let fixture =
        Fixture { bowling: &bowling, batting: &batting, match_type: MatchType::TWENTY_OVER, category: Category::Men };
    let alone = simulate_many(&fixture, 300, 1);
    assert_eq!(simulate_many(&fixture, 300, 7), alone);
    assert_eq!(alone[41], simulate(&fixture, 42));
}

fn team(directory: &Path, name: &str) -> Team {
    let path = directory.join(name);
    Team::parse(name, &fs::read_to_string(&path).unwrap_or_else(|e| panic!("{}: {e}", path.display()))).unwrap()
}

/// Every innings the Java engine wrote down, ball for ball: its runs, wickets, overs and balls, and the checksum
/// of each ball's runs and wicket.
#[test]
fn plays_every_golden_innings_as_java_did() {
    let directory = Path::new(env!("CARGO_MANIFEST_DIR")).join("tests/golden");
    let mut innings = 0;
    for sides in ["flat", "rated", "mixed"] {
        for (category, suffix) in [(Category::Men, "men"), (Category::Women, "women")] {
            let name = format!("{sides}_{suffix}");
            let bowling = team(&directory, &format!("{name}_bowling.tsv"));
            let batting = team(&directory, &format!("{name}_batting.tsv"));
            let results = fs::read_to_string(directory.join(format!("{name}.txt"))).unwrap();
            let mut match_type = None;
            for line in results.lines() {
                if let Some(format) = line.strip_prefix("# ") {
                    // The first comment says what the columns are, and the rest name a format
                    match_type = MatchType::named(format).or(match_type);
                    continue;
                }
                let fields: Vec<i64> = line.split(' ').map(|f| f.parse().unwrap()).collect();
                let match_type = match_type.expect("a format before its results");
                let fixture = Fixture { bowling: &bowling, batting: &batting, match_type, category };
                let played = simulate(&fixture, fields[0] as i32);
                let ours = [
                    played.seed as i64,
                    played.runs as i64,
                    played.wickets as i64,
                    played.overs as i64,
                    played.balls,
                    played.checksum as i64,
                ];
                assert_eq!(ours[..], fields[..], "{name} {} seed {}", match_type.name, fields[0]);
                innings += 1;
            }
        }
    }
    // Three pairs of sides, men's and women's, in six formats, 100 seeds each
    assert_eq!(innings, 3 * 2 * 6 * 100);
}
