# A career framework for more than cricket

This is a plan of work, written for whoever picks up the next piece of it. The aim is to refactor the career
(`league.*` and `model.league`) so that its framework can run another sport, without changing how the cricket plays.
Every phase has landed (see the status table); the notes at the end say where the code differs from the plan. Correct anything here
that the code turns out to contradict.

## Decisions already made

These were decided by Sam on 2026-12-18 and shouldn't be reopened without asking.

- **The second sport is motorsport.** The seams are designed against it, not against "any sport". It was chosen
  knowing it is structurally unlike cricket, which is the point.
- **Existing career saves can be dropped.** No migration steps are needed for this work. Old saves and old downloaded
  career files only have to be refused cleanly.
- **One repository for now**, laid out so the core can be pulled out into a library later.

## Status

| Phase | State | PRs |
|---|---|---|
| 1. Guard rails | Done | #409 |
| 2. Drop save compatibility | Done | #410 |
| 3. Generalise the event | Done | #412, #417, #421, #422, #424, #427, #429, #430, #432, #450, #452 |
| 4. Player and line-up seams | Done (`Category` and `Difficulty` moved to the core in #468) | #408, #414, #418, #419, #420, #423, #436, #440 |
| 5. Separate the versus layer | Done: the core imports nothing from `league.versus` | #412 (package), #428, #431, #434, #438, #439, #441, #442, #443, #445 |
| 6. Extensions | Done | #413, #416 |
| 7. Module split | Done: `career-core` (see below for the cricket side) | #453, #455, #456, #457, #459, #461, #462, #463, #464, #465, #466, #467, #468, #469 |
| 8. Web | Done: no cricket word on the core's pages (`CareerWordsTest`); cricket's own pages stay in the app, which phase 7 left as cricket's side | #425, #426, #433, #435, #437 |
| 9. Proof: a minimal motorsport | Done: `career-core`'s own tests found a motorsport career and play whole seasons with the market, the board and the money running, and `CouplingTest` keeps it off the versus layer | #444, #447, #449, #451, #452, #454, #458, #460 |

## Where the code stood when this was written

Measured at `bfc9140a` from the import graph, not from reading every class, so treat the table as a map to check and
not as a finding. The career code was about 28,000 lines.

| State | Packages | What ties them to cricket |
|---|---|---|
| Nearly neutral | `board`, `competition`, `finance`, `commerce`, `coaches`, `history` | `Category`, `Weather`, `Groundkeeping`, and in `history` `MatchMinds` |
| Neutral mechanics over a cricket player | `market`, `squad`, `world`, `career` | `Player` and its attribute records, `Workload`, `Knocks`, `Form`, `Squad` |
| Cricket | `league` root (`FixtureSimulator`, `FixtureSetup`, `Scoring`, `TieBreaker`), `groundspeople`, `records` | The engine, scorecards, pitches |

`board` imported no cricket type at all. Outside the career, 38 controllers and a handful of classes in `match`,
`simulate`, `persistence`, `repository` and `engine` imported it.

To measure it again, count each file's imports of cricket types (drop the `-c` to see them):

```
grep -rc "^import org.merrihurst.subtletungsten\.\(engine\|match\|simulate\|api\|model\.[A-Z]\|model\.players\|model\.pitch\|model\.ground\|model\.scorekeeping\|model\.field\)" \
  subtle-tungsten-main/src/main/java/org/merrihurst/subtletungsten/league \
  subtle-tungsten-api/src/main/java/org/merrihurst/subtletungsten/model/league | grep -v ':0$'
```

The blockers were these.

- **The shared records embed cricket.** `LeaguePlayer.player` is a cricket `Player`. `FixtureResult` has innings and
  overs short, `PlayerPerformance` has runs, wickets and stumpings, `SideScore` has `netRunRateBalls`, and `Ground`
  has a pitch leaning and a boundary.
- **A fixture is two clubs, one at home.** `Fixture(homeClubId, awayClubId)` and `Outcome` (`HOME_WIN`, `AWAY_WIN`,
  `TIE`, `DRAW`) assume it, and so does everything that schedules, tabulates or pays for one.
- **The competition structure is code.** `Division` and `CompetitionFormat` are enums naming the county pyramid and
  the three formats.
- **Playing a fixture has no interface.** The tests' `QuickFixtures` subclasses `FixtureSimulator` to stand in for
  the cricket.
- **`Career` holds cricket state.** `Groundstaff`, `Matchups`, `RecordBook` and `feats` are components of the
  aggregate, and a save is the JSON of those records (`CareerMapper`, `FORMAT_VERSION` 11).

## What motorsport breaks

Use this list to test a seam: if a design only works for two sides at a home ground, it isn't the seam.

- **The event.** A race has every team in it and ends in a finishing order, not a win, a draw or a tie.
- **Standings.** Two are kept from the same results, the drivers' and the constructors'.
- **Venues and gate money.** Circuits belong to the calendar, not to a team. Income is sponsors and prize money.
- **Cups and promotion.** There are no knockouts, and in a ladder of series it is drivers who move up, not teams.
- **The line-up.** Two drivers and a reserve, not an eleven chosen from a squad by role.
- **The car.** Development spending that changes results has no cricket equivalent. It is the real test of the
  extension mechanism.

## Target shape

Two framework layers, each under its own package root with no Spring, no jOOQ and no database access, then cricket's
two modules and the app above them.

- **`career-core`**: events with any number of entrants, standings, the ledger, wages, sponsors, the board, the
  market, contracts, the dressing room, world generation, `CareerEngine` and the interface a save store implements.
- **`career-versus`**: what only two-sided sports with home venues need: home and away scheduling, cup draws,
  promotion and relegation of teams, grounds and gate money. Cricket uses it and motorsport doesn't.
- **`cricket-engine`**: today's `model`, `engine`, `match` and `simulate`.
- **`cricket-career`**: cricket's implementation of the seams, with `groundspeople`, `records` and the fixture
  simulator.
- **The app**: Spring, the web layer, SQLite and the static club data, which reach the core through interfaces.

Dependencies only point downwards: the app on the cricket modules, those on `career-versus`, that on `career-core`.

### The seams

Small interfaces, not type parameters: a `Career<P, R>` would thread through some three hundred files. The names are
suggestions.

- **`Event` and `Classification`.** An event has entrants. Its result is an ordering with a sport's own payload, and
  a cricket fixture is the two-entrant case.
- **`Standings` with a `PointsRule`.** A competition can keep several, for teams or for players. This replaces
  `Scoring` and `TieBreaker` for cricket.
- **`EventPlayer`.** Takes an event's setup and returns what was played. `FixtureSimulator` implements it.
- **`PlayerModel`.** Generating, developing, ageing, valuing and classifying a player, so that the core's player
  holds a sport's attributes without knowing them.
- **`LineUp`.** Who a sport fields from a squad.
- **`Conditioning`.** Injuries, workload and form. After a fixture it returns only the conditions it changed, which
  the career puts among everyone's.
- **`Pyramid`.** Divisions, formats and the calendar as data, as `MatchType` went from an enum to a record
  (`docs/match-formats.md`). Promotion of teams is optional.
- **`IncomeSource`.** The ledger takes lines from whatever a sport or layer supplies, so gate money is one source
  among several.
- **Extensions.** A sport-only feature has its own state on the career, weekly and pre-season steps (`WeeklyStep` and
  `PreSeasonStep` exist already), decisions for the user, ledger lines and an influence on the event. Groundstaff and
  a car's development must both fit.
- **`Glossary` and `StatBook`.** The words and statistics that the press, awards, records and pages use.

## Rules for every phase

- **No change to how the cricket plays.** `InningsSimulatorDeterminismTest`, `SeasonRolloverDeterminismTest` and the
  `FixtureBenchmark` checksum must hold. Only the save format is free to change. If a pin has to move, stop and say
  why before moving it.
- **Small pull requests**, each leaving the build green, squash-merged as usual. A phase is many of them.
- **The dependency test only tightens.** Each PR that removes a coupling removes its allowance from the guard rail.
- **Don't design ahead of the proof.** Where a seam's shape is unclear, sketch how the minimal motorsport of phase 9
  would implement it before settling it.
- **Keep the docs true.** `CLAUDE.md` and the design docs name classes this work moves.

## Phases

### 1. Guard rails

Add a test that pins which career packages may import which cricket types, so that coupling can only shrink. ArchUnit
is the obvious tool, and a plain test over the sources would do if a new dependency isn't wanted.

Build it so that it can take more rules later: phase 5 needs the core packages kept from the versus ones, and phase 7
keeps Spring and jOOQ out of the core.

Done when the test passes on the code as it is and fails on a new import of a cricket type into a career package.

### 2. Drop save compatibility

Doing this first makes every later phase cheaper.

- Remove `CareerMapper`'s steps that bring older versions up to date, and the test fixtures of old saves.
- Remove the constructors on `Career` and the shared records that exist only so older saves and callers still
  compile, where nothing else needs them.
- Decide what the version number becomes, and keep refusing a version the app can't read. Later phases that change
  the save bump it again, each with no migration, so the refusal has to keep working whatever the number.

Check before starting: what a stored career of an old version does when a returning client loads it
(`SqliteCareerStore`, `CareerRepository`), and what an old uploaded file does (`CareerFiles`). Both must be refused
with something the user can read, not fail the request.

Done when an old save and an old file are each refused cleanly, with a test of each.

### 3. Generalise the event

The riskiest phase: it touches scheduling, tables, history and the weekly loop.

- Create the versus package, empty, with its guard-rail rule, so that what this phase finds is two-sided has a place
  to go.
- Introduce `Event`, `Classification` and `Standings` with a `PointsRule`.
- Express cricket's fixture, result and tables through them. `Outcome` becomes something the two-sided case derives.
- Split `FixtureResult` and `PlayerPerformance` into a neutral part and cricket's scorecard payload.

Done when nothing outside the cricket packages and the code phase 5 will move to the versus layer (scheduling, cup
draws, promotion, grounds and gate money) mentions a home or away club, runs or wickets.

### 4. Player and line-up seams

- Extract `EventPlayer`, with `FixtureSimulator` and the tests' `QuickFixtures` as implementations.
- Extract `PlayerModel`, `LineUp` and `Conditioning`, and take the cricket `Player` out of `LeaguePlayer`.
- Turn `Division` and `CompetitionFormat` into data behind `Pyramid`.
- Move `Category` and `Difficulty` to the core, as neither is cricket's.

Done when `market`, `squad` and `world` import no cricket attribute type.

### 5. Separate the versus layer

Start it as a package boundary that the guard rail enforces, so the line can move while phases 3 to 5 find where it
is. It becomes a module in phase 7.

- Move home and away scheduling, cup draws, promotion and relegation of teams, grounds and gate money out of the core
  packages.
- Put income behind `IncomeSource`.

Done when the core packages import nothing from the versus ones.

### 6. Extensions

Move `groundstaff`, `matchups`, `recordBook` and `feats` out of `Career` into extension slots, with their steps and
decisions.

Done when `Career` has no component that only cricket uses.

### 7. Module split

- Create the Maven modules of the target shape, with the core's packages under a root of their own.
- Make the save store an interface of the core, with SQLite in the app.
- Supply the static clubs to the core through an interface, not `ClubRepository`. Done early, for phase 9: the core
  asks a `league.world.ClubDirectory`, which `ClubRepository` implements.

The coverage and SpotBugs gates apply to each module, so tests move with their code and a module can fall under a
gate that the whole passed.

Done when `career-core` builds with no dependency on a cricket module, Spring or jOOQ.

### 8. Web

- Career pages and controllers take their wording from the `Glossary`.
- Pages only cricket has (the pitch, groundstaff, the scorecard, the 3D season moments) move to the cricket side.

Done when a career page that isn't cricket's has no cricket word in its template.

### 9. Proof: a minimal motorsport

Build it in the core's test tree, not as a game: races decided by a driver's rating, the car's rating and chance; two
championships; a ladder of series; and the car's development as an extension. It replaces `QuickFixtures` as the
stand-in sport and becomes the library's test kit.

Done when it plays whole seasons on `career-core` without `career-versus`, with the market, the board and the money
all running.

## Open questions

- ~~How a player's sport attributes are saved once the core doesn't know their type.~~ Settled in phase 4: a
  `LeaguePlayer` holds an `Athlete`, an interface the core asks what it must know of a player, and each sport supplies
  its own implementation (cricket's is `league.cricket.Cricketer`, wrapping the engine's `Player`) and a Jackson module
  that writes and reads it (`persistence.AthleteCodec`). The save is the athlete's own JSON under `athlete`, with no
  type tag, since a career has one sport. A motorsport driver would be a `Driver` athlete with its own module; a save
  says which sport wrote it (format 25), so one sport's save is refused by another rather than misread; when a second
  sport saves careers, the store picks the modules by that name.
- Whether men's and women's competitions (`Career.women`, `WomensSeason`) are a core idea, several competitions in
  one career, or cricket's.
- ~~Whether `history`, which makes up the seasons before a career starts, belongs to the core or to the versus
  layer.~~ Settled: the record and the seam are the core's, and making up the seasons is the sport's (see the phase 5
  notes).
- How much of the press (`Press`, `SeasonWriteUp`) is framework and how much is wording.

## Notes from the work

Add what later phases need to know here: where a seam ended up different from the plan, and why.

### The event (phase 3)

- **`Outcome` is derived.** A result holds a `model.league.Classification`: a status (finished, unfinished, never
  started) and the entrants' places, with shared places for a tie. `league.versus.Outcome` is what the two-sided
  pages and the pre-history make of it with the fixture, and what's drawn as opposed to no result is the format's
  (`CompetitionFormat.canBeDrawn`). The core reads `won`, `lost`, `tied` and `winner`, which mean the same in a race.
- **The plan's `Scoring` and `TieBreaker` aren't table code.** They're the scorecard and the super over, which stay
  cricket's. What `Standings` replaced is `LeagueTable`'s own ordering: points from a `PointsRule`, deductions, a
  list of `TieBreak`s, then lots. `StandingsTest` keeps drivers' and constructors' standings from the same races,
  which is the case it has to serve. `Standings.headToHead` is a two-sided rule.
- **Payloads, not type parameters.** `FixtureResult.Detail` and `PlayerPerformance.Figures` are empty interfaces the
  core keeps and never opens; cricket's are `league.cricket.ScoreSummary` and `CricketFigures`, which `CareerMapper`
  maps them to. A race's detail would be the grid and laps, and its figures the points-scoring data.
- **Cricket's fixture is in `league.cricket`.** `FixtureSimulator`, `FixtureSetup`, `FixtureSide`, `Scoring`,
  `TieBreaker`, `Influences` and `Verdict` moved there from the league root, and `PlayedFixture` (a result and who
  was hurt) to `league.event`, so the root holds nothing. `EventPlayer` still takes cricket's `FixtureSetup`, which
  the career builds itself until a sport's seams come with one `Sport` value; a race's setup would be its grid.
- **The two-sided rules were in `league.versus`** (in phase 7's preparation, those written for the county pyramid, the
  cup's rounds and draw, the fixture list, promotion and relegation, ground grading, shared grounds, rivalries and the
  stadium, moved on to `league.cricket`, leaving `Sides` and `Outcome`). The fixture list, the cup, promotion and relegation, ground
  grading, shared grounds and rivalries moved there, and `versus.txt` lists where the core still calls them: the
  weekly loop, the rollover and the pre-history, which phase 5 puts behind a layer.
- **A fixture lists its entrants.** `Fixture.entrants` is any number of clubs; a two-sided sport lists the side at
  home first, and only `league.versus.Sides` reads the order (`home`, `away`, `opponent`). `versus.txt` lists the core
  packages that still ask it, which is where the core still assumes two sides at a home ground.
- **A table is the sport's beyond its results.** `LeagueTable` counts played, won, lost, tied, drawn and no result for
  any number of entrants and asks a `TableRules` for the tie-breaks before lots and for its own columns
  (`Standing.Detail`). Cricket's is `league.cricket.CricketTable` (wins, four-day wins, head to head, net run rate).
- **The season's figures are cricket's.** `SeasonAwards`, `SeasonStats`, `SeasonReview` and `SeasonWriteUp` moved
  to `league.cricket`. A saved `Honour` still holds cricket's `SeasonReview`, which wants to become a payload as a
  result's detail did once a second sport has a season to review.
- **Left for phase 5.** Outside `league.cricket` and `league.versus`, what still reads cricket's payload is the
  money and match-day code (`WeeklyMoney`, `WeeklyOverRates`, `Matchmaking`) and `squad.CareerLine` (since the
  sport's, see phase 9's notes); and `history.PreHistory`, which makes up cricket's scores for the seasons before a career (since moved
  to `cricket.history`, see phase 5's notes). What still asks home or away
  goes through `league.versus.Sides`, and `versus.txt` lists where; phase 3 is done when phase 5 has emptied those
  lines.

### Extensions (phase 6)

- **An extension is a slot, not a plug-in.** `league.extension.Extension` names a slot (its save key, its state's
  type and its initial state) and `Extensions` holds every slot's state on `Career`. The rest of a feature (its steps,
  the user's decisions, its money and its bearing on an event) is the sport's own code reading and writing the slot,
  wired where it was already: the groundspeople's are `WeeklyPitches`, `Groundspeople.winter`, `hire` and `askFor`,
  the wage lines in `WeeklyMoney` and `RolloverMoney`, and `Pitches` in a fixture's setup. A registry of hooks would
  only have moved the same fixed order, which the determinism pins and the news both depend on, somewhere less
  readable.
- **A sport lists its slots.** `Sport.extensions` (cricket's in `CricketSport`) are the slots, and a save reads back only the slots listed, as
  the type each says (`persistence.ExtensionStates`). A save with a slot the game doesn't know is refused. A slot's
  state must be value-equal, as a record is, because a slot given its initial state back holds nothing.
- **Car development fits.** An `Extension<Garage>` would hold each team's car rating and budget; a weekly step spends
  the budget, raises the rating and posts the cost through `Treasury`; a user action sets the budget, as `hire` does;
  the race's setup reads the rating, as `Pitches` feeds a fixture's; and a pre-season step brings in new regulations.
  The one gap is the ledger: `LedgerCategory` is a closed enum, so a sport's own line needs phase 5's `IncomeSource`
  or an open category.
- **What's left on `Career`.** `coaches` and `difficulty` aren't cricket's. `women` is the open question of several
  competitions in one career, and `Groundspeople.found` and `CoachingStaff.found` still run when a career is founded,
  which the core's founding will need to take from the sport.

### Web (phase 8, the pages that don't wait on phase 3)

- **Two seams, both in `league.sport`.** `Glossary` is a record of the words a sport lends the pages, an entry added
  when a page needs one and each documented with motorsport's. `StatBook` is the sport's figures: which ratings a
  page shows of every player and a player's in each; a player's speciality and their ratings in words, for their own
  page; and what a market searches by (with a lowest figure each), orders by (the finer ratings too), and shows in its
  results' columns. A rating can mean nothing for a player (`scout` is empty, as for a non-keeper's keeping), which a
  search with a minimum for it doesn't find and an order by it puts last. The pages take both from the career's sport
  (the glossary on every page's `Menu`, the book where a page lists ratings), and `UserMarket` holds the book its
  searches go by, the `Sport` bean's.
- **A market search is keyed by the sport's ratings.** `UserMarket.Search` holds a lowest figure per rating key and an
  order that's `ABILITY`, `POTENTIAL`, `AGE` or a rating's key, so a saved filter is the sport's too. The page's
  parameters are derived from the ratings (`minBatting` from batting's noun), so links and saved searches read as
  before. It holds a kind wanted of each of the sport's `StatBook.Trait`s too, by key, which `StatBook.is` judges
  a player by: cricket's are how a player bowls (pace, fast, medium, spin, finger or wrist spin, or a left-armer of
  pace or spin; only a bowler or an all-rounder is found by it, not a batter or keeper who'd rarely bowl), the hand
  they bat with, and whether their batting game is attacking or defensive (one of their
  attacking and defensive abilities five or more points above the other). The page's parameter is the trait's key
  in lower case (`bowls`, `bats`, `batting`). A sport with none has a market that's searched as before, and a trait
  a saved search names that the sport no longer has, or a kind it no longer offers, asks nothing. Cricket's batting traits are what a player is
  today; a batting position of their own, when players have one, would be another trait.
- **The guard rail is `CareerWordsTest`.** It scans every `career*` template and the partials it includes for cricket
  words against `src/test/resources/glossary/career-pages.txt`, which can only shrink. Pages only cricket has are left
  out, to move to cricket's side in phase 7: the pick page, the scorecard, the record book, the match's partials, and
  cricket's parts of other pages (what the groundspeople are asked for, an extension's, and a ground described by its
  pitches and boundary, `partials/pitchRequests`, `pitchAsk`, `groundDescription` and `groundPlaying`).
- **The list is empty.** A player's figures are the `StatBook`'s too: in brief after the matches they've played
  (`briefColumns`, `brief`, cricket's runs and wickets in the squad's table) and in full (`figureColumns`, `figures`,
  a line of the player page's tables). Both read a `CareerLine`, the sport's own line of figures, which it makes
  from each performance (`StatBook.line`); cricket's is `league.cricket.CricketLine` (innings, runs, wickets). A
  table's own columns and how it breaks ties are its `TableRules`' (`columns`, `tieBreaks`, each row's cells its
  `Standing.Detail`'s), as `CricketTable` keeps four-day wins and net run rate. The review of a season takes its
  leaders' headings (`SeasonReview.Leaders.boards`) and a retired player's figures (`Retirement.figures`) from
  `SeasonReview`, which is cricket's. The stats page is cricket's own (`CareerWordsTest.CRICKETS_OWN`), since every
  column of it is a batter's or a bowler's from cricket's `SeasonStats`; a sport's statistics page would be its own
  too, rather than a `StatBook` of every statistic a sport keeps.
- **Words still in the controllers.** Moving words out of a template doesn't make the controller that builds the page
  neutral: `SquadController`, `CareerTablesController` and `CareerHistoryController` take the book and the rules from
  the career's sport, but still reach cricket's own records and review.
- **Still cricket's in the market:** `Role` (the search's role and a row's), which is cricket's `PlayerType`-like
  classification, and the captaincy column.

### Player and line-up seams (phase 4)

- **The seams are interfaces with cricket's answers in `league.cricket`.** `Athlete` (`model.league`) is what the
  career asks of a player; `PlayerModel` (development and ageing), `LineUp` (whom a side fields), `Conditioning` (form,
  tiredness and injuries) and `AthleteGenerator` (a new player's attributes) are a sport's rules. Cricket's are
  `Cricketer`, `CricketPlayerModel`, `CricketLineUp`, `CricketConditioning` and `CricketAthletes`, each a stateless
  component with an `INSTANCE` for code outside Spring. `market`, `squad` and `world` import none of cricket's
  attribute types.
- **The career package still names cricket's answers.** `CareerEngine` takes the `EventPlayer` and the `PlayerModel`,
  but `Weekly`, `WomensSeason`, `Matchmaking`, `SquadDesk` and the rest call `CricketConditioning.INSTANCE` and
  `CricketLineUp` directly, as threading each seam separately through every step would touch most of the career for
  no gain while there's one sport. The next step is one `Sport` value a career is founded with, holding its seams, the
  athlete codec and its extension slots, threaded once; until then `league.career`'s allowances name them.
- **Shared neutral rules stayed.** `PlayerCondition` keeps how a condition carries and fades, and `Medical` what
  medical spending saves, whatever the sport. A selection's ids (`Selection`) are the career's.
- **Still cricket-shaped**, to change when a second sport needs it:
  - `Selection.keeperId`, which is saved (since the line-up's specialist, see phase 9).
  - `PlayerRole`, `PlayerBrief.role` and the roster's make-up in `RosterGenerator` (since the sport's, see phase 9). A roster of drivers would have one
    role, so the roles and their mix belong to the `AthleteGenerator`.
  - `Athlete`'s captaincy, which is cricket's measure. A sport without captains answers it as unrated.
  - `PlayerModel.Season.captained` and `fullSeason`.
  - One `PlayerModel` bean, and likewise for the others: with a second sport they go with the `Sport`.
  - `CricketConditioning.tiredness`, which turns a condition's load into the engine's tiredness, stays outside the
    seam: only cricket's own match reads it, so a sport's event player is where its equivalent belongs.
- **Divisions are data** (#436). `model.league.Division` is a record (name, labels, tier, category, standing, the
  division above, rank) and `Pyramid` lists a sport's; cricket's are `league.cricket.CountyPyramid`'s. The career's
  tables of money and standards go by `Division.level()`, its standing's tier, so no rule names a division and a women's
  division answers as the men's it stands with. The levels are a shared scale (`Division.REGIONAL_LEVEL` is the
  semi-professional one), which a motorsport ladder would use too. Divisions sort by rank and are equal by name, so
  sorted maps iterate as the enum's did; saves keep the name (`persistence.Divisions`).
- **Formats are data** (#440). `model.league.CompetitionFormat` is a record (name, rank, whether it can be drawn),
  equal by name and sorted by rank (then name) as divisions are, and cricket's three are
  `league.cricket.CricketFormats`'s, which the `Sport` holds (`Sport.formats`); saves keep the name, read back from the
  sport's formats (`persistence.Formats`), so the save didn't change. A switch over the enum became
  `CricketFormats.pick(format, fourDay, oneDay, t20)`, which refuses a format that isn't cricket's, so every rule that
  keeps a number or word for each format still keeps it where it was, and each package that does has one allowance
  on `CricketFormats`: `career`, `commerce`, `competition`, `finance`, `squad`, and cricket-leaning `groundspeople`,
  `records` and `versus`. The money tables (`TicketPrices`, `AttendanceModel`, `Concessions`, `MatchDay`) and
  `PointsSystem`, `SeasonCalendar` and `Availability` are those rules. They go with the format axis: a table held by
  format (`TicketPrices` and `PointsSystem` hold a field for each of cricket's three, so that's a save change), or the
  number moved onto the sport's side behind `IncomeSource` and a `Sport`.
- **Left of phase 4:** `career`, `versus` and the pre-history still list cricket's pyramid (`CountyPyramid`), and the
  packages above cricket's formats, until a career is founded with a `Sport` holding them. Moving `Category` and
  `Difficulty` to the core waits for phase 7's root.

### The versus layer (phase 5)

- **The ledger is open.** `LedgerLine` (`league.finance`) is what an entry is for; `LedgerCategory` is the career's own
  lines, placed ten apart so that a sport's line can go between them, and `persistence.LedgerLines` reads a save's
  lines back from those the game lists. A car's development would be a sport's own `LedgerLine`. No line has moved out
  of `LedgerCategory` yet: the gate, cup and grounds lines want to go with the code that posts them.
- **Match-day money is an `IncomeSource`.** `league.career.IncomeSource` is what a sport's events earn its clubs in a
  week, as `Takings` (home days, cash already worked out, travel, the user's crowds); the career settles the accounts.
  Cricket's is `league.cricket.MatchDayTakings`, which holds everything that knew a fixture's home ground, its days and
  its weather, the cup's shared gates and prizes and the double-headers. `FinanceEngine` still turns a home day into
  its gate, food, merchandise and boxes, and posts the grounds lines, so `HomeDay` and those lines are still the core's.
  A club's `Takings` keep where each fixture's home days start (`firstDay`), which cricket shares a double-header's
  crowd by, and the week's fills, which the core keeps the latest of (`WeeklyMoney.FILLS_KEPT`); the source still
  adds its news to a list it's given.
- **`StadiumService` only makes the versus layer's rules (`cricket.StadiumDesk`) under the career's lock**, as the money services make the commerce desks' (`commerce.SponsorDesk`, `StaffDesk` and the rest). A ground graded against the division above is a two-sided club's.
- **A career is founded with its `Sport`** (`league.sport.Sport`, #439): the rules the core asks a sport, its pyramid,
  competition structure, table rules, player model, conditioning, line-up, athlete generator, stat book, glossary and
  extension slots. Only rules that keep nothing between calls: what plays events (`EventPlayer`) or earns money
  (`IncomeSource`) needs the app's data and is wired into the engine beside it. A career carries its sport
  (`Career.sport`), threaded once rather than through every step, and it isn't saved: `CareerMapper` ignores it on
  write and gives a career it reads back the app's (`withSport`). Cricket's is `league.cricket.CricketSport.SPORT`,
  also the Spring bean. The web layer takes the book, the glossary and the table rules from the career's sport.
- **The competition's structure is the sport's** (`league.competition.CompetitionStructure`, on the `Sport`, #441):
  the season's fixtures, the cup's rounds, names and draws, who moves between divisions, what a division asks of a
  ground, and what a season does to the rivalries. It takes and gives plain data, so it knows no `Career`, and each
  call names the men's or the women's game. Cricket's (`league.cricket.CricketCompetitions`) is built from the versus
  layer's rules, and holds the Women's Cup's format. What the core keeps of them is its own: a round's draw
  (`competition.CupRoundDraw`, by the round's number) and a career's rivalries (`competition.Rivalries`, the heat on
  geography's pairs; how a season heats them is cricket's `RivalryHeat`, which reads its scores).
  Still cricket-shaped: `drawCup` and `schedule` are asked per `Category`, `schedule` takes last season's four-day
  fixtures and the fixtures the women's give way to, and the cup's name ("Challenge Cup") is in the news and the
  press. A motorsport's structure would schedule a calendar of races with every team in each, have no cup
  (`cupRounds` of none), move no team, and heat no rivalries or heat them from close finishes on track.
- **Who hosts is the structure's; the rest of `Sides` is cricket's** (#443, #445). `CompetitionStructure.host` says
  which entrant's ground an event is at (none at a neutral venue, and never one for a motorsport's races), `hosts`
  asks it of a club, and `billing` names an event as a fixture list does. `Fixture.opponents` gives the clubs a club
  plays, one in a match and the rest of the field in a race. With those, what still read two sides as home and away
  was cricket's own match-day code, which moved out of the core: `Matchmaking` (which also makes the user's own match,
  `Matchmaking.make` and `played`), `Pitches`, `WeeklyPitches`, `WeeklyOverRates`, `CareerOccasions` and `Press` to
  `league.cricket`, and the week's records and feats (`Records`) to `league.records`. `versus.txt` is empty. The two
  weekly steps are the sport's (`Sport.weeklySteps`), run before the career's own in the same order as before; a
  motorsport's would spend on its cars. The core still names the rest of what moved (`career.txt`:
  `CareerOccasions`, `Matchmaking`, `Pitches`, `Press`): they want reaching through the sport, `Matchmaking` behind
  the `EventPlayer` (a sport's player would take a fixture and the career and pick its own sides) and `Week`'s
  `Pitches.Order` as a payload the sport's steps keep for themselves.
- **The last home and away names left the core** (#450). The user's own fixture keeps each entrant's side by club
  (`OwnFixture.Pick`) rather than a home and an away XI (save format 23); the days a club stages are `HostedDay`s and
  the cost of going to one it doesn't is `TierEconomics.trip`; and `Matchmaking.Made.userFirst` puts the user's team
  first, so `CareerEngine` no longer reads home or away. The cup's name is the structure's (`cupName`), for the news
  and the press. Still open: the gate, cup and grounds lines are still `LedgerCategory`'s. The
  pages take the stat book and table rules from the career's sport, passed into their static helpers.
- **The pre-history is the sport's; its record is the core's.** `history.History` (the seasons before a career, as the
  honours board and the records show them) and `career.Beginnings` (the seam a career's start comes from) stay in the
  core. Making those seasons up is the sport's, so cricket's `PreHistory`, `WomensPreHistory`, `Era`, `ResultOdds` and
  `PreHistoryBeginnings` are `league.cricket.history`'s: they play a two-sided pyramid's seasons with cricket's scores.
  `Beginnings.women` gives the women's pyramid's start the same way, so nothing in `career` calls a pre-history. A
  motorsport's `Beginnings` would make up past champions from a ladder of series. `ClubMove` and `SeasonMovement` (a
  club's move between divisions, and a season's) are the core's `competition`'s, since a ladder moves too; the rule
  that settles them (`PromotionRelegation`) is the versus layer's.

### Preparing the module split (phase 7)

- **What moved.** The career's `EventPlayer` sets up a day's fixtures (cricket's `CricketEvents`, #453); the user's
  own match is told to the engine through `UserEvents`, with cricket's `OwnMatches` behind it, so `CareerEngine`
  holds no simulator (#455); the app's request services are in `service`, and only lock a client's career to make
  the core's desks' rules (`commerce.*Desk`, `career.UserEdit`; #456, #459); the pages take the book and the table
  rules from the career's sport, and `Takings` keeps what cricket's income set aside (#457); the rules written for
  the county pyramid (cup rounds and draw, fixture list, promotion and relegation, ground grading, shared grounds,
  rivalry heat, the stadium) are cricket's, which leaves `league.versus` with `Sides` and `Outcome` (#461); and a
  fixture's venue and groundkeeping are worked out on cricket's side (`cricket.Venues`, #462).
- **Phase 7's own to settle**, as `career.txt` lists them: `Category` (career, competition, finance, world,
  `model.league`) and `Difficulty` (career, market), which a sport may share or not; the static clubs, seen through
  `ClubDirectory` (#458) but still carrying cricket's `PitchType` and `Boundary` in `model.league.Ground`
  (`model.league`, `world`); and Spring's `@Component` and `@Autowired` in `career` and `world`.
- **Cricket still in the core:**
  - `SeasonAwards` and `SeasonReview` in `Rollover` and `Honour`, which the phase 9 work is putting behind the sport.
  - `Groundkeeping` in commerce, for `StaffDesk`'s words on the groundstaff line.
  - `Squad`, `Cricketer`, `Role` and `Matchmaking` in career (`SquadDesk`), left to the motorsport work.
- **A format's traits are the sport's** (`CompetitionFormat.Traits`): its label, how many days it lasts, its usual day
  and the day its tickets are judged by, and what it draws, costs and sells against the sport's yardstick format. So
  the money (`AttendanceModel`, `Concessions`, `MatchDay`, `CashForecast`, `PreSeasonTargets`, `TicketDesk`) and the
  core's calendar ask the format rather than naming cricket's; the traits aren't saved, a format read back being the
  sport's own. A day's sky is the career's `finance.Sky`, which cricket's weather maps onto by name. What was
  cricket's calendar is `league.cricket.CricketCalendar` (its weeks and days, the cup's weeks), reached through the
  structure (`days`, `startDay`, `cupWeek`); `SeasonCalendar` keeps only the season's length. `PointsSystem`,
  `Availability` and `SeasonDays` moved to `league.cricket`. The motorsport's race keeps `Traits.plain`.
  `TicketPrices` keeps a price by format (`byFormat`, save format 26), a format's usual price being its share of the
  level's (`TicketPrices.usualPrice`), so the core packages hold no cricket format; only cricket's own records and
  groundspeople still pick by them.
- **`records` and `groundspeople` are cricket's** (`league.cricket.records`, `league.cricket.groundspeople`). The core
  reaches them through `league.career.CareerHooks`, a sport's list on `Sport.hooks`: what its own features do when a
  career is founded, after each day's fixtures, at the week's end, with the season's verdicts, over the winter and
  as a new season begins, and what their staff cost and are called. The engine calls every hook at each point where
  it called the feature before, so nothing moved in time. Cricket's are `Chronicle` (the record book, matchups and
  feats, and the achievements' news) and `Groundskeepers` (the head groundspeople, whose rules, `Groundspeople` and
  `GroundstaffDesk`, moved to `league.cricket` with them). `Treasury.post` is public, so a sport's feature can post
  what it costs.
- **The manager's achievements stay cricket's for now.** `Achievement` lists the season's (a title, promotion, the
  cup) beside the match's (an innings victory, a double hundred), and its season's name cricket's pyramid ("from the
  National League"). The season's kind is any sport's, but lifting it into the core means an achievement a sport
  supplies, with the feats' save and the achievements page keyed by it; that waits until a second sport wants
  achievements of its own.
- **The last allowances went** (#466, #467, #468): a season's review is the sport's (`Honour.Review`); the
  groundstaff line's words are the `Glossary`'s; a player's part (cricket's `Role`) is the `StatBook`'s
  (`StatBook.Part`), and a squad's size and a user's candidates the `LineUp`'s; Spring is wired in the app
  (`service.CareerBeans`); a ground holds how it plays as its sport's (`Ground.Playing`, cricket's `CricketGround`,
  drawn for an amateur club by the sport's `GroundGenerator`; save format 27); and `Category` and `Difficulty` are the
  core's.

### The module split (phase 7)

- **The core's root is `org.merrihurst.career`** (#469), not under `subtletungsten`, so that its name says it's no
  game's in particular and a second sport's module can depend on it without taking on cricket's name. `league.career`
  became the root package itself (the `Career` aggregate and its engine), each other core package keeps its name
  under the root (`league.competition` is `career.competition`), `model.league` is `career.model`, and the save
  store's interface is `career.store.CareerStore`, with SQLite's in the app. Names in the notes above are as they
  were then.
- **The root keeps the `Career` aggregate and its engine.** What stands apart from the engine has its own package: a
  club's choices (`career.choices`: `ClubChoices`, `UserClubChoices`, `ComputerChoices`) and a season's honours
  (`career.honours`: `Honour`, `SeasonHonours`, `Titles`). The week (`Weekly` and its steps), the rollover and its
  pre-season steps, and the women's season (`Women`, `WomensSeason` and the rest) stay in the root: they share its
  package-private seams with `CareerEngine` and with each other (`Newcomers`, `Academies`, `Transfers`, `Treasury`'s
  postings, `DressingRooms`' hooks), and a package of their own would make a dozen of its classes and some forty of
  their members public to the app.
- **`career-core` is one module with the versus layer in it.** `career.versus` is two types (`Sides`, `Outcome`), and a
  module of its own would hold nothing a sport could take or leave; `CouplingTest.VERSUS` keeps the rest of the core
  off it, as Maven would between modules. If the layer grows, it can move out without touching the core.
- **What Maven keeps and what `CouplingTest` still does.** `career-core` depends on no module of the project's, nor
  on Spring, jOOQ or Guava, so the compiler refuses cricket's types in the core. `CouplingTest`, now in the core's
  tests, keeps three rules: the core names nothing of cricket's or the app's even in a comment or a string; the core
  doesn't use `career.versus`; and the motorsport, in the core's test tree, uses neither. `CareerWordsTest` stays with
  the templates, in the app.
- **Tests.** A test of a core package that needs no sport moved to the core's tests (the motorsport, and the pure
  rules, whose divisions are a made-up pyramid on every level, `model.Tiers`, and the tests of a career's rules that
  hold for any sport, which found their careers with the motorsport's `career.motorsport.Careers`); one that plays cricket's career, or asserts what only the county pyramid has (the cup),
  or times cricket's matches (`ContinueSpeedTest`), stayed in `subtle-tungsten-main` under its core package, which on the
  class path still sees what's package-private (which a `module-info` would forbid, so the modules have none). So the core's own tests cover only about 60% of its lines: the core's
  coverage is checked by `subtle-tungsten-main`, against the core's classes, with both modules' tests (JaCoCo's Ant
  `check`, at every module's limits), and `career-core` checks none of its own.
- **The cricket side stays as it was, for now.** The target's `cricket-engine` (model, engine, match, simulate),
  `cricket-career` (`league.cricket`) and app are still `subtle-tungsten-api` and `subtle-tungsten-main`. Splitting
  them is cricket's own tidying and changes nothing for a second sport, and it waits on: `engine.InningsCalculator`
  naming `match.MatchService`; `match` and `simulate` reading the static data through `repository` (jOOQ); `simulate`
  playing careers through `league.cricket`; and Spring's stereotypes on the engine's calculators, chosen by profile.

### The proof (phase 9, before a career can be founded with it)

- **The motorsport is in the test tree**, `league.motorsport` under `subtle-tungsten-main/src/test`, which moved to the
  core's tests in phase 7 (`career.motorsport` in `career-core`). `Motorsport.SPORT` is a `Sport` of a ladder of three series (`Ladder`), one format (a race
  that always has a winner), a calendar of races at circuits with every team of a series in each and no cup
  (`RaceCalendar`), the constructors' championship as a division's table (`Championship`), drivers who improve while
  young and fade past thirty-three (`DriverModel`, `Drivers`), form and crash injuries (`Fitness`), two cars and a
  reserve (`Cockpits`), a driver's pace and racecraft for the pages (`Timing`), and the car's development as an
  extension (`Garage`, with its cost on its own ledger line, `MotorsportLine.CAR_DEVELOPMENT`). `Race` plays a race
  over many entrants from the drivers, the cars and chance. `MotorsportSeasonsTest` plays three seasons through the
  sport's seams alone and checks the tables, both championships, the money, the cars and the ladder.
- **The guard rail is `CouplingTest.MOTORSPORT`.** The motorsport may use only the core: not cricket, the versus layer,
  the cricket-leaning packages or the app. `motorsport.txt` lists what the core still forces on it (only
  `model.Category`, which phase 7 moved into the core as `model.league.Category`).
- **A table pays from the whole result.** `PointsRule` saw only the classification, but a constructors' points are its
  cars', which only the result's performances hold. It now has a second method, given the `FixtureResult`, which by
  default asks the classification as before; `LeagueTable` asks that one. Cricket's tables are as they were.
- **What fitted as planned.** A fixture of many entrants and its `Classification`; payloads for a race's detail
  (`Grid`) and a driver's figures (`RaceFigures`); `Standings` for the drivers' championship over a classification of
  drivers the sport builds from the payload; `TableRules` for wins and podiums; a structure with no cup and no
  movement of teams; and the car as an extension slot with its own `LedgerLine`.
- **A career is founded with it.** `MotorsportCareerTest` founds one through `CareerEngine.found` and plays two whole
  seasons through `advance`, with the computer's market, the board, the money, the drivers' ladder and the cars'
  development running, in under a second a season. What it took:
  - **The clubs behind an interface.** The core sees the static clubs as a `league.world.ClubDirectory`, which
    `ClubRepository` implements and the motorsport's `Paddock` (eighteen teams, six a series, a circuit each
    through `Ground.venue`) does too.
  - **The sport's beginnings, events and income.** `Founding` (a `Beginnings`) starts each team with the same
    balance and no women's sides; `RaceDays` (an `EventPlayer`) runs a round's races from each team's selection and
    car; `Purse` (an `IncomeSource`) pays prize money by the points a team scored.
  - **The car's development is a weekly step** (`Workshop`, in `Sport.weeklySteps`), which spends each team's budget
    and posts the bill on `MotorsportLine.CAR_DEVELOPMENT`.
  - **A season's honours are the sport's** (`Sport.honours`, a `league.career.SeasonHonours`): cricket's
    (`league.cricket.CricketHonours`) are its season awards and the season's review, as the rollover gave them;
    a sport with none (`SeasonHonours.NONE`) gets an empty review and awards nobody. The `SeasonReview` it returns is
    still cricket's type, which the honours board saves.
  - **The day's standout is the stat book's** (`StatBook.standout`: cricket's player of the match, none by default),
    so the accolades ask it rather than cricket's `PlayerOfTheMatch`.
  - **Who was left out is the event's** (`EventPlayer.Matchday.candidates`), which the dressing room counts by
    rather than cricket's `Matchmaking`; an event that names none leaves nobody out.
  - **The record book and the newcomers' keeper are optional.** `Records` does nothing for a sport without the
    `RecordBook` extension, and an academy's stopgap needs only the sport's essential player (`Athlete.essential`).
  - **An event's days are the structure's** (`CompetitionStructure.days`): unless a sport says otherwise, as many as
    its format lasts from the format's usual day of its week, so a race is a Sunday.
  - **A race keeps each car's finish in its detail** (`Grid`), since a career keeps a fixture's result without its
    performances (`FixtureResult.slim`), and the constructors' points and the drivers' championship are worked out
    again from the results.
  - **A save names its sport** (`"sport"`, format 25), and one of a sport the app doesn't play, or naming none, is
    refused with `CareerMapper.OTHER_SPORT`: what the save holds (athletes, figures, a result's detail) only that
    sport's own code reads back. The app plays cricket alone, so a motorsport career isn't saved yet.
  - **A side's size is the line-up's** (`LineUp.size`, and what the user is told of a wrong one, `wrongSize`), not
    `SquadDesk`'s eleven.
  - **`History`'s seasons keep no points.** What a season's results were worth is its era's, cricket's
    `PointsSystem`, which nothing read back from the history; so the history saves no cricket rule.
- **Still open, for phase 7:** the core the motorsport career runs on still holds the allowances in `career.txt`
  (cricket's formats in `SeasonCalendar` and the money, `SeasonReview` on the honours board, the women's seasons,
  the groundspeople's winter), which phase 7 cuts before the motorsport moves to `career-core`'s tests; and the
  `IncomeSource` still takes the app's `Clubs`.
- **Fixed since:**
  - **A club's coaches are the sport's.** `Sport.coachRoles` (`coaches.CoachRoles`) is a head coach, who lifts the
    side's form, and the others, each a `model.CoachRole` that names itself ("Batting coach") and what it brings on
    ("Batting comes on"); `Coaching` keeps each role's points, which the sport's player model asks of the roles it
    knows (cricket's `CricketCoaches`, the head, batting and bowling coaches as before, drawn in the same order). A
    save writes a role by its key, as it wrote the enum (`persistence.CoachRoleKeys`). The motorsport has a team
    manager and a race engineer. Whom the medical staff's line speaks of (`Glossary.tired`, cricket's bowlers) is the
    glossary's, and the core's other messages no longer say XI or wicketkeeper.
  - **What a club sells to sponsors is the sport's.** `Sport.sponsorSlots` (`finance.SponsorSlots`) lists each
    `finance.SlotType`, a record that names itself and says what it's worth beside the main shirt and whether a stand
    is sold at a time. The core offers the shirt, kit, ground and stand names, the ones its rules name; cricket's
    (`CricketSponsors`) adds its T20 shirt and boundary boards in their old order, so its offers are drawn as before,
    and the motorsport sells race suits, a livery, its kit and its pit wall. A save writes a kind by its key, as it
    wrote the enum (`persistence.SlotTypeKeys`).
  - **A club's own building is its facilities.** The pavilion was the core's: `Ground.facilities`, a 1-to-5
    standard that brings players on, which a club builds up (`BuildingProject.Kind.FACILITIES`) and whose upkeep it
    pays. Its name is the glossary's (`Glossary.facilities`, cricket's "pavilion", the motorsport's "factory"). The
    stadium's other projects (stands, floodlights, boxes) stay the core's, as any club with a ground has them.
  - **A career's points are the sport's** (`Sport.points`, a `PointsRule`), which `Tables` counts a division by;
    cricket's is `PointsSystem.STANDARD`, as `Tables.POINTS` was. A run-in asks the rule for the most an event pays
    (`PointsRule.most`), not cricket's win. `PointsSystem` itself, a field for each of cricket's formats, is
    cricket's (`league.cricket`); `History`'s seasons no longer hold it (see above).
  - **The cup is optional.** `CompetitionStructure.cupRounds` is none unless a sport says otherwise, and then
    `cupRoundLabel` and `drawCup` needn't be written; the board's report leaves the cup out.
  - **A player's role is the sport's.** `league.world.Role` is what a brief passes on, and cricket's `PlayerRole` is
    `league.cricket`'s. The sport's `AthleteGenerator` says what a roster is made of (`roster`, its `specialists`
    first), and draws a squad's extra players (`filling`), a youngster's or stopgap's role (`youngster`) and the one a
    side can't be without (`specialist`); cricket's draw as the world's did. A motorsport's roster is three drivers.
  - **A championship of players is the core's.** A sport may keep one beside its clubs' table
    (`Sport.championship`, a `PlayerChampionship` that classifies the players in each result and says what they take
    from it); `Tables.players` works a division's out again from the results, as a table is, so nothing is saved.
    Cricket keeps none (`PlayerChampionship.NONE`), and nothing is worked out or drawn for it.
  - **Players can climb.** A structure may move players between clubs at the end of a season
    (`CompetitionStructure.climb`, a list of `PlayerMove`s, judged on the championship of players), which the rollover
    applies after the clubs' moves by moving each player's contract as it stands (`PlayerMoves`), with the news. The
    motorsport's ladder is that rule; cricket's structure moves no one, and keeping no championship isn't even asked.
    A page to show a championship of players waits for a sport founded in a career.
  - **A career's figures are the sport's.** `squad.CareerLine` is an interface, a line of some fixtures added up
    (`matches`, `plus`), which the sport's `StatBook` makes from each performance (`line`) and shows (`brief`,
    `figures`); `CareerRecord` keeps the lines by season, club, division and format as before. Cricket's is
    `league.cricket.CricketLine`, the record `CareerLine` was, which the save writes as it did (`CompactRecords`), so
    the save is unchanged; an empty record's total is `CareerLine.NONE`, which cricket reads as its own empty line.
    A driver's is starts, wins, podiums and points (`RaceLine`), which `Timing` shows. This was the last of phase 3.
  - **A side's specialist is the sport's.** A `Selection` names the one player its line-up needs in a place of their
    own (`specialistId`: cricket's keeper, none for a grid), as the user's picked side does (`OwnFixture.Pick`, save
    format 24). Whether the sport would field a side the user picked is its `LineUp`'s (`refusal`: cricket's
    overseas limit and a keeper who keeps wicket); the desk checks only that each player is fit and free.
  - **What a schedule follows on from is the structure's.** It says what of a season's fixtures to keep over the
    winter (`carriedOver`: cricket's four-day fixtures, none for a race calendar), which `Competition.carried` saves
    (format 22) and `schedule` is given back.
  - **A squad's size is the sport's.** `Sport.squads` (`market.SquadSizes`) holds the side, those who hope to play
    beside it, the market's least and most a club may hold, the size a computer club renews and signs towards, the
    home players and full-time contracts a club must keep; the market, the board's least wage budget, the dressing
    room and a club's budget before its board has set one go by it. A computer club's fee is held to eleven quarters
    of an average wage at the size it would like, which for a county is an eighth of its wage bill as before, so that
    fees go by what players earn and not by how many a club employs. How big a club is made, and how many of it from
    overseas, at each `world.Standard` is the sport's `AthleteGenerator`'s (`rosterSize`, a `RosterSize`).
    Cricket's are as the constants were (`CricketSport.SQUADS`, `CricketAthletes.rosterSize`), so it draws and plays
    as before; a motorsport team keeps three to six drivers, four if the computer runs it, two of whom race. A team
    with its four seldom trades before a season, since a signing must beat its second driver.
    Its teams are founded with less money than when they carried some 28 drivers (`Founding.OPENING_BALANCES`), and
    every one still starts within its board's wage budget, which its `WageBudgetTest` now asks of three in four.
- **`QuickFixtures` stays for what is cricket's.** A test of what a season does to the world that isn't about cricket
  can run on the motorsport's real races (`league.motorsport.Careers`): `WinterSolvencyTest`, the order of a
  rollover's money, has moved there. The rest of `Worlds.QUICK`'s tests are about the cricket career (the county
  clubs, the women's sides, pitches, staff, the decisions' stops on cricket's calendar) and stay on it until phase 7
  splits the core's tests from cricket's.

