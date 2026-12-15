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

All eight steps are done, and the late-match tuning is settled. With `MatchCalibration` playing whole matches
(`InningsSimulator.matchAnalysis`: 1000 of each multi-day format, 2000 of each one-day one), every figure is on target:

| Measure                          | Before | Now  | Target |
|----------------------------------|--------|------|--------|
| Test innings 2 runs/wkt vs 1st   | 0.92   | 0.88 | 0.88-1.03 |
| Test innings 3 runs/wkt vs 1st   | 0.91   | 0.84 | 0.76-0.93 |
| Test innings 4 runs/wkt vs 1st   | 0.87   | 0.79 | 0.65-0.85 |
| Four-day innings 4 runs/wkt vs 1st | 0.94 | 0.83 | 0.65-0.85 |
| Test spin wickets by innings (%) | 12, 17, 28, 38 | 14, 20, 28, 33 | |
| Test spin wickets over the match | 23%    | 23%  | 20-35% |
| Test stumpings in innings 4      | 4.5%   | 2.7% | |
| 50-over innings 2 runs/wkt vs 1st | 0.93  | 0.89 | 0.88-1.08 |
| 50-over spin wickets             | 21%    | 26%  | 20-35% |
| T20 innings 2 runs/wkt vs 1st    | 0.91   | 0.89 | 0.88-1.08 |
| T20 spin wickets                 | 17%    | 21%  | 20-35% |

What did it:

- **Uneven bounce counts for more, and for seamers most** (`AttributeBasedBallCalculator`): 0.8 rating points a
  point for a seamer, 0.2 for a spinner, where it was 0.4 for both. Every bowler gets harder to face as the pitch
  wears, which the rough alone couldn't do: three or four times the rough only reached 86-87% in the fourth innings,
  with stumpings past 5%.
- **Spin rises half as steeply over a match** (`PitchAttributes.FRESH` and `WORN`, each `PitchType`), about the same
  midpoint, and **the rough turns half as much** as before (`Footmarks.MAX_EXTRA_SPIN`, 40) but bounces more
  unevenly (`MAX_EXTRA_BOUNCE`, 55 from 40), which keeps a four-day match's fourth innings in range. The captain's swing
  from seam to spin over a match is halved with it (`BasedOnPreviousSpellBowlerChooser.PREFERENCE_PER_PROGRESS`).
- **A one-day pitch barely wears** (`PitchAttributes.ONE_DAY_WEAR`): it goes only 30% of the way from midway towards
  fresh or worn, so the side batting second in a T20 doesn't face a fully worn pitch.
- **Spinners leave rough near the wide line alone** (`TargetChooser.worthAimingAt`, given the format's `WideLines`
  through `BowlingSituation.wideLines`): in a T20's second innings they had been aiming at the rough 40 cm outside
  the off stump, 4 cm inside the wide line, and gave away nearly six extras an over, which is what had held the
  one-day second innings' runs per wicket up. Without those wides the 50-over wide lines came in to 47 and 30 cm,
  and with less turn from the rough a Test's came in to 76 and 48, so that wides still come at about the rate drawn
  without landings.
- **One-day captains bowl spin through the middle overs** and keep seamers for the death
  (`BasedOnPreviousSpellBowlerChooser.MIDDLE_OVERS_SPIN_PREFERENCE`), and **a one-day chase attacks only once it
  needs 1.6 times the par rate** (`SituationalBattingApproachChooser.LIMITED_OVERS_BEHIND`), not 1.2. The first
  doesn't apply to an innings outside a match (`MatchStage.inMatch`), and such an innings has no chase, so the batch
  simulator's neutral mode is unchanged.

These are coupled, so retune them together: the wide lines are set against how far the rough turns the ball
(`Footmarks.MAX_EXTRA_SPIN`), and so is `TargetChooser.ROUGH_CLEAR_OF_WIDE_LINE_CM`; the rough's uneven bounce and
the seamers' rating per bounce point share the late-match work between them; and the spin curve and the captain's
preference per progress together set spin's share by innings.

The neutral mode draws and decides exactly as before, so `InningsSimulatorDeterminismTest` is unchanged; the detailed
mode's figures moved, and its determinism test was re-pinned.

The second innings of a one-day match is near the bottom of its range, and so is a Test's. Real chases are too, as a chase that is lost
tends to collapse, so the range may want lowering rather than the chase easing further.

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
- **Rebuilt, not remembered.** Footmarks, and the hidden patches bowlers have learnt, are rebuilt from the scorecard
  on each request (by `PitchWear`), as minds are. What can't be rebuilt (the features drawn for the pitch, and each
  ball's trajectory) is saved.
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
- `Angle`: over or round the wicket, close to the stumps or wide of the crease. The width is two more constants
  rather than a component of its own, so saved balls keep it without a new format.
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
  `BowlingPlan(angle, target, setUp)` by asking a new rulebook class, `TargetChooser`. The stock ball depends on style (a
  seamer on a good length in the off channel, a spinner fuller), and changes for rough outside the batter's off stump at
  this end (spinners aim at it from wide of the crease on its side, changing angle if they must), a visible crack, a
  field set for the short ball or a tail-ender to bounce (up to the format's bouncers an over,
  `MatchType.getBouncersPerOver`, beyond which `Bouncer` has the umpire call a no-ball), yorkers at the death, a swinging new ball, and the batter's hand (right-arm seamers
  and off-spinners go round the wicket to left-handers). A bowler who has kept a batter on strike may set them up
  (`SetUps`): after two that swing the usual way, one that swings back; after two that turn, one that goes straight
  on; after a short ball, a yorker. `BowlingSituation` holds only what the bowler can see, including where they aimed
  the over's balls to this batter.
- **Bowling it**: `Delivering`, the first `TrajectoryModel`, lands the ball at the target plus a spread in length and
  line. The spread is such that the chance of landing a good-length ball in its length and line is `P_HIT` of the
  bowler's accuracy that day (accuracy plus form, less fatigue): 0.35 + 0.5 × accuracy / 100, so 60% for 50 and 80% for
  90. The spread in length is the same whatever the target.
  Swing moves the line before it lands (movement, ball age, sky). The bowler allows for the swing they expect, so only
  its variation, which is part of the spread, takes the ball off its line. Deviation off the pitch is drawn from the
  surface where it lands (seam or spin, scaled by the bowler's movement; a crack spreads it widely); bounce comes from
  the spot's bounce bias and unevenness. Wide of the crease spreads the line a little more.
- **Turning a landing into odds** (`LandingEffect`, used by `AttributeBasedBallCalculator`): the surface where it
  landed replaces the pitch as a whole in the bowler's rating; length and line add to the edges (full and straight
  threatens the stumps; short or wide is easier to leave and to score off; full tosses and long hops go for boundaries);
  deviation and bounce shift the dismissal mix (kept low: bowled and LBW; steep or big deviation: edges and gloves; turn
  from the rough, meaning more spin where it landed than on the pitch as a whole: bat-pad catches and stumpings; pitched
  outside leg: no LBW; going across the batter from their leg side: fewer LBWs, and fewer still from wide of the crease,
  while coming in from wide of it gives more). A pitched landing takes the place of the accuracy term in the scoring
  edge, which is kept only for a neutral one, as accuracy has already decided where the ball landed. A landed ball is a
  wide only if it passes the batter, after moving off the pitch, beyond the format's `WideLines` (stricter in
  limited-overs cricket, and on the leg side there), so wides come from how far a bowler's line strays rather than from
  the format's rate scaled by `BallOdds`' accuracy and style terms, and no ball the pitch map shows near the stumps is a
  wide. The extras draw is still made, so as many numbers are drawn; it only decides the other extras. The other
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
