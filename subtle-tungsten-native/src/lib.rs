//! The cricket engine's core simulation in Rust: one ball (`ball`), one innings (`innings`) and many innings at
//! once (`batch`), playing each seed exactly as the Java engine's neutral innings simulator does.
//!
//! `ffi` is the ball calculator alone, as a C library the Java engine can decide its own balls with.
//!
//! The innings cover `InningsSimulator.massAnalysis`: every ball bowled with a neutral landing to the standard field on a
//! balanced pitch at the reference ground. `full` is the whole match engine, which is still being ported
//! (`docs/native-engine.md`). Balls that land somewhere, set fields, grounds, weather, whole matches
//! and careers are still the Java engine's alone.

pub mod ball;
pub mod batch;
pub mod ffi;
pub mod full;
pub mod innings;
pub mod java_random;
pub mod landing;
pub mod model;
pub mod playout;
pub mod squads;
mod zig_tables;
mod ziggurat;
