# Continue, and deciding the week ahead

Continue plays on through as many weeks as it takes to reach the next thing that matters to the user, and the other
clubs' fixtures of the user's week are played as soon as it stops there. Nothing is left running in the background, so
every page shows all that has been played the moment Continue, or simulating the user's fixture, returns.

## Where Continue stops (`CareerEngine.advance`)

- At the user's own fixture, which they play or have simulated (`Decision.OwnFixture`), and at a match they've started
  and not finished (`AwaitingMatch`). The user confirms their side for it on the team sheet here, before it's played or simulated (`docs/league.md`, "The
  user's team sheet").
- At a deadline: the mid-season window's last week (`WindowClosing`), a bid for one of the user's players
  (`BidReceived`, which lapses with the window) and contracts about to run out (`ContractsExpiring`).
- At the season's end, once its last week is played (`SeasonPlayed`), so that the hub shows the last results and the
  final tables before the next Continue rolls the season over to the review and the pre-season (`NewSeason`).
- At a sacking or a job offer, which have pages of their own (`CareerArrivals`).

A decision that only tells the user something, such as sponsors' offers, building finished or a loan nearly paid, doesn't
stop Continue (`Decision.stops()`): it is in the news, and sponsor offers are on the hub at the next stop. Every week
played through has all its business, news, achievements, press and hooks, as it would one week at a time.

Having their fixture simulated carries on in the same call, as Continue would, so the hub shows the result beside the
next match with no step between.

## The hub after Continue

Continue adds where it was pressed to the hub's address (`?from=season-week`), and the hub then shows a line of what was
played (`HubDashboard.playedOn`), every result of the user's club in the weeks played through (`LatestResults`), and all
the news they brought, if more than the usual few items.

## Deciding the week ahead (`CareerEngine.decidedAhead`)

When Continue stops at the user's fixture, `CareerService` plays the rest of that week before it returns, under the
career's lock, as the weeks before were played. It's what ending the week would play anyway, so it costs no more time in
all: the call that stops pays for it, and the week's end after the user's match then plays only that match's week's
leftovers. The tables and fixtures show the other results while the user plays theirs.

Deciding ahead changes only when a fixture is played, never its result: every fixture is seeded.

- A fixture waits only if one of its clubs is the user's, or has already played a fixture that waits. Each fixture
  draws its injuries from a generator of its own (`Streams.of(seed, INJURIES, season, week, fixture.id())`), so the
  order fixtures are played in doesn't matter.
- `wantsDecidingAhead(career)` is true when the user has their own fixture waiting this week and nothing is decided.
- `withDecided(current, snapshot, decided)` applies the results only if `current` still matches the snapshot, and
  otherwise returns it unchanged. Taking another job takes back what was decided, as it waited on fixtures that may no
  longer be the user's; the next Continue decides again.
- A career saved without its week decided plays the whole week when it ends, with the same results.

It used to be done in the background while the user played, with a note on the pages while results came in. That made a
page show a week half played, so it was dropped for the simpler order above.
