# The roller

In a multi-day match the captain of the side about to bat chooses a heavy roller, a light one or none, before each
innings but the match's first and before each day's play after the first. It's a small choice with a real trade-off:
easier batting now, against moisture early in a match or a pitch that breaks up sooner later in one.

## What it does

`model.pitch.RollerEffect` works out what the rollers used so far are doing to the pitch now, and `apply` changes how
it plays: the whole pitch (`Match.pitch`) and any spot on it, after its features and rough (`PitchInPlay.at`).

| | Heavy roller | When |
|---|---|---|
| Flattens | takes 12% off the uneven bounce and 8% off the turn | at first, wearing off evenly over 20 overs |
| Brings up moisture | up to 20% more seam movement, for as long as the flattening lasts | from the start of a match, falling to nothing 35% of the way through |
| Hastens the break-up | up to 5 points of uneven bounce and 4 of turn, for the rest of the match | from 40% of the way through, rising to the end; the more cracks the more (a quarter of it with none, all of it with three) |

- The light roller does half of each.
- The flattening is a share of whatever is there, so it quietens a crack or the rough in proportion, and does most on
  the worn pitches where batting is hardest. The harm is in points, and shows as the flattening that hides it wears off.
- Rolling again doesn't add to the flattening: the stronger of what's left and what's new counts. Break-up does add up,
  to at most twice one heavy rolling's.
- The first innings has no choice, as the pitch is rolled for the toss and `PitchAttributes.FRESH` is how it plays then.

## Who chooses

`engine.RollerChooser` is the computer's rule, asked by `RulebookCaptain.chooseRoller`:

- In the first quarter of the match, the light roller, or none on a green seamer.
- After that the heavy one, unless the pitch has two or more visible cracks, is dry (40% of the way through) and the
  side may have to bat on it again (the first and second innings), when it's the light one.

It sees only what a captain can: visible cracks, never the hidden low patches. A computer captain who misses the call
(`Captaincy.Call.ROLLER`) sends for the light roller instead of the heavy one, or for the heavy one instead of either of
the others.

The user's own choice comes in two places, neither of which stops play:

- The page between innings lists the three with what each would do now, and their captain's advice chosen, whenever their
  side bats next, or would if they bat again rather than enforce the follow-on.
- Before the first over of an innings or a day, the batting card offers the same choice, which can be changed until the
  over is bowled (`MatchCommand.UseRoller`).

Playing on without choosing uses the advice (`Captain.rollIfDue`), so auto-play and playing a match out never wait for
it. The bowling side is told what the other captain used as it's chosen, at the end of the day before.

A side that forfeits an innings doesn't roll for it, and the choice then belongs to whichever side bats next. A super over
has no roller, as only matches with days do. A day-night match is rolled before each day's play too, in the afternoon.

The time of year needs no rule of its own. It makes green seamers likelier in April and dustbowls in September
(`time-of-year.md`), and the choice and the harm go by the type, its cracks and how far the match has gone: a green pitch is
left alone early on, and a cracked one gets the light roller while the side may have to bat on it again.

## How it's kept

The choices can't be worked out from the balls, so each `Innings` keeps them (`Rolled`: the innings' overs, the match's
overs and the roller), and a save has them from the format after `MatchMapper.WITHOUT_ROLLERS`. An innings only has them if it was started with
`offerRollers`; one without, as in any older save or an innings built by hand, is never rolled. So a match in progress
when this arrived plays its current innings out as before, and has the roller from its next.

`RollerEffect` reads only those few choices and the time gone, never the balls, so there's nothing for `PitchWear.Tracker`
to follow: the fast simulators and a full reading of the match call the same function.

A choice for an over that hasn't begun is left out of `Innings.copyAt`, so the chances of winning from the same position
are the same whether or not it had been made (`WinSimulator` has its captains choose). Declaring drops it too.

## What's shown

The pitch's description (`PitchCondition`) says what the roller has done, and still calls the pitch as worn as it is
underneath. The commentary says who used which as play starts, on the first ball after it (`Kind.ROLLER`).

## Determinism and calibration

Nothing is drawn at random. The simulator's neutral and detailed innings are outside a match, so they're never rolled and
their pins stand. Whole matches are rolled by the computer's captains in `InningsSimulator.playMatch`,
`FixtureSimulator` and the app alike.

1000 whole matches of each (`InningsSimulator.matchAnalysis`), without the roller and then with it, against the targets of
`CalibrationReport`, none of which changed:

| Runs per wicket against the first innings' | Target | Test | Four-day | Women's Test | Women's four-day |
|---|---|---|---|---|---|
| Second innings | 0.88-1.03 | 0.93, 0.94 | 0.91, 0.91 | 0.95, 0.96 | 0.93, 0.94 |
| Third innings | 0.76-0.93 | 0.87, 0.89 | 0.85, 0.87 | 0.90, 0.92 | 0.89, 0.88 |
| Fourth innings | 0.65-0.85 | 0.76, 0.76 | 0.76, 0.75 | 0.82, 0.81 | 0.81, 0.79 |
| Spin's share of the wickets (%) | 20-35 | 31.8, 31.8 | 31.9, 32.0 | 31.6, 31.9 | 31.4, 31.9 |

So the sides batting second and third gain a little from it, and the fourth innings pays for some of that. These are small
enough that some of the difference is chance.

## Decisions

- **No stop for the user.** Stopping auto-play before each day for a small choice would be a nuisance, so it's offered where
  the user already is, with a default.
- **Modest harm.** A heavy roller on a badly cracked pitch at the very end of a match costs about 4 rating points against
  seamers for good. It shouldn't decide matches.
- **The umpires' limits aren't modelled**: seven minutes' rolling, or the bowling side's right to have the pitch swept.
