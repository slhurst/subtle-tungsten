# Win probability

From any ball, the rest of the match is played out a few hundred times between two computer captains, and the share of
each result is the chance of it, for the match's player team.

- `engine.chance.WinSimulator` does the playing. It copies the match as it stood (`Innings.copyAt`), so it never
  changes the match, and seeds its own generators from the match's id and the run's number, so it never draws from the
  match's streams. The same position always gives the same chances, and neighbouring positions share their luck, which
  keeps the chart from jumping about.
- It leaves out what nobody can yet know: weather still to come (today's sky lasts, and only stoppages already reached
  count), and injuries. It plays the attribute-based odds, whatever `BallCalculator` profile the app runs.
- `match.WinChances` keeps what's been worked out while the match is in memory. Nothing is saved.
  `subtletungsten.win-chance-runs` sets the runs (200; a multi-day match, whose runs are slower, has two thirds), and 0
  turns it all off.

## Where it shows

- The worm's tab of the innings page and the end page chart the chances over the match (`winChance.js`, from
  `/match/chances`), a point an over, or every ten overs of a multi-day match. It's asked for only where the chart
  shows, so play never waits for it.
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
