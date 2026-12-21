# Record books

A career keeps the best that has been done in its cricket, and the best few of each season, side, fixture and
competition, shows them on `/career/records` and the season's review, celebrates the ball that
breaks a record in a match the user plays, and tells of the week's broken records in the news.

## What's kept

`league.cricket.records.RecordBook`, in a slot of its own on the career (`RecordBook.EXTENSION`), has one `Mark` for each
record set, apart for the men's and women's games and for each format:

- the highest score, best figures and highest total;
- the highest partnership for each wicket;
- each ground's highest chase (the runs made by a side that won batting last).

A side's all-time run scorers and wicket takers aren't in the book: they're added up from the players' career records
(`ClubLeaders`), which are never dropped. The book remembers the names of those who leave the game, which nothing else
does.

`Weekly` and `WomensSeason` offer each week's full results to the book. Partnerships come with them, in
`InningsScore.partnerships` (counted by `engine.PartnershipTally`), and like the other figures are dropped from the
career's slim copy of a result and from the stored history of fixtures, which only the week being played needs them from.

## Lists of bests

The book keeps only the single best of the whole game. `league.cricket.records.Bests`, a slot of its own
(`Bests.EXTENSION`), keeps the best few of each kind for narrower reaches, apart for each game and format:

- **The season** (top 5 scores, innings figures and partnerships), and **each side's season** (top 3 of each). These
  are the season's review's: `SeasonReview.bests` copies the men's game's and the user's side's into the review as the
  season ends, with the names of whoever made them, and `Records.remembering` lets them go at the new season.
- **Each side**, for good (top 5 scores, innings figures, match figures in four-day cricket, partnerships of any wicket
  and totals): the side's records on `/career/records`.
- **Each side against each other side**, for good (the best total, score and figures): a fixture's records, shown
  both ways on the records page.
- **Each competition** (a division, or the cup, `Bests.CUP`), for good, with the same kinds as a side's.

Only sides in a division keep lists of their own, so an amateur cup tie counts towards the season's and the cup's
lists alone. Scores and figures come from the card, which keeps an innings' best four batters and three bowlers, and
match figures from the players' performances. Who did something is kept by id, and named from `Records.names`, which
remembers those who have left the game; `persistence.CompactBests` writes each list as an array, as a long career
has hundreds of fixtures' lists. A better performance goes above an equal one only if it betters it, so the first to
do something stays above those who match it.

## Breaking a record

A record is broken by a better performance, never an equal one, and is only made news of or celebrated once it's worth
it (`RecordKind.floor`), as otherwise a career's first weeks would be nothing but records. The first of its kind
breaks nothing.

- **In a match.** `Occasion.records` carries the bars (`engine.moment.RecordBars`) to `MomentRule`, which makes the
  ball that goes past one a `RECORD` moment, with a `BATTING_RECORD` or `BOWLING_RECORD` celebration. An earlier innings
  of the same match raises the bar. A record chase is the match's winning ball, which is celebrated as the win.
- **In the news.** `league.cricket.records.Records` compares the book before and after the week. Scores, figures and totals of
  the user's game are news whoever sets them; partnerships and chases only when the user's side or ground is involved,
  as a young career breaks them weekly. A new all-time leading run scorer or wicket taker of the user's side is news.

## Left open

- Matches the user plays outside their career set no records.
- Two matches of the same week don't see each other's records until the week is played, so both may celebrate.
