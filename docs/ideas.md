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
- **Batter against bowling type.** A match-up is rating against rating. A lean in each batter for or against pace,
  spin and the short ball would make match-ups personal, and `BasedOnPreviousSpellBowlerChooser` already weighs them.
- **Form across matches.** A run of scores lifts or lowers a player's confidence. It's the "memory across matches" of
  `player-minds.md`, and needs something saved.

## The laws

- **Free hits.** After a no-ball in limited overs, the next ball can dismiss the batter only by a run out, and they
  swing freely.
- **Over-rate penalties.** A slow fielding side loses a boundary fielder for the last overs of a T20, or points in the
  Championship.
- **Retired hurt and concussion substitutes.** A career draws each fixture's injuries, but nothing happens in the
  middle: a batter could retire hurt and come back, or a bowler break down in a spell.
- **Ball changes.** A ball knocked out of shape or lost is replaced, which changes the swing in the middle of an
  innings.

## Batting

- **Farming the strike.** A set batter with a tailender turns down singles early in the over and takes one off the
  fifth or sixth ball. `Delivery.nonStriker` is there to read.
- **Collapses.** A wicket raises the next batter's risk only by their not being set. A small rise in nerves after two
  quick wickets would give real collapses.

## Bowling

- **Plans resolved against the batter.** The bowler sets a batter up (two outswingers, then the one that comes back)
  and the batter reads it or doesn't. On the roadmap in `player-minds.md`, as a new `Delivery` component.
- **Round the wicket, and the crease.** The angle changes the odds of an LBW and which footmarks a spinner can reach.

## Fielding and umpiring

- **Fielder and umpire minds.** On the roadmap in `player-minds.md` too: a fielder who tires through a long day, an
  umpire slower to give the home captain out, a keeper standing up to a medium pacer.
- **Overthrows and misfields as events.** Throwing is rated, but a shy at the stumps that misses and runs away for four
  would show it.

## The economy

- **Balances that keep growing.** After the steeper wages for the best players (#358), the richest County Championship
  clubs' balances level off, but the median still grows by about £3m a season (`EconomyReport`, 16 seasons × 8
  careers). Rich clubs earn more than they can spend: they may pay at most 2.5× the going rate, there are only so many
  good players to buy, and wage bills catch up only as contracts come up, so their wage budgets already go unspent.
  Counting less of the balance in a board's budget (a quarter today) wouldn't help: it would shrink budgets nobody
  reaches. What would:
  - **Owners take a dividend** from cash above a reserve, such as a season's wages. Balances level off and nothing in
    the market or on the field changes, but the money leaves the game. It could be the computer's clubs only, or the
    user's too, on the ledger. The likeliest choice.
  - **Less income at the top** (central money, the sponsorship spread). Less surplus to begin with, but it undoes part
    of making the economy less balanced.
  - **A higher premium**, so money buys more quality. Earlier tries failed the 40% title-share check (#351, #358).
  - **Leave it.** The median drifts up slowly; the richest are already level.

## Longer arcs

- **Series and seasons, and injuries.** Now planned as part of the League: see `league.md`.
