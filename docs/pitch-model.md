# Plan: a granular pitch, where the ball lands, and what it does

## Goal

Today the pitch is one `PitchAttributes(seamMovement, unevenBounce, spin)` for the whole surface, moving from `FRESH`
to `WORN` as the match goes on (`PitchAttributes.at`). Every ball is the same ball: `AttributeBasedBallCalculator`
turns ratings into a survival edge and a scoring edge, and a bowler's accuracy only shifts the scoring edge. There's no
line, length, end, footmark or bounce.

The pitch becomes a surface with places that play differently: footmarks that grow and turn more as the match goes on,
cracks that send the ball sideways, patches that keep low or kick. Each bowler's mind chooses where to land the ball,
their accuracy decides how often they manage it, and where it actually lands, and what the surface there does to it,
shapes what happens. Alongside: pitch types (a green seamer, a dustbowl, a road), bowling over or round the wicket, a
pitch map on the match page, and shot directions that follow the line and length.

Bowlers choose their own targets; the user sees where the balls land. A user's bowling plan can come later through
`UserCaptain`.

## Status

All eight steps are done. Still open:

- Late-match batting is still a little easy. `MatchCalibration` plays whole matches (`InningsSimulator.matchAnalysis`),
  and the rough's effect was doubled against it. Runs per wicket in a Test's fourth innings fell from 86% of the
  first innings' to 83%, just inside the target of 65-85%; real Tests are, roughly, nearer 75%. Stronger rough mostly
  adds stumpings and spinners' wickets (40% of the fourth innings' already), so the rest probably belongs to the
  pitch's wear (`PitchType`) and to batting last under a chase, not to the rough.
- The spinners' share of the wickets climbs steeply over a Test: about 12% in the first innings and 40% in the
  fourth, which is probably steeper than real Tests. Over whole matches it's 24%, which is in range.
- Chasing sides in limited-overs matches score about 15% fewer runs per wicket than the side batting first (below the
  target of 88-108%). The pitch hardly changes in a day, so it's the chase, not the rough.

## Principles

- **Neutral changes nothing.** `Delivery.landing` is `Landing.NEUTRAL` unless a landing is modelled: a good length in
  line with the stumps, on a pitch that's the same everywhere. It must give exactly the odds there were before, so
  `InningsSimulatorDeterminismTest` stays as it is. The batch simulator's `massAnalysis` plays neutral; its
  `detailedAnalysis` lands every ball, and has a determinism test of its own.
- **Own random streams.** Where the ball lands, its swing, deviation and bounce are drawn by a new `Delivering`, built
  like `Fielding`: `ThreadLocalRandom` in the app, a generator split from the form's in the simulator (after fielding's
  and umpiring's, so theirs don't move). A pitch's features are drawn with the form, like the weather. A bowler's mind
  that wants variety gets a generator of its own.
- **Effects that balance out.** Each effect is tuned so that an average bowler's spread of landings around their stock
  ball comes out at about today's odds, as the seam, spin and bounce constants are, then checked with
  `CalibrationReport`.
- **Rebuilt, not remembered.** Footmarks are rebuilt from the scorecard on each request, as minds are. What can't be
  rebuilt (the features drawn for the pitch, and each ball's trajectory) is saved.
- **Physical units.** Spots are in metres and centimetres and features have a place and a size, so a physical model of
  the ball's flight can use them as they are (see below).

## Design

### Model (`model.pitch`, in the api module)

- `PitchSpot(fromStumpsM, lineCm)`: where a ball lands. The line is measured as a bowler sees it when bowling towards
  the end the spot is at, positive to their right, so a spot stays put whoever is batting. `offsideCm(hand)` and
  `forBatter` convert to and from a batter's off side.
- `Length` (`FULL_TOSS` to `SHORT`) and `Line` (`WIDE_DOWN_LEG` to `WIDE_OUTSIDE_OFF`), relative to the batter. Lengths
  depend on pace: a spinner's good length is fuller, and they move evenly between 50 and 85 mph.
- `End` (`A`, `B`): over *n* of an innings is bowled from `End.of(n)`, so ends needn't be saved. Every innings is
  taken to start from `A`, so in a multi-day match the wear on each end carries across innings by that rule. If a
  captain later chooses the end to start from, the choice must be saved so footmarks can still be rebuilt.
- `Angle`: over or round the wicket.
- `Bounce`: `KEPT_LOW`, `TRUE`, `STEEP`.
- `Trajectory(angle, target, landed, swingCm, deviationCm, bounce)`: one ball's path. Saved on `BallResult` from step 3.
- `PitchFeature` (sealed: `Crack`, `LowPatch`, `HighSpot`): an end, a `PitchArea`, a bounce bias and an effect that
  grows with the match.
- `PitchType`: where the pitch's attributes start and end, and how many features of each kind it gets. `BALANCED` is
  the curve there was before.
- `PitchSurface(type, features)`: on `Match`, beside the weather, drawn by `PitchPreparation`. There's no ground or
  venue yet, so the type is drawn for each match.

### Engine

- `Landing` (`engine.ball`): `NEUTRAL`, or `Pitched(trajectory, surface)`, where the surface is how the pitch plays
  where the ball landed. Later it may carry the local bounce bias and how much the spot spreads the deviation.
- `Footmarks.of(followThroughs)` (in `model.pitch`, so that `PitchSurface` can use it): rebuilt from one
  `FollowThrough(bowledFrom, arm, angle, speedInMph)` per ball, which will come from the saved trajectories. A bowler
  from end E scuffs end E on their follow-through side, decided by arm and angle: a right-armer over the wicket roughs
  up outside a left-hander's off stump. The rough deepens with balls bowled, more for quicker bowlers, and plays more
  as the pitch dries: `footmarks.apply(surface, end, spot, progress)`, where `end` is the one the ball pitches at.
- `PitchSurface.at(end, spot, progress, days)`: the pitch as a whole, plus every feature at that spot, where `end` is the
  one the ball is bowled towards. Footmarks will add the rough there.
- **Choosing the target** is the bowler's decision: `PlayerMind.plan(BowlingSituation)` returns a
  `BowlingPlan(angle, target)` by asking a new rulebook class, `TargetChooser`. The stock ball depends on style (a
  seamer on a good length in the off channel, a spinner fuller), and changes for rough outside the batter's off stump at
  this end (spinners aim at it, changing angle if they must), a visible crack, a field set for the short ball,
  yorkers at the death, a swinging new ball, and the batter's hand. `BowlingSituation` holds only what the bowler can
  see.
- **Bowling it**: `Delivering`, the first `TrajectoryModel`, lands the ball at the target plus a spread in length and
  line. The spread is such that the chance of landing a good-length ball in its length and line is `P_HIT` of the
  bowler's accuracy that day (accuracy plus form, less fatigue): 0.35 + 0.5 × accuracy / 100, so 60% for 50 and 80% for
  90. The spread in length is the same whatever the target.
  Swing moves the line before it lands (movement, ball age, sky). The bowler allows for the swing they expect, so only
  its variation, which is part of the spread, takes the ball off its line. Deviation off the pitch is drawn from the
  surface where it lands (seam or spin, scaled by the bowler's movement; a crack spreads it widely); bounce comes from
  the spot's bounce bias and unevenness.
- **Turning a landing into odds** (`LandingEffect`, used by `AttributeBasedBallCalculator`): the surface where it
  landed replaces the pitch as a whole in the bowler's rating; length and line add to the edges (full and straight
  threatens the stumps; short or wide is easier to leave and to score off; full tosses and long hops go for boundaries);
  deviation and bounce shift the dismissal mix (kept low: bowled and LBW; steep or big deviation: edges and gloves;
  turn from the rough, meaning more spin where it landed than on the pitch as a whole: bat-pad catches
  and stumpings; pitched outside leg: no LBW). A pitched landing takes the place of the accuracy term in the scoring
  edge, which is kept only for a neutral one, as accuracy has already decided where the ball landed. A landed ball is
  a wide only if it passes the batter, after moving off the pitch, beyond the format's `WideLines` (stricter in
  limited-overs cricket, and on the leg side there), so wides come from how far a bowler's line strays rather than
  from the format's rate scaled by `BallOdds`' accuracy and style terms, and no ball the pitch map shows near the stumps
  is a wide. The extras draw is still made, so as many numbers are drawn; it only decides the other extras. The other
  calculators ignore the landing.

### Perception and captaincy

`MatchStage`, what anyone can see, gains the pitch type, the visible features (cracks, rough) and the footmarks. Low and
high patches stay hidden until balls landing there have kept low or kicked, which bowlers learn from the saved
trajectories. The toss weighs the pitch type, and the bowler chooser favours a spinner at the end with rough outside the
batters' off stumps.

### Saving

Format 8 added the pitch (type and features) to the match row, and format 9 an optional trajectory to each saved ball.
Older saves load with a balanced pitch with no features, and their footmarks start from the next over.

### The page

The match state gains the pitch's visible features and each ball's landing. A pitch map beside the ground shows the 22
yards, the features, and where the over's balls landed. The conditions panel describes the pitch type and features, the
commentary uses the trajectory ("pitched short", "kept low", "spat out of the rough"), and the zone a shot is aimed at
is weighted by line, length and hand (see `shot-direction.md`).

## Steps (one PR each, with the determinism test unchanged)

1. **Types.** The `model.pitch` types, `Landing` and `Delivery.landing`.
2. **Pitch types and surface.** `PitchType`, `PitchFeature`, `PitchSurface`, drawn when a match is made, saved (format
   8), and described in the conditions panel. `Match.pitch()` follows the type's curve.
3. **Plans and bowling them.** `TargetChooser`, `PlayerMind.plan`, `TrajectoryModel` with `Delivering`, and the
   trajectory on each `BallResult`, saved. The calculator still ignores landings, so results don't change yet.
4. **Landings change the ball.** `LandingEffect`, the dismissal mix and wides by line, calibrated with the simulator's
   detailed mode (from step 7, which can land here first).
5. **Footmarks.** Rough from follow-throughs, growing and drying, with spinners and angles aiming at it.
6. **Perception and captaincy.** What `MatchStage` shows, hidden patches learnt from trajectories, and the toss and
   bowler choice reading the pitch.
7. **Simulator and calibration.** A detailed mode for `InningsSimulator`, `CalibrationReport` figures for landings on
   target and dismissals by length and feature, and a determinism test for the detailed mode.
8. **The page.** Pitch map, commentary and shot directions.

## Towards a physical simulation

The trajectory is qualitative for now: a landing spot drawn around the target, and swing, deviation and bounce drawn
from the conditions, which `LandingEffect` turns into rating edges and a dismissal mix. A physical model would work the
ball out instead, and the design keeps the way open to it:

- **What it would model.** The release (height, the bowler's position on the crease from their angle, speed, seam
  position or spin rate and axis), flight (drag, swing from the ball's condition and the air, drift and dip for
  spinners), the bounce (each area of the pitch with its own restitution and friction, so a low patch is low
  restitution, a crack an uneven surface that throws the seam, rough high friction), and the ball's path from the bounce
  to the batter. Outcomes would come partly from geometry: whether it would hit the stumps, whether it passes the edge,
  where it meets the bat.
- **What's already in place.** `PitchSpot` and `Trajectory` are in physical units, and step 2's features have a place
  and a size, so a physical model reads and fills in the same records. `TrajectoryModel` is the seam: `Delivering` is
  the qualitative implementation, and a `PhysicalTrajectoryModel` could replace it, returning a `Trajectory` (or a
  richer subtype with heights and speeds at the batter). `LandingEffect` is kept apart from the model that produces the
  trajectory, so it can keep turning trajectories into odds while geometric outcomes are added one at a time.
- **Where it would run.** The `simulate.des` experiment already splits a ball into events (`BowlerStartsRunUpEvent`,
  `BallPitchesEvent`, `BatterMeetsBallEvent`), which is the natural place for a ball worked out step by step.
- **What it must keep.** The same rules as now: its own random stream, a neutral setting that changes nothing, and
  calibration against `CalibrationReport`'s targets.

## Open questions

1. Should the user be able to set a bowling plan, through `UserCaptain`? Not for now: bowlers decide, and the user sees
   the result.
2. Should pitch types belong to grounds? Yes once there are grounds (see `docs/ideas.md`); until then each match draws
   one.
