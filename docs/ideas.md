# Ideas for a deeper simulation

Ideas not yet taken on. Each should keep `InningsSimulatorDeterminismTest` meaningful: a new random effect draws from
its own generator (as `Fielding` does), and a neutral setting draws exactly as before. Re-run `CalibrationReport` after
each, as getting set and fielding did, so totals stay realistic.

## Conditions

- **Grounds.** Each match draws its own `PitchType`. A ground could have a type of its own, and its boundary size could
  shift the share of 4s and 6s. A home side could get a small edge.

## Captaincy and tactics

- **Field settings.** An attacking, balanced or defensive field for the bowling side, mirroring batting aggression:
  attacking fields bring more catches and more boundaries, defensive ones fewer wickets and more singles. Once fields
  are set, these could follow:
  - **Batters reading the field.** A batter's mind weighs the field: attacking a spread field, working singles
    against a ring, defending against a ring of catchers. Through `PlayerMind`, once fields are calibrated.
  - **Placing named players.** Let the user choose who stands where, rather than the captain putting the best
    catchers close in and the quickest in the deep. Left out because it's a lot of clicking for little difference.

## Longer arcs

- **Series and seasons.** Form carried from match to match, fast bowlers' workload carried too (so they're rested and
  rotated), career statistics, and choosing the squad between matches.
- **Injuries.** Rare, more likely for tired quick bowlers (`Workload` already measures it), and leaving the side a
  bowler short.
- **Shot direction for real.** `ShotDirection` is made up to suit the result, though weighted by the line, length and
  batter's hand when a ball has a trajectory. Modelling it in the engine, with the field, would make the picture of the
  ground mean something, and would underpin field settings. The `simulate.des` experiment is a natural home for it.
- **Rain-revised targets.** Rain only delays the start of a limited-overs match, so both sides lose the same overs. With
  a revised target (DLS-style), it could also stop either innings part way through.
- **Weather follow-ups.** Check that the computer bowling first when dew is forecast doesn't skew win rates. Dew
  assumes a limited-overs match has exactly two innings, which a super over would break.
