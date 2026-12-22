# Record books

A career keeps the best that has been done in its cricket, and the best few of each season, side, fixture and
competition, shows them on `/career/records` and the season's review, celebrates the ball that
breaks a record in a match the user plays and tells them of it in a toast, tells of the week's broken records in the
news, and shows the club's and its competitions' broken records on the hub once.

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
- **On the innings page.** As well as the game's, `Occasion.reaches` lists every reach of records the match can
  break, the widest first: the game's, its competition's (the division, or the cup) and each club's, as
  `engine.moment.RecordReach`es, which `CareerOccasions` makes from the record book and from the top of each of
  `Bests`' lists (`Bests.bars`, raised to the same floors, with a club's partnerships of any wicket).
  `engine.moment.RecordBreaks` goes through an innings ball by ball as `MomentRule` does, and says in a sentence what
  each ball broke (`MatchState.Ball.records`), such as "J Smith goes past Kent's highest T20 score". A club's batting
  records are only its batters' to break and its bowling records its bowlers'. A ball that breaks several reaches'
  records at once is told of for the widest alone, and each reach's record once for each performer, so a bowler's
  next wicket doesn't tell of it again. `static/recordToasts.js` shows each as a toast when the ball is shown
  (`ballsShown`), so a ball played in 3D tells of it only once its result is shown. Breaking a club's or a
  competition's record isn't a moment: what the page stops for, and what the 3D stage plays, is as before. A ball
  waiting on a review tells of nothing, as it would give the verdict away.
- **On the hub, after a simulated fixture or the weeks Continue played.** `league.cricket.records.BrokenRecords` finds
  the user's club's records, and its division's and the cup's, broken this season or the last, from `Bests` alone:
  each list keeps when its performances were made, so its best broke a record if it's above one made earlier (and
  it's past the floor). Nothing is saved for them. The hub lists them in a dialog with when each was broken, and
  `static/recordsBroken.js` shows it with only those newer than the latest it has shown, which it remembers in
  `localStorage` by the career's id, as `seasonMoments.js` does. The first time, only the latest week's are shown.
  Without scripts or storage the dialog isn't shown, and the records are in the news and on the records page.
- **In the news.** `league.cricket.records.Records` compares the book before and after the week. Scores, figures and totals of
  the user's game are news whoever sets them; partnerships and chases only when the user's side or ground is involved,
  as a young career breaks them weekly. A new all-time leading run scorer or wicket taker of the user's side is news.

## Left open

- Matches the user plays outside their career set no records.
- Two matches of the same week don't see each other's records until the week is played, so both may celebrate.
- The hub shows a list's best only once it has gone past an earlier one, so a club's first record of a kind, which
  broke nothing, isn't shown.
- A record broken by two performances in the same week is shown on the hub as the better of them alone, and one
  whose earlier best has been pushed off its list by better ones of the same week isn't shown at all.
- A record broken by a ball that was waiting on a review, or in an over caught up on without being replayed, has no
  toast.
- The highlights reel carries each ball's records (it's described by the same `InningsView.overBalls`) but doesn't
  show them yet.
- Only club and competition records of the user's side and its competitions are shown on the hub; a fixture's
  records (one side against another) and the season's lists aren't told of anywhere.
