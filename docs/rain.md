# Plan: the same rain for played and simulated matches, with revised targets

All of it is in. What differs from the plan below: the existing bowling allowance never strands a side after a cut, so
it's unchanged; rain that doesn't end a fixture stops it with a chance of 6% under cloud and 20% under overcast; and
players hurt in a washed-out first attempt can still bowl on the reserve day.

## Goal

Today only `FixtureSimulator` can cut a limited-overs match short or wash it out (`LimitedOversRain`), and it decides
an unfinished chase on run rate, which ignores wickets. A played `Match` only ever has a delayed start. Afterwards,
rain can stop either innings of a fixture whether it's played or simulated, and a DLS-style rule revises the target
and decides abandoned matches.

Multi-day matches don't change: they already share their stoppages, and lost time needs no target.

## The rain

- `RainForecast` draws all of it and `LimitedOversRain` goes. It stays in `MatchWeather`, so it's saved and is the
  same however the fixture is played.
- A limited-overs `Stoppage.from` becomes the overs bowled in the match, both innings together, when rain arrives,
  rather than always 0. `overs` is the match time lost.
- Play stops only between overs, as `Innings.cutShort` already requires.
- Lost time is shared out when it arrives:
  - in the first innings, evenly between the two sides;
  - in the second, all from the chasing side;
  - if nothing is left to bowl, the match is over.
- Nobody, user or computer, hears of a stoppage before it comes. `Match.oversPerInnings` and `oversLostToWeather` sum
  every stoppage today, so they must count only those reached.
- Start with today's rates (cloudy 4%, overcast 15%, 30% of those a washout) on top of the delayed start, so league
  results move as little as possible.

## The revised target

A pure `RainRule` in the api module's `model`, since `Match.result` needs it.

- **Resources.** The share of an innings' scoring still to come, given overs left and wickets lost:
  `Z(u, w) = Z0(w) * (1 - exp(-b(w) * u))`, the published shape of the Standard Edition. The constants are our own,
  fitted to this engine for 50 and 20 overs by a `@Slow` calibration test, so it matches how our matches score. It
  isn't the official DLS table.
- **R1 and R2** are the resources each side actually had: what it started with, less what each stoppage took.
- **Target**, with S the first innings' score:
  - `R2 <= R1`: `floor(S * R2 / R1) + 1`;
  - `R2 > R1`: `floor(S + G * (R2 - R1)) + 1`, where G is a fitted average first innings score.
- **Abandoned chase.** With at least 5 overs (T20) or 20 (50 overs) faced, the side is compared with the par score:
  ahead wins, level ties, behind loses. With fewer, there's no result.
- **Wording.** "won by 12 runs (DLS method)"; a chase that passes its target still wins by wickets.

The ground and pitch are ignored, as in the real method.

## Changes

| Where | What |
|-------|------|
| `Match` | `isDecided` and `result` go by the revised target, not the two totals. New no result and abandoned outcomes. |
| `Innings` | A stoppage calls `cutShort` and `setRunsToWin`. Both are already saved. |
| Bowling allowance | A mid-innings cut can leave nobody able to finish. The allowance must be worked out so that the overs left can still be bowled, never two running. |
| `InningsCalculator` callers | `MatchService` and `FixtureSimulator` apply a stoppage after each over through one shared method. |
| `Verdict`, `Scoring` | `onRunRate` goes. Net run rate in a revised match credits the first side with target − 1 from the chasing side's overs. |
| Page | A rain break with overs lost and the new target; the par score during a chase under threat; no result and abandoned on the end page. |
| Computer | The batting, field and batting-order choosers already read `runsToWin` and `getMaxOvers`. Check `InningsPhase` behaves when the maximum drops mid-innings. |
| Cup | A washed-out played tie gets a second match on the reserve day, with the simulation's second weather draw, before any super over. `OwnFixture` has to allow for the second match. |
| Saved matches | No new fields expected. Old matches only have stoppages at 0, which still mean a delayed start. |

Friendlies keep only the delayed start: rain that ends a match is for league and cup fixtures.

## Steps

Each is a PR that leaves the app working.

1. `RainRule` and its calibration, used by nothing yet.
2. `Match` understands revised targets and unfinished limited-overs matches, including the bowling allowance.
3. Move the rain into `RainForecast` and `MatchWeather`, and switch the simulation to it. `Verdict.onRunRate` and
   `LimitedOversRain` go. Fixture results change here: rerun `PreHistoryCalibrationTest` and refit `ResultOdds` if
   needed.
4. Played fixtures: apply stoppages in `MatchService`, including "Play to end", and show them on the page.
5. The cup's reserve day for played ties.
6. Update `league.md` (rain, net run rate) and remove the item from `ideas.md`.

Until step 4, a played fixture draws the new stoppages but must ignore those after the start.

## Tests

- A seeded rain-hit fixture reaches the same overs, target and verdict through both paths, given the same balls.
- `RainRule`: no stoppage leaves the target at S + 1; fewer overs or more wickets lost never mean more resources.
- `InningsSimulatorDeterminismTest` is unaffected, as it plays in `Weather.NEUTRAL`.
