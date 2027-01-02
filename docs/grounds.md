# Grounds that play differently

## Overview

A ground has a pitch leaning and a rope with its own shape, and both matter:

- the boundary's size shifts the share of 4s and 6s, and how many catches are taken in the deep;
- the rope has a distance on each bearing, so short square boundaries and long straight ones matter to where a batter
  hits and where the field goes;
- the home side gets a small edge;
- a club asks for the pitch it wants for a home match;
- a named head groundsperson, hired like a player, decides how often that happens;
- a groundstaff budget line decides how reliably the pitch behaves and how quickly play restarts after rain;
- pitch inspections stop the pitches a club asks for from being a free advantage.

The ground is saved with the match, so a highlights reel watched later has the right rope, and a match outside a
career can be played at any club's ground.

## Principles

- **A neutral ground changes nothing.** `MatchGround.NEUTRAL` is a round ground of the reference size with no home
  side, which leaves the odds alone, so `InningsSimulatorDeterminismTest` holds. The simulator's neutral mode plays
  there, and so does a match outside a career unless the user picks a ground.
- **No new draws on the ball calculator's stream.** The ground scales thresholds that are already drawn against, as the
  field does (`Approach.boundaryFactor`). Where a ground adds chance, such as whether the preparation asked for comes
  off, it comes from the form's pitch generator. A fixture that asks for nothing draws as if pitches couldn't be asked
  for.
- **Effects relative to a reference.** As the field is judged against the phase's standard field, a ground is judged
  against the reference ground: the median boundary, about 68 m. So the average ground leaves `CalibrationReport`'s
  figures where they are.
- **Saved, not looked up.** The ground goes on the `Match` when the match is made, beside the weather and the pitch.
- **The computer plays by the same rules.** Computer clubs ask for pitches, hire groundspeople, pay groundstaff and are
  inspected, by rule.

## Design

### Model

- **`Boundary`** (`model.ground`, api module): the rope's distance in metres on each of 16 bearings, measured from
  the middle of the pitch and interpolated between them. `Boundary.circular` tells a round rope, whose distances are
  exact. Bearings are the 3D contract's, with 0 straight beyond end `A`.
- **`MatchGround`** is on `Match`, beside `surface`: its boundary and home side. `MatchGround.NEUTRAL` is the reference
  circle with no home side. A cup final is at the headquarters ground, which has no home side.
- **`Ground`** has a `Boundary`. `clubs.sql` gives each ground three numbers: straight, square and an offset (how far
  the square boundary on one side is shorter than on the other), which `Boundary.shaped` turns into the 16 radii, so
  the static data stays readable. A generated amateur ground is a small circle drawn from the cup's own generator.

### The boundary in the odds

`GroundEffect` and `GroundOdds` turn the rope's distance in the direction the shot is aimed (the `Delivery`'s
`towards` zone, or where shots and sixes usually go for a ball that isn't aimed) into three factors on the reference
ground:

- a boundary factor that scales 4s and 6s together;
- a six factor that moves the split between them;
- a deep-catch factor that scales the chance of being caught in the deep.

A short boundary lifts the first two and lowers the third. A long one turns sixes into fours, boundaries into twos and
threes, and mis-hits that would have cleared the rope into catches. At 62 m there are about a third more sixes than at
68 m, and at 74 m nearly a third fewer, with catches in the deep about a fifth fewer and 13–15% more.

- **Which catches.** Only catches in the deep change. Edges to the keeper and slips, close catches and caught and
  bowled don't depend on the rope. A zone with no deep fielder gets no deep-catch factor.
- **Who takes it.** `Fielding` shares out catches by the same `CatchingWeights` as the odds, so it scales the deep
  fielders' weights by the ground.
- **No draws.** A six factor redraws the line between sixes and fours from the same draw, and a factor below 1 compares
  the same single draw with `usual × factor`, so a factor of exactly 1 changes nothing.
- **Where it goes.** `Delivery` and `OverCalculator.Conditions` each have a `ground` component. Every calculator
  multiplies it in where it multiplies in the field's boundary factor; the probability-based one takes it relative to
  the reference ground, as it does the field (`FieldOdds.relative`).
- **Placing the shot.** A shot's reach is a share of the way to the rope, which the 3D measures to the real rope
  (`Outfield`), so a six on a short square boundary lands in the stand.
- **The wind.** What it adds to or takes off a hit's carry counts as metres of rope for sixes and deep catches
  (`wind.md`).
- **The captain.** `FieldChooser` moves a deep fielder across to an uncovered short side
  (`towardsTheShortSide`), as a tie-break inside a preset.

### Home advantage

- **Knowing the pitch.** At its own ground a side's bowlers know the pitch's hidden patches from the first ball, and a
  visiting captain winning the toss can tell only a green seamer from a balanced pitch.
- **Familiarity.** The minds add a small rating edge to the home side's bowling and take it off the visitors'
  (`MatchMinds.homeEdge`: 0.6 points in a long match, 1.2 in a 50-over match and 1.0 in a T20, as a point counts for
  more balls in a long match).
- **Calibration.** Over 1,500 four-day and 4,500 of each short format between equal sides, home sides win 52.7%, 53.5%
  and 53.1% of decided matches; the patches and the toss alone are worth about half a point. `ResultOdds` gives the
  home side 53% as well, and nothing at a neutral venue.

### Asking for a pitch

- **`PitchRequest`**: `AS_IT_COMES`, or a `PitchType`. A club has a standing request for each format, and can set a
  different one for a single home fixture.
- **The user** sets them on the stadium page (standing requests) and on the fixture list (a single home fixture,
  before its week is played). Asking never stops Continue.
- **The computer** asks by rule (`PitchRequestRule`), from the two attacks: a dustbowl when its spinners are clearly
  better than the visitors', a green seamer for its seamers, and a road for a T20 when the crowd is the priority. It
  asks for nothing when nothing stands out.
- **Preparing it.** `PitchPreparation.draw(leaning, request, groundsperson, keeping, random)` gives the type asked for
  with a chance that rises with the head groundsperson's skill, their specialism and the ground's leaning, and
  otherwise the leaning or a drawn type. In a career the time of year moves those chances (`docs/time-of-year.md`).

### Pitch inspections

Without a cost, every club would ask for a dustbowl or a green seamer against weaker visitors. County cricket's answer
is the pitch inspection.

- **When.** After each week, `PitchInspector` looks at the league fixtures played on a pitch that isn't balanced: a
  four-day match won inside two days, or a limited-overs first innings bowled out cheaply (150 in one-day cricket, 100
  in a T20).
- **The decision**, with no draw: 8 points off the home club in a four-day match and 2 in a limited-overs one, doubled
  for a second offence in a season, unless the League has changed it (`docs/rule-changes.md`). It goes in the news and the table's deduction column.
- **The computer** asks for nothing extreme for the rest of a season in which it has been marked down.

In eight weeks of real cricket the computer asked for a pitch at 45% of league fixtures, and the inspector marked six
of them down, all limited-overs. No four-day match was won inside two days, so the four-day trigger may need loosening.

### The head groundsperson and the groundstaff

The head groundsperson decides how well a request is carried out, which is a craft. The groundstaff budget pays for the
people, covers and machinery, which decide how reliably the pitch behaves and how fast the ground recovers from rain.

**The head groundsperson** (`Groundsperson`, kept in the career's `Groundstaff.EXTENSION` slot):

- **Who they are.** A name, an age, a skill from 1 to 100, and a specialism: one `PitchType` they prepare best, or
  none. Each club has one.
- **Contracts.** A wage and a length, paid weekly on its own ledger line. Wages scale with skill and division.
- **Hiring.** Staff aren't bound by the transfer windows, so a club can hire from the pool of free groundspeople in any
  week, on the stadium page, and must have one. Releasing one pays half the remaining wages. A groundsperson refuses a
  wage below what their skill earns in that tier.
- **Over a career.** Skill rises a little each winter until about 50, then falls, and they retire in their sixties.
  Each winter brings a few new ones into the pool.
- **The computer** fills a vacancy at once with the best it can afford, preferring a specialist in its ground's
  leaning. It replaces one only when a vacancy forces it, so the pool holds good free agents for the user.
- **Records** count the pitches each prepared and the requests that came off.

**The groundstaff budget** (`StaffBudget.groundStaff`, the `GROUND_STAFF` ledger line):

- The League pays every club its division's standard as a grounds grant (`GROUNDS_GRANT`), so the standard costs
  nothing net.
- **Reliability** (`Groundkeeping`) is the spending against the standard. Away from it, one draw settles whether a pitch
  gains a crack or patch (below) or loses a feature (above) before any are drawn. A smoothed-away feature is a crack if
  there is one, then a low patch, and a high spot only on a pitch with nothing else. The pitch's wear has no
  randomness to tighten, so its reliability comes through those features.
- **Rain.** Stoppages are 30% shorter at twice the standard, and longer below it, with nothing drawn.
- **The staff page** (`StaffService`, `/career/staff`, under the club's tabs) is where the user sets the staff
  lines, each up to twice the division's standard and in all within the standard plus what's left of the board's wage
  budget. A line keeps its share of the standard when the club goes up or down. A club the user has left goes back to
  the standard. The computer keeps the standard, raised with a surplus (`league.md`, "Spending a surplus"). Coaches are
  hired there too (`league.md`, "Coaches").

### Standalone matches

A match outside a career can be played at any club's ground, chosen on the match form (`StandaloneGrounds`, `Venue`),
or at the neutral ground, which is the default. The pitch is drawn from the ground's leaning; the neutral ground draws
from no leaning. There's no home side. The 3D gets the ground's rope and stands, half full of a neutral crowd. A day-night match
(`docs/day-night.md`) can be at any of them, as a ground without floodlights has some brought in.

### The pages

- The stadium page gives the ground's rope straight and square, the pitches it leans to, the head groundsperson and the
  standing requests.
- The conditions panel names the ground and gives its size and shape, with the short square boundary for the batter
  facing from this end (`GroundCondition`).
- Commentary says when a six clears a rope 5 m or more shorter than the ground's average, or carries one as much longer
  (`Commentator.rope`).
- The 3D draws the rope's shape and sets each stand behind it (`MomentGround.boundary`).

### Saving

- **Matches** save their `MatchGround`: its name, the 16 radii (so shapes need no new format) and its home side. A
  save without one loads at `MatchGround.NEUTRAL` (`MatchMapper.WITHOUT_GROUND`). When the career no longer knows a
  match, as with a reel watched after its week, the 3D gets the match's own rope (`Occasion.plain`), but not its
  stands, crowd or stakes, because only the career has those.
- **Careers.** The `Boundary` is static data and isn't saved. Requests, inspection records, staff budgets, the
  groundspeople (pool and contracts) and their records are saved. A career without groundspeople is given them as it
  loads, one without groundstaff budgets spends the standard, and one without shaped grounds keeps its grounds round.

## Possible additions

- A drawn plan of the ground on the stadium page, with its radii.
- A record on the stadium page of the ground's pitches and the results on them.
- Poaching an employed groundsperson from another club, with compensation as managers have
  (`JobMarket.compensation`).
- The computer spending more on groundstaff when it asks for pitches often.

## Alternatives dismissed

- **Letting the visitors bowl first without a toss.** Inspections are the check on prepared pitches.
- **A home side in standalone matches.** Neither national team plays at a club's ground.
