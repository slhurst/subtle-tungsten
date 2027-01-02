# Batting roles

A career's batters have a preferred place in the order, and how much it matters to them. In their place they play a
little above themselves; out of it, below, the more so the further out and the stronger the preference.

## The model

- `model.players.BattingRole` splits the order into four roles: opener (1–2), top order (3–4), middle order (5–7)
  and lower order (8 down, including a twelfth place a concussion replacement can take). How many roles lie between
  two says how far out of place a batter is.
- `model.players.BattingPreference` is a role and a strength from 1 to 100 (`NONE` has neither). It's a component of
  `Player`, like captaincy, so it reaches a match with the player and needs no plumbing through `MatchFitness`.
- `ratingPoints(position)`: in role, `+1 × strength/100`; out of role, `−1.5 × steps × strength/100`. An opener of
  the strongest preference sent in at nine is down 4.5 points, about a day's form and more than the best captain's
  management (3). Out of place costs more than in place gains, as an unfamiliar job unsettles more than the usual
  one settles.

## In a match

- The points are added to the batter's ratings as form and captaincy are (`AttributeBasedBallCalculator`, through
  `Delivery.roleFit`). Only the attribute-based calculator models it.
- A batter's position is where they came in: the order of first appearance, as striker or non-striker, on the
  innings' balls (`MatchMinds.comeIn`). A batter who retired hurt keeps their place when they come back. One yet to
  come in is judged where the next in will bat; the mind is settled before every over, so a batter who comes in
  mid-over takes that place, which is wrong only for a second new batter in the same over, and the same whether
  the minds follow the innings (`MatchMinds.Following`) or read it afresh.
- The fit is held by the batter's `PlayerMind` (`roleFit`) and set by `settle`, as the order moves.

## What doesn't change

- Every player outside a career has `NONE`, so their fit is 0 and the calculator skips the sum: non-career matches,
  the simulator and the calibrations play exactly as before. Nothing is drawn in a match.
- A career's preferences are derived from the player's id and ratings by `league.cricket.BattingPreferences`, from
  a generator of its own (as `FinerAttributes` does), so the world draws exactly what it did.

## Who prefers what

- Only those picked to bat (`BattingAttributes.rated()`) have a preference; a bowler bats in the lower order anyway.
- Nobody picked to bat prefers a place below the middle order's, so never one below seven: the lower order is where
  the bowlers bat, and a role there only says how far out of place a batter sent in there is.
- The role leans on how they bat: defence and seam for opening; defence, spin and composure for the top order; spin
  and attack for the middle. Keepers and all-rounders lean six points towards the middle order. Each fit is drawn
  with five points of noise, so some play against type.
- Strength is about 50, with a spread of 25, from 1 to 100. Pages call under 34 "mild", under 67 "firm" and the rest
  "strong".
- A preference doesn't change over a career (`Development` keeps it).

## The computer's order

`PreferredOrder` arranges the XI that `SquadSelector` picks:

- The seven best batters fill the first seven places, and the rest follow as they bat. So no tail-ender goes up the
  order, nor a leading batter down into the tail, to please anybody.
- Of the ways to share the seven between the opening pair, the top order and the middle order (at most 210, so it
  tries them all) it takes the one worth most: each batter's rating points for the role, plus their batting, which
  counts for a little less in the lower roles (1, 0.95 and 0.85). Nobody is given a higher role than a batter more
  than twelve points better (`MOST_GAP`).
- Those who share a role go in best first, and a side nobody of which minds keeps its order.

The user's team sheet starts from the selectors' side, so it starts from this order too, and every computer side uses it.

Measured over every club of a generated world, three times in each format, before and after batters stopped
preferring the lower order and the selectors began sharing out the places (they used to swap pairs within six points):

| Batters with a preference | Before | New preferences, old order | New preferences and order |
| --- | --- | --- | --- |
| In their role | 39% | 54% | 60% |
| In their role, of strong preferences | 42% | 63% | 70% |
| Two or more roles out | 29% | 18% | 16% |
| Fit, in rating points a side | -3.3 | -1.0 | -0.3 |

Weighted by the balls each place faces in a format, the side's batting and fit together rise by less than 0.1 of a
point, in every format, so the order costs nothing in runs. With no
limit on the gap 70% would be in their role, but the shorter formats would lose more than they gained. Leaning who is
picked towards the roles nobody fills was tried: it put only 1% more in their role, so the selectors still pick on
merit alone. `PreferredOrderTest` prints the shares.

`BattingOrderCaptain` still sends in the next in the order, as the order already has the preferences in it; its
nightwatchman and promoted hitter are judged as before.

## On the pages

- The team sheet (`careerPick`) shows each batter's preferred role beside their playing role, with the strength in
  its title, and marks the places in the "Plays" list they prefer ("Bats 1 (preferred)"), so the user sees whether
  a batter is in their place as they choose.
- A player's page, in the squad or on the market, says "Place in the order: Strong preference for opening".

## Saves

- A career's players are saved as their `Player`, and a career saved before preferences reads each back with
  `NONE` (`Player`'s constructor takes a missing preference as none). So an old career's players don't mind where
  they bat; players who join it later do.
- Batters could once prefer the lower order. One saved so reads back preferring whichever higher role their traits suit
  best, as strongly as before (`BattingPreferences.corrected`, by `AthleteCodec`), so no career needs founding again. It's
  chosen without the noise a new player's is drawn with, as the reader doesn't know whose player it is, so those put
  right play to type. A match already under way keeps the preferences it was saved with.
- A match saves each player's preference (`SavedPreference`, match format 26); a match saved in version 25 reads
  every player as having none.

## Still open

- Preferences that change: a batter who keeps being sent in somewhere may come to like it, or a young batter's
  preference may only settle after a few seasons.
- Old careers: preferences could be derived for players saved without them, on loading, by a career format bump.
- `BattingOrderCaptain` could weigh the fit of each batter waiting when a wicket falls, for an order the user has
  set out of preference, and the user's captain's advice could mention it.
- The format: an opener's job differs in a T20 from a four-day match. A preference could be by format.
- The press and the commentary could notice a batter out of their place.
