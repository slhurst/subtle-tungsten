# Ideas for a deeper simulation

Ideas not yet taken on. Each should keep `InningsSimulatorDeterminismTest` meaningful: a new random effect draws from
its own generator (as `Fielding` does), and a neutral setting draws exactly as before. Re-run `CalibrationReport` after
each, as getting set and fielding did, so totals stay realistic.

## Conditions

- **Grounds and pitch types.** `PitchAttributes` always runs from `FRESH` to `WORN`. A ground could set where it starts
  and ends (a green seamer, a subcontinent dustbowl, a flat road), and its boundary size could shift the share of 4s and
  6s. A home side could get a small edge. Mostly data, as the pitch curve already exists.

## Players

- **Bowling attributes.** The note on `BowlingAttributes` lists them: accuracy (which could replace the style-wide
  `wayward` for wides and no-balls, and feed dot-ball pressure), swing and turn. A pace bowler and a line-and-length
  bowler would then succeed differently.
- **Batter traits.** Running between the wickets (twos and run outs), strike rotation against boundary hitting, and
  weakness against the short ball, so players with similar overall ratings play differently.

## Captaincy and tactics

- **Field settings.** An attacking, balanced or defensive field for the bowling side, mirroring batting aggression:
  attacking fields bring more catches and more boundaries, defensive ones fewer wickets and more singles.
- **A smarter computer captain.** Promoting a hitter when runs are needed quickly, a nightwatchman before stumps,
  choosing when to take the new ball, declaring by the time left (extend `DeclarationRule`), and picking bowlers to suit
  the conditions.
- **Reviews (DRS).** A limited number of reviews per side for LBWs and catches behind, with umpiring errors drawn
  separately. It adds drama and a decision for the user.

## Longer arcs

- **Series and seasons.** Form carried from match to match, fast bowlers' workload carried too (so they're rested and
  rotated), career statistics, and choosing the squad between matches.
- **Injuries.** Rare, more likely for tired quick bowlers (`Workload` already measures it), and leaving the side a
  bowler short.
- **Shot direction for real.** `ShotDirection` is made up to suit the result. Modelling it from the bowler's line, the
  batter's hand and the field would make the picture of the ground mean something, and would underpin field settings.
  The `simulate.des` experiment is a natural home for it.
- **Rain and bad light.** `Weather` (skies and dew) changes how the ball behaves but never stops play. Rain or bad
  light could cost overs, making a multi-day draw likelier, and shorten a limited-overs match.
- **Rain-revised targets.** Once weather can cost a limited-overs match overs, revise the target (DLS-style).
- **Weather follow-ups.** Check that the computer bowling first when dew is forecast doesn't skew win rates. Dew
  assumes a limited-overs match has exactly two innings, which a super over would break.
