# Ideas for a deeper simulation

Ideas not yet taken on. Each should keep `InningsSimulatorDeterminismTest` meaningful: a new random effect draws from
its own generator (as `Fielding` does), and a neutral setting draws exactly as before. Re-run `CalibrationReport` after
each, as getting set and fielding did, so totals stay realistic.

## Captaincy and tactics

- **More from field settings** (see `field-settings.md`):
  - **Placing named players.** Let the user choose who stands where, rather than the captain putting the best
    catchers close in and the quickest in the deep. Left out because it's a lot of clicking for little difference.

## Players

- **More detailed attributes.** A player is little more than batting, bowling, keeping and potential. Finer ones
  (against pace and spin, temperament, running between the wickets, fielding positions) would give the market, the
  team sheet and the ball calculators more to work with. It touches every calculator and the calibrations.

## Longer arcs

- **Series and seasons, and injuries.** Now planned as part of the League: see `league.md`.
