//! The sides the Java engine's determinism test pins its results with: England and South Africa in 2016, whose
//! players have nothing but a batting and a bowling rating.

use crate::model::Hand::{Left, Right};
use crate::model::Style::{Fast, FastMedium, FingerSpin, Medium, WristSpin};
use crate::model::{Batting, Bowling, Fielding, Hand, Player, Style, Team};

fn player(name: &str, batting: i32, hand: Hand, bowling: i32, style: Style) -> Player {
    Player {
        name: name.to_string(),
        batting: Batting::flat(batting, hand),
        bowling: Bowling::flat(bowling, Right, style),
        keeper: false,
        fielding: Fielding::AVERAGE,
        preference: None,
    }
}

fn keeper(name: &str, batting: i32, hand: Hand, bowling: i32, style: Style) -> Player {
    Player { keeper: true, ..player(name, batting, hand, bowling, style) }
}

pub fn england_2016() -> Team {
    Team::new(
        "England 2016",
        vec![
            player("AN Cook", 95, Left, 10, FingerSpin),
            player("AD Hales", 70, Right, 10, Medium),
            player("NRD Compton", 80, Right, 5, FingerSpin),
            player("JE Root", 95, Right, 40, FingerSpin),
            player("JWA Taylor", 85, Right, 5, WristSpin),
            player("BA Stokes", 85, Left, 70, FastMedium),
            keeper("JM Bairstow", 85, Right, 2, Medium),
            player("MM Ali", 75, Left, 60, FingerSpin),
            player("CR Woakes", 60, Right, 70, FastMedium),
            player("SCJ Broad", 45, Left, 90, FastMedium),
            player("ST Finn", 10, Right, 85, Fast),
        ],
    )
}

pub fn south_africa_2016() -> Team {
    Team::new(
        "South Africa 2016",
        vec![
            player("S van Zyl", 70, Left, 50, Medium),
            Player { bowling: Bowling::flat(45, Left, FingerSpin), ..player("D Elgar", 85, Left, 45, FingerSpin) },
            player("HM Amla", 95, Right, 10, Medium),
            keeper("AB de Villiers", 98, Right, 35, Medium),
            player("F du Plessis", 80, Right, 35, WristSpin),
            player("T Bavuma", 70, Right, 10, Medium),
            player("JP Duminy", 70, Left, 40, FingerSpin),
            player("KJ Abbott", 40, Right, 10, FastMedium),
            player("DW Steyn", 35, Right, 95, Fast),
            player("DL Piedt", 10, Right, 75, FingerSpin),
            player("M Morkel", 10, Left, 85, Fast),
        ],
    )
}
