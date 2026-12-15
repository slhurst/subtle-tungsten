# 3D moments: what might surprise you

Notes from building `docs/3d-moments.md` (PRs #215 to #226). Each is something that behaves differently from what
the plan, or real cricket, would lead you to expect.

## Behaviour

- **Umpire's call is display only.** The engine has no umpire's call: a review finds the umpire right or wrong. The
  ball-tracking shows "umpire's call" for an upheld review with high doubt (`BallTracking.CLOSE_DOUBT`, 70), but the
  side still loses its review.
- **A stroke is always taken as offered** in the tracking, so impact outside off is always not out.
- **Four byes and leg byes no longer get a flourish.** A `FOUR` is off the bat only. The page used to flourish them.
- **A fifty in a multi-day match is below the default threshold** (weight 60 against 70), and "set batter" means 20
  runs in a T20, 30 in a 50-over match and 50 in a multi-day one. This is what keeps a four-day match to about one
  moment a session.
- **`RESULT` is wider than the plan.** It also covers the last ball of a match won in the field when the overs run
  out, which can be a dot ball. It never fires for a draw or a declaration.
- **Some moments show nothing without 3D.** A dropped catch and a review that ends not out are moments but have no
  flourish, to keep the page as it was.
- **The result is shown later than before.** The score, commentary, flourish, sound and the screen reader's
  announcement wait for the moment's telling cue, a few seconds after the ball arrives.
- **A pending appeal holds its 3D back.** A ball given out and waiting on a review keeps its flourish, and its
  moment plays once the review is taken or declined.
- **A reviewed ball ends on its verdict.** A milestone or a win it brings gets no extra celebration.
- **A paused tab pauses a moment.** Its promise stays pending until the tab is visible again.

## What has no 3D

- Wides, byes, leg byes, and a run out off an extra or with no shot direction.
- Obstructing the field, hit the ball twice, retired out and timed out.
- A simulated fixture, which keeps only a summary (the plan's open questions 1 and 2 are still open).
- "Survived on the last day" in a career.

## Grounds and reels

- **The boundary is one radius**, not one per bearing, because `Ground` has only `boundaryMetres`. The rope is a
  circle about the middle of the pitch, so it is nearer behind the striker than in front.
- **The ground is sent once per reply** (`MatchState.setting`), not in each script.
- **A highlights reel revisited later loses its stakes, and after the season its ground.** Once the career week has
  been played the fixture is dropped from `career.own()`. `CareerOccasions.played` still finds it that season from the
  ground the match keeps, so the reel is at the home ground in the clubs' colours, but the weights lose their lift. A
  cup final, or any match of an earlier season, plays at a plain ground.
- **A reel plays even with the 3D setting off**, because it is asked for. It has at most twelve moments, and falls
  back to the heaviest three when fewer than three pass the threshold.
- **The reel's sky and light are the match's last** for every moment in it.
- **Kits clash eagerly.** Green against navy counts as a clash, so the opposition wears its trim.
- **A season moment plays only at week 0** of the next season, after the review page, and for the club the user
  ended the season managing.

## Under the bonnet

- **The threshold travels as a STOMP header** (`moments`), not in a message body, and scripts are trimmed from balls
  the page was already sent. Raising the setting mid-over doesn't bring those back.
- **The occasion reaches `InningsView` through a `ScopedValue`** in `MatchService`, not through parameters.
- **Stakes and crowd are worked out on every request**, with no cache.
- **`MomentRule` takes the `Match`**, not only the innings, because only the match knows its last ball ended it.
- **Player height doesn't exist**, so a bowler's release height follows their pace.

## Not seen by eye

- A review moment arising in live play on the innings page. It was checked on the development page and with a real
  script that had a verdict cue added.
- An overturned review and a fielding-side review after the user's decision. Server tests cover them.
- A season played through to a title. The hub was checked with a planted career.
- The hub without WebGL.
- Any of it with a screen reader.

## Possible flake

`MatchFlowIntegrationTest` timed out waiting for a reply once on CI (#225) and once locally under heavy load, and
passed on re-run both times. Nothing ties it to these changes, and nothing rules it out.
