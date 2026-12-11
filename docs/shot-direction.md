# Shot direction

## What it was

`ShotDirection` made up where each ball went after the fact, to suit the result and the field, from the match, innings,
over and delivery numbers. The field's effect on the odds (`FieldOdds`) was averaged over where a ball's shots are
likely to go, so a fielder in a zone mattered to every ball a little rather than to the balls hit there.

## What it is

The engine decides where the batter hits each ball that lands, before the ball is decided, and keeps it.

1. **Aim.** `OverCalculator` asks `Strokeplay.aim` for a `Zone`, drawn from `ShotZones.shots` (line, length, hand,
   speed), after the ball is landed. It goes on the `Delivery` as `towards`.
2. **Odds.** `FieldOdds` judges the ring and deep fielders on that zone alone: a shot aimed at long on's zone is less
   likely to go for four, one aimed at an empty zone more. The close catchers are still judged on every zone, as edges
   go where they go. The standard field stays judged on every zone, so averaged over where shots are aimed the factors
   are exactly the unaimed ones (each is linear in a zone's share); a test pins that.
3. **Fielding.** A catch that isn't the keeper's, the bowler's or a close catcher's goes to a fielder in the zone, and
   so does a run out. If nobody stands there, the fielder is picked as without an aim.
4. **Placing.** Once the ball is decided, `Strokeplay.place` works out the `Shot` (angle, reach, in the air, the
   position it went to) from the result, the zone and the field: a four goes through the zone clear of anyone on the
   rope, a single to the zone's ring or deep fielder, a dot to its close or ring fielder, a catch to the catcher, an
   edge behind. A ball that went nowhere (left, missed, bowled, an appeal) is `Shot.NOWHERE`, so it can be told from
   one that wasn't modelled. It's saved with the ball (format 13).
5. **The page.** `ShotDirection` shows the saved shot. A ball saved before (or not landed) has none, so it's still made
   up, by drawing a zone from the delivery's numbers and placing it with the same `Strokeplay.place`.

## Randomness

`Strokeplay` draws from its own generator, as `Delivering` does: `ThreadLocalRandom` in the app, and in the
simulator's detailed mode one split off the form's after all the others, so theirs don't move. Nothing is drawn when
balls aren't landed, so the neutral mode, and `InningsSimulatorDeterminismTest`, are unchanged. The detailed mode's
determinism test was re-pinned: its odds and catchers now follow the aimed zone.

## Why not `simulate.des`

The discrete-event experiment isn't wired into the app or the simulator, and the aim needs to reach the odds, the
fielding and the saved ball, which all go through `OverCalculator`. Putting it there gets the same result for every
calculator without a second path. `BatterMeetsBallEvent` could later ask `Strokeplay` too.

## Still open

- Sixes go where the shot was aimed, by `ShotZones.shots`, so a six square of the wicket is as likely as any other
  shot there. `ShotZones.sixes` only weights the made-up shots of old saves. Making the share of sixes depend on the
  zone would need the calculator's six-or-four split to take a factor.
- A shot aimed at an empty zone that is caught goes to whichever fielder would have caught it without an aim, who may
  stand elsewhere. A run out by somebody not in the field (as when none was set) is placed in the zone, with no
  position.
- Only the attribute-based calculator uses the aim in its odds; the others ignore it, but their balls are still aimed,
  fielded and placed.
