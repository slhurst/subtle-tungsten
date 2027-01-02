# Key moments in 3D

## Overview

A ball is shown as a line on the ground picture, a dot on the pitch map, a line of commentary and, for a wicket or a
boundary, a flourish on the scoreboard (`atmosphere.js`). The balls that matter also get a few seconds of 3D: the
bowler runs in, the ball swings, pitches where it really pitched, and the off stump goes, or the catch is held at
second slip, or the ball clears the rope at long on into the stand the user built last winter. Everything else is quick.

A career's fixture has a ground with stands, a boundary, floodlights, a crowd and two clubs' colours, and a season has
moments of its own (a title, a promotion, a cup win); see `league.md`.

- **Scripts** cover any ball off the bat, left or missed, bowled, LBW, caught, boundaries, run outs, stumpings, hit
  wicket, dropped catches and missed stumpings; the batters run the runs of any ball, and a milestone or a win is
  celebrated for a couple of seconds longer (`Party`). Over six seeded matches played in detail, about one in
  twenty-five of the dismissals, missed chances and boundaries need the ball moved more than 15 cm from where its saved
  movement takes it (`SimulatedMomentsTest` has the count and the most it allows). Wides, byes and leg byes, and the
  dismissals that aren't about the ball (obstructing the field, hit the ball twice, retired out, timed out), have no
  script and keep the flourish.
- **The stage** (`static/moments3d.js`, `createStage`, and its parts in `static/moments3d/`) plays any script in the contract's shape. The development page
  (`/dev/moments` under the `dev` profile) plays one of each kind, at a few made-up grounds, with the scripts the
  director makes of made-up balls (`/dev/moments/script/{kind}`, `/dev/moments/season/{kind}`). The pitch's
  marks (rough and cracks) aren't drawn, because a script doesn't carry them.

`3d-moments-surprises.md` lists the behaviour that might not be expected, and `3d-moments-improvements.md` plans what
to improve next, with a status table.

## Principles

- **The picture follows the result.** The engine has decided the ball before anything is drawn, as `Strokeplay.place`
  works a shot out from its result. The 3D never decides anything, and never shows what didn't happen: a ball that
  bowled the batter hits the stumps, even if the saved swing and deviation alone would have missed them. What the
  engine modelled (landing spot, swing, deviation, bounce, the shot's angle and reach, the fielder) is shown as it
  was; what it didn't (height, timing, the last few centimetres) is solved to fit.
- **The server directs, the page plays.** The geometry is worked out in Java, where it can be tested and counted by
  JaCoCo, and sent as a script of keyframes in metres. The JavaScript only draws it. The browser tests
  (`browser-tests.md`) only check that it draws, so nothing that can be wrong in an interesting way goes there.
- **No engine randomness.** A script is a pure function of the saved ball, the field and the ground. Where it needs
  variety (which way the bails fly), it comes from the match, innings, over and ball numbers, as the made-up shots of
  old saves do, so a moment looks the same every time it's replayed. `InningsSimulatorDeterminismTest` isn't touched.
- **Nothing is saved.** Scripts are rebuilt from the scorecard on each request, as minds are.
- **Rare, short and skippable.** A moment takes four to nine seconds to watch, a ball run for two or three as
  much longer as the running takes (beyond four seconds of it, as it's never cut), a review up to twelve (it has a
  second look and a verdict as well), and most overs have none. The skip key skips it,
  `prefers-reduced-motion` never shows one, and the user can turn them down or off. The replay speed doesn't
  decide whether one is shown: the instant speed shows an over at once but for a ball whose moment is played.
- **The page works without it.** No WebGL, a lost context or a failed load falls back to the flourish. The canvas
  is hidden from screen readers, who are told the result by `app.js` already.
- **No build step, no assets.** The page's scripts are plain files and stay so. Figures and stands are built from
  primitives in code, in club colours, so there are no models or textures to source, license or load.

## Design

### Which balls are moments (`engine.moment`)

The server decides which balls are moments, as the page can't know a fifty, a hat-trick or the winning runs from a
ball's symbol. `MomentRule.of(match, innings, stakes)` gives, for each ball of each over, a
`Moment(kind, weight)` or none. It needs the match to know that the innings' last ball ended it. A ball that is
several things has the kind listed first here, at the weight of the heaviest:

| Kind | When | Weight |
|---|---|---|
| `RESULT` | the ball a match is won, lost or tied on: the winning runs, the final wicket, or the last ball of the overs | 100 |
| `RECORD` | the ball that breaks one of a career's records (`docs/record-books.md`) | 95 |
| `MILESTONE` | the run that brings up a fifty or any hundred, or a bowler's fifth wicket of the innings | 75 for a fifty (60 in a multi-day match), 85 for five wickets, 90 for a hundred |
| `REVIEW` | a review, either side's, whatever came of it | 75 |
| `INJURY` | a ball that hurts the batter, who retires | 80 |
| `WICKET` | any dismissal | 55; 70 for a set batter's; 95 for a hat-trick ball |
| `SIX` | a six off the bat | 45 |
| `FOUR` | a four off the bat, so not byes or wides that reach the rope | 20 |
| `DROPPED` | a dropped catch or missed stumping | 45 |

A batter is set on 20 in a T20, 30 in a 50-over match and 50 in a multi-day one. A fifty and a set batter depend on
the format because the default threshold has to let through about the same share of a match in each
(`MomentRateCalibrationTest` measures 3.3 a T20 innings and 1.2 a four-day session).

The weight rises by 25 while the match is on the line: a chase in its last five overs that needs between four and
twelve an over, or one with two wickets or fewer in hand and thirty or fewer to get. It rises again by the
`Stakes` passed in (from the `Career`, when the match is one of its fixtures, by `FixtureStakes`): 5 for a cup tie,
10 for a semi-final and 15 for the final; and for a league fixture among a club's last three that can still decide
something, 15 for the County Championship's title and 10 for promotion or relegation. "Can still decide" is judged cheaply from
the table as it stands: the club across the line from one of the two (the last club in the places if it's outside
them, the first outside if it's in them) is no more points away than that club can still win. So any wicket of a
cup final is a big moment, and a multi-day fifty in a relegation decider is. Any other match has `Stakes.NONE`.
The user's setting is a `MomentThreshold`: off, big moments only (70, the default), or every wicket and six (40).
Fours only pass a threshold when the match is on the line.

`MatchState.Ball` gains `moment`, and `atmosphere.js` takes its flourish and sound from that rather than `ballKind`.
Every moment gets its flourish whatever it weighs, except a dropped chance and a review that ends not out, which
have none; the threshold only governs the 3D.

### The script (`engine.moment`)

`MomentDirector.script(ball)` takes a `MomentBall` (the saved ball, its bowler, the field as placed, the end, the
boundary and the numbers it's seeded from) and returns a `MomentScript`, sent on the ball only when it has a moment:

- `ground`: the boundary's radius in metres on each bearing, so a `Shot`'s reach (a percentage of the way to the
  rope) and each fielder's place become metres.
- `tracks`: a list of `Track(actor, keyframes)`, each keyframe a time in milliseconds and a place (x, y, z in metres
  from the middle of the pitch). The actors are the ball, the bowler, both batters, the keeper, the nine fielders and
  both umpires.
- `cues`: timed events with no place: `RELEASE`, `PITCH`, `BAT`, `STUMPS`, `CATCH`, `DROP`, `GATHER`, `THROW`,
  `TAKE`, `ROPE`, `APPEAL`, `FINGER`, `CELEBRATE`, `WALK_OFF`. The page hangs poses, sounds and the stumps' flight off them.
- `shots`: the cameras, each a kind and a span: `BEHIND_ARM`, `SIDE_ON`, `STUMP`, `FOLLOW_BALL`, `WIDE`,
  `CELEBRATION`.

The ball's path is in three legs, each a simple ballistic curve:

1. **Release to pitch.** From the bowler's hand (height from the bowler, side from `Trajectory.angle` and their arm,
   speed from `speedInMph`) to `Trajectory.landed`, bent by `swingCm`. A full toss has no bounce.
2. **Pitch to batter.** Moved by `deviationCm`, with height from the length, the speed and `Bounce`. For a ball that
   bowled the batter, was LBW, was edged or was left, the height and the last of the movement are solved so it
   arrives where the result needs it.
3. **Off the bat.** Along the `Shot`'s bearing to its reach, in the air if `aerial`, ending at the fielder's place,
   the rope, or the stand. A `Shot.NOWHERE` ball has no third leg.

Fielders stand where the `Field` puts them, and the one the shot went to (`Scene.Played.fielder`, or whoever is
nearest to where it was going) fields it (`Flight.Gather`): they come in and cut off a ball along the ground where they
first can, stop a stride short of it, pick it up (`GATHER`) and, if there were runs, throw it in to the keeper, who has
come up to the stumps and takes it in front of them (`THROW`, then `TAKE`, from when the keeper has it wherever they
go). Nobody was run out, so the throw never gets there before the batters are home, and a fielder who has the ball
early holds it for up to a moment (`Flight.HELD_AT_MOST_MS`). The fielding fits the runs, as a run out's does: a ball
that would have been in a hand too soon for the runs that were run wasn't cut off but fetched from where it stopped,
and if that is still too soon it wasn't hit so hard and the fielder was slower to it. A ball with no run to it is
picked up and kept, and one nobody gets to while the moment lasts is still being chased as it ends.

The numbers in it aren't fitted to anything but the eye, on `/dev/moments`. The chase (6.5 metres a second), the
reaction, the pick-up and the throw (26 metres a second, about 58mph) are the run out's, which were there first and
are about what a good fielder manages. The rest were set by watching: held for more than `HELD_AT_MOST_MS` a fielder
looks to be wondering what to do with the ball; `HOME_FIRST_MS` is as little as still shows the bat grounded before
the ball is taken; and a throw more than `LATEST_THROW_MS` late arrives after the picture has moved on. Whoever
changes one should watch `hitOnGlove` (a single, cut off and thrown in) and `winningRuns` (two, fetched and held).

A run out adds the batters' running and the throw: the ball goes where its `Shot` says, the fielder gathers it and
throws to the end the batter out was running to (which follows from the runs completed and `nonStrikerOut`), and how
fast the batters ran is solved from how long that took, so that the one out is a stride or three short as the wicket is
broken. Batters who would have had to dawdle hesitated first. For ones who would have had to sprint, a fielder who had
the ball before another run was taken on held it for up to `HELD_AT_MOST_MS`, and beyond that the ball was hit softer
and gathered later. Between runs the batters pull up for the crease, turn in a fifth of a second and get into their
stride again (`Flight.Running`), so two runs take longer than twice one. Whoever goes to the ball or up to the stumps
does so at a jog at least, setting off later for a ball there's no hurry to, as a figure creeping along looks to be
sliding. Whether the throw hits or is taken at the stumps comes from the ball's numbers, unless the scorecard gives the
run out to the keeper or the bowler.

A ball that is the occasion for more (`Moment.Celebration`: a batting or bowling milestone or record, or a win for
either side) is scripted as what it is, and then held for a couple of seconds more: the cue says whose it is, the fielding
side runs in to the bowler or the batters to each other, and the last camera shot is the celebration's.

A ball that hurt the batter, who retires, is shown hitting them (`Hurt`). The engine says only that it hurt them and
how badly (`RetiredHurt.injury`), so where it hit is made up to fit: a concussion is always a blow on the helmet,
whatever became of the ball; any other hurt is a blow in the ribs off a ball the batter didn't hit (a `Scene.Struck`,
which a leg bye that hurt is too, though an extra otherwise has no script), and a rap on the gloves off one they did,
which is how the ball still goes where the scorecard says. The ball's height and line are fitted to where the batter's
helmet, ribs or hands are, as they are to the stumps for a ball that bowls them. Any runs are still run; then the
batter gives in to it, their partner, the keeper, the bowler and the two nearest fielders come over, the blow is shown
again in slow motion and the last shot is close on the batter (`STRIKER`, which is filmed from their off side, so
nobody stands there or crosses it on the way). Nothing is celebrated on such a ball, and one that was
also a chance put down is shown as the chance.

The director is given the ball's saved `Trajectory`, `Shot` and field, not the client's rounded copies. A ball with
no trajectory (an old save, or a calculator that doesn't land balls) gets one made up from its numbers, as its shot
already is; if that can't be made to fit the result, it has no script and keeps the flourish.

### Reviews

An `Appeal` records what was appealed for (LBW or a catch behind), what the umpire gave, whether the batter really
was out, how doubtful the side that could review was, and what came of it. It doesn't record why: not where the pad
was struck, nor where the ball was going, and it has no umpire's call (a review finds the umpire right or wrong, and
one that finds them right costs the review). So for an LBW, `BallTracking` chooses what wasn't modelled, to tell a
story that ends in the verdict:

- Where the ball pitched is the saved landing spot, judged by the lines the engine uses (`Line`): outside leg is
  beyond the leg stump, which is where the engine gives nobody out LBW.
- The pad is struck near where the saved deviation takes the ball, at a height near the one its length and bounce
  give, between 0.7 and 2 metres in front of the stumps. The search is over those three, and takes the story that
  moves the ball least from its saved line (height and the batter's stride cost less, since nothing saved fixes them).
- From the pad the ball is carried on exactly as it was going, with no bend, to the plane of the stumps.
- The three judgements are read off that picture, never set apart from it: the impact is in line if the ball's
  middle is between off and leg stumps, and umpire's call if less than half of it is; the ball is hitting if its
  middle is within the stumps' width and height, and umpire's call if it only clips them by less than half its width.
- The verdict follows as the law has it: not out if it pitched outside leg, struck outside the line (the engine's
  batters always offer a stroke to a ball that's appealed for) or was missing; otherwise the umpire's decision if
  anything was umpire's call; otherwise out. Only stories that give the engine's verdict are considered.
- A review that found the umpire right when the side that asked was very sure (a doubt of 70 or more) is shown as
  umpire's call when a story within reach makes it one, and no other review is. The side still loses its review, as
  the engine has it.
- If no story within reach gives the verdict (a ball saved as out that pitched outside leg, or one too wide to
  have struck a pad), there is no tracking, and the review is shown as a catch behind's is.

A reviewed catch behind, and an LBW without tracking, is looked at again from side on in slow motion.

When play stops for the user to decide on an appeal, its ball is shown as the umpire gave it, with its flourish but
without a script, even for a batter given out: a review may take the dismissal back, and the picture never shows one
that didn't stand without the review that undid it. Once the decision is settled, by the user or by their captain,
the reply carries that ball's script though the page has shown the ball (`MatchService` counts it as not shown): the
review, or the wicket if the decision was left to stand. The page goes back to that ball and replays from it
(`settledFrom` in `app.js`), so the verdict and the choice of the next batter follow the picture. A not out left to
stand is no moment.

### The contract

The script is what the Java and the JavaScript agree on, so its shape is fixed here. The records are client DTOs
(`api.dto.toclient`), and Jackson writes them as they are.

- **Axes.** Metres, from the middle of the pitch. The ball is always bowled towards `+z`, whichever end it was really
  bowled from, so the striker's stumps are at `z = +10.06` and the bowler's at `-10.06`; `y` is up; `+x` is a
  right-hander's off side, so a left-hander's off side is `-x`. A `MatchState.Shot` bearing `b` (clockwise from
  straight past the bowler, seen from behind the striker) is the direction `(sin b, 0, -cos b)` from the striker.
  `end` says which end it was bowled towards (`A` or `B`), for a ground that isn't the same all the way round: the
  page turns the ground half way round for `B`, never the action.
- **`MatchState.Ball.moment`** is `null` or a `Moment(kind, weight, script, scoreline)`: `kind` is one of the kinds
  above, `weight` is 0 to 100, `scoreline` is the batting side's score as it stood before the ball and after it
  (`Scoreline(before, after)`, worded by `match.Scorelines`, e.g. `"Kent 145/3 (17.2 ov), need 32 runs from 16
  balls"`, or with the lead in an innings that isn't a chase once the other side has batted), and `script` is `null`
  when the moment has no script and keeps the flourish. That's when it can't be scripted, and also when the page
  wouldn't play it:
  - its weight is below the page's threshold (see the `moments` header), or below every threshold, as a four's is
    unless the match is on the line;
  - the page has been sent the ball before. The over's balls are sent again from the first with every reply, but a
    script comes only on the balls bowled since the `position` the request carried, which are the only ones the
    page replays. A request with no `position` gets them all.
- **The `moments` header.** The page says which moments its user wants in a STOMP header on every message it sends
  (beside `content-type` in `app.js`'s `send`): `moments`, one of `OFF`, `BIG_MOMENTS` or `EVERY_WICKET_AND_SIX`
  (`MomentThreshold`). Without it, or with anything else, the server takes the default, `BIG_MOMENTS`. A page that
  can't or won't play any (no WebGL, `prefers-reduced-motion`) sends `OFF`. It's a header
  because it goes with every message whatever its payload. The setting only decides which scripts are sent: every
  moment still comes with its `kind` and `weight`, and the page still checks the weight against the setting itself.
- **`MomentScript(seed, durationMs, end, ground, cast, tracks, cues, shots, tracking)`.** `seed` is the number the
  page takes its variety from (made from the match, innings, over and ball numbers). `tracking` is `null` unless the
  ball was a reviewed appeal for LBW that ball-tracking could be found for.
- **`ground`** is `MomentGround(boundaryM, stands, floodlights, crowd, sky, light, boards, boundary)`. Only
  `boundaryM` and `boundary` are in a script from the server: the rest is the same for every moment of a match, so
  it's sent once (see the setting, next) and is `null` in the script. A script may carry any of it itself, as the
  development page's do, and what it carries is used before the setting's. `boundaryM` is the rope's average radius;
  a match outside a career gets a default (`MomentBall.DEFAULT_BOUNDARY_M`). `boundary` is the rope's distance on
  each of 16 bearings (as `Boundary` has them, bearings as the stands' below), or `null` for a round rope, a circle
  `boundaryM` about the middle of the pitch, which is how a page that doesn't know of `boundary` draws every rope.
  A shot's or a fielder's reach is a percentage of the way to the rope in its direction from the striker's popping
  crease, so the rope is nearer behind the striker than in front, and a six on a short side lands as far past the
  rope as one on a long side does. The stands start behind the furthest the rope comes along each of them.
  - `stands` is a list of `MomentStand(name, fromDeg, toDeg, rows, state, fill)`, in order round the ground and
    never overlapping; an empty list is a ground with none, and `null` is a ground that doesn't say, which the page
    gives its plain stands. A bearing is in degrees round the ground from the middle of the pitch: 0 is straight
    beyond end `A`, and the direction of bearing `b` is `(sin b, 0, cos b)` when the ball is bowled towards `A`, and
    the opposite when it's bowled towards `B`. `fromDeg` may be below 0 and `toDeg` above 360. The front row is 6 m
    behind the rope, and each of the `rows` is 0.8 m further back and 0.45 m higher, with two seats to the metre
    along it, so a stand's rows and length are its capacity. A `Ground` doesn't say where its stands are or what
    shape, so `Stands` makes both up the same way every time: about eight times as long as deep (from 3 rows to 36),
    in the ground's order, the first centred behind end `A`, with equal gaps; and if they don't fit round the rope
    they're all shortened and deepened to hold as many, to 80 rows at most. `state` is `OPEN`, `CLOSED` (being extended: its seats are
    there, bare, behind scaffolding) or `BUILDING` (a new stand going up: half its rows, scaffolding and a crane).
    `fill` is how much of it is filled, 0 to 1, and is 0 unless it's open.
  - `floodlights` is `NONE`, `OFF` or `ON`. They're on for a league T20 at a ground that has them, which is played
    into the evening.
  - `crowd` is `Crowd(home, away, homeShare)`: the two clubs' colours as CSS hex colours, and how much of the crowd
    is the home club's (half at a neutral ground; otherwise 90%, less 3% for each point of the clubs' rivalry). The
    page puts about six in ten of the crowd in one colour or the other. The fill is the crowd the fixture's first
    day is expected to draw (`AttendanceModel`, as the gate will be worked out, without its chance) over the open
    seats.
  - `sky` is `CLEAR`, `CLOUDY`, `OVERCAST` or `RAIN` (rain stops play at some time today), from the match's weather;
    `light` is `DAY`, or in a match under lights `EVENING` in its first innings and `NIGHT` in its second.
  - `boards` is a list of `Brand(name, colour, trim)`: the sponsors on the boards 1.6 m behind the rope, each a name
    to write in `trim` on `colour` (CSS hex colours). The page lays boards 5 m long all round, the sponsors taking
    turns, with gaps in front of the sight screens. An empty list or `null` is a ground with none. For a league
    fixture they're the home club's sponsors this season: whoever has its boundary boards first, then its shirt,
    ground name, T20 shirt and kit, each once; the cup's headquarters has none.
- **The setting.** `MatchState.setting` is `MomentSetting(ground, batting, fielding)`, on every reply that says where
  the innings has got to: the ground in full, as above, and the two sides' kits. The page keeps the last it was sent
  and hands it to the stage with each script (`play(script, { setting })`), which is how a script's `null`s are
  filled. A reply without one (the end of an innings) leaves the last. A match outside a career has a setting too:
  its rope and its sky, with everything else `null`, which is the plain ground and the page's own colours. The
  ground is about 100 bytes a stand, so sending it in every script would add a tenth to a fifth to each.
- **`cast`** is `MomentCast(strikerLeftHanded, bowlerLeftArm, bowlerPace, batting, fielding, category,
  ballRadiusM, bowlerAction, looks)`, with `bowlerPace` one of `FAST`, `MEDIUM` or `SPIN`, which sets the run-up.
  `bowlerAction` is how the bowler's action looks, `BowlerAction(style, armDeg, openness, leap, frontArm, flourish,
  stoop)`, or `null` for the plain action of the pace: the kind of bowler (`FAST`, `FAST_MEDIUM`, `MEDIUM`,
  `FINGER_SPIN` or `WRIST_SPIN`), how far the arm is from upright as the ball goes, how chest-on the gather is, how
  high the bound, how high the leading arm reaches, how much is made of the follow-through and how bent the bowler
  runs in. The engine models none of it, so `BowlingAction.look` makes it up within what bowlers of the kind do,
  from the bowler's name, so that a bowler always bowls alike and no two quite alike. Where the ball is let go
  follows from the arm, and is in the ball's track, so the stage only puts the hand there. `category` is `MEN` or
  `WOMEN`, and draws the players (not the umpires) as men or women; `ballRadiusM` is the ball's size. A script without
  them is a men's (`docs/womens-cricket.md`). `looks` is what each actor looks like by name, a `Look(skin, hair,
  height)` of two CSS hex colours and a share of the usual height, or `null` for the page's plain figure. The engine
  knows none of it, so `Looks` makes it up from each player's name, read as no more than a number, so that a player
  looks alike in every moment; the umpires, who have no names, look alike all match. A bowler's height moves where the
  ball is let go. `batting` and `fielding` are each a
  `Kit(shirt, trousers, cap, sponsor)` of CSS hex colours, or `null` to take the setting's, as a script from the
  server does; with neither, the page's own. A multi-day match is played in whites with the club's colour for a cap
  (and a batter's helmet); any other in the club's colour with its second colour for a cap, the side that isn't the
  user's changing to its second colour when the two clubs' are too alike. `sponsor` is a `Brand`, as on the boards,
  written across the shirt's front whatever the shirt, or `null` for none: a club's main shirt sponsor this season,
  or in a T20 its T20 shirt's if it has sold that. A sponsor's colours are its badge's (`SponsorProfile`). The umpires
  never change.
- **`tracks`** is a list of `Track(actor, keyframes)`, each keyframe a `Keyframe(t, x, y, z)` with `t` in
  milliseconds from the start of the script, in order. The page interpolates linearly, so the ball's track is sampled
  closely enough to be a curve (every 40 ms or less, and exactly at each cue), and a figure's has a keyframe wherever
  it changes speed or direction. A figure's `y` is 0 unless it leaves the ground. An actor before its first keyframe
  is at it, and after its last stays there; the ball is hidden before its first, which is the release. The actors are
  `ball`, `bowler`, `striker`, `nonStriker`, `keeper`, `umpire`, `squareLegUmpire`, and each fielder by the name of
  its field `Position`, e.g. `SECOND_SLIP`. A season's moment has none of those: its actors are the club's side,
  `squad1` to `squad11`, of whom `squad1` is the captain, wearing the cast's `batting` kit. Which way a figure faces
  and how its legs go are the page's to work out from how it's moving.
- **`cues`** is a list of `Cue(t, kind, actor, detail)`, in order. `actor` and `detail` are `null` unless the kind
  has them: `BAT` has the stroke as its detail (`FORWARD`, `BACK`, `DRIVE`, `CUT`, `PULL`, `SWEEP`, `LOFT`, `RAMP`,
  `REVERSE_SWEEP`, `SWITCH_HIT`, `LEAVE`, `MISS`, `PADDED` for a ball that hits the pad, and `FLINCH` for one that hits
  the batter with the bat nowhere near it) and is when the ball passes the bat, which for a ball that bowls the
  batter is in front of the crease, before `STUMPS`; `CATCH` and `DROP` have the catcher as their actor (for a missed
  stumping, `keeper`), `FINGER` has the
  umpire, `GATHER`, the moment a fielder picks the ball up, has the fielder, `THROW`, the moment they let it
  go, has the thrower, and `TAKE`, the moment a throw that breaks no wicket is taken, has whoever takes it. `STUMPS` has no
  actor when the ball breaks the wicket by itself (bowled, or a direct hit), and otherwise whoever broke it: `keeper`
  or `bowler` with the ball in hand (a stumping, or a run out from a throw they took), or `striker` (hit wicket).
  The wicket broken is the one at the end the ball is at (the sign of its `z`) at the cue. `CELEBRATE` has no actor
  or detail for a wicket's ordinary celebration; for an occasion its actor is `striker` (the batting side's) or
  `bowler` (the fielding side's) and its detail `MILESTONE` or `WIN`. `WALK_OFF` has
  the batter who is out, whose track's last leg from then on is the walk; most scripts end before it. `NO_BALL`, just after the release, has
  the umpire who calls it, and `SIGNAL` the umpire who gives a signal other than out, which is its detail: `FOUR` or `SIX`
  half a second after the `ROPE`, or `NOT_OUT` for an appeal turned down that is then reviewed. A script has at most
  one of each kind of cue.
  A reviewed ball also has `REVIEW`, whose actor makes the T-sign (`striker` for the batting side, `bowler` for the
  fielding side, whose captain isn't known), and `VERDICT`, whose actor is the umpire and whose detail is `OUT` or
  `NOT_OUT`. Its `FINGER`, if it has one, is the decision on the field, which the review may take back, and its one
  `CELEBRATE` comes after the verdict. A season's moment has a `CELEBRATE` whose actor is the captain and whose
  detail is `SEASON`, which is the whole side's, and for a title or a cup a `TROPHY`, whose actor is whoever lifts it
  at that time, having carried it until then, and whose detail is `LEAGUE` (a shield) or `CUP`.
  A ball that hurts the striker has a `BLOW` at the time of its `BAT`, whose actor is `striker` and whose detail is
  where the ball, which is there at that time, hits them (`HEAD`, `BODY` or `HAND`), and a `HURT`, when they give in to
  it wherever they have got to.
- **`shots`** is a list of `CameraShot(kind, fromMs, toMs, rate, replay)`, shown in order. Each plays the script from
  `fromMs` to `toMs` at `rate` times real speed, so a second shot that goes back over the wicket at 0.3 is the
  slow-motion replay, and `replay` puts the tag up. What the user watches is the sum of the spans over their rates.
  The live spans follow on from one another, all through the batters' running: the middle of two or three runs used to
  be skipped, and the batters were somewhere else all at once. (Only what follows a replay may start a little late.) The
  kinds are `BEHIND_ARM`, `SIDE_ON`, `STUMP`, `FOLLOW_BALL`, `WIDE`, which follows the play from a gantry behind the
  striker (it has the whole pitch until the ball leaves it, goes out with the ball, looking a little ahead of it, comes
  back to the batters with a throw or when the ball is only held, and closes in on a catch or a ball at the rope; but
  when the batters run to the other end it stays where it is, behind the striker from where the ball is fielded, with
  the whole pitch always in the picture, which opens out to take in the fielder beyond and closes again with the throw,
  as chasing the ball out and back while it's held and thrown shook the picture), `CATCH`,
  which is close on where a ball in the field
  is caught or put down, from the striker's side of it, and moves in as the ball comes down, `UMPIRE`, which is
  close on the umpire of the `FINGER` or the `SIGNAL`, or of the
  `VERDICT` for a shot that ends after it, `CELEBRATION`, which is close on whoever the `CELEBRATE` cue
  is about, and `STRIKER`, which is close on the striker where they are as the shot ends, for one who is hurt. A page
  that doesn't know a kind films it `WIDE`. A season's moment uses `WIDE` and
  `CELEBRATION` only, and both are filmed about its side, not the pitch. A `TRACKING` shot is the ball-tracking
  picture, in a script that has a `tracking`: its span starts a little before the ball pitches and ends after the
  last of the projected path.
- **`tracking`** is `Tracking(pitchedAt, impactAt, projected, pitching, impact, wickets, decision, verdict,
  umpiresCall)`. `pitchedAt` and `impactAt` are keyframes on the ball's track (`pitchedAt` is `null` for a full
  toss), and the real path is the ball's track up to `impactAt.t`. `projected` is keyframes from `impactAt` on, one of
  them exactly in the plane of the stumps (`z = 10.06`), going about 0.7 m past it when the ball is missing; their
  times are slowed to be watched (240 ms to the stumps), not the ball's speed. `pitching` is `IN_LINE`,
  `OUTSIDE_OFF`, `OUTSIDE_LEG` or `null` for a full toss; `impact` is one of those or `UMPIRES_CALL`; `wickets` is
  `HITTING`, `MISSING` or `UMPIRES_CALL`. `decision` (what was given on the field) and `verdict` are `OUT` or
  `NOT_OUT`, and `umpiresCall` says that the verdict is only the decision left standing.

### The page

- **Library.** Three.js, as a webjar (`org.webjars.npm:three`), like jQuery and Bootstrap. It ships only as an ES
  module now, so the stage is the page's one set of ES modules, with an import map in `head.mustache` that tells
  them where `three` is. `moments3d.js` builds the stage and plays a script on it, and imports its parts by relative
  paths from `static/moments3d/`: `sums.js`, `script.js` (reading a script), `ground.js`, `sky.js`, `skeleton.js` (a
  figure's bones: how big it is, and where its arms bend to reach what they hold), `figures.js` (the bat and a figure, drawn
  on those bones), `poses.js`, `actions.js` (who does what, and when), `season.js`, `cameras.js` and `tracking.js`
  (ball-tracking). Static files are served as they are, with no bundling or versioned paths, so a new part is only
  a new file there. So that a deploy can't leave a browser pairing a new `moments3d.js` with an old part it kept,
  every static file is served `no-cache`, with an ETag hashed from its content (`web.StaticRevalidation`): the
  browser checks each with the server and gets a 304 for what hasn't changed. The stage is imported on the first
  moment, not with the page, so a match with moments off never downloads it.
- **Stage.** One renderer and one scene per page, built once and reused: the outfield, the square, the pitch with its
  visible marks (the rough and cracks the pitch map already draws), stumps, creases, the rope, and the stands. The
  pixel ratio is capped, the crowd is instanced, and rendering stops when no moment is playing or the tab is hidden.
  `createStage(element)` gives `play(script, options)`, a promise kept with `{ skipped }` when the moment has been
  watched or skipped and broken when it can't be drawn, `skip()`, `frame(script, options)` for one frame,
  `dispose()` and `supported`. A moment waits while its tab is hidden. `options.onCue(cue)` is called the first
  time the picture gets to each cue.
- **What the page makes of a script.** A `CELEBRATE` with no actor is the fielding side's when the script has a
  `STUMPS`, `CATCH` or `FINGER` cue, and otherwise the striker's, who raises the bat. For a `MILESTONE` the striker
  also takes the helmet off, or the bowler holds the ball up; for a `WIN` both batters, or all the fielders, have
  their arms up; the batters run to each other with a bat and a fist raised, and leap about once they get there. Legs
  take strides as long as their speed has them (`strideAt` in `script.js`), at any pace from a walk to a run, so that
  the feet keep up with the ground. A stump the ball hits comes out of the ground and falls flat, or goes end over end,
  by the script's seed. A wicket broken by hand loses its bails and is only knocked askew, and the ball stays in that
  hand. The fielder of a `GATHER` turns to the ball, goes down on their haunches to it as it reaches them and comes up
  with it in the hand, where it is drawn, whatever its track says, until the `THROW`: for that they turn to where it
  goes, draw the arm back and throw at the cue, and with no `THROW` they keep it; a catcher who drops it
  puts their hands on their head; batters carry their bats as they run and stretch to ground them at the crease; and
  `SIDE_ON` is square of whichever end the wicket was broken at. Until the
  ball is let go it is drawn in the bowler's hand, and after a `CATCH` in the catcher's and after a `TAKE` in the taker's, and a catch far from where the catcher stands is dived for. At a `SIGNAL` the umpire
  puts both arms up for a six, waves one across for a four, or shakes their head, and at a `NO_BALL` holds an arm out. A
  striker who is `PADDED` has the front pad where the ball is and the bat behind it, still coming down. One hit by the
  ball (`BLOW`) is stood so that it finds them: ducking into one that hits the helmet, up on their toes for one in the
  ribs, and for one on the gloves playing the stroke with the hands where the middle of the bat would have been. At the
  `HURT` they go down on one knee with a hand to the helmet, double up with a hand to the ribs, or bend over the hand
  and shake it, with the bat in the top hand, and everybody turns from the ball to them. One who plays a
  `SWITCH_HIT` jumps round as the ball is let go and bats as a left-hander would (or a right-hander, for one who is left-handed), and for a `REVERSE_SWEEP`
  the hands change places on the bat. Both hands always reach the bat: the body leans out after a ball that is too far
  away, and the gloves are drawn round the handle. A `SIDE_ON` shot of a ball that goes on behind the
  wicket is filmed from in front of square, looking back at the catchers. For a catch or a drop there it looks
  between the striker and the catcher, turning a little with the ball, and goes further back until both fit, so that
  a catch at gully or a fourth slip isn't out of the side of the picture. The keeper watches a ball go past to the
  slips over their shoulder, turning their feet only a little, their shoulders more and their head the rest, as
  other fielders turn to face it. After the `BAT` the batters and the umpires watch the ball too: the head turns as
  far as a head does, and the feet bring the rest round if it isn't far enough. A striker who is bowled looks at
  the stumps instead, and an umpire with a signal or a decision to give turns back to give it.
  `BEHIND_ARM`
  closes in as the ball is let go, to no more than the bowler, the batters, the keeper and a catcher it sees take the
  ball. `STUMP` is low and close to the striker's stumps. `STUMP`,
  `CELEBRATION` and `UMPIRE` move slowly in as their shot goes on, and a band crosses the picture as it cuts from a live
  shot to a replay, both from the time alone, so a single frame draws the same. In a script with a `VERDICT`, the
  `CELEBRATE` is the fielding side's if the verdict is `OUT` and
  the striker's if not, whatever was given on the field; the umpire's finger comes down at the `REVIEW`; and at the
  `VERDICT` the umpire gives the batter out, crosses their arms to take back an out, or sweeps their hands for a not
  out that stands, and the verdict is put up over the picture. A `TRACKING` shot hides the figures and the ground
  and draws the pitch with the strip between the wickets picked out, the real path in red and the projected one in
  blue, marks where the ball pitched, struck and reached the stumps, and a panel of the three judgements (red where
  the batter is still out, green where saved, amber for umpire's call), each appearing as the ball gets there. Its
  camera comes down from high behind the bowler to just above the stumps' height, nearly in line with them, as the
  ball reaches the striker. From there a ball higher than the stumps where it reaches them, or outside their line, looks it: from
  higher up, a ball passing over the top with the pad struck in front of the stumps looked as if it would hit them.
  The panel and the verdict are HTML over the canvas, hidden from screen readers as the canvas is.
- **Where.** In the ground picture's panel, which it covers while it plays, with a button to make it full-window
  (Escape leaves it). Where the picture is hidden, as it starts on a narrow screen, it opens over the scoreboard
  instead. `moments.js` (`createMoments`) puts it there, and fetches the stage on the first moment.
- **Replay.** `replay.js` waits a fixed time between balls. It has a hold: `show` may return a promise, and the
  next ball waits for it. Skip ends the moment, which keeps the promise. Changing speed doesn't end it. Only a ball shown in its turn is
  played: a skipped replay and `prefers-reduced-motion` never show one. The instant speed shows the balls before a
  moment's ball at once, then plays the moment (`createReplay`'s `holds`), then shows the rest. Everything that follows a replay (the next over of auto-play, the choice
  of a batter or a review, the page moving on at the end of an innings) follows the hold, so the last ball of a
  match is watched before the result page.
- **The result isn't given away.** The ball's score, commentary, flourish, sound and announcement to screen readers
  wait until the picture gets to the cue that settles it: a review's `VERDICT`, otherwise the first `STUMPS`,
  `CATCH`, `DROP`, `ROPE`, `FINGER` or `CELEBRATE` (which comes first only for runs that are a milestone or the
  win), or its end if it has none. Until then the caption over the picture names only the bowler and the batter,
  and the score under it is the one before the ball; then the caption tells the outcome and the score is the one
  after. The score is on the picture because a scoreboard isn't always in sight: not in the full window, not when the
  picture covers it on a narrow screen, and in the highlights only the end of the match is.
- **Sounds come off the cues.** `moments.js` triggers `momentCue` as the picture gets to each cue, and
  `atmosphere.js` plays the bat on `BAT` (not for a `LEAVE`, a `MISS`, a `PADDED` or a `FLINCH`), a thud and the crowd's
  wince on `BLOW`, the stumps on `STUMPS`, a shout on `APPEAL`,
  the crowd on the cue that settles the ball, and applause or a roar on a milestone's or a win's `CELEBRATE`. A
  replay in the script is silent, as each cue is told once. A ball watched as far as its result isn't sounded again
  when the page shows it; one that is skipped, or not watched, has the one sound it always had.
- **When it can't.** If the stage doesn't load in a few seconds, there's no WebGL, the context is lost or `play`
  is refused, the ball is shown at once with its flourish, and the page doesn't try again until it's reloaded. It
  then tells the server `OFF`, so no more scripts are sent.
- **Again.** Under the ground picture, a button plays the last moment that came with a script again. It's the same
  cameras; other angles are still open (question 4).
- **Figures.** Jointed capsule figures in the club's colours (whites with a coloured cap in the four-day format),
  with a handful of keyed poses blended between: run-up, delivery stride, forward and back strokes, a pull, a leave,
  a dive, a catch, an appeal, arms up. The bat and the batter's stance follow the striker's hand. A stroke is one
  swing of the bat, which turns as one thing: the hands lead it down from the backlift and the blade comes after
  them, quickest as it meets the ball, and it goes on through to where the stroke finishes without stopping at the
  ball, over the front shoulder for a drive. The hands make that swing in front of the chest, in the body's own
  frame (`poses.js`, `beforeChest`): hands that go from one place on the ground to another while the body strides and
  turns are left inside it or behind it, and no elbow looks right then. The top hand's elbow points out from its own
  shoulder, up and in front of the chest, in the same frame (`skeleton.js`, `TOP_ELBOW`), a way that no arm holding
  a bat with the other hand on it ever points itself, so it can't swing round; and the bottom hand's is tucked in. A hand
  that would be nearer to its shoulder than an arm folds, or in the chest or the face, has the bat moved for it
  (`tooNear`), and a batter playing a stroke moves their hips so that it needn't be. One who cuts, pulls or sweeps a ball
  close to them moves to leg first, to give themselves room. The body goes by where the hands must be for a straight bat: down over a long stride to
  a ball that keeps low, and up for one that gets up, leaning in over a shorter stride with the back foot dragged
  after it, so the hands stay below the shoulders. Neither foot leaves the ground. Anyone running pumps their arms.
  A striker
  who is out doesn't hold the stroke: they stand up out of it with the bat hanging, and one whose wicket was broken
  behind them (bowled, hit wicket, stumped) looks round at it first. A run out and a reviewed ball have no such reaction. A second or so
  after being told, whoever is out (a run out's either batter) walks off to their own side of the pitch, if the script
  lasts that long, which is mostly when there's something to celebrate; the fielders running in go round the batters.
  One whose dismissal was reviewed stays for the verdict. The fielders in the ring and the deep start a little further
  out than their places, walk in with the bowler and are in them, still, as the ball is let go.
  Nobody holds a pose dead still: everyone breathes and shifts their weight, an appeal bounces, fists pump and a raised
  bat is waved, each written from the time since its cue and out of step from one figure to the next by the seed.
- **Movement.** A frame is worked out from the script and the time alone, so that a replay, a single frame and the
  development page all draw the same: nothing is carried from one frame to the next, and whatever is smoothed is
  smoothed over the script. A track changes pace all at once at a keyframe, so a figure's place is the track's averaged
  over a third of a second (`script.js`, `eased`): it sets off, pulls up and rounds a corner by degrees, and at a
  steady pace is exactly where the script has it. A figure turns to face the way it's going, but a fielder with only
  a step or two to go (`script.js`, `moveOf`) doesn't: they step across as they stand, still facing the ball
  (`poses.js`, `sidestepping`), as a keeper does to an edge. A body doesn't move all at once either: a pose is gone to in parts
  (`poses.js`, `flow`), whatever leads first, the rest after it, the arms a little past and back (`sums.js`, `settle`),
  and feet that have somewhere to go are picked up and put down (`stepping`). A hand that a pose on its way sends
  into the figure's own trunk or head is put at the nearest place outside (`sums.js`, `outOfBody`, which `strike`
  asks for every hand that isn't on a bat). So a catcher's hands go to the ball
  once they are under it, give with it as it's taken and bring it in to the chest; one the ball comes down on top
  of steps back to make room before the hands go up, and holds it there; the fielding side knows a wicket
  that nobody has to ask for as it falls, the nearest first, crouches and leaps, and those the script has running in
  punch the air as they run; a striker stands up out of a stroke once it's played, and looks to the umpire while an
  appeal is up; a batter's hand goes to the helmet before the helmet comes off; and an umpire bows their head a moment
  before the finger goes up.
- **Settings.** Beside the sound toggle, remembered in `localStorage` as the replay speed is. The choices and their
  weights are rendered into the page from `MomentThreshold` (`InningsPage.MomentChoice`), so the JavaScript has no
  numbers of its own.

### Dressed by the League

For a league fixture the ground is the home club's: its boundary size, each stand at its capacity and place, a stand
under construction shown closed, floodlights if built and lit for a day-night T20 (or, from twilight, for a day-night multi-day match,
whose ball is pink: `docs/day-night.md`), and the crowd filled to the
fixture's attendance in a mix of both clubs' colours. The weather sets the sky and light. A match outside a career
plays at a plain ground with a modest crowd. A cup final is at the cup's headquarters, with the crowd split evenly.

`Occasions.of(clientId, match)` says what a match is, and `MatchService` asks it before it takes the innings' lock,
because `CareerOccasions` takes the career's to read the career, and that lock comes before a match's. It finds the
fixture by the match's id among the career's own fixtures this week, so nothing about it is saved with the match.
The stage builds the ground once and again only when what's built changes (the rope, stands, floodlights, crowd or
boards);
the sky, the light, the kits and the end are set for each script. A six that comes down in a stand is ringed, so
it can be found among the crowd.

The sky (`sky.js`) goes from a pale horizon to a deeper blue or grey above, with a few clouds under `CLEAR` and
`CLOUDY` and a sky full of them under `OVERCAST` and `RAIN`. The page isn't told the match, so the clouds are placed by
a seed made from the ground as built, crowd and all, and every moment of a match has the same ones. Under `RAIN` it
rains, by the script's time, so slowly in a slow-motion replay. With the floodlights on in the `EVENING` or at `NIGHT` each figure has a shadow away from
each of the four pylons, and at `NIGHT` the grass darkens from the middle out to the rope.

A match's crowd stays seated until the cue that settles the ball (`cheersFor` in `script.js`), so that it doesn't give
the result away, then gets up for a boundary, a wicket or a review's out, more for a six than a four, and sits down
again. For a milestone or a win it stays up. The setting doesn't say which side is at home, so everyone cheers alike.

### Season moments

A career has moments that aren't balls: the title, promotion, a cup won. They reuse the stage with a short fixed
script on the hub page when the news arrives.

- **Which, and when.** `SeasonMoments.current(career)` gives the user's club's, the league's before the cup's: a
  `LEAGUE` for its division won (which says so if it's promoted too), a `PROMOTION` for going up without the title,
  and a `CUP`. Relegation and mid-table get nothing. The news arrives with the roll-over, cup included, since the
  final is in the last week, and it's current for the pre-season that follows (the career's week 0). What happened
  is read from that season's entry in the user's CV (`ManagementState.seasons`), which is only there if they were
  the club's manager as it ended, so nothing new is saved, a manager who has joined since celebrates nothing, and
  nor does a new career whose club the pre-history made champions.
- **The script.** `SeasonDirector.script(SeasonScene)` is a pure function of the kind, a seed (the season, the club
  and the kind), the ground and the kit. The side celebrates on the outfield before the middle of the biggest open
  stand, moved 12 degrees round if that would put a sight screen behind them. For a trophy the ten run in from a few
  metres off to stand in two rows, the captain walks out to the front with it, and at 2.5 s it goes up (`TROPHY`,
  `CELEBRATE`). Promotion has no trophy: the side jogs a lap of honour along the rope, strung out behind the
  captain, and stops before the stand at 3.4 s (`CELEBRATE`). Both are filmed `WIDE` and then `CELEBRATION` from half
  a second before the celebrating starts, which is held for 4.2 s, so about seven seconds are watched. There's no
  ball, batter or umpire.
- **The ground.** `SeasonMoments.script` dresses it as a fixture's is (`CareerOccasions.dressed`): the club's own
  ground as it stands now, every open stand full and all in the club's colours, or for the cup the cup's
  headquarters six-tenths full, the beaten side's supporters having gone. The sky is clear or cloudy and, at a
  ground with floodlights, half are celebrated in the evening under them, by the seed. The script carries its
  ground and kit itself, as there's no match to send a setting.
- **What the page makes of it.** The side is drawn capped, in the batting kit. A member standing still faces the
  middle of the ground when there's a trophy, as for a photograph, and out to the crowd when there isn't; on a lap
  they clap over their heads. From the `CELEBRATE` everyone has their arms up and jumps in their own time, paper in
  the club's colours goes up from either side (the same paper every time, from the seed), and the crowd is up and
  down. The trophy is in the captain's hands, a shield or a two-handled cup, and goes over their head at its cue.
  `WIDE` is from over the middle of the ground, taking in the side and the stand; `CELEBRATION` is in front of the
  side and closing in on the captain, or for a lap behind the side looking past them to the crowd; and the sun is
  put behind the camera.
- **The hub.** The hub (`careerHub.mustache`) lists what there is to celebrate in words, which is all there is
  without scripts or WebGL 2. `seasonMoments.js` plays each once, the first time the hub is opened after the news,
  through `moments.js` (`explicit`, `host`, `show`), in a screen in the card or the full window, with skip. The card
  comes after the hub's Next, so the page is scrolled as far as it takes to show the whole picture. Having
  been shown is remembered in `localStorage` under `seasonMoment:<career id>:<season>:<kind>`, as it starts. It
  never plays by itself under `prefers-reduced-motion`, with the innings page's setting at `OFF`, in a hidden tab or
  where storage can't be had; the button beside each (Watch, or Watch again) plays it whenever asked.
  `GET /career/moment?kind=` gives the script, asked for only when it's about to be played, and 404 when the club
  has nothing of that kind to celebrate now.

### Highlights

A played match's end page (`endMatch.mustache`) offers its moments again, in order, as a reel. A fixture the user
has simulated keeps only a summary, so it has none (see the open questions).

- **Which.** The user chooses (`HighlightChoice`): how big (`Size`: the innings page's settings but `OFF`, under
  their names so the reel starts at the user's own if the browser remembers one, and "only the biggest", at 85, a
  five-wicket haul's weight, which only a reel has, since play mustn't pass a hundred by), what kind (everything;
  wickets and chances; fours and sixes; milestones and the result; turning points and the result, each judged by the
  ball as well as its moment's kind, so a winning six is a boundary too), which innings (every one, or one), whose
  (everyone's, or one player's: a ball is theirs if they faced it, bowled it, fielded in its dismissal or were out
  off it, a run-out non-striker included) and how many (`Length`: up to 6, 12 or 30). The players offered are those
  who had a part in some moment a reel could show, grouped by side in the side's order, with a substitute fielder
  under the side they fielded for (`Highlights.offer`, which works out the default reel with them so the end page
  reads the match's moments once). `Highlights.reel` takes the moments of the kind, innings and player chosen that
  are heavy enough. A reel is asked for, so `OFF` is taken as the default. If fewer than three pass, the reel is the
  heaviest three of the kind, innings and player chosen instead (of those some setting would show), and it's never
  more than the heaviest the length allows, the earlier of two that weigh the same. They're shown in the order they
  happened. The default is every kind in every innings, everyone's, up to twelve, at `BIG_MOMENTS`. A ball is
  given only its most telling kind, so a wicket that also swung the match is a wicket, not a turning point.
- **Naming an innings.** An innings is named as a scorecard names it, by the batting side's own innings
  (`Highlights.sideInnings`): the third innings of a Test is "Yorkshire, 2nd innings" if it's Yorkshire's second,
  and with a follow-on the side following on bats its 2nd innings in the match's 3rd. In a match of one innings a
  side the side's name says which it was, so it's "Kent" alone, and a `Highlight`'s `inningsName` is empty.
- **The same moment.** Nothing is kept: a highlight is described by the code that described its over as it was
  bowled (`InningsView.overBalls`, with `InningsView.moments`), so its kind, weight and script are what the innings
  page was sent. Only the match's last ball is its `RESULT`.
- **Two requests.** A script is 3 to 12 KB, so a list of highlights comes without them. The end page is rendered
  with the reel at the default setting, as a list in words, which is all there is without scripts or WebGL.
  `GET /match/highlights?matchId=&moments=&kinds=&innings=&player=&length=` gives the reel for a choice as `{ highlights: [Highlight], stage }`
  (the page asks when a reel is first played, when the user chooses again, or at once if the browser has remembered
  another setting; anything the server can't read is the default), and `GET /match/highlight?matchId=&innings=&over=&delivery=`
  gives one `Highlight` with its script, by its ball's address (each counting from 1, `delivery` among the over's
  deliveries), when the reel gets to it. Both are refused for a match that isn't the browser's (404) or isn't over
  (409), and the second for a ball with no script (404).
- **The occasion.** `Highlights` asks `Occasions` for the match's, as play does, so a fixture's moments keep the
  weight its stakes gave them and are scripted for its rope, and the reel's `stage` is sent once with the list: the `setting` as `MatchState.setting`
  has it at the end of the match, and `battingTeam`, who batted last, so the page can swap the kits for an innings
  the other side batted in. The sky and light are the match's last. A career's fixture is
  only known as one until its week has been played. A reel watched later that season is still dressed as the fixture
  was (`CareerOccasions.played` finds it from the ground the match keeps and who played, if it has its result and the
  ground still has the match's rope), but with nothing riding on it, so its weights are unlifted. After the season, or
  at a neutral ground, it's at a plain ground.
- **`Highlight`** is `(innings, over, delivery, inningsName, battingTeam, ball, bowler, batter, outcome, score, title,
  scripted, moment)`: `ball` is e.g. `"17.3"`, `outcome` is worded as the innings page words a ball, `inningsName` is the
  batting side's innings (above), `score` is the innings' after it, `title` is the kind in words, and `moment` is the ball's `Moment` (with its
  scoreline), whose script is `null` in a list.
- **Playing.** `highlights.js` plays on the innings page's stage through `moments.js` (`explicit`, `host`, `show`
  and `card`), in a screen in the panel or the full window: a card with the kind, the moment's place in the reel
  ("3 of 12"), the innings and the score as the ball was bowled, then the moment, with a caption that keeps the outcome
  back as it does in play and the score at the ball under it. Next passes to the next moment, Back plays the moment
  again (or, from its card, the one before), the left and right arrows do the same, Stop ends
  the reel, and each moment can be played by itself. A moment with no script is told on a card of words. Nothing
  plays until it's asked for, so the reel plays whatever the setting and under `prefers-reduced-motion`; without
  WebGL 2 the buttons aren't offered.

## Risks

- **It looks cheap.** Capsule figures suit a stylised look. The fall-back is to drop the figures and show the ball
  alone, Hawk-Eye style, which the scripts and the stage support.
- **The picture and the result disagree.** Solving the unmodelled parts to fit can strain against the saved ones (a
  big deviation away from a batter who was bowled). The director's tests take balls from seeded detailed-mode innings,
  check every dismissal can be scripted, and count how many need more than a set correction.
- **Pace.** A moment every over would make a Test unplayable. The default threshold aims for about one a session in a
  four-day match and three or four in a T20 innings, measured over simulated matches. One takes four to nine seconds to
  watch, longer when the batters run two or three, and a review up to twelve, which `SimulatedMomentsTest` holds every
  script of its matches to.
- **Payload.** A script is a few kilobytes (about 3 KB of JSON for a ball that bowls the batter and 6 KB for a six,
  against 30 KB for the rest of a reply in the middle of a T20 innings), and "every wicket and six" in a T20 over could
  carry three. They're sent with the over, as its balls are, so the server sends each script once, and only to a page
  that will play it (see the contract). At the default setting most replies carry none.

## Open questions

1. Should a simulated fixture of the user's keep its moments' balls, so the result page can show highlights? It means
   `FixtureSimulator` keeping the trajectory, shot and field of perhaps a dozen balls. Suggested: yes, for the user's
   fixtures only.
2. Should computer fixtures that decide a title or a cup final get highlights on the same terms?
3. Full-window by default on a phone, where the panel is small?
4. Should a moment be replayable from other angles?
