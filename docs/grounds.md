# Plan: grounds that play differently

## Goal

A career's ground already has a pitch leaning (`Ground.pitchLeaning`, which `PitchPreparation` follows 60% of the
time) and a boundary (`Ground.boundaryMetres`, 60 to 76 m in `clubs.sql`). Only the 3D stage uses the boundary. On
the scorecard a 60 m ground plays exactly like a 76 m one, the rope is a circle, and home and away sides are alike.

This plan takes on the "Conditions" ideas in `ideas.md`:

- the boundary's size shifts the share of 4s and 6s, and how many catches are taken in the deep;
- the rope has a distance on each bearing, so short square boundaries and long straight ones matter to where a batter
  hits and where the field goes;
- the home side gets a small edge;
- a club asks for the pitch it wants for a home match;
- a named head groundsperson, hired like a player, decides how often that happens;
- a groundstaff budget line decides how reliably the pitch wears as its type should and how quickly play restarts
  after rain.

It also adds a few improvements that sit next to these:

- the ground is saved with the match, so a highlights reel watched later is at the right ground;
- a match outside a career can be played at any club's ground;
- the six share depends on where a shot is aimed (`shot-direction.md`, "Still open");
- pitch inspections, which stop the pitches a club asks for from becoming a free advantage;
- a staff page where the user sets staff spending.

## Status

Step 1 is done. Every match keeps its ground (`Match.ground`, a `MatchGround`), and a career's fixtures are played
at the home club's ground, or at headquarters for a neutral venue. The ground doesn't yet change how anything plays.
The ground is saved in format 15, and format 14 matches still load, at the neutral ground. When the career no longer
knows a match, as with a reel watched after its week, the 3D gets the match's own rope (`Occasion.plain`), but not
its stands, crowd or stakes, because only the career has those.

Step 2 is done. The rope's distance changes the odds in every calculator (`GroundEffect`, `GroundOdds`): at 62 m
there are about a third more sixes than at 68 m, and at 74 m nearly a third fewer, with catches in the deep about a
fifth fewer and 13–15% more. `Fielding` does change after all: it shares out catches by the same `CatchingWeights` as
the odds, so it can scale the deep fielders' weights by the ground, or the catches the odds add would go to anyone.
The simulator's detailed mode plays at round grounds from 60 m to 76 m.

Step 3 is done. Each ground in `clubs.sql` has straight, square and offset distances, which `Boundary.shaped` turns
into the 16 radii, and `GroundEffect` knows the end the over is bowled towards, so the odds use the rope where a shot
is aimed (or, unaimed, where shots and sixes usually go) and each deep fielder's catches the rope in their zone. The
computer's captain moves a deep fielder across to an uncovered short side (`FieldChooser.towardsTheShortSide`). A
shot's reach stays a share of the way to the rope, which the 3D now measures to the real rope (`Outfield`), so a six
always lands past it; the page draws the rope's shape and sets each stand behind it (`MomentGround.boundary`). Careers
saved before (format 4) keep their grounds round, as they were played. Recalibrated with shaped grounds in the
detailed mode, the figures stay within a run or two of step 2's.

Step 4 is done. At its own ground a side's bowlers know the pitch's hidden patches from the first ball, a visiting
captain winning the toss can tell only a green seamer from a balanced pitch, and the minds take a small edge off the
visitors' bowling and add it to the home side's (`MatchMinds.homeEdge`: 0.6 rating points in a long match, 1.2 in a
50-over match and 1.0 in a T20, as a point counts for more balls in a long match). Over 1,500 four-day and 4,500 of
each short format between equal sides, home sides won 52.7%, 53.5% and 53.1% of the decided matches; the patches and
the toss alone were worth about half a point. `ResultOdds` gives the home side 53% as well, and nothing at a neutral
venue. A ground that's neither side's plays exactly as before.

Step 5 is done. A match outside a career can be played at any club's ground, chosen on the match form
(`StandaloneGrounds`, `Venue`), with the pitch drawn from the ground's leaning. The neutral ground stays the default and
draws its pitch exactly as before. The 3D gets the ground's rope and stands, half full of a neutral crowd.

Step 6 is done. Every club has a head groundsperson (`Groundsperson`, `Career.groundstaff`), paid on its own ledger
line, and the user can hire one from the pool on the stadium page in any week, paying the old one's severance. They
age, retire and are replaced each winter, and the computer fills a vacancy with the best it can afford, preferring a
specialist in its ground's leaning until standing requests exist. They don't change any pitch yet. Careers saved in
format 2 are given theirs when they load, as a new career is.

Step 9 is done. Each club spends on groundstaff (`StaffBudget.groundStaff`, the `GROUND_STAFF` ledger line), and the
League pays every club its division's standard as a grounds grant (`GROUNDS_GRANT`), so the standard costs nothing
more than before. `Groundkeeping` is the spending against the standard: away from it, one draw settles whether a
pitch gains a crack or patch (below) or loses a feature (above) before any are drawn, and rain stoppages are 30%
shorter at twice the standard (longer below it), with nothing drawn. A smoothed-away feature is a crack if there is
one, then a low patch, and a high spot only on a pitch with nothing else. The pitch's wear has no randomness to tighten,
so its reliability comes through those features. Saved careers are format 4, and older careers spend the standard.

Step 10 is done. The finances tab has a staff page (`StaffService`, `/career/staff`) where the user sets the four
lines, each up to twice its division's standard and in all within the standard plus what's left of the board's wage
budget, and sees what each does. A line keeps its share of the standard when the club goes up or down, and a club the
user has left goes back to the standard, which the computer keeps. Follow-up: the computer's extra groundstaff for a
club that asks for pitches often waits for pitch requests (step 7).

Step 7 is done. A club asks its groundsperson for a pitch (`PitchRequest`): the user by format on the stadium page and
for single home fixtures on the fixture list, the computer by `PitchRequestRule`. `Pitches` works out each fixture's
order, and `PitchPreparation.draw(leaning, request, groundsperson, keeping, random)` gives the type asked for with a
chance that rises with skill, specialism and the ground's leaning. Asking for nothing draws exactly as before. The
groundspeople's records count the pitches they prepared and the requests that came off. The requests are saved with
the groundstaff, which an older career without them reads as none. A pitch given as asked has its features counted by
the groundkeeping (step 9) as any other.

Step 8 is done. After each week, `PitchInspector` looks at the league fixtures played on a pitch that isn't balanced.
A four-day match won inside two days, or a limited-overs first innings bowled out cheaply (150 in one-day cricket, 100
in a T20), costs the home club 8 or 2 points, twice as many for a second offence in the season. The deductions go on
the table and in the news, and a computer club that has been marked down asks for nothing extreme for the rest of the
season. In eight weeks of real cricket the computer asked for a pitch at 45% of league fixtures, and the inspector
marked six of them down, all limited-overs. No four-day match was won inside two days, so the four-day trigger may
need loosening.

The page (below) is done but for the stadium page's plan. The conditions panel names the ground and gives its size
and shape, with the short square boundary for the batter facing from this end (`GroundCondition`), and the commentary
says when a six clears a rope 5 m or more shorter than the ground's average, or carries one as much longer
(`Commentator.rope`). The stadium page gives the ground's rope straight and square and the pitches it leans to. Left
for later: a drawn plan of the ground on the stadium page, and its record of pitches and results, which the head
groundsperson's record covers in part.

## Principles

- **A neutral ground changes nothing.** `MatchGround.NEUTRAL` is a round ground of the reference size with no home
  side. It gives exactly the odds there are now, so `InningsSimulatorDeterminismTest` stays as it is. The simulator's
  neutral mode plays there, and so does a match outside a career unless the user picks a ground.
- **No new draws on the ball calculator's stream.** The ground scales thresholds that are already drawn against, as the
  field does (`Approach.boundaryFactor`). Where a ground adds chance, such as whether the preparation asked for comes
  off, the chance comes from the form's pitch generator, as `PitchPreparation` does now. A fixture that asks for nothing
  draws exactly as it does today.
- **Effects relative to a reference.** As the field is judged against the phase's standard field, a ground is judged
  against the reference ground: the median boundary, about 68 m. So the average ground leaves `CalibrationReport`'s
  figures where they are.
- **Saved, not looked up.** At present a match's ground is known only from the career during the fixture's week
  (`CareerOccasions`), which is why a reel watched later plays at a plain ground (`3d-moments-surprises.md`). The ground
  now goes on the `Match` when the match is made, beside the weather and the pitch.
- **The computer plays by the same rules.** Computer clubs ask for pitches, hire groundspeople, pay groundstaff and are
  inspected, by rule.

## Design

### Model

- **`Boundary`** (`model.ground`, api module): the rope's distance in metres on each of 16 bearings, measured from
  the middle of the pitch and interpolated between them. `Boundary.round(m)` is a circle. `distanceTowards(bearing)` is
  the distance the other code asks for. Bearings are the 3D contract's, with 0 straight beyond end `A`.
- **`MatchGround(Boundary boundary, OptionalInt homeTeamId)`** goes on `Match`, beside `surface`.
  `MatchGround.NEUTRAL` is the reference circle with no home side. A cup final is at the headquarters ground, which has
  no home side.
- **`Ground`** swaps `boundaryMetres` for a `Boundary`. `clubs.sql` gives each ground three numbers: straight, square
  and an offset (how far the square boundary on one side is shorter than on the other). These build the 16 radii, so
  the static data stays readable and nobody has to write 16 numbers per ground. A generated amateur ground is a small
  circle drawn from the cup's own generator.

### The boundary in the odds

- **A size factor.** `GroundEffect` turns the distance in the direction the shot is aimed (the `Delivery`'s
  `towards` zone, or the average over the zones for a ball that isn't aimed) into three factors on the reference ground:
  - a boundary factor that scales 4s and 6s together;
  - a six factor that moves the split between them;
  - a deep-catch factor that scales the chance of being caught in the deep.

  A short boundary lifts the first two and lowers the third. A long one turns sixes into fours, boundaries into twos
  and threes, and mis-hits that would have cleared the rope into catches.
- **Catches in the deep.** On a short boundary, a lofted mis-hit that a deep fielder would hold on a big ground carries
  over the rope instead. On a long boundary, more of them hang up to be caught.
  - **Which catches.** Only catches in the deep change. Edges to the keeper and slips, close catches and caught and
    bowled don't depend on the rope.
  - **In the odds.** The deep-catch factor scales the dismissal mix's caught weight by the share of catches that are
    taken in the deep, which comes from `FieldEffect`'s deep catchers in the aimed zone. It also scales the wicket
    factor by the same amount, using the comparison the field already uses for a factor below 1 (`BallOdds.wicket`:
    the same single draw against `usual × factor`). So no draws are added, and a factor of exactly 1 keeps today's
    branch.
  - **The batter's side of it.** The catches lost on a short ground are meant to become sixes, not dot balls. So
    step 2 tunes the six factor and the deep-catch factor together, and checks that a short ground's extra sixes
    roughly match the catches it loses in the deep.
  - **Where nobody stands.** A zone with no deep fielder gets no deep-catch factor, because no deep fielder is there to
    hold the catch.
  - **Who takes it.** `Fielding` already sends a catch in the aimed zone to the fielder standing there, so a long
    ground gives its deep fielders more catches with no change to `Fielding`.
- **Splitting sixes from fours** (`BallOdds`). At present `boundaryWeighted` scales `sixBelow` and `fourBelow` together.
  A six factor redraws the line between them from the same draw, so as many numbers are drawn, and a factor of exactly
  1 keeps today's branch. This also closes `shot-direction.md`'s open point, because `ShotZones.sixes` can now weight a
  zone's six share in play, not only in the made-up shots of old saves.
- **Where it goes.** `Delivery` gains a `ground` component, and `OverCalculator.Conditions` gains one for the over, as
  `field` did. `GroundEffect.NEUTRAL` comes from `Delivery.of` and `Conditions.of`. Every calculator multiplies it in
  where it multiplies in the field's boundary factor. The probability-based calculator takes it relative to the
  reference ground, as it does the field (`FieldOdds.relative`).
- **Placing the shot.** `Strokeplay.place` already gives a shot's reach as a share of the way to the rope. With a
  `Boundary` that share becomes metres on the real rope, so a six on a short square boundary lands in the stand, not
  in the air short of it.
- **The captain.** `FieldChooser` puts the deep fielder whose zone is uncovered on the short side, where boundaries
  cost most. This is a tie-break inside a preset, not a new preset. With a round ground it picks as it does now.

### Home advantage

The engine has none, and `ResultOdds` says so. In real county cricket a home side wins somewhat more than half of
the decided matches. Two causes are modelled here, with no draws added:

- **Knowing the pitch.** Home bowlers start the match having learnt the ground's hidden patches (`MatchStage`, which
  at present learns them from trajectories as the match goes on), and the home captain's toss call reads the pitch's
  type with no doubt about it.
- **Familiarity.** A small rating edge for the home side's batters and bowlers (`HOME_EDGE`, a few rating points),
  applied through the minds' perception, not as a new `Delivery` component. It is tuned so that home sides win 53% of
  decided matches, one figure for every format, with each format's share printed by the report so a gap shows up.

Then `ResultOdds` gains a home term, refitted by `PreHistoryCalibrationTest`, so the pre-history and the engine agree
again. Cup ties at a village keep their romance: the village is at home.

### Asking for a pitch

- **`PitchRequest`**: `AS_IT_COMES`, or a `PitchType`. A club has a standing request for each format, and can set a
  different one for a single home fixture.
- **The user** sets them on the stadium page (standing requests) and on the fixture list (a single home fixture,
  before its week is played). Asking never stops Continue: if nothing is asked for, the standing request stands.
- **The computer** asks by rule (`PitchRequestRule`), from the two attacks: a dustbowl when its spinners are clearly
  better than the visitors', a green seamer for its seamers, and a road for a T20 when the crowd is the priority. It
  asks for nothing when nothing stands out.
- **Preparing it.** `PitchPreparation.draw(leaning, request, groundsperson, random)` gives:
  - the type asked for, with a chance that rises with the head groundsperson's skill, is higher for their specialism,
    and is higher again when the request matches the ground's leaning;
  - otherwise the leaning, as now;
  - otherwise a type drawn as now.

  `AS_IT_COMES` draws exactly as `draw(leaning, random)` does today. The features are prepared as they are now.
- **Saved** with the career: the standing requests on `Money`'s neighbours in the club's management, and the single
  ones on the fixture until it has been played.

### Pitch inspections

Without a cost, every club would ask for a dustbowl or a green seamer against weaker visitors. County cricket's answer
is the pitch inspection, and this plan uses it.

- **When.** After a four-day match that ends inside two days, or a limited-overs match whose first innings is bowled
  out cheaply, on a pitch that isn't `BALANCED`.
- **The decision.** The inspector reads the scorecard and the pitch's type and features, with no new draw. A clearly
  poor pitch costs the home club points, 8 in a four-day match and 2 in a limited-overs one, and a second offence in a
  season doubles that. It goes in the news and the table's deduction column, which `#257` already shows beside a club
  that has one.
- **The computer's rule** weighs the risk: a club that has been marked down once this season asks for nothing
  extreme.

### The head groundsperson and the groundstaff

The two parts do different jobs. A named head groundsperson decides how well a request is carried out, which is a
craft. The groundstaff budget pays for the people, covers and machinery, which decide how reliably the pitch behaves
and how fast the ground recovers from rain.

**The head groundsperson** (`Groundsperson`, in `model.league`):

- **Who they are.** A name, an age, a skill from 1 to 100, and a specialism: one `PitchType` they prepare best, or
  none. They're generated by `league.world` with the career's players, from their own generator split after the
  existing ones. Their names are checked against the same list of names to avoid.
- **Contracts.** Each club starts with one, matched to its division and its ground's leaning. A contract has a wage and
  a length, paid weekly on its own ledger line (`LedgerCategory.GROUNDSPERSON`). Wages scale with skill and division,
  and are set against the typical skill in each tier, as players' are, so they don't inflate.
- **Hiring.** Staff aren't bound by the transfer windows, so a club can hire from the pool of free groundspeople in any
  week, and must have one. Releasing one pays half the remaining wages, as for players (`MarketRules.SEVERANCE_SHARE`).
  A groundsperson refuses a club whose wage offer is below what their skill earns in that tier.
- **Over a career.** Skill rises a little each winter until about 50, then falls, and they retire in their sixties.
  Each winter brings a few new ones into the pool, so it doesn't run dry.
- **The computer** fills a vacancy at once with the best groundsperson it can afford, preferring one whose specialism
  matches its standing requests. It replaces one only when the vacancy forces it, so the pool holds good free agents
  for the user.
- **The user** hires from the stadium page: the pool, sorted by skill, with each one's specialism, wage demand and
  record (the pitches they produced and how often a request came off).
- **Poaching** an employed groundsperson from another club is left for later. It would need compensation, as
  managers have (`JobMarket.compensation`).

**The groundstaff budget:**

- **`StaffBudget`** gains `groundStaff`, a fourth annual line (`LedgerCategory.GROUND_STAFF`). The division's standard
  figures go up by what that costs, so a club spending the standard amount is no worse off than now.
- **Reliability** is the spending measured against the division's standard. At the standard, a pitch has the feature
  counts its type has today, so a fixture that asks for nothing at the standard spending draws exactly as now. Below
  it, each type may carry one more unasked-for crack or patch, and above it, one fewer. The counts are settled before
  any are drawn, so the number of draws follows the count as it does now. The pitch's wear also stays nearer its
  type's curve, as unevenness is scaled towards the type's own figure.
- **Rain.** Play restarts sooner after rain: the weather's stoppages are shortened by a factor that rises with
  spending, with no new draw.
- **The staff page.** Today every club spends its division's standard on coaching, medical and youth, and nobody can
  change it. A page on the finances tab lets the user set each line, within the board's budget, and see what it does.
  The computer keeps the standard, plus a little more groundstaff spending when it asks for pitches often. The
  coaches are hired here too (`league.md`, "Coaches").

### Standalone matches

A match outside a career can be played at any club's ground, or at the neutral ground, which is the default. The
match form lists the grounds from `ClubRepository` with their dimensions and leaning.

- The pitch is drawn with `PitchPreparation.draw(leaning, random)`, and the neutral ground keeps
  `draw(random)`, so a match at the neutral ground draws exactly as now.
- There's no home side, because neither national team plays there, so `homeTeamId` is empty.
- The 3D setting dresses it with the ground's rope and its stands, half full and in neutral colours. A standalone
  match has no career to say otherwise.

### The page

- The stadium page shows the ground's shape as a small plan with the radii marked, its leaning, the head
  groundsperson and the groundstaff spending, the standing requests, and a record of the pitches it has produced and the results on them.
- The conditions panel names the ground and its dimensions ("short square boundary on the leg side").
- The 3D contract's `MomentGround.boundaryM` stays for old pages. A new `boundary` (16 radii) is used when present, the
  rope is drawn as that shape, and `Stands.around` places the stands behind it.
- Commentary uses the shape when it matters ("cleared the short boundary at square leg").

### Saving

- **Matches.** Format 15 adds the `MatchGround`: its name, the 16 radii (so shapes need no new format) and its home
  side. Format 14 saves load as `MatchGround.NEUTRAL`, so they play as they did (`MatchMapper.WITHOUT_GROUND`), and
  that step can go once nobody has a format 14 match. While the fixture's week is being played, `CareerOccasions`
  still dresses the 3D from the career, whatever format the match was saved in.
- **Careers.** The `Boundary` is static data and isn't saved. Requests, inspection records, staff budgets, the
  groundspeople (pool and contracts) and their records are saved. A snapshot that can't be read as before gets a `CareerMapper` step.

## Steps (one PR each, determinism test unchanged throughout)

1. **The ground on the match (done).** `Boundary` (round only), `MatchGround`, `Match.ground`, `FixtureSetup`
   carrying the ground (`Clubs.venue`), and format 15. When the career can't say more, the 3D occasion falls back to
   the match's own rope (`Occasion.plain`), so a reel watched later at least has the right boundary. Nothing plays
   differently yet.
2. **The boundary's size in the odds (done).** `GroundEffect`, `Delivery.ground`, `Conditions.ground`, the six factor and
   the deep-catch factor in `BallOdds`, and every calculator using them. The simulator's detailed mode plays at a
   spread of grounds, and `CalibrationReport` gains 4s, 6s and catches in the deep per innings by boundary band. Tune
   until the reference ground matches today and the bands look right: roughly a third more sixes at 62 m than at 68 m
   and a third fewer at 75 m, with catches in the deep moving the other way by about a fifth, and runs per wicket
   staying in range in each band. The detailed mode's
   determinism test is re-pinned here, deliberately.
3. **Shapes (done).** Three numbers per ground in `clubs.sql`, the 16 radii, the size and deep-catch factors per aimed zone, the six
   share by zone, `Strokeplay.place` in metres, `FieldChooser`'s short-side tie-break, and the rope and stands in 3D. Recalibrate
   with step 2's report.
4. **Home advantage (done).** Hidden patches known at home, the toss reading the type, `HOME_EDGE`, and `ResultOdds`'
   refitted home term. Re-run `EconomyRunner` for the points balance and movement checks.
5. **Standalone matches at a club's ground (done).** The ground picker on the match form, the leaning's pitch, and the 3D
   setting.
6. **Head groundspeople (done).** `Groundsperson`, generating them, contracts, the pool, hiring and releasing, development and
   retirement, the computer's rule, and the stadium page's list. They have no effect yet.
7. **Asking for a pitch (done).** `PitchRequest`, `PitchRequestRule`, `PitchPreparation`'s new overload with the
   groundsperson's skill and specialism, the stadium page's standing requests and the fixture list's single ones, and
   saving.
8. **Pitch inspections (done).** The inspector, deductions, news, and the computer's caution. A test checks that a season of
   requested dustbowls costs points.
9. **Groundstaff budget (done).** `StaffBudget.groundStaff`, reliability of features and wear, shorter rain stoppages,
   and the ledger line. Re-run `EconomyRunner`, with the groundspeople's wages in it too.
10. **The staff page (done).** The user sets the four staff lines, and the computer's rule for groundstaff.

Step 5 depends only on step 1. Steps 6 to 10 depend on step 1 and come in that order, so they can go in parallel with
steps 2 to 4.

## Decisions

1. **Home edge:** 53% of decided matches, one figure for every format.
2. **Groundspeople:** a named head groundsperson, hired from a pool, decides how well a request is carried out.
   Reliability of the pitch's features and wear, and recovery from rain, come from a groundstaff budget line.
3. **The toss:** no rule letting the visitors bowl first without a toss. Inspections are the check on prepared
   pitches.
4. **Standalone matches:** can be played at any club's ground, with no home side.
