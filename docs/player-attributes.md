# Plan: finer player attributes

## Goal

`ideas.md` describes a player as little more than batting, bowling, keeping and potential. That's no longer quite
true: a batter already has seam, spin, aggressive, defensive, running, power and short-ball abilities
(`BattingAttributes`), a bowler accuracy, movement and speed (`BowlingAttributes`), and a fielder catching, keeping
and speed (`FieldingAttributes`). The world generates them for specialists, `Development` moves them, the player card
shows them, and the attribute-based calculator, the captain and the batter's mind use them. A career also has a
derived temperament (`league.squad.Temperament`) for derbies.

What's still missing is what the idea names and those don't cover:

- **Temperament in the middle.** `Temperament` only weighs on a derby. Nothing makes one batter steadier than
  another under the ordinary pressure of a match: a run of dot balls, or the nineties.
- **Bowling's other skills.** Every bowler is as good at the death as with the new ball, and tires at the same rate.
- **Fielding positions.** A side's best catcher stands at slip and in the deep alike, and a fielder's arm is their
  speed: nobody is a slip specialist or has a weak throw.

So this adds five attributes, one rule for how each counts, and the decisions and pages that use them. Against pace
and spin are already covered by seam, spin and short-ball ability, and running between the wickets by running
ability, so they aren't added again; the team-sheet and market stages use them more.

## Principles

- **A rating equal to its headline changes nothing.** Each new attribute is on the same scale as an existing one,
  its *headline*, and only the gap between them counts, as with the existing traits. A player whose finer attributes
  all equal their headlines plays exactly as now, and the old constructors give such a player. So the change is opt-in
  per player, and `InningsSimulatorDeterminismTest` (whose teams are written out unrated) doesn't change; it's the
  guard that the neutral path stays exact through the engine stages. Generated players, men's and women's, do get
  gaps, close catching and throwing for everyone, so careers play differently once the engine stages land. Where a gap
  of zero would still put a multiplication on the path, the code leaves it out, as `BallOdds` does for nerves, so the
  floating-point sums stay the same.
- **Nothing is drawn from a match's streams, nor from the world's.** A generated player's finer attributes are
  derived from their id and their existing ratings by a generator seeded from the id, as `Temperament` and
  `PlayerValuation`'s wage spread are. The world generator draws exactly the numbers it draws now, so a career founded
  with a given seed has the same players with the same headline ratings, now with finer ones too.
- **Old saves and new players agree.** The same derivation fills in an old save's players when it's loaded, so a
  career saved before is as if it had been founded with them.
- **Mean gap zero.** Each gap is drawn symmetrically about zero, so a squad is on average as strong as before and the
  calibration should move little. Clamping to 0–100 biases it a little for the best and the worst, so it's checked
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
their finer ratings at their headline, as now.

### Composure

`composure` is a batter's temperament: how much the pressure of a match tells on them. It scales the parts of the
wicket chance that pressure adds: the dot balls beyond the format's usual run and a big occasion's nerves
(`BallOdds.underPressure`), and the extra risk in the nineties (`BallOdds.whenFaced`). Each is multiplied by
`clamp(1 - gap / COMPOSURE_POINTS, 0, 2)`: linear in the gap, so a batter `COMPOSURE_POINTS` above their overall
rating feels none of it, and as far below feels it twice over (`BallOdds.calm`). The settled partnership's relief and the neutral factor
are left alone, so a composed batter isn't simply a better one. `COMPOSURE_POINTS` is 20, beyond the widest gap a
career's batters are given (12), so none is at either end. Both calculators that use `BallOdds` apply it, the
probability-based one included, as it's the only batting trait that doesn't need the attribute-based edge.

It builds on `Temperament`, rather than duplicating it. `Temperament.susceptibility` is half a player's nature, a
number uniform on [0, 1) derived from their id, and half their age. A rated batter's composure is derived from that
same nature alone (not their age), so the player
who feels a derby is the one who feels a run of dot balls. `Temperament` keeps deriving its nature as now, so derby
nerves don't change.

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
close positions by it, and the others by `fielding` and `speed` as now. It picks the close catchers from a side already
in catching order, the better between equals the one earlier in it, so a side whose close catching is all its catching
is placed exactly as before. Without a field set, nobody is known to be close, so it doesn't count.

### Throwing

`throwing` is a fielder's arm. Its gap from their speed, averaged over the fielders who aren't the keeper or the
bowler, is the side's arm for an over (`OverCalculator.arm`): a new component on `Delivery`, worked out from the
conditions' bowling side as the keeper's keeping is, and zero for a side whose throwing all equals its speed. The
attribute-based calculator takes it, point for point, off the batters' running gap (`BallOdds.running` and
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

The static squads (`teams.sql`) get nullable columns, null meaning the headline, as for running and accuracy. They're
left unrated in the first stage, and rated from reputation in the engine stages, where the calibration report reads
them; the determinism and calibration tests use their own unrated teams, so neither moves.

## Growth and decline

`Development.winter` moves each new attribute with its headline's change, as it moves the existing traits, so a gap
lasts a career: composure and close catching with batting and fielding, stamina and death with bowling, throwing with
speed (which `Development` only ever lowers, so both only fall, as an arm goes with age). Each moves by exactly its headline's change, so the gap stays as it
was drawn, bounded by its spread, until a rating reaches 0 or 100 and is clamped; and a player's other traits move
together in the same way, so whether they'd count as rated doesn't drift either. A coach's growth reaches them through their headline's change,
and an academy's youngsters come from `PlayerGenerator`.

## Saves

- **Careers.** `CareerMapper` gets format 8, with a step in `decode` that finds each player in the JSON and fills in
  their finer attributes from `FinerAttributes`, from their id and their saved ratings. A fixture of a version 7 save
  checks it. Nothing is drawn from any of the career's generators. Unlike a match in progress, an old career's
  players do get finer attributes of their own, so once the engine stages land an old career plays with them, just
  as a newly founded one does.
- **Matches.** `MatchMapper` gets format 18. A match saved before reads its players with their finer attributes at
  their headlines, as nobody then had any, so a match in progress plays on as it would have. In a career saved
  before, that match is the one exception: its players are at their headlines for the rest of it, and from the next
  fixture they play by the ratings the career gives them.
- **The static database** is regenerated by every build, so its columns need no step.

## Decisions and pages

- **Bowling changes.** `BasedOnPreviousSpellBowlerChooser.deathPreference` credits a bowler with what their death
  bowling is worth in the death overs of a match, beside its credit for a spinner in the middle overs, so the
  computer's captain brings its death bowlers on at the end. It doesn't hold them back earlier: a limited-overs
  bowler's quota already spreads the overs about. Stamina lets a bowler's spell run
  on before `Workload` makes them the worse choice, with no rule of its own.
- **The field.** `FieldPlacement` puts the best close catchers close in (above).
- **Selection.** `SquadSelector` weighs a bowler's death rating into their score for a T20 and a 50-over match, by the
  death overs' share of the innings (a fifth), and a quarter of their stamina's gap for a four-day one, as it weighs a
  batter's aggression and defence. The market's valuation
  (`PlayerValuation`) and the computer clubs' spending (`league.finance`, being reworked alongside this) are left alone: a player's value stays their headline ability.
- **Pages.** The player card shows the new ratings beside the old, and the market's search can be put in order of
  any of them (`UserMarket.Order`), which then shows that rating in a column of its own. It doesn't filter on them:
  a club looking for a death bowler orders by death bowling within the bowlers it would otherwise find, and five more
  minimums would crowd a search form that already has four.

## Calibration

The determinism test and the men's and women's calibration tests play unrated teams, so the stages must leave them
alone; that they do is the check that the neutral path is exact. (Since the stages, the women's calibration test holds
its targets on the rated static squads, as the report does, and only its moments test still plays the unrated XIs.) What the attributes do to cricket is checked where
they're rated:

- `InningsSimulatorRunner`'s calibration report, for the men and with `--women`, once the static squads are rated.
- `RainRuleCalibrationTest`, which plays generated sides and so sees the new gaps; its constants are refitted if it
  fails.
- `EconomyRunner` (a CPU-hour, in the background), whose points shares, titles and movement show whether the gaps
  have made careers more or less predictable.

Each engine stage reports these numbers in its PR.

## Stages

Each is one pull request that builds green on its own.

1. **This plan.**
2. **The attributes, saved and generated, with no effect on play.** The five components and constructors that default
   them to their headlines; the nullable columns and `TeamRepository`; `FinerAttributes` and `PlayerGenerator`;
   `Development`; the career and match format steps with old-save fixtures; the player card. It has no effect on
   play only because nothing reads the attributes yet. Its tests: that `FinerAttributes` gives a player the same
   whatever order players are made in and however often it's asked, that the gaps average out at nothing, that the
   old constructors give each at its headline, and that saves of the previous formats read as described.
3. **Batting and bowling in the engine.** Composure in `BallOdds`, death in the attribute-based calculator, stamina in
   `Workload`; the static squads rated for them; the bowler chooser and `SquadSelector`. Calibration and economy runs.
4. **Fielding in the engine.** Close catching in `Fielding` and `FieldPlacement`, the side's arm on `Conditions` and
   `Delivery` and in `BallOdds`; the static squads rated for them. Calibration and economy runs.
5. **The market.** Ordering the market's search by the new ratings.

## Status

Stages 2 to 4 are done: the attributes are generated, saved and shown, and all five play. Rating the static squads for
composure, stamina and death bowling moved the men's calibration report by at most 1.5% on any format's runs per
innings or balls per wicket, and rating them for close catching and throwing by at most 1.3% more, all within range;
the women's moved by as little (its 50-over and T20 misses were there before, and were retuned since: see
`docs/womens-cricket.md`, "What the engine plays"). `RainRuleCalibrationTest` still passes
without refitting. With 8 careers of 20 seasons, `EconomyRunner` passes every check before and after each stage.

Stage 5 is done too: the market's search can be put in order of any of the five. The plan is complete.
