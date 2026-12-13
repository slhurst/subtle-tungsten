# Ideas for a deeper simulation

Ideas not yet taken on. Each should keep `InningsSimulatorDeterminismTest` meaningful: a new random effect draws from
its own generator (as `Fielding` does), and a neutral setting draws exactly as before. Re-run `CalibrationReport` after
each, as getting set and fielding did, so totals stay realistic.

## Conditions

The four ideas below are now planned in `grounds.md`.

- **Grounds.** Each match draws its own `PitchType`. A ground could have a type of its own, and its boundary size could
  shift the share of 4s and 6s. A home side could get a small edge.
- **Non-round grounds.** `Ground` has only `boundaryMetres`, so the rope is a circle (`3d-moments.md`). A boundary per
  bearing would make short square boundaries and long straight ones matter to where a batter hits and where the field
  goes, and the 3D stage would draw the rope's real shape.
- **Preparing the pitch.** A career club could ask for the pitch it wants for a home match, with each ground leaning
  towards some types and features (`pitch-model.md`). Drawn with the form like `PitchPreparation`, never from the ball
  calculator's stream.
- **Groundsmen.** A club hires a groundsman, and a better one is more likely to produce the preparation asked for.
  Staff are already a cost in `league.md` ("Finances"), so this would give that money something to buy.

## Captaincy and tactics

- **More from field settings** (see `field-settings.md`):
  - **Placing named players.** Let the user choose who stands where, rather than the captain putting the best
    catchers close in and the quickest in the deep. Left out because it's a lot of clicking for little difference.
  - **Batters reading more of the field.** Batters now read catchers and men on the rope (`FieldReader`). They could
    also read the short-ball trap (ducking or hooking by their short-ball ability) and a packed off or leg side.

## Players

- **More detailed attributes.** A player is little more than batting, bowling, keeping and potential. Finer ones
  (against pace and spin, temperament, running between the wickets, fielding positions) would give the market, the
  team sheet and the ball calculators more to work with. It touches every calculator and the calibrations.
- **Coaches.** A career club hires coaches, and better ones lift form and help players reach their potential. Coaching
  is already a staff cost in `league.md` ("Finances"), with nothing yet for it to buy.

## Longer arcs

- **Series and seasons, and injuries.** Now planned as part of the League: see `league.md`.
- **Rain-revised targets.** Rain only delays the start of a limited-overs match, so both sides lose the same overs. With
  a revised target (DLS-style), it could also stop either innings part way through.
- **Weather follow-ups.** Check that the computer bowling first when dew is forecast doesn't skew win rates. Dew
  assumes a limited-overs match has exactly two innings, which a super over would break.
