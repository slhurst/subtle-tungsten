//! `full::fields` against what `NativeFieldHarness` wrote of the Java's fields. Enums are their ordinals.

use std::fs;
use std::path::Path;
use subtle_tungsten_native::full::fields::*;
use subtle_tungsten_native::full::types::*;
use subtle_tungsten_native::model::Style;

const PHASES: [Phase; 4] = [Phase::Powerplay, Phase::MiddleOvers, Phase::DeathOvers, Phase::None];
const STYLES: [Style; 6] =
    [Style::Fast, Style::FastMedium, Style::MediumFast, Style::Medium, Style::FingerSpin, Style::WristSpin];

fn golden(name: &str) -> Vec<String> {
    let path = Path::new(env!("CARGO_MANIFEST_DIR")).join("tests/golden/full").join(name);
    let text = fs::read_to_string(&path).unwrap_or_else(|e| panic!("{}: {e}", path.display()));
    text.lines().filter(|line| !line.starts_with('#')).map(String::from).collect()
}

fn match_types() -> impl Iterator<Item = MatchType> {
    MatchType::ALL.into_iter().chain([MatchType::SUPER_OVER])
}

fn positions(field: &Field) -> String {
    field.positions.iter().map(|&p| (p as usize).to_string()).collect::<Vec<_>>().join(",")
}

fn flags(flags: impl Iterator<Item = bool>) -> String {
    flags.map(|flag| if flag { '1' } else { '0' }).collect()
}

#[test]
fn presets_place_whom_the_java_places() {
    let lines = golden("fields_presets.txt");
    let mut position = 0;
    let mut fields = 0;
    for line in &lines {
        let parts: Vec<&str> = line.split(' ').collect();
        let int = |i: usize| parts[i].parse::<i32>().unwrap();
        if parts[0] == "P" {
            let at = Position::ALL[position];
            assert_eq!(at as usize, position);
            assert_eq!((at.angle(), at.depth() as i32, at.zone() as i32), (int(1), int(2), int(3)), "{at:?}");
            position += 1;
            continue;
        }
        let preset = FieldPreset::ALL[int(1) as usize];
        let (phase, style) = (PHASES[int(2) as usize], STYLES[int(3) as usize]);
        let field = preset.field(phase, style).thinned_to(int(4) as usize);
        assert_eq!(positions(&field), parts[6], "{line}");
        assert_eq!(flags(match_types().map(|t| preset.suits(&t, phase, style))), parts[5], "{line}");
        fields += 1;
    }
    assert_eq!((position, fields), (30, 9 * 4 * 6 * 4));
}

#[test]
fn fields_nobody_would_set_are_judged_as_the_java_judges_them() {
    let lines = golden("fields_random.txt");
    assert_eq!(lines.len(), 1500);
    let position = |ordinal: &str| Position::ALL[ordinal.parse::<usize>().unwrap()];
    for line in &lines {
        let parts: Vec<&str> = line.split(' ').collect();
        let field = Field::of(&parts[0].split(',').map(position).collect::<Vec<_>>());
        let legal = flags(match_types().flat_map(|t| {
            PHASES.into_iter().flat_map(move |phase| [false, true].map(|behind| (t, phase, behind)))
        })
        .map(|(t, phase, behind)| is_legal(&field, &t, phase, behind)));
        assert_eq!(legal, parts[1], "{line}");
        assert_eq!(positions(&field.thinned_to(6)), parts[2], "{line}");
        let adjusted = FieldPreset::ALL.map(|preset| FieldSetting::new(field.clone(), Some(preset)).adjusted);
        assert_eq!(flags(adjusted.into_iter()), parts[3], "{line}");
        assert_eq!(positions(&field.moved(position(parts[4]), position(parts[5]))), parts[6], "{line}");
    }
    assert!(FieldSetting::new(FieldPreset::Death.field(Phase::None, Style::Fast).clone(), None).adjusted);
}
