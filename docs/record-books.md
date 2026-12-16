# Record books

A career keeps the best that has been done in its cricket, shows it on `/career/records`, celebrates the ball that
breaks a record in a match the user plays, and tells of the week's broken records in the news.

## What's kept

`league.records.RecordBook`, a component of `Career` of its own, has one `Mark` for each record set, apart for the
men's and women's games and for each format:

- the highest score, best figures and highest total;
- the highest partnership for each wicket;
- each ground's highest chase (the runs made by a side that won batting last).

A side's all-time run scorers and wicket takers aren't in the book: they're added up from the players' career records
(`ClubLeaders`), which are never dropped. The book remembers the names of those who leave the game, which nothing else
does.

`Weekly` and `WomensSeason` offer each week's full results to the book. Partnerships come with them, in
`InningsScore.partnerships` (counted by `engine.PartnershipTally`), and like the other figures are dropped from the
career's slim copy of a result and from the stored history of fixtures, which only the week being played needs them from.

## Breaking a record

A record is broken by a better performance, never an equal one, and is only made news of or celebrated once it's worth
it (`RecordKind.floor`), as otherwise a career's first weeks would be nothing but records. The first of its kind
breaks nothing.

- **In a match.** `Occasion.records` carries the bars (`engine.moment.RecordBars`) to `MomentRule`, which makes the
  ball that goes past one a `RECORD` moment, with a `BATTING_RECORD` or `BOWLING_RECORD` celebration. An earlier innings
  of the same match raises the bar. A record chase is the match's winning ball, which is celebrated as the win.
- **In the news.** `league.career.Records` compares the book before and after the week. Scores, figures and totals of
  the user's game are news whoever sets them; partnerships and chases only when the user's side or ground is involved,
  as a young career breaks them weekly. A new all-time leading run scorer or wicket taker of the user's side is news.

## Older careers

A career saved before the book has its highest scores and best figures started from its players' figures
(`Records.found`), without opponents. Partnerships, totals and chases start empty. No format version change is needed.

## Left open

- Matches the user plays outside their career set no records.
- Two matches of the same week don't see each other's records until the week is played, so both may celebrate.
