# Rule changes

The League, which runs the county pyramid, now and then changes one of its rules over a winter, announces it in the
news and plays to it from the next season. A career's rules drift a little over a decade, as a governing body's do,
without becoming a different game. Everything is in `league.cricket.rules`.

## The rules

Each rule is one number with a standard value, which every career starts with, and narrow bounds (`Rule`):

| Rule | Standard | Bounds | Step | What it changes |
|---|---|---|---|---|
| `OVERSEAS` | 2 | 2–3 | 1 | The most overseas players an XI may field |
| `PITCH_PENALTY` | 8 | 4–12 | 4 | What the pitch inspector docks for a first poor pitch in a four-day match; a limited-overs match costs a quarter of it, a second offence twice as much |
| `DRAW_POINTS` | 4 | 2–6 | 1 | What a drawn four-day match is worth, against a win's 12 |
| `FOUR_DAY_ROUNDS`, `ONE_DAY_ROUNDS`, `T20_ROUNDS` | 11 | 9–11 | 1 | The most rounds of the format a division plays: the balance of the formats |

The bounds keep every change safe:

- **Overseas** never drops below two. A squad is only sure of nine home players (`CricketSport.SQUADS.homeMinimum`),
  so a limit of one could leave a club with no legal XI. Raising it to three needs nothing else.
- **Rounds** can only be cut, as the calendar has eleven weeks for each format (`CricketCalendar`). A cut format's rounds
  are drawn up and given their weeks as in full, and those past the limit left out (`SeasonScheduler`), so its derbies
  keep their holiday weekends and the other formats are drawn exactly as before. In a cut season not every pair meets in
  that format, so a club's home matches may be one out of balance, and next season's four-day home sides are tossed for
  where a pair didn't meet. Fewer home matches mean less taken at the gate, which is the point of the trade-off. A
  division with fewer clubs plays as many rounds as it can, up to the limit.
- **Points** change only the four-day draw, so the most a match pays (`PointsRule.most`, which the run-in counts) never
  changes.

## How the League decides

`RuleMaking`, one of cricket's `CareerHooks`, decides in the winter (after the players develop, before the new season's
fixtures are made):

- It changes a rule about one winter in three (`CHANCE`), and never more than one.
- A rule changed in the last three winters (`REST`) is left alone.
- Otherwise each rule is picked by weight: two each for overseas, pitches and draws, one for each format's rounds, so
  that the balance of the formats as a whole comes up about as often as any other rule.
- Within its bounds a rule moves a step either way; at a bound, only back.

It draws from `Streams.of(seed, Purpose.RULES, season, 0)`, a generator of its own seeded by the career and the season
the change is for, so a career's rules are the same however its seasons were played and nothing else draws
differently.

## Where it's kept and how it's read

The changes are kept in a cricket extension slot, `Rulebook.EXTENSION` (`"rulebook"`). Only the changes are saved; a
season's rules (`SeasonRules`) are the standard ones with every change made for that season or before, worked out
whenever they're asked for. A career that has never seen a change holds nothing, and an old save reads as one.

The core never names the rules. A seam whose answer a season's rules can change has a `forSeason(Career)` method that
returns itself by default, and cricket's answers with the season's version:

- `LineUp.forSeason`: `CricketLineUp` with the season's overseas limit, which the selectors pick to and a user's side
  is refused beyond (the pick page tells the user the limit).
- `PointsRule.forSeason`: `PointsSystem` with the season's draw, which the tables (`Tables`, each format's as well as the whole) and the run-in
  (`FixtureStakes`) use.
- `CompetitionStructure.forSeason`: `CricketCompetitions` with the season's rounds, which schedules the men's and the
  women's fixtures.

The pitch inspector is cricket's own, so `WeeklyPitches` passes it the season's rules directly.

A change holds from the season it's for, so a season's tables, worked out again at its end after the winter's decision,
still pay its own points. The men's and the women's game play to the same rules.

## On the page

The tables page has a folded "The League's rules" section (`partials/seasonRules`, cricket's own so `CareerWordsTest`
leaves it alone) with the season's rules in sentences and the changes made so far, latest first, the season's own
marked. The scoring table beside it shows the season's points.

## Later

- More rules: the follow-on margin, bonus points for runs and wickets (once the tables keep them), the number of
  promotion places, squad sizes, or a salary cap.
- Let the user's club have a say: a vote of the clubs, swayed by the user's board standing, before a change is made.
- The press could preview a change in the pre-season and its effect at the season's end.
