# Win probability

From any ball, the rest of the match is played out a few hundred times between two computer captains, and the share of
each result is the chance of it, for the match's player team.

- `engine.chance.WinSimulator` does the playing. It copies the match as it stood (`Innings.copyAt`), so it never
  changes the match, and seeds its own generators from the match's id and the run's number, so it never draws from the
  match's streams. The same position always gives the same chances, and neighbouring positions share their luck, which
  keeps the chart from jumping about.
- It leaves out what nobody can yet know: weather still to come (today's sky lasts, and only stoppages already reached
  count), and injuries. It plays the attribute-based odds, whatever `BallCalculator` profile the app runs.
- `engine.chance.NativeWinSimulator` finds the chances with the Rust port instead when `subtletungsten.native-library`
  is its library's path (README, "The engine in Rust"). It plays five times as many matches in a fraction of the time,
  but its cricket is only nearly the Java's, so its chances are within about three points of them. What that playout
  has no rules for (women's and day-night matches, super overs, anybody hurt, replaced or missing, a review awaited)
  the port's whole engine plays out, drawing just what `WinSimulator` draws, so its chances are what that would find
  with as many runs. It plays twice as many as the Java would, not five times, so those chances have a little more
  luck in them. So a match that changes hands part way (somebody is hurt) can have a step of a few points in its chart
  there. `WinSimulator` finds where a match stood for both, and plays it on itself only where the port can't: two
  players of one name, or a failure, which is logged.
- `match.WinChances` keeps what's been worked out while the match is in memory. Nothing is saved. A position is known
  by the balls before it and who bowled them, so it stays known as the match goes on.
- A chart worked out all at once is slow: a finished one-day or four-day match takes seconds on many cores and over ten
  on two, and more cores help little, as the play-outs hold each other up. So `WinChances.warm` works it out as the
  match is played: after each over the user plays, a thread of its own finds the points that more play can't move
  (each finished over the chart shows, each finished innings' end, and the balls of the stretch that has moved the
  chances furthest so far, where the turning point is unless a later stretch beats it). It reads the match from a
  copy, as the chart's own request does, and holds no lock while it plays. The end page then finds nearly all of its
  chart known. An innings played out to its end in one go (`MatchService.playOut`) isn't warmed, so its chart is
  worked out when it's asked for, as before.
  `subtletungsten.win-chance-runs` sets the runs (200; a multi-day match, whose runs are slower, has two thirds), and 0
  turns it all off.

## Where it shows

- The worm's tab of the innings page and the end page chart the chances over the match (`winChance.js`, from
  `/match/chances`), a point an over, or every ten overs of a multi-day match. It's asked for only where the chart
  shows, and warmed in the background, so play never waits for it.
- The end page names the turning point: the stretch of the chart that moved furthest, narrowed to its over and then
  its ball.
- A moment's caption says how its ball moved the chances.
- A ball that moves a chance by 20 points is a moment of its own (`Moment.Kind.SWING`, "Turning point"). Only the
  balls of a chase that could do that are tried (`MomentRule`): wickets and boundaries of its last ten overs, or near
  its last runs or wickets in a multi-day match, and every ball of the last two overs. A lone ball earlier than that
  doesn't move a match so far.

## Still open

- The chart's chances are each a sample, so are good to a few points.
- A career's simulated fixtures have no end page, so no chart.
