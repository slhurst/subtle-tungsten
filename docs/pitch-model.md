# A granular pitch, where the ball lands, and what it does

## Overview

The pitch is a surface with places that play differently: footmarks that grow and turn more as the match goes on,
cracks that send the ball sideways, patches that keep low or kick. Each bowler's mind chooses where to land the ball,
their accuracy decides how often they manage it, and where it actually lands, and what the surface there does to it,
shapes what happens. Alongside are pitch types (a green seamer, a dustbowl, a road), bowling over or round the wicket,
a pitch map on the match page, and shot directions that follow the line and length.

Bowlers choose their own targets; the user sees where the balls land. A user's bowling plan through `UserCaptain` is a
possible addition.

## Calibration

With `MatchCalibration` playing whole matches (`InningsSimulator.matchAnalysis`: 1000 of each multi-day format, 2000
of each one-day one), every figure is on target:

| Measure                            | Figure | Target |
|------------------------------------|--------|--------|
| Test innings 2 runs/wkt vs 1st     | 0.88   | 0.88-1.03 |
| Test innings 3 runs/wkt vs 1st     | 0.84   | 0.76-0.93 |
| Test innings 4 runs/wkt vs 1st     | 0.79   | 0.65-0.85 |
| Four-day innings 4 runs/wkt vs 1st | 0.83   | 0.65-0.85 |
| Test spin wickets by innings (%)   | 14, 20, 28, 33 | |
| Test spin wickets over the match   | 23%    | 20-35% |
| Test stumpings in innings 4        | 2.7%   | |
| 50-over innings 2 runs/wkt vs 1st  | 0.98   | 0.88-1.08 |
| 50-over spin wickets               | 27%    | 20-35% |
| T20 innings 2 runs/wkt vs 1st      | 0.92   | 0.88-1.08 |
| T20 spin wickets                   | 23%    | 20-35% |

The one-day rows are the weekly balance report's (`docs/balance-report.md`, 1000 matches of each), from after the
field's catches were moved from the powerplay to the death overs and a one-day pitch's wear was cut. Before that the
second innings of a one-day match sat at the bottom of its range or under it (0.84 in a T20), and no way of chasing
lifted it without losing matches: the death overs were where runs came cheapest, so a side that won early had missed
them, and a first innings never did. A Test's second innings is still near the bottom of its range.

What holds the figures there:

- **Uneven bounce counts for seamers most** (`AttributeBasedBallCalculator`): 0.8 rating points a point for a seamer,
  0.2 for a spinner. Every bowler gets harder to face as the pitch wears, which rough alone can't do: three or four
  times the rough reaches only 86-87% in the fourth innings, with stumpings past 5%.
- **Spin rises gently over a match** (`PitchAttributes.FRESH` and `WORN`, each `PitchType`), and **the rough turns a
  limited amount** (`Footmarks.MAX_EXTRA_SPIN`, 40) but bounces unevenly (`MAX_EXTRA_BOUNCE`, 55), which keeps a
  four-day match's fourth innings in range. The captain's swing from seam to spin over a match matches it
  (`BasedOnPreviousSpellBowlerChooser.PREFERENCE_PER_PROGRESS`).
- **A one-day pitch barely wears** (`PitchAttributes.ONE_DAY_WEAR`): it goes only 20% of the way from midway towards
  fresh or worn, so the side batting second in a T20 doesn't face a fully worn pitch. At 30% that side still made
  about a twentieth fewer runs a wicket for the wear alone.
- **Spinners leave rough near the wide line alone** (`TargetChooser.worthAimingAt`, given the format's `WideLines`
  through `BowlingSituation.wideLines`). Aiming at rough just inside the line gives away nearly six extras an over in
  a T20's second innings. The wide lines are set so that wides come at about the rate drawn without landings.
- **One-day captains bowl spin through the middle overs** and keep seamers for the death
  (`BasedOnPreviousSpellBowlerChooser.MIDDLE_OVERS_SPIN_PREFERENCE`), and **a one-day chase attacks only once it
  needs 1.6 times the par rate** (`SituationalBattingApproachChooser.LIMITED_OVERS_BEHIND`). The first doesn't apply
  to an innings outside a match (`MatchStage.inMatch`), and such an innings has no chase, so the batch simulator's
  neutral mode has neither.

These are coupled, so retune them together: the wide lines are set against how far the rough turns the ball
(`Footmarks.MAX_EXTRA_SPIN`), and so is `TargetChooser.ROUGH_CLEAR_OF_WIDE_LINE_CM`; the rough's uneven bounce and
the seamers' rating per bounce point share the late-match work between them; and the spin curve and the captain's
preference per progress together set spin's share by innings.

## Principles

- **Neutral changes nothing.** `Delivery.landing` is `Landing.NEUTRAL` unless a landing is modelled: a good length in
  line with the stumps, on a pitch that's the same everywhere. It leaves the odds alone, so `InningsSimulatorDeterminismTest` holds. The batch simulator's `massAnalysis` plays neutral; its
  `detailedAnalysis` lands every ball, and has a determinism test of its own.
- **Own random streams.** Where the ball lands, its swing, deviation and bounce are drawn by `Delivering`, built
  like `Fielding`: `ThreadLocalRandom` in the app, a generator split from the form's in the simulator (after fielding's
  and umpiring's, so theirs don't move). A pitch's features are drawn with the form, like the weather. A bowler's mind
  that wants variety gets a generator of its own.
- **Effects that balance out.** Each effect is tuned so that an average bowler's spread of landings around their stock
  ball comes out at about the unlanded odds, as the seam, spin and bounce constants are, then checked with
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
  captain later chooses the end to start from, the choice must be saved so footmarks can still be rebuilt. The wind
  (`wind.md`) makes an end suit a bowler, but captains answer it by which over they bring the bowler on for.
- `Angle`: over or round the wicket, close to the stumps or wide of the crease. The width is two more constants
  rather than a component of its own, so saved balls keep it without a new format.
- `Bounce`: `KEPT_LOW`, `TRUE`, `STEEP`.
- `Trajectory(angle, target, landed, swingCm, deviationCm, bounce)`: one ball's path. Saved on `BallResult`.
- `PitchFeature` (sealed: `Crack`, `LowPatch`, `HighSpot`): an end, a `PitchArea`, a bounce bias and an effect that
  grows with the match.
- `PitchType`: where the pitch's attributes start and end, and how many features of each kind it gets.
- `PitchSurface(type, features)`: on `Match`, beside the weather, drawn by `PitchPreparation`, which follows the
  ground's leaning and the club's request (`grounds.md`).

### Engine

- `Landing` (`engine.ball`): `NEUTRAL`, or `Pitched(trajectory, surface)`, where the surface is how the pitch plays
  where the ball landed. Later it may carry the local bounce bias and how much the spot spreads the deviation.
- `Footmarks.of(followThroughs)` (in `model.pitch`, so that `PitchSurface` can use it): rebuilt from one
  `FollowThrough(bowledFrom, arm, angle, speedInMph)` per ball, from the saved trajectories. A bowler
  from end E scuffs end E on their follow-through side, decided by arm and angle: a right-armer over the wicket roughs
  up outside a left-hander's off stump. The rough deepens with balls bowled, more for quicker bowlers, and plays more
  as the pitch dries: `footmarks.apply(surface, end, spot, progress)`, where `end` is the one the ball pitches at.
- `PitchSurface.at(end, spot, progress, days)`: the pitch as a whole, plus every feature at that spot, where `end` is the
  one the ball is bowled towards. Footmarks add the rough there.
- **Choosing the target** is the bowler's decision: `PlayerMind.plan(BowlingSituation)` returns a
  `BowlingPlan(angle, target, setUp)` by asking a rulebook class, `TargetChooser`. The stock ball depends on style (a
  seamer on a good length in the off channel, a spinner fuller), and changes for rough outside the batter's off stump at
  this end (spinners aim at it from wide of the crease on its side, changing angle if they must), a visible crack, a
  field set for the short ball or a tail-ender to bounce (up to the format's bouncers an over,
  `MatchType.getBouncersPerOver`, beyond which `Bouncer` has the umpire call a no-ball), yorkers at the death, a swinging new ball, and the batter's hand (right-arm seamers
  and off-spinners go round the wicket to left-handers). A bowler who has kept a batter on strike may set them up
  (`SetUps`): after two that swing the usual way, one that swings back; after two that turn, one that goes straight
  on; after a short ball, a yorker. `BowlingSituation` holds only what the bowler can see, including where they aimed
  the over's balls to this batter.
- **Bowling it**: `Delivering`, a `TrajectoryModel`, lands the ball at the target plus a spread in length and
  line. The spread is such that the chance of landing a good-length ball in its length and line is `P_HIT` of the
  bowler's accuracy that day (accuracy plus form, less fatigue): 0.35 + 0.5 × accuracy / 100, so 60% for 50 and 80% for
  90. The spread in length is the same whatever the target.
  Swing moves the line before it lands (a seamer's swing, ball age, sky). The bowler allows for the swing they expect,
  so only its variation, which is part of the spread, takes the ball off its line. Deviation off the pitch is drawn
  from the surface where it lands (seam or spin, scaled by a seamer's seam or a spinner's movement, see
  `player-attributes.md`; a crack spreads it widely); bounce comes from the spot's bounce bias and unevenness. Wide of the crease spreads the line a little more.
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
  the format's rate scaled by `ExtraOdds`' accuracy and style terms, and no ball the pitch map shows near the stumps is a
  wide. The extras draw is still made, so as many numbers are drawn; it only decides the other extras. The other
  calculators ignore the landing.

### Perception and captaincy

`MatchStage`, what anyone can see, gains the pitch type, the visible features (cracks, rough) and the footmarks. Low and
high patches stay hidden until balls landing there have kept low or kicked, which bowlers learn from the saved
trajectories. The toss weighs the pitch type, and the bowler chooser favours a spinner at the end with rough outside the
batters' off stumps.

### Saving

A match saves its pitch (type and features) and an optional trajectory with each ball. A save without them loads with a
balanced pitch with no features, and its footmarks start from the next over.

### The page

The match state has the pitch's visible features and each ball's landing. A pitch map beside the ground shows the 22
yards, the features, and where the over's balls landed. The conditions panel describes the pitch type and features, the
commentary uses the trajectory ("pitched short", "kept low", "spat out of the rough"), and the zone a shot is aimed at
is weighted by line, length and hand (see `shot-direction.md`).

### The roller

In a multi-day match the batting side's captain may have the pitch rolled before an innings or a day's play, which
changes how all of it plays for a while. `roller.md` has the design.

## Towards a physical simulation

The trajectory is qualitative: a landing spot drawn around the target, and swing, deviation and bounce drawn from the
conditions, which `LandingEffect` turns into rating edges and a dismissal mix. A physical model would work the ball out
instead, and the design keeps the way open to it:

- **What it would model.** The release (height, the bowler's position on the crease from their angle, speed, seam
  position or spin rate and axis), flight (drag, swing from the ball's condition and the air, drift and dip for
  spinners), the bounce (each area of the pitch with its own restitution and friction, so a low patch is low
  restitution, a crack an uneven surface that throws the seam, rough high friction), and the ball's path from the bounce
  to the batter. Outcomes would come partly from geometry: whether it would hit the stumps, whether it passes the edge,
  where it meets the bat.
- **What it would build on.** `PitchSpot` and `Trajectory` are in physical units, and pitch features have a place
  and a size, so a physical model reads and fills in the same records. `TrajectoryModel` is the seam: `Delivering` is
  the qualitative implementation, and a `PhysicalTrajectoryModel` could replace it, returning a `Trajectory` (or a
  richer subtype with heights and speeds at the batter). `LandingEffect` is kept apart from the model that produces the
  trajectory, so it can keep turning trajectories into odds while geometric outcomes are added one at a time.
- **What it must keep.** The same rules as the qualitative model: its own random stream, a neutral setting that changes nothing, and
  calibration against `CalibrationReport`'s targets.

## Open questions

1. Should the user be able to set a bowling plan, through `UserCaptain`? Not for now: bowlers decide, and the user sees
   the result. What kind of ball to bowl is part of the plan too (`docs/bowling-variations.md`).
