//! The whole match engine, ported class by class so that a fixture plays ball for ball as `FixtureSimulator` plays it.
//!
//! It's apart from `innings`, which is a faster telling of the simulator's neutral innings alone, and of the win
//! chances' approximate playouts. Here the Java is followed as it's written: a module holds the Java classes named at
//! its head, a method has its Java name in snake case, and draws and sums are made in the Java's order.
//! `docs/native-engine.md` has the plan and the rules.

pub mod types;

pub mod scorebook;
pub mod matches;

pub mod climate;
pub mod surface;

pub mod bowling;
pub mod delivery;
pub mod fielding;
pub mod strokes;

pub mod captain;
pub mod fields;
pub mod minds;
pub mod workload;

pub mod chances;
pub mod fixture;
pub mod innings;
pub mod over;
