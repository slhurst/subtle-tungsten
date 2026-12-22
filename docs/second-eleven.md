# Second elevens and youth

A club is more than its first team. Below it a county keeps a second eleven, where the squad's fringe players keep
playing and the academy's youngsters get their first taste of men's cricket, and whose figures tell a manager who is
pressing for a place. This is the design for that structure in a career, in phases.

## Goal

- Every league club has a **2nd XI**, made each week of those of its squad the first team didn't pick and the
  youngsters of its academy.
- The 2nd XIs play **a competition of their own** in the same weeks as the first teams.
- Their **figures are kept**, apart from the first team's, so the user can see who's in form for promotion to the
  first team: on the player's page and on a 2nd XI page.
- The **academy's intake** each winter feeds it (`squad.YouthIntake`, already built; see `league.md`, "Academies").
- It's **cricket's** feature: an extension slot and a weekly step, so the career's core stays sport-neutral and the
  motorsport test career doesn't see it.

## Phase 1 (built)

### The structure

Nothing is saved about who belongs to a 2nd XI, because it follows each week from what's already in the career
(`SecondElevenWeek.side`):

- the club's registered players (`MarketBook.eligible`, so those lent out play for the borrower's and one borrowed
  can't play against his parent club), less everyone who played for the first team in any of the week's fixtures
  (from the week's full results), less anyone not fit on the match's day;
- and the youngsters of the club's academy (`Squads.academy`), who can't play for the first team.

The selectors pick the eleven from them as they pick a first team (`CricketLineUp.select`, `SquadSelector`), for the
one-day format. A club whose only keeper played for the first team picks its best eleven anyway and the match finds a
stand-in (`SecondElevenWeek.withoutKeeper`). A club that can't raise eleven, at most two from overseas, doesn't play
that week: the fixture shows as not played, and counts to nobody's table.

The user's 2nd XI is picked by the selectors too. Choosing it is phase 2.

Only the men's clubs of the pyramid (the County Championship to the National League) have 2nd XIs. The amateur clubs
exist only for the cup, and women's sides are left for later (see "Later phases").

### The competition

Each division's clubs' 2nd XIs play each other once in a one-day (50-over) match, every other week from week 2 to
week 22 (`SecondElevenSchedule`): eleven rounds, enough for a division of twelve; one of eleven clubs gives each a week
off. A division that ever grew past twelve would play its further rounds in the other fortnight's weeks rather
than miss them. Home and away swap from one season to the next. The table counts as the first team's does: the sport's
`PointsRule` and `TableRules` (`SecondElevens.table`), so a win is 6 points and net run rate breaks ties.

The schedule draws nothing. It's worked out from the season's divisions when its first week is played and then kept
with the season's results (`SecondElevens.fixtures`, `results`); before that, the pre-season's pages work it out again
from the same divisions, so they show the same fixtures.

The 2nd XIs aren't promoted or relegated: they play in their first team's division.

Why one-day matches: a 50-over match gives every player a chance with bat and ball, so it says most about form for a
match's cost, and the user can compare it with the first team's one-day figures. Why once a fortnight: three first-team
fixtures a week can use fifteen or sixteen of a squad, and a 2nd XI every week would often be short; a real county's
2nd XI plays about that often.

### Playing them

The week's 2nd XI fixtures are played by a weekly step of cricket's (`SecondElevenWeek`, last of
`Sport.weeklySteps`), after every first-team fixture of the week, so it knows who the first teams picked. They're
played by **the same fixture player as the rest of the week** (`CricketEvents.players`): the real `FixtureSimulator`
in the app, and `QuickFixtures` in the tests, so a test of a season stays quick. The core's `WeeklyStep.Week` carries
the week's `EventPlayer` for that (`Week.events`); a step whose sport plays events of its own asks it, and any other
ignores it. Each match is a full simulation at the home club's ground, on its pitch's leaning, seeded by its own
fixture id (`SecondElevenSchedule.FIRST_ID` upwards, between the first teams' ids and the women's), so it draws from
none of the career's generators.

**Cost.** `FixtureBenchmark` times a one-day match at about 2 ms on one thread (a four-day match at about 5.4 ms, a
T20 at 0.85). A founded career's season has 374 2nd XI fixtures, so about 0.75 s of one thread's simulation, against
about 3.4 s for the first teams' (each division's 66 matches in each format, and the cup), so a season's matches cost
about a fifth more. They're played in parallel a round at a time: a whole season of them, picking the sides included
(about 0.1 s of it), took 1.5 to 2 s on a 24-core machine already running two other builds. A T20 2nd XI would cost
under half as much, but says less about a batter's or bowler's form, and a lighter model than the real simulation
wasn't needed.

### What a 2nd XI match changes

Only the 2nd XIs' slot. In phase 1 a 2nd XI match leaves nobody tired or hurt, moves nobody's form or confidence,
counts no appearance towards a player's development, and makes no news. So the first teams, the market, the money and
the boards play exactly as they did before there were 2nd XIs, and `SeasonRolloverDeterminismTest`,
`InningsSimulatorDeterminismTest` and the `FixtureBenchmark` checksum all hold.

### The figures

`SecondElevens.figures` keeps each player's 2nd XI figures as a `CareerRecord`, by season, club, division and format,
exactly as the first team's are kept (`Squads.records`) but apart from them: so they count to no career total,
season's leaders, award, record book or best, and the save writes them as compactly (`CompactRecords`). When a new
season's first week is played, the figures of anyone no longer in the game (not in the market or an academy) are
dropped, so a long career's save keeps only the players it can still show.

The results are kept as a fixture list needs them (`FixtureResult.slim`), for the current season only. A 2nd XI
match has no scorecard page yet.

**For development.** `SecondElevens.appearances(career, playerId, season)` is how many 2nd XI matches a player played
in a season. It's there for a rule that counts a young player's matches towards their growth (`Development.playing`
counts only first-team appearances, which `PlayerCondition.appearances` holds), so that a youngster playing regular
2nd XI cricket comes on faster than one only training in the academy. Phase 1 doesn't use it, because it would change
how players develop and so every seeded career.

### The pages

- **The 2nd XI page** (`/career/seconds`, `SecondElevenController`, `careerSeconds`; under the club's tabs and
  linked from the squad page): who's played for the 2nd XI this season, in the squad or the academy, with their
  first-team appearances beside their 2nd XI matches and figures, most appearances first; the 2nd XI's fixtures and
  results; and its division's table. It's cricket's own page, so `CareerWordsTest` leaves it out.
- **The player page** has a "For the 2nd XI" card under the first team's season by season, once there are figures to
  put in it.

### Saving

The slot is `secondElevens` (`SecondElevens.EXTENSION`, listed in `CricketSport`). A career saved before it reads back
with none, plays its 2nd XIs from its next week (the season's earlier rounds show as not played) and so needs no new
format version.

## Later phases

1. **The user picks their 2nd XI** (a team sheet like the first team's, `SquadDesk.sheet`), and can send a player down
   to it or call one up for a week. Computer clubs could rest a tired first-teamer by playing them in the 2nd XI.
2. **Development counts 2nd XI cricket.** As `league.md` ("Development") already plans: a player's 2nd XI
   appearances (`SecondElevens.appearances`) are added to their first-team ones at a weight of about a half before
   `Development.playing` takes the share of a season, so a youngster in the 2nd XI grows faster than one in neither but
   slower than a first-team regular, and never earns the regular's bonus, which goes by first-team appearances alone.
   An academy youngster's year counts both the academy's training and their matches. Cricket's `PlayerModel` would
   read the slot, as the core's `PlayerCondition.appearances` doesn't know of it. This changes every seeded career, so
   `SeasonRolloverDeterminismTest` is repinned in the same change.
3. **Form carries.** A 2nd XI innings or spell moves the player's rolling form and confidence as a first-team one
   does, so a player in form below comes up in form. 2nd XI bowling leaves tiredness, so a bowler who has just bowled
   for the 2nd XI is fresher for the first team only after rest.
4. **More formats.** A three-day 2nd XI championship and a 2nd XI T20 competition beside the one-day one, as a county
   has, with the figures by format already kept apart.
5. **The selectors read the 2nd XI.** The computer's selectors (and the user's advice on the team sheet) weigh a
   fringe player's 2nd XI form when choosing between two of a like rating, and a computer club promotes an academy
   youngster who is outscoring its 2nd XI.
6. **The press and the hub.** A 2nd XI hundred or five-for by one of the user's players in the news, a 2nd XI
   scorecard page (keeping the full result, which costs save space), and 2nd XI honours at the season's end.
7. **Women's 2nd XIs**, once women's squads are big enough to need them.
