# A player's career figures and splits

A player's page in the user's squad shows their career figures added up by format, each competition's share folded
beneath, the season-by-season figures, and their splits: by where they batted, by which innings of the match it was
and by the sort of pitch.

## Career figures

`CareerRecord` keeps an entry for each season, club, competition and format, so that they add up to anything. The
page adds them up:

- **Career figures** (`SquadController.figures`): one line for each format played, every season, club and competition
  together. Formats aren't added to one another, as an average of four-day and T20 innings together says nothing of
  either (the page used to list every entry and a "Career" line of them all).
- **By competition** (`SquadController.competitions`), folded under the table: each division and the cup in each
  format, every season together. It's left out when each format was played in only one competition, as it would say
  the same again.
- **Season by season**, as before.

## Splits

`league.cricket.records.Splits`, in a slot on the career (`Splits.EXTENSION`): each player's `Line`s, by id. A line is
one format cut one way (`Kind`), at one index:

- `POSITION`: where they came in, from 1 for the opener who took the first ball, then in the order the batters
  arrived. Batting only.
- `INNINGS`: which innings of the match, 1 to 4 (1 and 2 in a one-day or T20 match), batting and bowling together.
- `PITCH`: the pitch's `PitchType`, its index the type's place in the enum's order (so a new type goes at the end;
  `SplitsTest` pins the order, and a save with an index of no type is refused).
  The whole match's figures, counted only for a player who batted or bowled in it, so a match spent only in the
  field adds nothing.

Each line holds innings, dismissals, runs, balls faced, highest score, legal balls bowled, runs conceded and wickets,
from which the page works out averages, strike and economy rates.

### Where they come from

A fixture's `CricketFigures` carry the innings they were made in: a `Knock` for each innings batted (innings, position,
runs, balls, out) and a `Spell` for each bowled (innings, balls, runs, wickets), and the match's pitch type. `Scoring`
counts them as it goes through the balls, for the simulated fixtures and the user's own matches alike. When the week
is played the record hook (`Chronicle`, through `Records.after`) adds every result's to the slot, men's and women's.

The knocks, spells and pitch are kept with a result decided ahead or the user's own until the week is played, as
those are saved before the hook runs; `CricketFigures.forHistory` (through the core's
`PlayerPerformance.Figures.forHistory`) drops them from the stored history, which is kept for good.

### Kept compactly

- For the whole career, not by season, so a player has at most nineteen lines a format (eleven places, four innings
  and four pitch types), and usually a handful, however long they play.
- A save writes each line as a bare array (`CompactRecords`): `[format, kind, index, innings, dismissals, runs,
  balls, highScore, ballsBowled, runsConceded, wickets]`.
- Everyone's splits are kept, so a player signed from another club brings theirs. Those who leave the game are dropped
  at the season's end, as the matchups are.

### Older saves

A career saved before splits were kept reads with none, and counts them from its next week. Fixtures summed up without
their cricket (the pre-history's, a test's `QuickFixtures`) add nothing. So the splits can fall short of the career
figures, which the page says.

## Shown

`PlayerSplits` makes the page's part, shown by `partials/playerSplits` (cricket's own, so `CareerWordsTest` leaves its
words alone): a fold for each format, the first open, with a table for each cut. A batting figure is a dash in a line
without an innings, and a bowling one in a line without a ball bowled or a run conceded.

## Not yet

- Splits on the market's player page and the season's statistics (best average at each position, and so on).
- Splits by season, or by opponent or ground, which would need more lines a player and so a look at the save's size.
- Batting by position against how the innings stood when they came in (the score, the overs left).
