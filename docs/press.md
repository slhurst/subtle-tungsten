# The press

Words about the user's side's cricket, made only from what the career already holds. Nothing is drawn from any
generator, and where there's a choice of words the fixture's id makes it, so a career always reads the same.

## Preview

A card on the hub previews the side's next unplayed fixture (`Press.preview`): who plays whom and where, both sides'
places in the table, what rides on it (`FixtureStakes`: a cup tie, or a title, promotion or relegation in the run-in),
their rivalry if it's a derby, and their form. It's worked out each time the hub is shown and isn't saved. It reads
only the results of fixtures that come before the one previewed (by week, then day), so it doesn't change as the rest
of the week is played.

## Reaction

The news of each of the side's results (`ResultsNews`) ends with up to two sentences (`Press.reaction`), the most
important first: the cup run, what the result did to a title, promotion or survival fight, a derby, a run of results
made or ended, and an upset. A result with none of those, or a match washed out, is left to speak for itself. The
words are kept with the news item, so they're as things stood then.

A women's side's manager now gets result news too, with the same reaction, read from the women's competition.

## Season review

`/career/review` carries the press's verdict on a finished season (`SeasonWriteUp`): the champions and the cup, who
went up and down, the leading batter and bowler, the four-day season's best innings, figures and stand (`SeasonReview.bests`), and how
the user's side did against the board's aim, with its own best innings and figures. It's written from
the season's `Honour` and the user's CV each time, so every season that kept a review has one. Seasons of the
pre-history have none.

## Left out

- Previews of other clubs' fixtures, and the women's season review (the review page is the men's).
- Players' form and head-to-head records (`docs/head-to-head.md`) in previews.
