# Finer player attributes

## Overview

Beyond the headline ratings, a batter has seam, spin, aggressive, defensive, running, power and short-ball abilities
(`BattingAttributes`), a bowler accuracy, movement and speed (`BowlingAttributes`), and a fielder catching, keeping and
speed (`FieldingAttributes`). Five finer attributes sit on top: composure, stamina, death bowling, close catching and
throwing. Against pace and spin are covered by seam, spin and short-ball ability, and running between the wickets by
running ability.

## Principles

- **A rating equal to its headline changes nothing.** Each new attribute is on the same scale as an existing one,
  its *headline*, and only the gap between them counts, as with the existing traits. A player whose finer attributes
  all equal their headlines plays by their headlines alone, and the shorter constructors give such a player. So the attributes are opt-in
  per player, and `InningsSimulatorDeterminismTest`, whose teams are written out unrated, guards the neutral path.
  Generated players, men's and women's, get gaps, close catching and throwing for everyone. Where a gap of zero would
  still put a multiplication on the path, the code leaves it out, as `PressureOdds` does for nerves, so the floating-point
  sums stay the same.
- **Nothing is drawn from a match's streams, nor from the world's.** A generated player's finer attributes are
  derived from their id and their existing ratings by a generator seeded from the id, as `Temperament` and
  `PlayerValuation`'s wage spread are. The world generator draws nothing for them.
- **Old saves and new players agree.** The same derivation fills in the players of a save without finer attributes.
- **Mean gap zero.** Each gap is drawn symmetrically about zero, so a squad is on average no stronger or weaker for them, and they
  move calibration little. Clamping to 0–100 biases it a little for the best and the worst, so it's checked
  rather than assumed (see Calibration).

## The attributes

| Attribute       | On          | Headline                  | Who has a gap                     | What it does                                  |
|-----------------|-------------|---------------------------|-----------------------------------|-----------------------------------------------|
| `composure`     | batting     | `overallRating`           | batters whose traits are rated    | how much pressure and the nineties tell       |
| `stamina`       | bowling     | `overallRating`           | bowlers whose traits are rated    | how quickly they tire                         |
| `death`         | bowling     | `overallRating`           | bowlers whose traits are rated    | their rating in the death overs               |
| `closeCatching` | fielding    | `fielding`                | everyone                          | catching in a close position                  |
| `throwing`      | fielding    | `speed`                   | everyone                          | run outs and the second run                   |

*Whose traits are rated* is the rule the world already follows: only players picked to bat have specific batting
abilities, and only those picked to bowl have accuracy and movement of their own. A batter's traits are rated if any
differs from their overall rating, and a bowler's if accuracy or movement does. The tail and the part-timers keep all
their finer ratings at their headline.

### Composure

`composure` is a batter's temperament: how much the pressure of a match tells on them. It scales the parts of the
wicket chance that pressure adds: the dot balls beyond the format's usual run and a big occasion's nerves
(`PressureOdds.underPressure`), and the extra risk in the nineties (`Temperament.whenFaced`). Each is multiplied by
`clamp(1 - gap / COMPOSURE_POINTS, 0, 2)`: linear in the gap, so a batter `COMPOSURE_POINTS` above their overall
rating feels none of it, and as far below feels it twice over (`Temperament.calm`). The settled partnership's relief and the neutral factor
are left alone, so a composed batter isn't simply a better one. `COMPOSURE_POINTS` is 20, beyond the widest gap a
career's batters are given (12), so none is at either end. Both calculators that use `BallOdds` apply it, the
probability-based one included, as it's the only batting trait that doesn't need the attribute-based edge.

It builds on `Temperament`, rather than duplicating it. `Temperament.susceptibility` is half a player's nature, a
number uniform on [0, 1) derived from their id, and half their age. A rated batter's composure is derived from that
same nature alone (not their age), so the player
who feels a derby is the one who feels a run of dot balls. `Temperament` derives its nature itself, so derby nerves
don't depend on composure.

### Stamina

`stamina` scales the tiredness a bowler builds in a spell (`Workload`) by `clamp(1 - gap / STAMINA_POINTS, 0.5,
1.5)`: `STAMINA_POINTS` (32) above their overall rating and they tire half as fast, as far below and half as fast again.
It scales the effort of each over, so the spell and the day's workload alike, and recovery is left alone.
`Workload.Following`, which the simulators use, works from the same effort, so it still gives exactly what
`Workload.of` gives.

### Death

`death` is a bowler's skill at the end of a limited-overs innings: yorkers, slower balls, holding their nerve. In
`InningsPhase.DEATH_OVERS` the attribute-based calculator adds `DEATH_WEIGHT` of the gap between it and their overall
rating to their bowling rating, as it adds the weather (`deathRating`; `DEATH_WEIGHT` is a half, as for accuracy and
movement). In any other phase it counts for nothing.

### Close catching

`closeCatching` is the catching of a slip, a gully or a short leg. `Fielding` uses it for the miss chance of a catch to
a fielder in a `Depth.CLOSE` position, and `fielding` for the rest (`Fielding.catching`); `FieldPlacement` fills the
close positions by it, and the others by `fielding` and `speed`. It picks the close catchers from a side already
in catching order, the better between equals the one earlier in it, so a side whose close catching is all its catching
is placed by catching alone. Without a field set, nobody is known to be close, so it doesn't count.

### Throwing

`throwing` is a fielder's arm. Its gap from their speed, averaged over the fielders who aren't the keeper or the
bowler, is the side's arm for an over (`OverCalculator.arm`): a new component on `Delivery`, worked out from the
conditions' bowling side as the keeper's keeping is, and zero for a side whose throwing all equals its speed. The
attribute-based calculator takes it, point for point, off the batters' running gap (`Running.running` and
`runOutRisk`), so a strong-armed side turns fewer singles into twos and runs more batters out. Who makes a run out is
still chosen by speed.

## Generation

`league.world` gets a `FinerAttributes` rule: given a `LeaguePlayer`, it returns the player with their finer
attributes, from a `SplittableRandom` seeded by their id and a salt of its own.

- Composure: the overall rating plus `(1 - 2 * nature) * COMPOSURE_SPREAD`, rounded, where `nature` is
  `Temperament`'s, uniform on [0, 1); so the gap is uniform within the spread.
- Stamina, death, close catching and throwing: the headline plus a Gaussian gap, rounded, each with its own spread.
- Every rating is clamped to 0–100, the range `Development` keeps ratings in.

A player is derived once: when generated, or when an old save is loaded, from the ratings saved then, so an old
player's gaps are measured from the ratings they've grown or faded to by that save. They aren't
derived again, so whether a player counts as rated is only decided at that moment. The finer attributes are saved from
then on.

`PlayerGenerator.generate` passes every player it makes through it, which covers a squad's players, youth intakes,
academies and free agents. Women are derived exactly as men are, since their ratings are measured against their own
game.

The static squads (`teams.sql`) have nullable columns, null meaning the headline, as for running and accuracy. They're
rated from reputation, and the calibration report reads them; the determinism and calibration tests use their own
unrated teams.

## Growth and decline

`Development.winter` moves each new attribute with its headline's change, as it moves the existing traits, so a gap
lasts a career: composure and close catching with batting and fielding, stamina and death with bowling, throwing with
speed (which `Development` only ever lowers, so both only fall, as an arm goes with age). Each moves by exactly its headline's change, so the gap stays as it
was drawn, bounded by its spread, until a rating reaches 0 or 100 and is clamped; and a player's other traits move
together in the same way, so whether they'd count as rated doesn't drift either. A coach's growth reaches them through their headline's change,
and an academy's youngsters come from `PlayerGenerator`.

## Saves

- **Careers.** A save older than `CareerMapper` format 8 has each player's finer attributes filled in from
  `FinerAttributes`, from their id and their saved ratings. Nothing is drawn from any of the career's generators.
- **Matches.** A match saved before `MatchMapper` format 18 reads its players with their finer attributes at their
  headlines, so it plays on unchanged. In a career, its players have their own ratings from the next fixture.
- **The static database** is regenerated by every build, so its columns need no step.

## Decisions and pages

- **Bowling changes.** `BasedOnPreviousSpellBowlerChooser.deathPreference` credits a bowler with what their death
  bowling is worth in the death overs of a match, beside its credit for a spinner in the middle overs, so the
  computer's captain brings its death bowlers on at the end. It doesn't hold them back earlier: a limited-overs
  bowler's quota already spreads the overs about. Stamina lets a bowler's spell run on before `Workload` makes them
  the worse choice, with no rule of its own.
- **The field.** `FieldPlacement` puts the best close catchers close in (above).
- **Selection.** `SquadSelector` weighs a bowler's death rating into their score for a T20 and a 50-over match, by the
  death overs' share of the innings (a fifth), and a quarter of their stamina's gap for a four-day one, as it weighs a
  batter's aggression and defence.
- **The market.** `PlayerValuation` and the computer clubs' spending ignore the finer attributes: a player's value is
  their headline ability. The market's search can be put in order of any of them (`UserMarket.Order`), which then
  shows that rating in a column of its own. It doesn't filter on them: a club looking for a death bowler orders by
  death bowling within the bowlers it would otherwise find, and five more minimums would crowd a search form that has
  four.
- **Pages.** The player card shows these ratings beside the headline ones.

## Calibration

The determinism test and the men's calibration test play unrated teams, which checks that the neutral path is exact.
The women's calibration test holds its targets on the rated static squads, as the report does; only its moments test
plays unrated XIs. What the attributes do to cricket is checked where they're rated:

- `InningsSimulatorRunner`'s calibration report, for the men and with `--women`;
- `RainRuleCalibrationTest`, which plays generated sides and so sees the gaps; its constants are refitted if it fails;
- `EconomyRunner` (a CPU-hour, in the background), whose points shares, titles and movement show whether the gaps
  make careers more or less predictable.
