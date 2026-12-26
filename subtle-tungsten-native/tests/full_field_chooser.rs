//! `FieldChooser` and `FieldReader` against what `NativeFieldChooserHarness` wrote of the Java's, in made-up innings of
//! every format.

mod fuzz;

use fuzz::*;
use subtle_tungsten_native::full::fields::*;
use subtle_tungsten_native::full::types::*;
use subtle_tungsten_native::full::workload::{MatchStage, Workload};
use subtle_tungsten_native::java_random::{JavaRandom, SplittableRandom};
use subtle_tungsten_native::model::Sky;

const STAGES: usize = 20;

fn add(setting: &FieldSetting, hash: &mut Hash) {
    for &position in &setting.field.positions {
        hash.int(position as i32);
    }
    hash.int(setting.preset.unwrap() as i32);
    hash.int(setting.adjusted as i32);
}

fn batch(batch: i64) -> String {
    let mut random = SplittableRandom::new(batch);
    let random = &mut random;
    let mut cast = Cast { players: Vec::new() };
    let batting = team(&mut cast, random);
    let bowling = team(&mut cast, random);
    let match_type = any(&TYPES, random);
    let (mut innings, current) = innings(&cast, &batting, &bowling, match_type, random);
    let (mut chosen, mut standard, mut readings) = (Hash::new(), Hash::new(), Hash::new());
    let mut presets = String::new();
    // None of these is anything to a field, though the stage has them
    let dry = MatchWeather { skies: vec![Sky::Cloudy], dew: false, stoppages: vec![], bad_light: 0.0, winds: vec![] };
    let workload =
        Workload { carried: vec![], start_elapsed: 0, overs_per_session: 0, stoppages: vec![], weather: dry };
    let pitch = PitchSurface { kind: PitchType::Balanced, features: Vec::new() };
    let history = HeadToHead::default();
    for _ in 0..STAGES {
        innings.set_aggression(current.striker.unwrap(), any(&AGGRESSIONS, random));
        let runs_to_win = if random.next_boolean() {
            None
        } else {
            let within = if random.next_boolean() { 20 } else { 300 };
            Some(innings.get_runs() + 1 + random.next_below(within))
        };
        innings.set_runs_to_win(runs_to_win);
        let progress = random.next_double();
        let first_session = random.next_boolean();
        let weather = weather(random);
        let footmarks = footmarks(random);
        let boundary = boundary(random);
        let stage = MatchStage {
            progress,
            first_session,
            workload: &workload,
            match_type,
            weather,
            pitch: &pitch,
            footmarks: &footmarks,
            patches: &[],
            in_match: true,
            boundary: &boundary,
            category: any(&CATEGORIES, random),
            history: &history,
        };
        let setting = choose_field(&cast, &innings, &current, &stage, random.next_below(90));
        add(&setting, &mut chosen);
        presets += &(setting.preset.unwrap() as i32).to_string();
        add(&standard_field(&cast, &innings, &current, &stage), &mut standard);

        let field = field(6 + random.next_below(4) as usize, random);
        let phase = any(&PHASES, random);
        let usual = FieldPreset::Standard.field(phase, any(&STYLES, random));
        let instruction = any(&AGGRESSIONS, random);
        let faced = random.next_below(100);
        let batter = &cast[any(&batting.players, random)].ratings.batting;
        let mph = 60 + random.next_below(40);
        readings.int(read_field(&field, usual, &match_type, instruction, faced, batter, mph) as i32);
    }
    format!("{} {} {} {presets}", chosen.hex(), standard.hex(), readings.hex())
}

#[test]
fn fields_are_chosen_and_read_as_in_the_java() {
    let lines = golden("field_chooser.txt");
    assert_eq!(lines.len(), 3000);
    for (i, line) in lines.iter().enumerate() {
        assert_eq!(&batch(i as i64), line, "innings {i}");
    }
}
