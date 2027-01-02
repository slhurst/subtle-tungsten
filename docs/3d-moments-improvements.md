# Improving the 3D moments: a plan

`3d-moments.md` has the design of the 3D stage. This is a list of improvements found by playing every kind of moment
on `/dev/moments` frame by frame on 2026-12-29, in the order they're worth doing. Each item stands alone and is one
pull request unless it says otherwise. Keep the status table up to date as items are done, and put anything learnt
doing one under "Notes from the work" at the end.

The short version: the drawing is good enough, and the filming isn't. Several of the best moments (a win, a ramp, a
catch in the deep, the umpire's finger) are shot from too far away, or from behind, to be seen. Fix the cameras first.

## Decided

- **A moment takes four to nine seconds to watch** (the user, 2026-12-29), not the three to five that `3d-moments.md`
  says. That is about what the director films now, so nothing needs cutting for its own sake, and an item may add a
  shot so long as the moment stays within nine. Item 4.2 writes it down and makes the tests hold it. Since then the user
  has asked for two runs to be shown without a cut however long that takes, so running is outside the nine.
- **A review may be longer** (the user, 2026-12-29): up to twelve seconds, which is what `ReviewTrackingTest` allows
  now, since it has a second look and a verdict where another moment has only the ball.

## Status

| Item | State | PRs |
|---|---|---|
| 0.1 An unknown `moment=` says so | Done | #576 |
| 0.2 The development page's own kinds come from the director | Done | #576 |
| 1.1 A win's celebration is filmed close | Done | #574 |
| 1.2 A stroke worth seeing is replayed | Done | #575 |
| 1.3 A catch or drop in the field is replayed from beside the catcher | Done | #580 |
| 1.4 The umpire's decision is seen from in front | Done | #582 |
| 2.1 The crowd reacts | Done | #578 |
| 2.2 The bowler runs in with the ball | Done | #573 |
| 2.3 Heads follow the ball | Done | #588 |
| 2.4 A batter who is out walks off | Done | #577 |
| 2.5 Nobody holds a pose dead still | Done | #589 |
| 2.6 The field walks in | Done | #581 |
| 2.7 A stump that is hit falls | Done | #590 |
| 3.1 Players don't all look alike | Done | #584 |
| 3.2 A sky | Done | #583 |
| 3.3 Cameras that move, and a cut into a replay | Done | #586 |
| 3.4 Behind the arm, framed to who's involved | Done | #587 |
| 4.1 Sounds on the cues | Done | #579 |
| 4.2 Hold every moment to four to nine seconds | Done | #585 |

## Rules for every item

These are `3d-moments.md`'s principles, as they bear on this work.

- **The server directs, the page plays.** Which camera films what, and where anybody goes, is decided in Java
  (`engine.moment`: `Cameras`, `Movement`, `Cues`, `Party`) and tested in `MomentDirectorTest`. The stage's JavaScript
  has no unit tests, only the browser tests that it draws, so nothing that can be wrong in an interesting way goes
  there. How a figure holds itself, where a camera of a given kind stands, and what the crowd does are the page's.
- **A frame is a pure function of the script and a time.** `stage.frame` draws any frame alone, and a replay is the
  same moment played again. So nothing may be simulated from frame to frame: a falling stump, a swaying figure, a
  camera that lags are all written as closed forms of the time since a cue, as the bails and the confetti are.
- **No engine randomness.** Variety comes from the script's `seed` or from a player's name, as `BowlingAction.look`
  does, so a moment looks the same every time. `InningsSimulatorDeterminismTest` must not be touched.
- **The result isn't given away.** The page holds the score back until the telling cue (`3d-moments.md`, "The
  page"). A new shot or sound must not show or sound the result before the picture gets there.
- **Four to nine seconds.** Every item that adds a shot says how long it adds, and leaves no moment longer than nine
  seconds to watch (`Cameras.watchedMs`), or a review longer than twelve. The longest now, a catch in the field that
  ends the match, is at 8.8, so what is added to a moment with a celebration is taken from somewhere else in it.
- **A new kind of camera** is a new `MomentScript.CameraKind`, its use in `Cameras`, its place in `CAMERAS`
  (`static/moments3d/cameras.js`), the contract in `3d-moments.md` ("The contract", `shots`), the development page's
  camera choice and the README's table of its parameters. A page that doesn't know a kind films it `WIDE`, and static
  files are served `no-cache`, so the two can't be out of step for long.
- **Baselines.** Almost every item changes what `/dev/moments` draws, so CI's screenshot comparison fails until the
  baselines are taken from the run (`screenshot-comparison.md`, "Updating the baselines"). A new scene on the page is
  added to `DevMomentBalls` and to `KINDS` in `e2e/tests/moments.spec.js`.

## How to look

Build the jar first, and build it again after any change: `./mvnw -q package -DskipTests -Pfast` takes a quarter of a
minute. A stale jar is easy to miss, because the page draws something either way (item 0.1). Then run it under the
`dev` profile (README, "Key moments in 3D (development)"), and ask for single frames with `w=` (seconds into
watching), `t=` (milliseconds into the script), `camera=` and `from=…&at=…&fov=…`.

A whole moment is best looked at as a contact sheet: step `w` by half a second with Playwright (it's in
`e2e/node_modules`, and needs the software-GL flags in `e2e/playwright.config.js`), screenshot `#stage` each time, and
lay the frames out with ImageMagick's `montage`. Two frames in a row that are the same picture are a finding in
themselves (item 2.5). Each item below gives the queries that show its problem; they all follow
`/dev/moments?`.

What the director films now, and how long it takes to watch, measured from `/dev/moments/script/{kind}`:

| Scene | Shots | Watched |
|---|---|---|
| Four (`ramp`, `reverseSweep`) | `BEHIND_ARM`, `WIDE` | 4.5 to 4.7 s |
| Six (`switchHit`) | `BEHIND_ARM`, `FOLLOW_BALL` | 5.0 s |
| Hit wicket, bowled | `BEHIND_ARM`, replay `STUMP` | 5.6 s |
| Stumped, an edge caught or dropped | `BEHIND_ARM`, replay `SIDE_ON` | 5.7 to 6.7 s |
| Five wickets | `BEHIND_ARM`, replay `STUMP`, `CELEBRATION` | 6.8 s |
| Dropped in the field | `BEHIND_ARM`, `WIDE`, replay `FOLLOW_BALL` | 7.2 s |
| Fifty, hundred | `BEHIND_ARM`, `WIDE`, `CELEBRATION` | 7.2 to 7.3 s |
| Winning runs | `BEHIND_ARM`, `WIDE`, `WIDE`, `WIDE` | 7.4 s |
| Run out | `BEHIND_ARM`, `WIDE`, `WIDE`, replay `SIDE_ON` | 8.0 to 8.2 s |
| Final wicket, caught in the field | `BEHIND_ARM`, `WIDE`, replay `FOLLOW_BALL`, `WIDE` | 8.8 s |

A replay is at 0.3 of real speed, so each 100 ms of the script it covers takes a third of a second to watch.

## 0. The development page

Do these first: the rest is checked by eye on this page, and at present it misleads.

### 0.1 An unknown `moment=` says so

`dev/moments.js` plays `bowled` for a `moment` it doesn't know (`chosen = TITLES.hasOwnProperty(…) ? … : "bowled"`).
With a jar from before the ramp was added, `moment=ramp` drew a batter being bowled, and nothing said why. Show the
status line's "can't be played" message instead (`failed`), which the browser tests already look for.

### 0.2 The development page's own kinds come from the director

`bowled`, `lbw`, the three catches, `four`, `six` and the reviews are written out in `dev/moments.js`, with shot lists
of their own that the game never plays: its four takes 8 s to watch where the director's takes 4.5 s, and its catch in
the deep 10.5 s. So looking at them doesn't check what a user sees. Make them the director's (`DevMomentBalls`), as
the later kinds are. `reach`, `stroke` and `salute` change a script after it's made, and work on either. Keep one
hand-written script if a test needs a script that no ball produces. The page's queries and `KINDS` stay as they are;
every baseline changes.

## 1. Filming

### 1.1 A win's celebration is filmed close

- **Now.** `Cameras.shots` ends with `p.win() ? WIDE : CELEBRATION`, so the heaviest moment there is (weight 100) ends
  with two seconds of figures twenty pixels high. See `moment=winningRuns&w=7.3` and `moment=finalWicket&w=8.5`.
- **Change.** Film it `CELEBRATION`. The page's `CELEBRATION` camera already stands further back for the fielding
  side (13 m against 8.5 m); check by eye that eleven running in fit, and that two batters meeting half way are both
  in the picture, since the camera aims at one celebrant's place as the shot ends (`viewOf`, `party`). If they don't,
  aim it between the two batters for a win.
- **Tests.** `MomentDirectorTest` expects `WIDE` last for a chase won and a side bowled out.
- **Adds** nothing.

### 1.2 A stroke worth seeing is replayed

- **Now.** A boundary is `BEHIND_ARM` until 150 ms after the bat (`CUT_AFTER_MS`), then `WIDE` or `FOLLOW_BALL`, with
  no replay. The ramp, the reverse sweep and the switch hit have poses of their own (`poses.js`, `stroke`) that look
  right from the stump camera, and no script films them from it. Compare `moment=ramp&w=2` with
  `moment=ramp&t=3048&camera=STUMP`.
- **Change.** In `Cameras`, for `Scene.Boundary`, add a slow-motion `STUMP` replay from as the ball pitches to about
  350 ms after the bat, after the live shots and before any celebration, when the stroke is an unorthodox one
  (`Shot.kind`) or the ball went for six. An ordinary four gets none. `Scene.Boundary` needs to know the stroke.
- **Tests.** `MomentDirectorTest`'s boundary cameras, and its bound of 6 s on a plain four or six
  (`camerasShowAFewSecondsAndReplayWicketsInSlowMotion`), which a six now passes; `docs/unorthodox-shots.md` says what
  3D shows of them.
- **Adds** about 2 s to those boundaries, which are the shortest moments: a six goes from 5 s to 7. One that is also
  a milestone or the winning hit is already at 7 or more, so there the replay is left out, or the wide shot before the
  celebration gives up the time.

### 1.3 A catch or drop in the field is replayed from beside the catcher

- **Now.** `Cameras.caught` replays one that isn't an edge with `FOLLOW_BALL`, whose camera is 22 m behind the
  striker. The catcher is about a twentieth of the picture's height, and the striker fills a corner. See
  `moment=finalWicket&w=5.8` and `moment=dropped&w=6.4`.
- **Change.** A new camera kind (say `CATCH`), which the page films from 10 m or so from where the ball is caught, on
  the striker's side of it and a little to one hand, low, looking at the catch, so the ball comes towards the picture
  and the catcher fills a third of it. `viewOf` already works out `caught`. A dive must stay in the picture
  (`moment=caughtSlip&reach=1.7` is the slips' version of that problem, already solved by `besideTheCatch`).
- **Tests.** `MomentDirectorTest` expects `FOLLOW_BALL` for these twice; a new scene on the page isn't needed, as
  `dropped` and `finalWicket` show it.
- **Adds** nothing.

### 1.4 The umpire's decision is seen from in front

- **Now.** An LBW's finger and a review's verdict are filmed `BEHIND_ARM`, from behind the umpire, whose back is all
  that's seen. See `moment=lbw&w=3.6` and `moment=reviewOverturned&w=9.5`.
- **Change.** A new camera kind (say `UMPIRE`), close on whichever umpire the `FINGER` or `VERDICT` cue names, from
  the striker's end of them. For an appeal, cut to it a little before the `FINGER` and hold it for under a second,
  which is how television keeps the answer back, then go on as now. For a review (`Cameras.review`), the last shot
  starts on the umpire for the verdict and then goes to the celebration. A stumping's and a run out's answer is the
  square-leg umpire's.
- **Tests.** `MomentDirectorTest`, `ReviewTrackingTest`. Check that the telling cue is still inside a shot at normal
  speed, or the page tells the result during a replay.
- **Adds** nothing if the time comes out of the `BEHIND_ARM` shot it interrupts, and a review stays within its
  twelve seconds.

## 2. Life on the field

All but 2.4 and 2.6 are the page's alone.

### 2.1 The crowd reacts

`bounceCrowd` (`ground.js`) has the crowd up and down, and `celebrate` (`moments3d.js`) only calls it for a season's
moment: a match's crowd never moves, even with a six among them (`moment=six&ground=big&w=6.5`). Call it from the
telling cue of a boundary, a wicket and a celebration, more for a six or a win than a four. The page doesn't know
which side is at home, so everyone reacts alike unless the setting is made to say.

### 2.2 The bowler runs in with the ball

The ball is hidden before its first keyframe, which is the release (`ballAt`), so the bowler runs in empty-handed
(`moment=fiveFor&t=2450&from=5.5,1.5,-8.5&at=0,1.1,-10.8&fov=30`). Before the release, draw it in the bowling hand
(`figure.handR`, as a caught ball is drawn in the catcher's), with no trail.

### 2.3 Heads follow the ball

Every stroke's pose looks towards the bowler (`TOWARDS_BOWLER`), the non-striker faces down the pitch and the umpires
never turn, so a second after a six the striker is frozen in the follow-through looking at where the bowler was
(`moment=switchHit&t=4200&camera=STUMP`). After the `BAT` cue turn `look` to the ball, as fielders already turn to
it, for the striker (unless they're out: `beaten` has its own), the non-striker and both umpires. A pose's `look` is
in the figure's own space, mirrored for a left-hander.

### 2.4 A batter who is out walks off

The striker's track ends with the stroke, so they stand at the crease while the fielders run to the bowler, and those
coming from behind the wicket run through them (`moment=fiveFor&t=5600&camera=STUMP`). In `Movement`, a batter who is
out starts to walk off a second or so after they know (the page's `dismissedAt` has when), away from the celebration,
and `party`'s `gather` sends nobody through where a batter stands. The page's `beaten` pose already has the head down
and the bat hanging; check that a walk at that speed looks like one, since `running` is all there is for legs.

### 2.5 Nobody holds a pose dead still

- An appeal, arms up and a milestone's salute are single poses, so two frames half a second apart are the same
  picture (`moment=hundred&w=6.6` and `w=7.1`). `cheering`'s jump has died away after a second. Give each a little
  movement written from the time since its cue: an appeal that bounces and turns to the umpire, a fist that pumps, a
  bat that waves.
- A batter stumped, and one run out, has no reaction (`dismissedAt` leaves them out on purpose, since a run out's
  script doesn't say which batter is out). A stumping does say, so the striker can look round as one bowled does.
- The partner does set off to a batter who has reached a milestone (`Movement.party`), 400 ms late and at a jog, and
  covers about 7 of the 17 metres before the script ends, so is never in the picture. Start them sooner or faster, or
  let the camera take in both once they're close.
- Anyone standing has no movement at all, which shows in slow motion. A breath and a shift of weight, out of step
  from one figure to the next by the script's seed, is enough.

### 2.6 The field walks in

A fielder with no part in the ball has one keyframe. In `Movement`, have those in the ring and beyond walk a couple
of metres towards the striker during the run-up and stop as the ball is let go, as fielders do. A fielder's place
when the ball is hit is what `Strokeplay` and the field were worked out from, so they must end where they stand now,
and start further back.

### 2.7 A stump that is hit falls

`poseWicket` leans a struck stump by 40 to 65 degrees and leaves it there, as if stuck in the ground at that angle
(`moment=bowled&t=4500&camera=STUMP`). A stump hit hard (no `actor` on the `STUMPS` cue) should come out and fall
flat, or cartwheel, by the seed; one broken by hand stays as it is.

## 3. Look

### 3.1 Players don't all look alike

There is one skin colour and one build (`colours.skin`, `BODY`), and hair only as a women's ponytail, so a helmet
taken off for a hundred shows a bald head (`moment=hundred&w=6.6`). The engine has no heights or looks, so make them
up from each player's name on the server, as `BowlingAction.look` makes up an action, and send them in the cast: a
tone, a height within a few per cent, a hair colour. A player then looks alike in every moment. The page needs a
material for each tone instead of the one, and hair under the helmet. A season's side (`squad1` to `squad11`) wants
the same.

### 3.2 A sky

The sky is one colour (`SKIES`): no cloud for `CLOUDY` or `OVERCAST`, no rain for `RAIN`, nothing at night but dark.
A gradient to the horizon, a few clouds placed by the match's seed, streaks of rain written from the time, and at
night a pool of light and a shadow towards each pylon. See `moment=six&ground=overcast&w=3` and
`moment=four&ground=night&w=5`.

### 3.3 Cameras that move, and a cut into a replay

Only `FOLLOW_BALL`, `TRACKING` and the season's cameras move; the rest are locked off, and every cut is hard. A slow
push in on a celebration and on the stump camera (a function of how far through the shot it is, as the season's
`through` is), and a short wipe or flash as a replay starts (a function of the time watched, so a single frame still
draws the same).

### 3.4 Behind the arm, framed to who's involved

`BEHIND_ARM` is wide enough to keep a gully in, so with no close catcher in the play half the picture is grass
(`moment=lbw&w=1`). Let the page narrow it to the bowler, the batters, the keeper and whoever the script's cues name.

The pitch's rough and cracks still aren't drawn, because no script carries them (`3d-moments.md`, "Overview"); they
could come once in the setting.

## 4. Sound and pace

### 4.1 Sounds on the cues

`moments.js` acts on one cue, the telling one, and plays the ball's sound then. The stage already tells it every cue
(`onCue`), each once, so a replay doesn't repeat them. Play the bat's knock on `BAT` (not for a `LEAVE` or a `MISS`),
the stumps on `STUMPS`, a shout on `APPEAL`, and applause for a milestone (`sound.js` has `bat`, `four`, `six` and
`wicket`; the wicket's is the clatter and the crowd together, which want separating so that the clatter isn't heard
twice). A bat's knock before the result is what the picture shows too, so it gives nothing away.

### 4.2 Hold every moment to four to nine seconds

- **Now.** `3d-moments.md` says three to five seconds ("Rare, short and skippable"), and nothing plays that short.
  The table above has 4.5 to 8.8. The tests allow more than was decided: `MomentDirectorTest` lets a moment with a
  celebration run to 12.5 s, and one of those it tries, a run out that ends the match, is probably past nine (a run
  out is 8 s before its celebration's 2 s).
- **Change.** Say four to nine seconds in `3d-moments.md`, where the principle is and under "Risks". Bring the
  tests' bounds to it: at least 4 s for anything with a replay or a celebration, and at most 9 s for every script the
  director makes. Cut whatever then fails: a run out's two wide shots take 4.5 s between them, and the live
  `BEHIND_ARM` shot of a wicket runs half a second into the celebration before the replay (`INTO_PARTY_MS`).
  `SimulatedMomentsTest` plays seeded matches in detail, and is the place to check that no real ball's script is
  over.
- **Reviews** may run to twelve seconds, which is what `ReviewTrackingTest` allows a tracked one now (7 to 12 s), and
  the development page's run to 11 or 12. Say so in `3d-moments.md` beside the nine, and hold a review whose second
  look is from side on to the same twelve, which no test does yet.

## Open questions

1. **Should the crowd take sides (2.1)?** It needs the setting to say which side is at home. Suggested: not yet.
2. `3d-moments.md`'s own question 4 (a moment again from other angles) gets easier with 1.3 and 1.4's cameras.

## Notes from the work

- **1.1** The batters who have won start up to 14 m apart, so the lens starts wide and closes in as they meet, rather than
  waiting on an empty picture for them to run into it.
- **1.2** The replay is left out of a boundary with something to celebrate. It shows 350 ms either side of the bat, so a
  spinner's slower ball doesn't make it longer.
- **1.3** A ball put down in the field used to fall on through the catcher, which nobody could see from 22 m away. It now
  pops out in front of them (`Flight`). The camera goes to whichever hand has the clearer view, and well round to the side
  of a catch close in, where the striker would be in the way.
- **1.4** The cut to the umpire is from 300 ms before the finger to 550 ms after. A side that goes on celebrating for less
  than half a second more isn't cut back to, as that's only a flicker. An umpire who gives a reviewed appeal out at first
  is cut to as well. A bowler or a non-striker can stand between the camera and the umpire at the bowler's end, so it
  goes to whichever side is clear.
- **4.2** Over the seeded matches, a run out that ended one took up to 12.1 s and an edge that carried a long way 13.4,
  because its slow-motion replay alone was 7.2. `Cameras.shorten` cuts down whatever is over nine, taking first what is
  missed least: how far into the celebration the picture comes back from the replay, the batters setting off, the
  aftermath, the run-up, and the start of the replay. An edge's replay is at most a second of the script.
- **3.3** The band is HTML over the canvas, like the replay tag, and isn't drawn when one camera is asked for
  (`camera=`). Only the way into a replay has one, not the way out.
- **3.4** A bowler running up is behind the umpire, so the picture can't be much narrower until the ball is let go, and
  closes in then. The bowler's umpire isn't one of those it's framed to, and can be cut off at the knees. The rough and
  the cracks still aren't drawn.
- **2.4** The walk only shows in a moment with a celebration, as any other wicket's script is over about when the batter
  would set off. A run out's batter can be told apart after all, by the end the wicket is broken at, so either one
  walks. The page only had running legs, so it has a walking pose now, which a fielder walking in (2.6) can use.
- **0.2** No test needed a script that no ball produces, so the page has none of its own left; `script=` still plays one from a file.
- **4.1** The sounds have been checked to play without errors, but not by ear, which is worth doing.
- **2.6** Who walks in is by the position's `Depth` and not by metres: the slips to a quick bowler stand as far from the
  bat as some of the ring.
- **3.1** A ball already carries the non-striker (`BallResult.nonStriker`), so everyone but the umpires has a name to
  be made up from. A season's side is the one the user last picked in one of the formats, captain first; if they've
  never picked one, its players are made up.
- **2.2.** A hand is as big as the ball, so a ball drawn at the middle of one can't be seen. `ballInHand` (`figures.js`)
  puts it in the fingers, for a caught ball as well as the bowler's.
- **2.3.** A batter's feet have to turn as well as their head, or a ball hit behind them is out of sight. Which way round is
  taken from where the ball ends up, so that the head doesn't swing about as the ball goes by.
- **2.5.** The swaying moves only the hips, the lean and the head. The hands stay where the pose has them, so a ball or a
  bat is still met where the script has it.
- **3.2** The page isn't told the match's seed, so the clouds go by one made from the ground as built, which is the same
  for every moment of a match.
