# Plan: women's cricket

## Goal

Every match and every career side is men's cricket now, though nothing says so. A player is a name and some ratings,
the ball calculators' odds are tuned to men's international and county figures (`CalibrationReport.Targets`), the 3D
stage draws one kind of figure, and the generated world has one pyramid of 70 clubs, each with one side.

This plan adds women's cricket alongside it. It takes in three ideas from the user's list:

- "Add a parallel women's structure. Clubs may have both with shared finances and grounds or may be men's/women's
  only. No mixed teams."
- "Change balance of matches to be more realistic for women's cricket, for women's only."
- "Adjust highlights graphics for women's cricket if applicable."

So:

- a women's pyramid and a women's cup, run beside the men's, in which a club can have a women's side, a men's side or
  both;
- a club with both has one bank account, one ground, one stadium, one set of staff and one board;
- a match is either men's or women's, never mixed, and a women's match plays to women's cricket's figures: fewer runs
  an over, far fewer sixes, slower bowling and a shorter boundary;
- the 3D stage and the highlights reel draw women's matches with women's figures.

## Status

Each stage in "Stages" is one PR, and updates this section as it lands.

- **Stage 1 is built.** The career's pages and news say "their" and "them" of a player. `Category` is on `Match`
  (saved in `MatchMapper` format 17; a match saved in 14 to 16 reads as `MEN`), on `Conditions` and on `Delivery`,
  which `InningsCalculator.playing` sets from the match in the app and in `FixtureSimulator`. Every match is still
  men's, and nothing reads the category yet.
- **Stage 2 is built.** `BallOdds.of(matchType, category)` gives three women's tables (four-day, 50 overs and T20),
  each with a `DismissalShift` for the women's mix, tuned against the reference figures below by
  `WomensCalibrationTest` in the neutral and the detailed mode, with `WomensSides` (the determinism test's XIs at
  women's speeds); `InningsSimulatorRunner --women` prints the full report. `BowlingStyle.typicalSpeedInMph(category)`
  and `BowlingAttributes.speedAsMensInMph` judge pace against the bowler's own game, in the ball calculator, the
  short-ball rules (`TargetChooser`, `FieldChooser`, the bowler chooser) and through `BowlingSituation.category` and
  `MatchStage.category`. `Boundary.forWomen` and `MatchGround.forWomen` bring the rope in, and `GroundEffect.referenceM`
  judges it against 60 m in a women's match. Nothing outside the simulator plays a women's match yet.
- **Stage 3 is built.** Under the `singleMatch` profile the new match form plays a women's match between the national
  squads' women (`WomensSquads`), with the rope brought in, the ground dressed for it, and the match saved as
  `WOMEN`. `names.properties` has the women's first-name lists (from stage 5, as the squads needed them) and the
  famous list has famous women. `MomentRule` weighs a women's six more and sets a woman sooner. The 3D still draws
  men.
- **Stage 4 is built.** `MomentCast.category` and `ballRadiusM` (3.5 cm against 3.6) come from the match through
  `MomentBall.category`, and `moments3d.js` draws a women's match's players 7% shorter (scaled about the feet, with
  `seenBy` and `fromFigure` measuring by the figure's size so that hands still meet the ball), a little narrower at
  the shoulders, with a ponytail below the cap or helmet; umpires are unchanged. `/dev/moments` takes
  `category=women`, and `DevMomentBalls` bowls its women's balls at women's speeds inside the women's rope.
  `SeasonDirector` still casts men, until a women's side can win something (stage 7).
- **Stage 5 is built.** `Division` has the four women's constants, with `category()`, `of(category)` and
  `standing()`, and every switch over it answers for them. Everything that walked every division walks the men's
  (`Division.of(MEN)`), so a career is as it was. The static data has `club_side`: every county and city club's men's
  side, 48 women's sides (40 filling the women's pyramid, 8 outside it), and seven town clubs with only a women's side
  (Loughborough, Reading, Cheltenham, Southampton, York, Guildford and Exeter, ids 71 to 77, `ClubKind.TOWN`), each
  with a ground. `ClubRepository.clubs()` is still the 70 men's clubs; `towns()` and `sides(category)` are new.
  `ClubIds.sideOf`, `clubOf` and `categoryOf` give a women's side the club's id plus 10,000. Outgrounds wait for the
  calendar (stage 7), and the town clubs have no rivalry rows yet.
- **Stage 6 is built.** `LeaguePlayer.category` (a man when saved before), `PlayerGenerator` and `RosterGenerator`
  making a side of the category's (her name from the women's lists, her speed from the women's typical speeds, drawn
  with the same numbers as a man's), `WorldGenerator.generateWomen`, and `Purpose.WOMEN`. A career's women's game is
  `Career.women` (`Women`): a `Competition` of its own (the pyramid's places by side id, and in time its fixtures,
  from id 500,000,000, results and honours), a `MarketState` of its own (the sides' players and contracts, and two
  squads' worth out of contract) and the rosters of the sides outside it, so that a part of the career that has
  learnt about sides can look at the women's game as a career of its own. Keeping it apart is a
  change from "Clubs and sides" below, where the women's sides join `Competition.divisions` and the men's market:
  everything that walks those now means "every club", for money, staff, boards and grounds, and would meet a side id
  it can't look up. Each part joins as it learns what a side is (the season in stage 7, money in 9). Women's player
  ids start at 5,000,000 (`Women.FIRST_PLAYER_ID`), so the men's ids are as they were, and the men's newcomers and
  coaches are named apart from the women. `WomensSides.found` gives a new career its women when it's founded and one
  saved before (career format 7) as its next season begins, not as it loads: it needs the static data, which
  `CareerMapper` hasn't, and the women play nothing until stage 7 anyway. A test checks that the men's market and
  competition after a season's end are the same with the women or without. The women don't age, develop or sign
  anyone yet.
- **Stage 7 is built.** `WomensSeason` runs the women's league on `WomensSeason.view`, the career with the women's
  competition and market in the men's places, so the scheduler, tables, matchmaking, captains and simulator work on it
  as they are; `Clubs` takes a side's id (a women's side is "Kent Women", at Kent's ground with the rope brought in,
  with Kent's physio). As a season begins its fixtures are made, from `Purpose.WOMEN`'s generator, and each woman
  starts in a form of her own; each week its fixtures are played, computer against computer, after the men's, day by
  day as theirs are, and the players' conditions and records are kept with the men's, by player id (the season's
  review and statistics take each game's alone: `SeasonStats.of(career, category, wanted)`); and at its end
  `PromotionRelegation.settle(category, ...)` moves the sides, graded by `GroundGrading.WOMEN`, and the champions are
  kept as the women's honours. A fixture between women's sides is a women's match (`FixtureSimulator` takes the
  category from the home side's id). The tables page has a tab for each game once the women are founded; the women's
  divisions show no prize money, as none is paid until stage 9. Left for later: the calendar's own days and shared
  grounds, and the women's `RainRule` constants (both built since, below), the other pages' category
  switch, and the women's winter (built since, below). The women's fixtures weren't decided ahead while the user plays
  theirs, so a week took longer to end (they are since, below).
- **Stage 8 is built.** The Women's Cup: its amateurs are the women's sides of the first 40 of the men's cup's
  amateur clubs (`WomensSides.amateurs`, ids 11,001 up, at the club's ground), kept with the 8 static sides outside
  the pyramid in `Women.outside`, which the view gives the career's world as its amateur rosters. The 48 of them start
  in the first qualifying round, the regional leagues join in the first round, the Championship in the second and the
  Premier Division in the third, which leaves 32, as in the men's cup, with half going through each qualifying round
  and 20 and 22 through the first and second (`WomensSeason.survivors`). Each round is drawn in its cup week from
  `Purpose.WOMEN`'s generator, all 50-over ties, the final at headquarters, and the winner is kept in the women's
  honours. A career whose women came before the cup gets its amateurs as its next season begins. No prize money yet.
- **The women's winter is built** (between stages 8 and 9, as it wasn't one of the stages). `WomensWinter` mirrors
  the men's rollover on the women's view, after the men's winter so that theirs is as it was: the pyramid's women age
  and develop, coached by their club's coaches judged against the women's division
  (`CoachingStaff.coaching(career, sides)`) and at its pavilion, and some retire or drift away; the women's sides of
  clubs that have academies get their own (kept in the same `Academy`, by side id, sharing the club's youth spending
  and founded in the side's first winter), and a town club's side, with no staff, has none; contracts run out and
  are renewed, and the sides sign free agents and stopgaps (`Newcomers.women`, women with women's ids, named apart
  from everyone); and the computer's sides trade in the pre-season window after the men's, and in the mid-season
  window and fill their rosters each week before the women play. All of it draws from `Purpose.WOMEN`'s generators.
  The sides outside the pyramid stand still, as the men's amateurs do. Transfer fees and wages aren't posted to a
  club's books until the women's money is (stage 9), and the user hears only of their own side's players, which can't
  be a women's side until stage 10. A man's id is now one above the highest man's, never a woman's
  (`Rollover.nextPlayerId`): since stage 7 put women's records with the men's, a new man had been numbered after
  the women.
- **The women's week is decided ahead** (with the winter, outside the stages). `DecidingAhead` plays the women's
  fixtures with the men's (`WomensSeason.decideAhead`), and the week takes them as they are, so they're in the women's
  tables while the user plays. To make that possible, the women's business of the week (the market's and the cup's
  draw, `WomensSeason.prepare`) now comes before anyone plays rather than after the men's week. None of the women's
  fixtures waits on the user's yet, as the user has no women's side until stage 10. `CareerBenchmark --ahead` measures
  it: per season (seed 1000, seasons 2 and 3), the user waited about 7.7 s for their weeks to end before, and 2.4 s
  after. Most of that came from a separate problem: maps by player id were copied with `Map.copyOf`, whose
  linear probing slowed to a crawl in some seasons once the women's ids (from 5,000,000) were in them with the men's.
  They're `HashMap`s now (`ById`), which took it to 3.1 s, and deciding the women ahead took it to 2.4 s.
- **Stage 10 is built: the user can manage a women's side** (before stage 9, whose economy work was still open). A
  career founded at, or a job taken with, a women's side has `Career.userClub()` as the side's id;
  `userBusiness()` is its club, whose money, tickets, sponsors, stadium, staff and groundstaff the user runs as before,
  and `userCategory()` is whose game it is. The cricket pages (squad, selection, market, academy, fixtures, stats,
  tables, the board) are seen through `WomensSeason.forUser`, the women's view, and `ClubService` writes their changes
  back (`fromUser`). The user's own women's fixtures stop the week as the men's do, are played in the app as women's
  matches (`MatchSetup.createLeagueMatch` takes the category), and the rest of the women's week is decided ahead
  around them. The club's men's side is the computer's (`BusinessChoices`: the user's business, the computer's
  selection). Every women's side has a computer manager (`WomensSides.managed`, `JobMarket.appoint`), boards set
  women's sides targets, and the job market offers them (`WomensSeason.everySide`). The start page lists the women's
  sides in the pyramid under their own heading. The cup page has the Men's/Women's tabs the tables page has; the
  stats page shows the user's own game.
  Departures from the plan:
  - (Until stage 9) The women's money wasn't posted, including a women's side's transfer fees and wages, so a
    women's side's board judges its finances by the club's balance, reckons its income as the division's central
    money, and expects crowds as the men's would be (`crowdRatio` 1).
  - The women's cup isn't among a board's targets.
  - The fixtures, honours and clubs pages have no category switch yet (a club's page is a side's, by its id), and the
    hub has no line for the other side's latest result.
- **Stage 11 is built: the Women's League has a past.** `WomensPreHistory` plays the League from its founding in
  1926 to the season before the career's first, and a new career's women's sides start where it leaves them, so
  which sides are in which division now depends on the seed, as the men's clubs' does. The League forms with every side
  founded by then: the strongest ten make the top division, the next ten the second, and the rest the regional
  leagues, which later sides join. Promotion and relegation follow the career's rules, and the regions are kept even
  by moving the side nearest the border. The Women's Cup is played from 1950. The honours page has Men's and
  Women's tabs, and counts a women's side's titles and cups from its honours.
  Departures from the plan:
  - It's simpler than the men's `PreHistory`. No fixtures are drawn, only each season's order, from each side's
    strength and a season's luck. A side's strength drifts towards what the static data's starting division says it
    became, and is pulled a little by the division it plays in.
  - It leaves no club records, past greats, grounds or money, and a women's side's reputation is its club's.
  - Only the honours are kept, in the women's `Competition`, so nothing new is saved. A career whose women were
    founded before this has no women's past, and keeps none.
  - The women's seasons don't lead to season reviews, which are the men's.
- **Stage 9 is built: the women's money is the men's equal** (after stage 11, waiting on the economy's
  popularity and concessions, which it builds on). A women's side's money is its club's, posted to the club's one
  ledger, and each figure is what a men's side of its division's standing (`Division.standing`) would earn or pay.
  - **In the season.** The women now play before the week's steps, so `WeeklyMoney` takes their crowds as well. A
    side's home days, with their gates, food and drink, shop and boxes (`Concessions`), go into its club's week, along
    with its cup gates and prizes and its travel. `WomensMoney.week` adds the side's wages, its division's central
    money and its own shirt sponsor.
  - **At the season's end.** Women's League prize money is paid (`WomensMoney.prizes`), and a women's title or cup
    lifts the club's following (`Rollover.honoured`), as a men's does. Wages and central money go on through the
    winter.
  - **The market.** Transfer and loan fees in the women's market are posted to the clubs. A side may spend only its
    share of its club's cash, by the two sides' central money, and its board's wage budget.
  - **Boards.** A women's board reckons on its division's central money plus the gates its side's following should
    bring (`HomeTakings.expected`).
  - **Town clubs.** A women-only town club has books of its own from the start: half a season's central money, and
    no staff. It's settled by its side's division. An administration costs the side points, but forces no sales.
  - **Departures from the plan:**
    - The women's lines were at first told apart only by their notes ("Women's wages" and so on), which missed their
      gates, concessions and travel. They now carry `LedgerEntry.side` (a line saved before reads as the men's), and
      the club's own costs, its staff and its ground, are the men's. The finances page still totals the two.
    - There's no `WOMEN_SHIRT` sponsorship slot to sell. A side's shirt is worth half the average sponsorship of a
      men's club of its standing (`WomensMoney.SHIRT_SHARE`), paid without a deal.
    - There's no wage-split control. The cash share above stands in for the computer's split.
    - Nothing is extra for staff and groundstaff with a second side.
    - `EconomyRunner` has no women's checks, though its report shows the women's sides' money on its own (see
      `docs/league.md`, "The economy report").
    - The cash forecast on the finances page leaves the women's side out.
  - **Founding.** A founded women's side's contracts are fitted to what its board would allow
    (`WomensMoney.fitted`, from `Rollover.womensTargets`, with a season's usual home days before the fixtures are
    made). Without that, a side's wages were its division's, whatever its club took in, and the first winter sent
    three men's clubs into administration where one went without the women's money.
  - **Tuning.** Checked on five quick-fixture seasons (seed 42), against the men's alone:
    - On the economy as it was before founded clubs were given an established following (#345), the men's
      administrations were 2, then 1, 1, 1, 0 a season, against 1, then 2, 1, 0, 0 without the women's money.
    - Since #345, neither has any administrations, and at most one club is in the red in any season.
    - Clubs end richer overall, as a second side adds its profit: about 1.7 billion pounds in all after five
      seasons, against 1.1 billion.
  - **The real engine.** `EconomyRunner` over 10 seasons and 4 careers, run before the founding fit:
    - Administrations were 0.86% of club-seasons, within the 1% target.
    - Wages, fees, money gap, movement, the market, free agents and points all passed.
    - The most successful club won 45% of its career's County Championships, against a target of at most 40%. Ten
      seasons is a short sample for that check.
- **Stage 7's leftovers are built: shared grounds, double-headers and the women's rain rule.**
  - **Days.** A professional women's side plays its 50-over matches on Saturdays, and the Women's Cup is on Tuesdays
    (`SeasonCalendar.matchDays`, which `SeasonDays` now follows). The rest are on their standing's days, so the T20s
    are on the men's evenings.
  - **Shared grounds.** The men's fixtures are made first. Where a women's home fixture falls on a day its club's men
    are at home, `SharedGrounds.arranged` swaps it to the other side's ground, if that's free. This draws nothing.
    In a founded career's first season, 83 of the 540 women's fixtures clashed before; 36 still do, because both
    grounds are taken. Departures from the plan:
    - There are no outgrounds yet, so a fixture whose grounds are both taken is played at home anyway.
    - The swaps aren't rebalanced, so a side can have one more or one fewer home match than the scheduler gave it.
    - Cup ties are drawn week by week, so they aren't checked against the other side's fixtures.
    - Women's four-day matches are still Monday to Thursday, not Tuesday to Friday as planned. In weeks 8, 9 and 17
      the professional four-day and T20 rounds share a week, and the T20 is on Friday.
  - **Double-headers.** Two league T20s on one evening at a club's ground are one crowd (32 a season in a founded
    career). That crowd is the bigger of the two plus a tenth, but never more than the two would have drawn apart
    (`WeeklyMoney.sharedCrowd`). Each side is paid for the share of it that its own crowd was.
  - **Rain.** `RainRule.of(type, Category.WOMEN)` has its own constants, fitted by `RainRuleCalibrationTest`, which now
    samples both games. Nothing uses the rule yet.

## Principles

- **Men's cricket doesn't change.** Every men's match draws and scores exactly as it does now, so
  `InningsSimulatorDeterminismTest`, `FixtureBenchmark`'s checksum and every men's calibration stay as they are. The
  women's game is new tables and new references chosen before any draw is made, never a change to the men's.
- **Women's cricket is judged against itself.** A women's player's ratings are on the same 0 to 100 scale as a man's,
  measured against her own game: a 70 batter is as good among women as a 70 batter is among men. What makes the women's
  game different (fewer boundaries, slower bowling, a shorter rope) lives in the women's odds, speeds and grounds, not
  in lower ratings. This keeps `PlayerGenerator`, `Development`, `PlayerValuation` and the captains' rules working on
  women's sides as they are, and it means a player card means the same thing for either.
- **A side, not a club, plays.** Competitions, squads, the market and the tables already work on club ids. A women's
  side gets an id of its own, so all of that works for it unchanged, and only the things a club shares (money, the
  ground, staff, the board) look through the side to its club.
- **No new draws on anyone else's stream.** The women's world, schedule, market and cup draw from generators of their
  own (`Purpose.WOMEN`, added at the end of `Purpose`), so a career founded from a seed has the same men's world it
  would have had without them.
- **Old saves load.** A match saved before this is a men's match. A career saved before this is given its women's
  sides when it loads, as `Groundspeople.found` gives an old career its groundspeople, and they start playing at the
  next season.

## Reference figures

These are the figures the women's odds are tuned to, as the men's are tuned to `CalibrationReport.Targets`, where
the women's ranges are kept with their sources in the comments. They were counted from Cricsheet's ball-by-ball
records ([cricsheet.org](https://cricsheet.org/downloads/)), as ESPNcricinfo's Statsguru refuses automated readers:
women's ODIs and T20Is between full members since 2022 (245 and 344 matches), England's domestic 50-over Rachael
Heyhoe Flint Trophy and T20 Charlotte Edwards Cup since 2022 (108 and 95), and every women's Test Cricsheet has since
2017 (16 with a result or a draw). Rain-reduced matches and no-results are left out. Runs per innings are first
innings; everything else counts both. Caught includes caught and bowled, as the engine has no separate dismissal for
it.

| Measure | Women's ODIs | RHF Trophy | Target | Women's T20Is | CE Cup | Target | Women's Tests | Target |
|---|---|---|---|---|---|---|---|---|
| Runs per innings | 236 | 227 | 215–250 | 142 | 138 | 125–150 | 326 | 270–340 |
| Runs an over | 4.97 | 4.76 | | 7.11 | 7.04 | | 3.19 | |
| Balls per wicket | 34.8 | 33.2 | 31–38 | 19.3 | 17.2 | 16–21 | 60.8 | 52–68 |
| Runs in boundaries % | 44.0 | 41.3 | 38–48 | 50.3 | 47.8 | 45–55 | 53.1 | 45–58 |
| Sixes per innings | 1.56 | 0.93 | 0.7–2 | 1.82 | 1.31 | 1–2.5 | 0.95 | 0.3–1.5 |
| Extras % | 6.2 | 8.6 | 5–10 | 5.8 | 6.4 | 5–10 | 4.7 | 3–7 |
| Caught % | 55.8 | 48.7 | 47–60 | 53.9 | 50.4 | 48–60 | 51.3 | 45–60 |
| Bowled % | 19.6 | 27.4 | 18–28 | 20.5 | 23.8 | 18–27 | 23.9 | 18–28 |
| LBW % | 12.7 | 13.9 | 10–16 | 9.0 | 8.4 | 5–12 | 21.0 | 14–24 |
| Run outs % | 7.8 | 6.3 | | 10.4 | 9.6 | | 3.3 | |
| Stumped % | 3.9 | 3.7 | | 6.0 | 7.7 | | 0.6 | |

For comparison, men's ODIs between full members over the same years made 266 in a first innings at 5.66 an over, with
5.6 sixes an innings and 60% caught. So the women's game scores about an eighth more slowly, hits about a quarter as
many sixes, loses wickets about as often, and has more bowled, stumped and run-out dismissals and fewer catches, mostly
because fewer balls are hit in the air towards the rope. A women's innings lasts about as long as a men's and makes
fewer runs. The targets take in both the domestic and the international figure; where they differ, the odds aim at the
domestic one (open question 6, answered with the plan's default). Extras go a point above the domestic 8.6% for the
limited-overs formats, as a landed ball's wides follow where it pitched rather than the format's rate.

The figures were counted again in December 2026, with the matches played since, and the targets stand: women's ODIs
between full members made 238.5 in a first innings at 4.96 an over, 35.1 balls a wicket, 44.1% in boundaries and 1.58
sixes an innings; women's T20Is 143.0, 7.10, 19.3, 50.3% and 1.82; the RHF Trophy 228.6, 4.74, 33.3, 41.2% and 0.91,
with 8.5% extras; and the CE Cup 138.4, 7.03, 17.3, 47.7% and 1.32, with 6.4% extras.

### What the engine plays

`InningsSimulatorRunner --women` plays 1,000 innings of each format between the static squads with their finer ratings
(composure, stamina, death bowling, close catching and throwing, as #354 to #357 gave them), bowling at women's
speeds, first with odds alone and then in detail, with every ball landed. `WomensCalibrationTest` holds 300 of each to
the same targets on the same sides. The 50-over and T20 tables were first tuned on the determinism test's unrated XIs,
which score about a tenth more and last a tenth longer, so on the squads both formats were short of runs and bowled
out too soon. The retune lengthened the 50-over wicket odds from 1 in 29 to 1 in 32 and the T20's from 1 in 16 to 1
in 17, had a scoring shot come once in 2.3 balls rather than 2.4 in 50-over cricket and once in 1.93 rather than 2.05
in a T20, and moved a little of the T20 mix from caught to bowled. The four-day table was in range and is unchanged.

| Measure | 50 overs before | after | in detail before | after | T20 before | after | in detail before | after |
|---|---|---|---|---|---|---|---|---|
| Runs per innings | **204.4** | 230.5 | **204.8** | 228.0 | 125.1 | 135.7 | **124.6** | 137.9 |
| Balls per wicket | 31.0 | 35.1 | **30.2** | 34.0 | 16.6 | 17.9 | **15.9** | 17.5 |
| Runs in boundaries % | 40.4 | 40.9 | 39.3 | 40.0 | 51.1 | 51.0 | 49.8 | 50.7 |
| Extras % | 8.3 | 7.7 | 8.5 | 7.7 | 7.5 | 7.0 | 8.6 | 7.8 |
| Caught % | 52.9 | 52.7 | 50.2 | 50.3 | 57.1 | 56.5 | 54.5 | 53.1 |
| Bowled % | 22.9 | 22.0 | 24.7 | 24.1 | 22.1 | 22.9 | 23.4 | 25.5 |
| LBW % | 12.3 | 12.6 | 13.8 | 13.9 | 7.9 | 8.1 | 9.3 | 8.4 |
| Sixes per innings | 1.0 | 1.2 | 1.0 | 1.1 | 1.6 | 1.7 | 1.5 | 1.8 |

Figures in bold were outside their targets. Over 1,000 whole matches, the second innings' runs a wicket against the
first's went from 0.92 to 0.90 in 50-over cricket and from 0.91 to 0.88 in a T20 (target 0.88 to 1.08), and spinners'
share of the wickets from 23.7% to 25.2% and from 20.8% to 20.7% (target 20% to 35%). The men's tables are untouched:
`InningsSimulatorDeterminismTest`, the men's report and `FixtureBenchmark`'s checksums are as they were.

The women's `RainRule` constants were refitted to it, as `RainRuleCalibrationTest`'s generated sides (of a county's
strength rather than the squads') now average 205 in a 50-over first innings, against 183, and 118 in a T20, against
109. Nothing else that the women's money reads depends on how many runs are scored: gates, prizes and central money
follow standing and results, and a change that lifts every side's scoring alike barely moves who wins. So the economy
wasn't run again for it.

Other differences the engine needs:

- **Pace.** Women's seamers bowl about 15 to 20 mph slower than men's: the quickest about 72 to 78 mph, a typical
  fast-medium bowler about 65 to 70, medium pace about 58 to 64. Spinners are about 5 to 8 mph slower: 42 to 50 mph.
- **The boundary.** The ICC's women's playing conditions put the rope between about 55 and 64 metres, against 59 to
  82 m (in practice 65 to 75) for men. A women's match at a shared ground brings the rope in.
- **The ball.** The women's ball is lighter (about 142 g against 156 to 163 g) and a little smaller (21.0 to 22.5 cm
  round against 22.4 to 22.9 cm). The odds don't need it, as it's in the figures above, but the 3D stage draws it.
- **Four-day cricket.** Domestic women's cricket has almost no multi-day matches, and women's Tests are four days and
  rare, so the four-day figures are the Tests': 3.2 runs an over, first innings of about 330, and draws common (11 of
  the 25 Cricsheet has). The user chose to have this world's women's pyramid play four-day cricket as the men's does
  (see "The women's pyramid"), so the women's odds have a four-day table too.

## Design

### The category of a match

- **`Category`** (`model`, api module): `MEN` or `WOMEN`, the one place a match says whose game it is. It's an enum
  rather than a boolean so that a later category (juniors, say, whose ball and rope differ again) has somewhere to go.
- **`Match.category`**, saved with the match in `MatchMapper` format 17. A match saved before reads as `MEN`.
- **`OverCalculator.Conditions.category`** and **`Delivery.category`**, as CLAUDE.md asks of a new influence that's
  the same for a whole match: a component on both, `MEN` from `Delivery.of` and `Conditions.of`, and a `withCategory`
  on each. `InningsCalculator` reads it from the match.
- **No mixed teams** is enforced where sides are made: `MatchSetup` refuses two teams of different categories, and the
  career's selection only ever offers a side's own players.

### The women's odds

- **`BallOdds.of(matchType, category)`.** `BallOdds.of(matchType)` stays and gives the men's tables, so every men's
  call is untouched. The women's are new constants beside them, `WOMEN_FIFTY_OVER` and `WOMEN_TWENTY_OVER`, each with
  its own `RunOdds`, `GettingSet`, `ExtraOdds` and `PressureOdds`. The six threshold is the main lever: about a third
  of the men's six share in 50-over cricket and a half in T20, with fours and twos taking up the difference. The
  table is picked before the ball's first draw, so a women's ball draws the same number of numbers in the same order as
  a men's; only the thresholds differ.
- **The phases.** `POWERPLAY` and `MIDDLE_OVERS` stay shared at first. If calibration finds the women's powerplay
  too rich (fielding restrictions matter more when fewer balls clear the rope), each table gets its own.
- **Pace against her own game.** The engine compares a bowler's speed with men's figures in a few places:
  `AttributeBasedBallCalculator.bowlingRating` (speed against `BowlingStyle.typicalSpeedInMph`),
  `shortBallEdge` (`SHORT_BALL_FROM_MPH` and `SHORT_BALL_FULL_MPH`), `TargetChooser.SHORT_BALL_MPH`, `FieldChooser`'s
  short-ball field and `FieldOdds`. Each becomes relative to the category: `BowlingStyle.typicalSpeedInMph(category)`
  gives 73, 69, 65, 61, 46 and 44 mph for women (against 90, 85, 80, 75, 52 and 50), and the short-ball thresholds move
  down by the same gap as the style's typical speed. For `MEN` each returns today's number, so nothing moves.
  `Delivering`, `Length` and the 3D's `Flight` use the real speed in their physics, which is right as it is: a slower
  ball dips and bounces as a slower ball does.
- **The rope.** A women's match is played with the rope brought in. `MatchGround.forWomen()` scales each of the
  ground's 16 radii by the same factor, so that the mean is 8 metres shorter (about where English grounds put the
  women's rope), then clamps each to the women's range of 55 to 64 m. Scaling keeps the ground's shape; a round ground
  stays exactly round (`Boundary.circular`), as all its radii scale and clamp alike. Where the clamp bites on a very
  lopsided ground, the long side is shortened more than the short one, which is what a groundsman does with a rope,
  and the mean ends up a little more or less than 8 m shorter. That's fine, because `GroundEffect` never uses the
  nominal figure: it reads the distances the match's `Boundary` actually has, on each bearing, against the women's
  reference, as it does for a men's ground. The reference ground (68 m round) becomes exactly the women's reference
  (60 m round), which a test pins. `GroundEffect` judges a boundary against the category's
  reference, `Boundary.REFERENCE_M` (68) for men and a new women's reference of 60 m, so a women's match at an average
  ground scores as the women's tables say, and a short or long ground moves it as a men's ground does.
  `GroundEffect.neutral(category)` replaces `NEUTRAL` where a category is known; `NEUTRAL` stays the men's.
- **Fielding.** `Fielding` draws catches from its own generator by `CatchingWeights`, which follow the odds, so it
  needs nothing new. If calibration wants more run outs, they come from the women's `RunOdds` (more twos and threes
  attempted) rather than from a new draw.
- **Rain.** `RainRule`'s constants are fitted to how this engine scores (`RainRuleCalibrationTest`). Women's cricket
  scores differently, so the rule gets a second set of constants fitted the same way, chosen by the match's category.
  It's needed as soon as women's fixtures are played, so it comes with the women's season (stage 7); a rain-hit women's
  fixture never uses the men's constants.
- **Moments.** `MomentRule`'s weights are tuned against `MomentRateCalibrationTest`. A six is rarer in a women's match,
  so it's a bigger moment (60 against 45: past the default threshold whenever anything rides on the match), and a
  woman is set sooner (15, 25 and 40 runs against 20, 30 and 50), since a side makes fewer. Without them a women's T20
  innings had about 2.6 big moments against a men's 3.3; with them, 3.1. `WomensCalibrationTest` holds a women's
  match to within a fifth of a men's.

### Calibrating it

- **Generated sides.** There are no women's national teams in `teams.sql`, and the calibrations shouldn't wait for
  them. `PlayerGenerator` already makes rated players for a career; a test helper, `WomensSides`, makes two seeded XIs
  of the same strength as `InningsSimulatorDeterminismTest`'s England and South Africa, with women's speeds.
- **`CalibrationReport.Targets.of(matchType, category)`**, with the women's ranges above, and a sixes-per-innings
  measure for both categories (the men's band set wide enough that it passes as the engine plays now).
- **`WomensCalibrationTest`** (`@Slow`), like `CalibrationReportTest.averageInningsStaysInLooseBounds` and
  `dismissalMixIsOnTargetInEveryFormat`, plays a few hundred seeded innings of each women's format in both the neutral
  and the detailed mode, and asserts each measure is in its range. `InningsSimulatorRunner` takes `--women` to print
  the full report while tuning.
- **Results.** In `FourDayCalibrationTest`'s way, a test of whole women's matches checks the share of 50-over and T20
  matches won by the side batting first stays between 45% and 60%, and that chases end in the last five overs about as
  often as men's do.
- **Men's guard.** The stage also adds a test that a men's `Delivery` and the same `Delivery` with `MEN` written
  explicitly give identical results over a seeded run, so a later women's change that leaks is caught before
  `InningsSimulatorDeterminismTest` has to.

### The 3D stage and the highlights

`moments3d.js` draws a `MomentScript` and decides nothing, so the script says whose match it is:

- **`MomentScript.MomentCast.category`**, `MEN` when absent so an older page or a saved reel's script draws as now.
  `MomentDirector` reads it from the `MomentBall` (from the match). `SeasonDirector` sets it for a women's side's
  title, and `squad1` to `squad11` are the women's XI.
- **Figures.** `buildFigure` takes the category from its kit. A woman's figure is about 7% shorter (`BODY` scaled
  about the feet, so poses that place hands and feet still reach), a little narrower at the shoulders, and has hair:
  a ponytail or bun behind the head that shows below the cap or helmet. The helmet, pads and gloves are the same shapes.
  Umpires stay as they are, as umpires of either sex stand in either game.
- **Kit.** Women's kits in this world are the club's colours as the men's are. The `Kit` record's shirt, trousers and
  cap don't change; only the sponsor can differ, as a women's side can have its own shirt sponsor (see "Money").
- **The ball and the rope.** `BALL_RADIUS` becomes the script's (`MomentCast.ballRadiusM`), about 3.5 cm against 3.6;
  barely visible, but cheap and right. The rope is already the script's (`MomentGround.boundary`), and `Outfield`
  measures a shot's reach to the real rope, so the brought-in rope needs no change in the page beyond drawing it where
  it's told, with the men's rope's advertising boards left in place behind it. That's how a shared ground looks.
- **How fast it moves.** `Flight` is driven by the bowler's real speed, so a women's delivery already arrives later.
  The cameras' timings in `Cameras` key off the flight, so they follow.
- **The development page.** `/dev/moments` takes `category=WOMEN`, and `DevMomentBalls` makes a women's ball of each
  kind, so the figures can be checked by eye as the rest of the stage is.
- **Highlights** (`match.Highlights`, `InningsView.overBalls`) rebuild a ball from the saved match, so they get the
  category from the match and need nothing else.

### Clubs and sides

- **Which clubs have which.** A new static table, `club_side(club_id, category, founded, starting_division,
  ground_id)`, says which sides each club has. Every existing club keeps its men's side. A women's side is given to
  about 40 of the 70 clubs at first: all twelve that start in the County Championship and most of the professional
  League, fewer further down, so the women's pyramid isn't simply the men's in another colour. A few clubs exist only
  for women's cricket (see "The alternate history"); they get new ids from 71 upwards in `clubs.sql`, with grounds,
  and no men's side. Ids never change once shipped, as for every club. A career saved before them meets them when it
  loads, as `WomensSides.found` places every women's side the static data has, these clubs' included. A test
  round-trips `sideOf`, `clubOf` and `categoryOf` over every static and amateur id.
- **Side ids.** `ClubIds.sideOf(clubId, category)` is the club id for men and the club id plus 10,000 for women; an
  amateur women's side is 11,001 and up. Nothing reaches 10,000 now: static clubs are 1 to 70 (71 up for the new
  women-only clubs) and a career's amateur clubs are 1,001 to 1,060 (`WorldGenerator.AMATEUR_CLUBS`), so the women's
  ranges can't meet the men's while the men's amateurs stay under 10,000, which `ClubIds` asserts, along with
  static clubs staying under 1,000. There are two categories; a third would take the next 10,000 (20,000 and up), and
  `ClubIds.categoryOf` is the one place that knows. Ids are used as map
  keys and in seeds (`Streams.of` takes fixture ids, not club ids), never as array indexes. `ClubIds.clubOf(sideId)` and `ClubIds.categoryOf(sideId)` go back. So
  `Competition.divisions`, `Fixture.homeClubId`, `MarketClub.clubId`, the squads and the tables, which are all keyed
  by an int id, take a women's side without change, and a reader of an old save sees only men's ids.
- **What a side shares.** `Money.finances`, `Money.sponsorships`, the `Stadium`, `Career.groundstaff`, `StaffBudget`
  and the board are keyed by club id; anything holding a side id asks `ClubIds.clubOf` first. `MarketClub.cash` is
  the club's cash, so the market reads it from the club, not the side. A women's side's `MarketClub` has its own
  `wageBudget` (see "Money").
- **Naming.** A women's side is shown as "Yorkshire Women" where both sides could be meant (tables mixing them,
  news, the jobs page) and as "Yorkshire" where the page is already about one category. `Clubs.sideName` is the one
  place it's built.
- **`Division`.** The women's divisions are new constants, saved by name like the men's: `WOMEN_PREMIER`
  ("Women's Premier Division"), `WOMEN_CHAMPIONSHIP` ("Women's Championship") and `WOMEN_NORTH` and `WOMEN_SOUTH`
  ("Women's National League North" and "South"). `Division.category()` says whose they are, and `Division.of(category)`
  lists a pyramid. `Division.standing()` is the men's division whose worth a women's one has: the Premier Division
  stands with the County Championship, the Championship with League Division One, and the regional leagues, which are
  semi-professional, with the National League. The exhaustive switches over `Division` (`StaffBudget`, `PrizeMoney`,
  `PlayerValuation`, `Standard`, `StadiumService`, `PreHistory` and the rest) then fail to compile until each says
  what a women's division is worth, which is the point: each is a decision about money. With money equal, each
  answers with its standing's, so changing one is a change of that case alone.

### The alternate history

The women's game in this world follows its real history and then goes further, as the men's does. Women's clubs
play from the 1880s (the real White Heather Club was founded in 1887) and touring professional sides from 1890. When
the real Women's Cricket Association forms in 1926, this world's forms the Women's League among the clubs that have
women's sides and a handful of women-only clubs, and the League's clubs take on more women's sides over the century.
Limited-overs cricket is played from the start, as it is the women's league's own game. The women's league turns
professional at the top in the 1990s.

The women-only clubs are named for their towns, as the city clubs are, and are towns that have no club yet; the static
data picks six to eight with real women's cricket history and a ground that could host. They're the women's game's
equivalent of the city clubs: a reason for derbies (`rivalry` rows) and a club the user can manage with no men's side
to worry about.

### The women's pyramid

| Tier | Competition | Sides | Status |
|------|-------------|-------|--------|
| 1 | Women's Premier Division | 10 | Professional |
| 2 | Women's Championship | 10 | Professional |
| 3 | Women's National League North / South | 10 + 10 | Semi-professional |

- **Formats.** Four-day, one-day (50 overs) and T20, as the men's, each pair meeting once in each, home and away
  alternating as `SeasonScheduler` already does between formats. Real domestic women's cricket has no four-day
  league, but this world's women's game is the men's equal (the user's answer to open question 3), so it plays the
  same three competitions. The four-day matches make sharing grounds harder (see the calendar below).
- **Promotion and relegation** as the men's: two up and two down between the top tiers, the regional champions up,
  and `PromotionRelegation`'s border rule for the regions. `GroundGrading` grades a women's division more lightly
  (the Premier Division as the men's Division Three, the Championship as Four), so a women-only club can go up.
- **The Women's Cup.** An open knock-out (`CupDraw`, `WeeklyCup`) of every women's side and a set of generated amateur
  women's clubs, all 50-over ties, with the final at the headquarters ground. Its rounds are on its own weeks.
- **Sizes.** 40 sides fill it. With about 40 of the 70 clubs plus six to eight women-only clubs there are a few
  spare, who start outside the pyramid as amateur sides in the cup and can be elected in (see the open questions).

### The calendar and shared grounds

A ground holds one match a day. Today a club has one side, so `SeasonCalendar` puts each format on its own days
(professional four-day Monday to Thursday, T20 Friday evening, 50 overs Sunday, the cup Wednesday; semi-professional
four-day Friday to Monday, and T20s and 50-over matches at weekends).

- **The women's days.** Women's 50-over matches are on Saturdays, which no professional men's fixture uses. Women's
  T20s are on Friday evenings in the men's T20 weeks, played before the men's T20 as a double-header when both of a
  club's sides are at home, which is how English grounds do it and which a single crowd pays for (see "Money").
  Women's four-day matches are Tuesday to Friday, in the weeks of their own round; where the club's main ground is
  busy with a men's four-day match those days, the women play at their outground (below), as county second XIs do.
  The
  Women's Cup is on Tuesdays.
- **The scheduler.** `SeasonScheduler` draws the men's fixtures first, exactly as now (so the men's schedule from a
  seed is unchanged), then the women's from `Purpose.WOMEN`'s generator, given the days each ground is already taken.
  Where a women's home fixture falls on a day its ground is busy, other than for a double-header, the pair's home and
  away swap for that fixture, kept balanced over the season as `balancedHomes` already does. Where both grounds are
  busy, the women's side plays at its outground.
- **Outgrounds.** A club's women's side may name its own ground in `club_side.ground_id`: a smaller ground in the same
  county, as many real women's sides use. A side without one that needs one gets a generated small ground (as an
  amateur club's is), kept in the `World` and saved with it, so it's the same ground all career. An outground doesn't
  count towards `GroundGrading`, which grades a club's main ground. A women-only club has its own ground and never
  clashes.
- **Semi-professional men's clubs** play at weekends, so their women's sides clash more. They are the clubs most
  likely to need the swap or the outground, which is realistic.

### Players

- **`LeaguePlayer.category`**, `MEN` for a player saved before. A player can't change category, and a side only ever
  signs, selects or loans players of its own.
- **Names.** `names.properties` gets women's first-name lists for each nationality (`English.women.first`,
  `Indian.women.first` and so on); surnames are shared. `Names` keeps one set of names in use across both categories,
  since players are equal by name.
- **Generation.** `PlayerGenerator` takes the category for speeds only (`typicalSpeedInMph(category)`) and the name
  pool; ratings, roles, ages and potential are drawn as for men, against the women's `Standard` for the division.
  Overseas players: women's sides take two, as men's do.
- **Pronouns.** The career's pages and news call a player "he" and "his" in places (the market's "His wage",
  `careerPlayer.mustache`'s "Releasing him", `Transfers`' "recalled from his loan", `MarketBook`'s "his severance").
  These become "their" first, in the first stage, which reads fine for everyone and saves carrying a pronoun about.
- **Development and injuries** are as for men. Injury rates per over could differ; nothing reliable says by how much,
  so they don't, at first.

### Money

A club with both sides has one ledger (`ClubFinances`), one bank balance and one overdraft; that's the point of
sharing. What's new is how much a women's side brings in and costs.

- **Ledger lines.** `LedgerEntry` gains a `Category side`, `MEN` for an entry saved before, rather than a second set
  of `LedgerCategory` values. The finances page totals both and can show either; the profit and loss is the club's.
- **Income.** In this world the women's game is the men's equal in money (the user's answer to open question 4): a
  women's side of a tier earns and costs what a men's side of the same tier does. Everything is per side, read from
  the same tables by the side's tier, so a women's figure is the men's until someone wants them apart, which is a
  change of constants, not of structure.
  - **Gates.** `AttendanceModel` takes the category, with a women's match drawing what a men's match of the same tier
    does (a factor of 1, kept as a constant so it can be changed). A double-header is one crowd that pays once: it's
    the bigger of the two matches' crowds plus a tenth (people come early or stay on), and its takings are split
    between the sides' lines in proportion to their crowds alone.
  - **Central money and prize money** per women's division (`TierEconomics`, `PrizeMoney`), the same as the men's
    division of the same tier.
  - **Sponsorship.** A new `SlotType.WOMEN_SHIRT` lets a club sell the women's shirt separately; a club that doesn't
    sell it has its main shirt sponsor on both. Its worth follows the women's side's popularity, on the same scale as
    the men's shirt.
- **Costs.** Women's wages are the men's at the same tier, which `PlayerValuation` and `Standard` give for women's
  divisions by mapping each to the men's division of its tier. Travel for women's away fixtures is its own amount, the
  same as a men's. Staff (`StaffBudget`) and groundstaff are the club's, shared, and a club with both sides pays a
  little more for them (about 15%), as more matches wear the square and fill the physio's room.
- **Wage budgets.** The board sets one wage budget for the club, and the club splits it between its sides. The
  computer splits by the sides' tiers; the user sets the split on the finances page, within limits the board sets so
  that neither side is starved.
- **The board** judges the club: its targets are one per side (a finish for each, and a cup target for one), and
  confidence moves with both. Each side's results count by its tier, so a side in a higher tier counts for more,
  and a women-only club's women's side is all there is.
- **`EconomyRunner`** gets checks for the women's tiers (that a women-only club in the Premier Division breaks even
  as a one-sided men's club of that tier does, and that a second side doesn't sink a club), tuned the way `docs/league.md` ("The economy report") tunes
  the men's.

### The career

- **The user manages one side.** An `Appointment` is to a side id. The manager of a club's men's side or its women's
  side also runs the club's business (tickets, sponsors, stadium, staff), as the manager does now, because there's one
  set of business and the user is the only one who'd want it. The other side's cricket (selection, its market, loans,
  renewals) is run by the computer's rules (`ComputerChoices`), within its share of the wage budget, and the user sees
  its squad and results without choosing for it.
- **Both sides.** Taking charge of both sides at a club is the user's choice when they're appointed, as a later stage,
  because it doubles the decisions every week (two fixtures, two selections, two markets). `Career.userClubs()` already
  returns a set; it becomes the user's sides, so the computer's market leaves both alone.
- **Jobs.** The job market (`JobMarket`, `Vacancy`) offers both categories' sides. A manager's reputation counts
  across both.
- **Starting.** The club picker lists sides, with a filter for men's, women's or all, and a women-only club is a
  starting choice.
- **`DecidingAhead`** plays the week's other fixtures in the background; the women's fixtures are just more of them.

### The pages

- **A category switch.** The tables, fixtures, stats, cup and honours pages take `?category=WOMEN` and show a pair of
  tabs (Men's, Women's) at the top when the career has both; they open on the user's side's category. The clubs page
  shows a club's sides, and a club page shows both squads.
- **The hub** shows the user's side's next fixture and results, and a line for the other side's latest result at the
  same club.
- **The squad and market** are the user's side's; the market only lists players of that side's category.
- **The money pages** are the club's, with women's lines marked and the wage split control on the finances page.
- **Standalone matches.** The new match form has a Men's / Women's choice. Until there are women's teams (see the
  open questions), a women's match is between the national squads' women (`WomensSquads`): the men's ratings, at
  women's speeds, under made-up names from the country's women's list, drawn from the squad's name so that they're
  the same after a restart. The ground's rope is brought in (`Venue.forWomen`).

### Saving

- **Matches:** `MatchMapper` format 17 adds `category`; older matches read as `MEN`.
- **Newer saves in an older build.** As for every format change, an older build refuses a save in a format it doesn't
  know (`CareerMapper.decode`), so a career with `WOMEN_*` divisions is never half-read by a build without them.
- **Careers:** the next free `CareerMapper` format (6 went to the coaches) adds `LeaguePlayer.category`, `LedgerEntry.side`, the women's sides' squads and
  outgrounds in the `World`, and the women's divisions in `Competition`. An older career reads every player and entry
  as `MEN`. When it loads, `WomensSides.found` adds the women's sides, their players and their places in the women's
  pyramid (from the static data's starting divisions, as the pre-history isn't replayed), drawn from
  `Purpose.WOMEN`'s generator, seeded from the career's seed and the season it's loaded in
  (`Streams.of(seed, Purpose.WOMEN, season, 0)`), so loading the same save twice gives the same women's world. The
  migrated career is saved in the new format at the next save, so it's migrated once; the same old save loaded in a
  different season would get a different women's world, which nothing depends on, as nothing outside the career
  refers to it. It runs
  in `CareerMapper.decode` for a snapshot older than that format, as `Groundspeople.found` does for one older than format
  3, so the career is migrated once, as it loads, and saved in the new format next time. The women's divisions are
  added to `Competition.divisions` then; their fixtures start at the next season's schedule, so a season under way
  isn't disturbed.
  `CareerStateRoundTripTest` gets a format 5 fixture.

## Stages

Each stage is one PR that builds green on its own and leaves men's cricket exactly as it was. Sizes are rough: S is a
few hundred lines, M up to about a thousand, L more, which may need splitting when it's built.

1. **Neutral wording and the category.** (S) "His" and "him" in the career's pages and news become "their" and "them".
   `Category` exists, on `Match` (format 17) and on `Delivery` and `Conditions`, always `MEN`. Small.
2. **The women's odds.** (L) `BallOdds.of(matchType, category)` with the three women's tables (four-day included), pace relative to the category,
   the women's rope and reference ground, `CalibrationReport` targets per category, `WomensSides` and
   `WomensCalibrationTest`, `InningsSimulatorRunner --women`. Tuned until the women's figures are in range; the men's
   checks untouched. The bulk of the engine work.
3. **A women's match in the app.** (M) The new match form plays two generated women's XIs (`singleMatch` profile), so the
   women's game can be played and watched before careers have it. `MomentRule`'s women's weights and their test.
4. **Women in 3D.** (M) `MomentCast.category` and `ballRadiusM`, the figures, `DevMomentBalls`' women's balls and the dev
   page's `category` parameter. Checked by eye on `/dev/moments`.
5. **Clubs and sides in the static data.** (L) `club_side`, the women-only clubs and their grounds, outgrounds,
   `ClubIds.sideOf` and `clubOf`, and the women's `Division` constants with their values in each switch (the women's
   name lists came with stage 3). Nothing in a career uses them yet. If it's too big, the `Division` constants and their switches go
   first, on their own.
6. **The women's world.** (L) `LeaguePlayer.category`, women's squads generated at founding and for old careers at load,
   the market split by category, the next free `CareerMapper` format (6 went to the coaches). Women's sides exist with squads but play nothing.
7. **The women's season.** (L) The women's calendar, `SeasonScheduler`'s second pass with shared grounds and double-headers,
   the tables, promotion and relegation, the women's `RainRule` constants, and the pages' category switch. Women's fixtures are all computer against
   computer. The women's pyramid plays four-day matches too, so the calendar puts them where they can share grounds.
8. **The Women's Cup.** (M) Amateur women's clubs, and the draw and rounds.
9. **Money.** (L) `LedgerEntry.side`, women's gates, central and prize money (all at the men's scale), `SlotType.WOMEN_SHIRT`, wages and the wage
   split, the board's per-side targets, and `EconomyRunner`'s women's checks.
10. **Managing a women's side.** (L) Appointments to sides, the club picker and the job market with women's sides, the
    hub's other-side line, and the user's own women's fixtures played in the app (the 3D from stage 4 included).
11. **The women's pre-history.** (M) The Women's League's honours from 1926, so a new career's women's pyramid has a past
    and the honours page has records, built the way `PreHistory` builds the men's.
12. **Both sides at once** (M, optional). A manager who takes charge of both of a club's sides.

## Risks

- **Engine leaks.** A category check that reads `MEN` as "not women" in one place and as the default in another, or a
  women's table picked after a draw, would move men's results. Stage 2's explicit-`MEN` test and the unchanged
  determinism test are the guard, and every engine change in stages 2 and 3 runs both.
- **Shared money hides a bad side.** A loss-making women's side at a rich club is absorbed silently. The finances
  page shows each side's lines, and `EconomyRunner` checks the women's sides on their own.
- **The scheduler.** Sharing grounds is the first time two competitions' schedules depend on each other. The men's is
  drawn first and never moved, so the risk is only that a women's schedule can't be drawn; a test schedules every
  combination of a seed's pyramid for several seasons of promotion and relegation and checks every fixture has a day
  and a ground.
- **Speed.** A second pyramid adds about 300 league fixtures a season to the 1,150 now (women's divisions are smaller
  and play two formats), most of them T20s. `CareerBenchmark` measures a season before and after stage 7.

## Open questions

These are the decisions above that the user may want to make differently. The user has answered 3 and 4; the rest
keep the plan's defaults until they say otherwise.

1. **One side or both?** The plan has the user manage one side and run the club's business, with the computer picking
   the other side, and leaves taking charge of both to an optional last stage. Should managing both be the default
   instead?
2. **Which clubs have women's sides, and which women-only clubs exist?** The plan gives about 40 of the 70 clubs a
   women's side and adds six to eight women-only town clubs. Is that the right balance, and should computer clubs found
   (or fold) women's sides over a career?
3. **Women's four-day cricket?** Answered: yes. The women's pyramid plays four-day, 50-over and T20 cricket as the
   men's does, with four-day women's odds tuned to women's Tests.
4. **What should women's cricket look like financially?** Answered: the same as the men's. In this alternate history
   the women's game is the men's equal, so a women's side earns and costs what a men's side of its tier does (see
   "Money"), with double-headers sharing a crowd.
5. **Women's national teams?** Standalone matches use `teams.sql`'s national men's teams. Adding women's national
   teams with real players' names raises the same questions the men's real names do; generated teams avoid them.
6. **International or domestic figures?** The reference figures mix international and English domestic women's
   cricket. Domestic scores are lower, especially below the top tier. Should the odds aim at international cricket (as
   the men's do) and let weaker sides score less, or at the domestic game?
7. **Elections into the pyramid.** Spare women's sides start outside it. Should the bottom regional sides face
   re-election against them, or should the pyramid grow?
