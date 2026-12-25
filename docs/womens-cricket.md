# Women's cricket

## Overview

Women's cricket is played alongside the men's:

- a women's pyramid and a women's cup, run beside the men's, in which a club can have a women's side, a men's side or
  both;
- a club with both has one bank account, one ground, one stadium, one set of staff and one board;
- a match is either men's or women's, never mixed, and a women's match plays to women's cricket's figures: fewer runs
  an over, far fewer sixes, slower bowling and a shorter boundary;
- the 3D stage and the highlights reel draw women's matches with women's figures.

A career has both games, and the user can manage a side of either. Under the `singleMatch` profile the new match form
can play a women's match between the national squads' women. "Gaps and possible additions" lists what isn't there.

## Principles

- **The women's game doesn't touch the men's.** It has its own tables and references, chosen before any draw is made,
  so a men's match draws and scores as if there were no women's game, and `InningsSimulatorDeterminismTest`,
  `FixtureBenchmark`'s checksum and every men's calibration hold.
- **Women's cricket is judged against itself.** A woman's ratings are on the same 0 to 100 scale as a man's, measured
  against her own game: a 70 batter is as good among women as a 70 batter is among men. What makes the women's game
  different (fewer boundaries, slower bowling, a shorter rope) lives in the women's odds, speeds and grounds, not in
  lower ratings. So `PlayerGenerator`, `Development`, `PlayerValuation` and the captains' rules work on women's sides
  as they are, and a player card means the same thing for either.
- **A side, not a club, plays.** Competitions, squads, the market and the tables work on an int id. A women's side has
  an id of its own, so all of that works for it, and only the things a club shares (money, the ground, staff, the
  board) look through the side to its club.
- **No new draws on anyone else's stream.** The women's world, schedule, market and cup draw from generators of their
  own (`Purpose.WOMEN`), so a career founded from a seed has the men's world it would have without them.
- **Old saves load.** A match saved without a category is a men's match. (Careers saved before women's sides can no
  longer be read at all, as `CareerMapper` reads only its own format.)

## Reference figures

These are the figures the women's odds are tuned to, as the men's are tuned to `CalibrationReport.Targets`, where
the women's ranges are kept with their sources in the comments. They are counted from Cricsheet's ball-by-ball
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
domestic one. Extras go a point above the domestic 8.6% for the limited-overs formats, as a landed ball's wides follow
where it pitched rather than the format's rate.

### What the engine plays

`InningsSimulatorRunner --women` plays 1,000 innings of each format between the static squads with their finer ratings,
bowling at women's speeds, first with odds alone and then in detail, with every ball landed. `WomensCalibrationTest`
holds 300 of each to the targets on the same sides. Tune on these squads: the determinism test's unrated XIs score
about a tenth more and last a tenth longer.

| Measure | 50 overs | in detail | T20 | in detail |
|---|---|---|---|---|
| Runs per innings | 230.5 | 228.0 | 135.7 | 137.9 |
| Balls per wicket | 35.1 | 34.0 | 17.9 | 17.5 |
| Runs in boundaries % | 40.9 | 40.0 | 51.0 | 50.7 |
| Extras % | 7.7 | 7.7 | 7.0 | 7.8 |
| Caught % | 52.7 | 50.3 | 56.5 | 53.1 |
| Bowled % | 22.0 | 24.1 | 22.9 | 25.5 |
| LBW % | 12.6 | 13.9 | 8.1 | 8.4 |
| Sixes per innings | 1.2 | 1.1 | 1.7 | 1.8 |

Over 1,000 whole matches, the second innings' runs a wicket against the first's is 0.90 in 50-over cricket and 0.88 in
a T20 (target 0.88 to 1.08), and spinners take 25.2% and 20.7% of the wickets (target 20% to 35%).

## The engine

### The category of a match

- **`Category`** (`model`, api module): `MEN` or `WOMEN`, the one place a match says whose game it is. It's an enum
  rather than a boolean so that a later category (juniors, say, whose ball and rope differ again) has somewhere to go.
- It is on **`Match`** (saved; a save without it reads as `MEN`), **`OverCalculator.Conditions`** and **`Delivery`**,
  which `InningsCalculator.playing` sets from the match, in the app and in `FixtureSimulator`.
- **No mixed teams:** `MatchSetup` refuses two teams of different categories, and selection only offers a side's own
  players.

### The odds

- **`BallOdds.of(matchType, category)`** gives the women's tables (four-day, 50 overs and T20), each with a
  `DismissalMix.Shift` for the women's mix; `BallOdds.of(matchType)` gives the men's. The six threshold is the main lever.
  The table is picked before the ball's first draw, so a women's ball draws the same numbers in the same order as a
  men's; only the thresholds differ. `POWERPLAY` and `MIDDLE_OVERS` are shared.
- **Pace against her own game.** `BowlingStyle.typicalSpeedInMph(category)` and `BowlingAttributes.speedAsMensInMph`
  judge pace against the bowler's own game, in the ball calculator, the short-ball rules (`TargetChooser`,
  `FieldChooser`, the bowler chooser) and through `BowlingSituation.category` and `MatchStage.category`.
  `Delivering`, `Length` and the 3D's `Flight` use the real speed in their physics, as a slower ball dips and bounces
  as a slower ball does. Women's seamers bowl about 15 to 20 mph slower than men's (the quickest about 72 to 78 mph, a
  typical fast-medium bowler 65 to 70, medium pace 58 to 64), and spinners about 5 to 8 mph slower, at 42 to 50 mph.
- **The rope.** The ICC's women's playing conditions put it between about 55 and 64 metres. `MatchGround.forWomen()`
  scales each of the ground's 16 radii by the same factor, so that the mean is 8 metres shorter, then clamps each to
  that range. Scaling keeps the ground's shape, and a round ground stays exactly round. Where the clamp bites on a
  lopsided ground the long side is shortened more than the short one, which is what a groundsman does with a rope.
  `GroundEffect.referenceM` judges a women's boundary against 60 m, and the reference ground (68 m round) becomes
  exactly that.
- **Fielding** draws catches by `CatchingWeights`, which follow the odds.
- **Rain.** `RainRule` has its own women's constants (`rain.md`), and a rain-hit women's match never
  uses the men's.
- **Moments.** A six is rarer in a women's match, so `MomentRule` gives it more (60 against 45), and a woman is set
  sooner (15, 25 and 40 runs against 20, 30 and 50), since a side makes fewer. `WomensCalibrationTest` holds a women's
  match to within a fifth of a men's big moments.

The women's ball is lighter (about 142 g against 156 to 163 g) and a little smaller. The odds don't need it, as it's
in the figures above, but the 3D stage draws it.

### 3D and highlights

`moments3d.js` draws a `MomentScript` and decides nothing, so the script says whose match it is:

- **`MomentCast.category` and `ballRadiusM`** (3.5 cm against 3.6) come from the match through `MomentBall.category`.
  A script without them is a men's.
- **Figures.** A woman's figure is 7% shorter (scaled about the feet, with `seenBy` and `fromFigure` measuring by the
  figure's size so that hands still meet the ball), a little narrower at the shoulders, with a ponytail below the cap
  or helmet. Umpires are the same in either game.
- **The rope** is the script's, so a brought-in rope is drawn where it's told.
- **The development page** takes `category=women`, and `DevMomentBalls` bowls its women's balls at women's speeds
  inside the women's rope.
- **Highlights** rebuild a ball from the saved match, so they get the category from it.

## Clubs and sides

- **Static data.** `club_side` says which sides each club has: every county and city club's men's side, 48 women's
  sides (40 filling the women's pyramid, 8 outside it), and seven town clubs with only a women's side (Loughborough,
  Reading, Cheltenham, Southampton, York, Guildford and Exeter, ids 71 to 77, `ClubKind.TOWN`), each with a ground.
  `ClubRepository.clubs()` is the 70 men's clubs; `towns()` and `sides(category)` give the rest. The town clubs have no
  `rivalry` rows.
- **Side ids.** `ClubIds.sideOf(clubId, category)` is the club id for men and the club id plus 10,000 for women; an
  amateur women's side is 11,001 and up. `clubOf` and `categoryOf` go back, and `categoryOf` is the one place that
  knows. A third category would take 20,000 and up. Ids are map keys and seeds, never array indexes.
- **What a side shares.** Finances, sponsorships, the stadium, groundstaff, staff budgets and the board are keyed by
  club id; anything holding a side id asks `ClubIds.clubOf` first.
- **Naming.** `Clubs` shows a women's side as "Kent Women".
- **`Division`.** The women's divisions are `CountyPyramid`'s `WOMEN_PREMIER`, `WOMEN_CHAMPIONSHIP`, `WOMEN_NORTH`
  and `WOMEN_SOUTH`. `category()` says whose they are, `Pyramid.of(category)` lists a pyramid, and `standing()` is the
  men's division whose worth a women's one has: the Premier Division stands with the County Championship, the
  Championship with League Division One, and the regional leagues, which are semi-professional, with the National
  League. The tables of money and standards go by a division's `level()`, its standing's tier, so a women's division
  has its standing's answer without a case of its own.

## The alternate history

Women's clubs play from the 1880s (the real White Heather Club was founded in 1887) and touring professional sides
from 1890. When the real Women's Cricket Association forms in 1926, this world's forms the Women's League among the
clubs that have women's sides and the town clubs. The women-only clubs are named for their towns, as the city clubs
are, and are towns that have no other club: a reason for derbies, and a club the user can manage with no men's side to
worry about.

`WomensPreHistory` plays the League from 1926 to the season before the career's first, and a new career's women's
sides start where it leaves them, so which sides are in which division depends on the seed. The League forms with every
side founded by then: the strongest ten make the top division, the next ten the second, and the rest the regional
leagues, which later sides join. Promotion and relegation follow the career's rules, and the regions are kept even by
moving the side nearest the border. The Women's Cup is played from 1950. The honours page has Men's and Women's tabs.

It's simpler than the men's `PreHistory`. No fixtures are drawn, only each season's order, from each side's strength
and a season's luck; a side's strength drifts towards what the static data's starting division says it became. It
leaves no club records, past greats, grounds or money, and a women's side's reputation is its club's. Only the honours
are kept, in the women's `Competition`.

## The women's pyramid

| Tier | Competition | Sides | Status |
|------|-------------|-------|--------|
| 1 | Women's Premier Division | 10 | Professional |
| 2 | Women's Championship | 10 | Professional |
| 3 | Women's National League North / South | 10 + 10 | Semi-professional |

- **Formats.** Four-day, 50-over and T20, as the men's. Real domestic women's cricket has no four-day league, but this
  world's women's game is the men's equal, so it plays the same three competitions.
- **Promotion and relegation** as the men's, graded by `GroundGrading.WOMEN`, which asks less (the Premier Division as
  the men's Division Three, the Championship as Four), so a women-only club can go up.
- **The Women's Cup** is a 50-over knock-out. Its amateurs are the women's sides of the first 40 of the men's cup's
  amateur clubs (ids 11,001 up), kept with the 8 static sides outside the pyramid in `Women.outside`. Those 48 start in
  the first qualifying round, the regional leagues join in the first round, the Championship in the second and the
  Premier Division in the third, which leaves 32. Each round is drawn in its cup week; the final is at headquarters.

### The calendar and shared grounds

- **Days.** A professional women's side plays its 50-over matches on Saturdays, and the Women's Cup is on Tuesdays
  (`CricketCalendar.matchDays`). The rest are on their standing's days, so the T20s are on the men's evenings.
- **Shared grounds.** A ground holds one match a day. The men's fixtures are made first. Where a women's home fixture
  falls on a day its club's men are at home, `SharedGrounds.arranged` swaps it to the other side's ground, if that's
  free, drawing nothing. In a founded career's first season 36 of 540 women's fixtures clash anyway, because both
  grounds are taken, and are played at home. The swaps aren't rebalanced, so a side can have one more or one fewer
  home match than the scheduler gave it. Cup ties are drawn week by week, so they aren't checked.
- **Double-headers.** Two league T20s on one evening at a club's ground are one crowd: the bigger of the two plus a
  tenth, but never more than the two would draw apart (`WeeklyMoney.sharedCrowd`). Each side is paid for the share of
  it that its own crowd was.

## The career

### The women's world

- **`LeaguePlayer.category`** is `MEN` for a player saved without one. A player can't change category.
- A career's women's game is `Career.women` (`Women`): a `Competition` of its own (the pyramid's places by side id,
  fixtures from id 500,000,000, results and honours), a `MarketState` of its own (the sides' players, contracts and
  free agents) and the rosters of the sides outside it. It's kept apart from the men's because everything that walks
  `Competition.divisions` and the men's market means "every club", for money, staff, boards and grounds, and would meet
  a side id it can't look up.
- Women's player ids start at 5,000,000 (`Women.FIRST_PLAYER_ID`), and `Rollover.nextPlayerId` numbers a new man one
  above the highest man's. Maps by player id are `HashMap`s (`ById`), as `Map.copyOf`'s linear probing slows to a crawl
  with both ranges in one map.
- `names.properties` has women's first-name lists for each nationality; surnames are shared, and `Names` keeps one set
  of names in use across both, since players are equal by name. Generation draws a woman's ratings, role, age and
  potential as a man's, with speeds from the women's typical speeds. Development and injuries are as for men.
- `WomensSides.found` gives a career its women when it's founded. A career saved without them gets them as its next
  season begins, drawn from `Purpose.WOMEN`'s generator seeded from the career's seed and season.

### The season and winter

- `WomensSeason` runs the league on `WomensSeason.view`, the career with the women's competition and market in the
  men's places, so the scheduler, tables, matchmaking, captains and simulator work on it as they are. Players'
  conditions and records are kept with the men's, by player id (`SeasonStats.of(career, category, wanted)` takes each
  game's alone).
- Deciding the user's week ahead (`CareerEngine.decidedAhead`) plays the women's fixtures with the men's, so the
  week's business for the women (`WomensSeason.prepare`) comes before anyone plays.
- `WomensWinter` mirrors the men's rollover on the women's view, after the men's winter: the pyramid's women age and
  develop, coached by their club's coaches and some retire or drift away; women's sides of clubs with academies have
  their own (sharing the club's youth spending; a town club's side has none); contracts are renewed, and the sides
  sign free agents and stopgaps and trade in the windows. The sides outside the pyramid stand still, as the men's
  amateurs do.

### Managing a side

- The user manages one side. A career at a women's side has `Career.userClub()` as the side's id, `userBusiness()` as
  its club, whose money, tickets, sponsors, stadium, staff and groundstaff the user runs, and `userCategory()` as whose
  game it is. The cricket pages (squad, selection, market, academy, fixtures, stats, tables, the board) are seen
  through `WomensSeason.forUser`, and `ClubService` writes their changes back (`fromUser`).
- The other side's cricket is the computer's (`BusinessChoices`: the user's business, the computer's selection).
- The user's women's fixtures stop the week as the men's do and are played in the app as women's matches.
- Every women's side has a computer manager, boards set women's sides targets, and the job market offers them. The
  start page lists the women's sides in the pyramid under their own heading.

## Money

In this world the women's game is the men's equal in money: a women's side earns and costs what a men's side of its
division's standing does. A women's side's money is its club's, posted to the club's one ledger, and each line says
whose it was (`LedgerEntry.side`; a line without one is the men's). The club's own costs, its staff and its ground, are
the men's.

- **In the season.** The women play before the week's steps, so `WeeklyMoney` takes their crowds. A side's home days,
  with their gates, food and drink, shop and boxes, go into its club's week, with its cup gates and prizes and its
  travel. `WomensMoney.week` adds wages, central money and the side's shirt sponsorship, which is worth half the
  average sponsorship of a men's club of its standing (`WomensMoney.SHIRT_SHARE`), paid without a deal.
- **At the season's end.** Prize money is paid (`WomensMoney.prizes`), and a title or cup lifts the club's following.
  Wages and central money go on through the winter.
- **The market.** Transfer and loan fees are posted to the clubs. A side may spend only its share of its club's cash,
  by the two sides' central money, and its board's wage budget.
- **Boards.** A women's board reckons on its division's central money plus the gates its side's following should bring.
- **Town clubs** have books of their own: half a season's central money, and no staff. An administration costs the side
  points, but forces no sales.
- **Founding.** A founded women's side's contracts are fitted to what its board would allow (`WomensMoney.fitted`), so
  that a side's wages aren't more than its club takes in.

A second side adds its profit, so clubs are richer for having one. Over 10 seasons and 4 careers of `EconomyRunner`,
administrations are within the 1% target and wages, fees, money gap, movement, the market, free agents and points
pass; the most successful club's share of County Championships can exceed its 40% limit on so short a run.

## Gaps and possible additions

- **Both sides at once:** a manager taking charge of both of a club's sides. It doubles the decisions every week.
- **Pages.** The tables, cup and honours pages have Men's and Women's tabs; the fixtures and clubs pages have no
  category switch (a club's page is a side's), and the hub has no line for the other side's latest result.
- **Money.** There's no women's shirt slot to sell, no control for the user over the wage split between sides, no
  extra staff or groundstaff cost for a second side, and the finances page's forecast leaves the women's side out.
- **Checks.** `EconomyRunner` has no women's checks, though its report shows the women's sides' money (`league.md`,
  "The economy report"). The women's cup isn't fitted into boards' cup targets.
- **Grounds.** A women's side could have an outground of its own for days when both of its club's grounds are busy,
  and women's four-day matches could be on different days from the men's.
- **Season moments** draw men's figures, whichever side won.
- **Rivalries** for the town clubs.

## Open questions

1. **One side or both?** Should managing both of a club's sides be the default?
2. **Which clubs have women's sides?** Should computer clubs found (or fold) women's sides over a career?
3. **Women's national teams?** Standalone matches use the national squads' women (`WomensSquads`): the men's ratings at
   women's speeds under made-up names. Real teams raise the questions the men's real names do.
4. **International or domestic figures?** The odds aim at the domestic game. Should they aim at international cricket,
   as the men's do, and let weaker sides score less?
5. **Elections into the pyramid.** Spare women's sides stay outside it. Should the bottom regional sides face
   re-election against them, or should the pyramid grow?
