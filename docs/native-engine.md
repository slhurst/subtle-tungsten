# The whole engine in Rust

How the match engine was ported to `subtle-tungsten-native`, so that a whole fixture is played by it. The README
("The engine in Rust") has what the crate already does and how to turn it on.

## Goal

A `FixtureSetup` played by the crate gives the match `FixtureSimulator` gives, ball for ball: the same runs, wickets,
fielders, trajectories, shots, reviews, injuries, field changes, rollings and result. It's used for a career's other fixtures
first, and then for the win chances of the positions the approximate playout leaves to the Java.

It stays off unless `subtletungsten.native-library` is set, and the Java engine stays the one the crate is checked against.

Out of scope: the 3D moments, the commentary, the career itself, and the overs of a match the user plays, which stop for
their decisions and take no noticeable time.

## Rules

- **Follow the Java as it's written.** `src/full` holds one module for each group of Java classes, named at its head.
  Methods keep their Java names in snake case. Draws and floating-point sums are made in the Java's order.
- **Java's arithmetic.** `Math.round` is `floor(x + 0.5)` and not Rust's `round`; `(int)` truncates and saturates, as `as i32`
  does; `floorMod` is `rem_euclid`; `int` sums wrap. `hashCode` and the order of a `HashMap` or `Set.copyOf` must be
  followed or shown not to matter.
- **No panics across the C interface.** A setup the crate can't play is refused, and the Java engine plays it.
- **Goldens.** Each module is tested against numbers written by a Java harness in the main module's test tree. A
  harness is a program and not a test, so the Java build doesn't need the crate.
- **Enums cross the interface by ordinal.** The Java caller's test checks that every enum it sends or reads has as many
  values, in the same order, as the crate's.
- **Nothing the Java does changes.** `FixtureBenchmark`'s checksums stay as they are.

## Parts

| Part | Modules | Status |
|---|---|---|
| Foundation: shared types | `types` | Done |
| A. Scorebook and match | `scorebook`, `matches` | Done |
| B. Weather, pitch, bowling and shots | `climate`, `surface`, `bowling`, `strokes` | Done |
| C. The ball and the field | `delivery`, `fielding`, `fields`, `over` | Done |
| D. Minds and captains | `minds`, `captain`, `workload` | Done |
| E. Fixtures, end to end | `innings`, `fixture`, `ffi/fixtures.rs`, `NativeFixtureSimulator` | Done |
| F. Win chances of the positions the approximate playout declines | `chances`, `ffi/positions.rs`, `NativeWinSimulator` | Done |
| G. Benchmark | | Done: below |

E is where they meet, and its test is the one that counts: whole fixtures of every format, men's and women's, by day and
by night, with injuries, short sides and captains, equal to the Java's in every field of every ball
(`NativeFixtureSimulatorTest`, and `NativeFixtures` for as many more as you like).

## Changing the engine

A change to how the Java plays fails `NativePortGoldensTest`, in CI too. Change the module of `src/full` that names the class,
write the goldens again with the harness the failure names, and run `cargo test --release` and `NativeFixtureSimulatorTest` with
the library built. A new component of a `FixtureSetup`, a `Match`, an `Innings` or a ball has to cross too: it's added to
`NativeFixtureSimulator` and `ffi/fixtures.rs`, and to `NativePosition` and `ffi/positions.rs`, in the same order in each.

CI's "Rust engine" workflow (`.github/workflows/native.yml`) builds, tests and lints the crate, then runs the Java tests that load
its library, which the Java build skips. It finds them by name, so such a test's class starts with `Native`.

## How fast it is

Measured on an idle machine with the Java engine warmed up. Both engines gave the same checksums.

| | Java | Rust | Faster by |
|---|---|---|---|
| Four-day fixture, one thread | 5.4 ms | 2.7 ms | 2.0 |
| One-day fixture, one thread | 1.7 ms | 0.87 ms | 1.9 |
| T20 fixture, one thread | 0.83 ms | 0.44 ms | 1.9 |
| A career's first season, from a cold start (1,251 fixtures) | 7.3 s | 3.5 s | 2.1 |
| Its third season (1,217 fixtures) | 3.4 s | 2.4 s | 1.4 |
| 200 playouts from a four-day position, all threads | 265 ms | 72 ms | 3.7 |
| 200 playouts from a T20 position, all threads | 71 ms | 17 ms | 4.3 |

A fixture's time includes passing the setup to the crate and rebuilding every ball of the match in Java, which a playout has no
need of. A season's includes everything a career does besides playing its fixtures. `FixtureBenchmark`, `CareerBenchmark` and `NativePositions` measure these.
