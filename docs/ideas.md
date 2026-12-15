# Ideas for a deeper simulation

Ideas not yet taken on. Each should keep `InningsSimulatorDeterminismTest` meaningful: a new random effect draws from
its own generator (as `Fielding` does), and a neutral setting draws exactly as before. Re-run `CalibrationReport` after
each, as getting set and fielding did, so totals stay realistic.

## Captaincy and tactics

- **More from field settings** (see `field-settings.md`):
  - **Placing named players.** Let the user choose who stands where, rather than the captain putting the best
    catchers close in and the quickest in the deep. Left out because it's a lot of clicking for little difference.
- **Batting out a draw.** `DeclarationRule` counts the time left, but the batting approach doesn't: on the last day a
  side that can't win should block, and the side bowling at it should crowd the bat, by the overs left as well as the
  runs.
- **The short-ball barrage.** The bouncers allowed in an over, by format, and using them up against the tail.

## Players

- **More detailed attributes.** Composure, stamina, death bowling, close catching and throwing: now planned in
  `player-attributes.md`.
- **Form across matches.** A run of scores lifts or lowers a player's confidence. It's the "memory across matches" of
  `player-minds.md`, and needs something saved.

## The laws

- **Over-rate penalties.** A slow fielding side loses a boundary fielder for the last overs of a T20, or points in the
  Championship.
- **Retired hurt and concussion substitutes.** A career draws each fixture's injuries, but nothing happens in the
  middle: a batter could retire hurt and come back, or a bowler break down in a spell.

## Bowling

- **Plans resolved against the batter.** The bowler sets a batter up (two outswingers, then the one that comes back)
  and the batter reads it or doesn't. On the roadmap in `player-minds.md`, as a new `Delivery` component.
- **Round the wicket, and the crease.** The angle changes the odds of an LBW and which footmarks a spinner can reach.

## Fielding and umpiring

- **Fielder and umpire minds.** On the roadmap in `player-minds.md` too: a fielder who tires through a long day, an
  umpire slower to give the home captain out, a keeper standing up to a medium pacer.
- **Overthrows and misfields as events.** Throwing is rated, but a shy at the stumps that misses and runs away for four
  would show it.

## Longer arcs

- **Series and seasons, and injuries.** Now planned as part of the League: see `league.md`.
