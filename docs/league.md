# Plan: the League

## Goal

Today a match stands alone: two sides, one format, and nothing carried to the next. The user picks England or South
Africa, plays, and starts again.

This plan sets every match inside an alternate history in which county cricket went the way of English football. There's
a pyramid of divisions with promotion and relegation every year, an open cup that any club can enter, big crowds and
sponsors at the top, and wages that fall away as you go down the tiers until the clubs are semi-professional. Players
move between clubs for fees. The user is a club's manager who runs both the cricket and the money, and can be sacked
and hired elsewhere.

It takes in the "Series and seasons" and "Injuries" ideas from `ideas.md`: form and workload carried from match to
match, career statistics, choosing the squad between matches, and injuries.

## Status

All twelve roadmap steps are built and merged: the world, fixtures, season, cup, finances, market, board, pre-history,
career pages and `EconomyReport`. "Known issues" lists what is left, and "The economy report" has the tuned numbers.

## Principles

- **The match engine doesn't change for the league.** A league fixture is an ordinary `Match` (or, between two
  computer sides, the same play without a user). Everything new lives around the match: who plays, where, in front of
  how many, and for how much money.
- **Everything draws from its own generator.** Each career has a seed. The schedule, the cup draws, crowds, the market,
  player development, injuries and the pre-history each get a generator split from it, in a fixed order. Each fixture's
  match is seeded from the career seed and the fixture's id. Nothing draws from the ball calculator's stream.
  `InningsSimulator` itself is left alone, so `InningsSimulatorDeterminismTest` stays unchanged. Each influence
  `FixtureSimulator` adds that the simulator lacks (the toss, real weather, the ground's pitch, injuries) gets its own
  generator, split in a fixed order after the ones the simulator already splits. So a fixture with those influences
  turned off draws exactly as the simulator does.
- **The static database stays read-only.** Clubs and grounds are reference data and go there. Everything that changes
  (squads, money, tables) belongs to a career and is saved in the writable store.
- **The computer plays by the user's rules.** Computer clubs face the same budgets, ground grading, windows and boards.
  The one exception is that they decide by rule rather than by asking.
- **Money drives the game.** The gap between the tiers has to be wide enough that promotion changes a club and
  relegation hurts, but not so wide that the same clubs win forever. An economy report checks this, as
  `CalibrationReport` checks runs.

## The alternate history

The first county matches were played much as they were in reality. The split comes in 1873, when an open challenge cup
for any club in England and Wales starts. In 1890 the leading professional counties break away to form the Cricket
League, as the Football League did in 1888. They play a fixed fixture list with points, not the loose arrangement of
challenge matches.

Limited-overs cricket is invented much earlier than in reality. A one-day, 50-over league match is played alongside the
three-day game from about 1905. A 20-over evening game for the industrial towns follows in the 1930s, under the first
floodlights. So the mixed-format table has a long history of its own.

The League adds divisions as more counties and then the big cities join. The minor counties and the newer city clubs
below it form a semi-professional non-league, as football's did. Three-day matches become four-day matches after the
war.

Every club, ground, player and sponsor name is either geographic or generated. None is a real club or a real brand.

## Clubs

There are 70 clubs:

- **52 county clubs.** One for each historic county.
  - The 39 historic counties of England: Bedfordshire, Berkshire, Buckinghamshire, Cambridgeshire, Cheshire,
    Cornwall, Cumberland, Derbyshire, Devon, Dorset, Durham, Essex, Gloucestershire, Hampshire, Herefordshire,
    Hertfordshire, Huntingdonshire, Kent, Lancashire, Leicestershire, Lincolnshire, Middlesex, Norfolk,
    Northamptonshire, Northumberland, Nottinghamshire, Oxfordshire, Rutland, Shropshire, Somerset, Staffordshire,
    Suffolk, Surrey, Sussex, Warwickshire, Westmorland, Wiltshire, Worcestershire and Yorkshire.
  - The 13 of Wales: Anglesey, Brecknockshire, Caernarfonshire, Cardiganshire, Carmarthenshire, Denbighshire,
    Flintshire, Glamorgan, Merionethshire, Monmouthshire, Montgomeryshire, Pembrokeshire and Radnorshire.
- **18 city clubs**, one in each of the larger cities and three in London: North London, South London, East London,
  Birmingham, Manchester, Liverpool, Leeds, Sheffield, Bristol, Newcastle, Bradford, Nottingham, Leicester, Coventry,
  Hull, Stoke, Plymouth and Cardiff.

A city club shares its catchment with the county around it. That gives the game its derbies: Manchester against
Lancashire, Leeds against Yorkshire, the London clubs against Middlesex and Surrey. The catchment is split between the
two, so a city club takes some of its county's support, and the split moves with success.

North and South are divided by a line from the Wash to Cardigan Bay, along the southern borders of Lincolnshire,
Rutland, Leicestershire, Warwickshire, Worcestershire, Shropshire and Montgomeryshire. That puts 34 clubs in the North
and 36 in the South.

The static database (`clubs.sql`) holds them, and `ClubRepository` loads them:

- `club`: a stable id, name, short name, kind (`COUNTY` or `CITY`), region (`NORTH` or `SOUTH`), catchment population,
  founding year, colours, the county a city club shares its catchment with, and the division it starts in until there's
  a pre-history to say.
- `ground` and `stand`: a name, its starting stands, its pitch leaning (a `PitchType` it tends to) and its boundary
  size. This takes on the "Grounds" idea in `ideas.md`. The ground with club id 0 is the headquarters, for the cup
  final.
- `rivalry`: pairs of clubs and how strong the rivalry is, from geography. A career starts from these, and its seasons
  change them ("Rivalries").

Counties have ids 1 to 52 (England 1 to 39, then Wales 40 to 52), cities 53 to 70, and a career's amateur clubs 1001
upwards.

Stable ids matter. Today `TeamRepository` numbers squads as it loads them, so an id can change between restarts. A
league fixture refers to clubs by id for years, so a club's id must never change.

## The pyramid

| Tier | Competition | Clubs | Status |
|------|-------------|-------|--------|
| 1 | County Championship | 12 | Professional |
| 2 | League Division One | 12 | Professional |
| 3 | League Division Two | 12 | Professional |
| 4 | League Division Three | 12 | Professional |
| 5 | National League North / South | 11 + 11 | Semi-professional |

Promotion and relegation work like this:

- Between the League's divisions, two clubs go up and two go down.
- The champions of each National League region go up to Division Three, and Division Three's bottom two drop into
  whichever region they belong to.
- If that leaves the regions uneven, the club in the bigger region nearest the border moves across. That is how the
  football leagues settle it too.
- Only as many clubs go down as come up, so a division's size never changes.

**Ground grading.** Each tier sets a minimum ground, as a starting point to be tuned (`GroundGrading`):

| Division | Capacity | Floodlights | Pavilion |
|----------|----------|-------------|----------|
| One | 12,000 | Yes | 4 |
| Two | 8,000 | Yes | 3 |
| Three | 5,000 | No | 3 |
| Four | 2,500 | No | 2 |

A club that wins promotion without the ground for the tier above stays down, and the next club up takes its place. This
gives the stadium a purpose beyond the gate. A grading is a `finance.GroundRequirement`, the same type a computer club
builds towards (`GroundGrading.requirementOf`). Which club moves region is the one nearest the border by latitude:
`ClubRepository.northing()` reads the `latitude` column of `clubs.sql`, and gives a generated amateur club a typical
latitude for its region.

Who starts where in the first season comes from the pre-history (see below).

## The multi-format season

Each division plays one table. Every pair of clubs meets three times a season, once in each format:

- a four-day match;
- a 50-over match;
- a T20.

The home side alternates between formats, and from one season to the next: a pair's four-day and T20 matches are at one
ground and their 50-over match at the other, and they swap the next season. Each club's home matches are balanced too,
which comes first when promotion and relegation make the two clash. A twelve-club division plays 33 fixtures a club, 11
of each format.

### Points

| Format | Win | Tie | Draw | No result / abandoned |
|--------|-----|-----|------|-----------------------|
| Four-day | 12 | 6 | 4 | 2 |
| 50 overs | 6 | 3 | — | 3 |
| T20 | 5 | 3 | — | 2 |

A four-day match washed out without a ball bowled pays 2, half a draw, since a played draw is earned. A match
abandoned part-way, once play has started, counts as a draw. Limited-overs matches score as no result, unless the
second innings has gone far enough for a result (20 overs in a 50-over match, 5 in a T20), judged by the DLS-style par
score (see `rain.md`).

Ties in the table are broken by:

1. wins in all formats;
2. if those are level, four-day wins, so the four-day game decides first;
3. head to head: the points the level clubs took off each other;
4. net run rate across the limited-overs matches with a result, if all the clubs still level have one;
5. drawing lots.

The weighting favours the four-day game but has to keep the short formats from being irrelevant. "Points balance"
below explains how this is checked and tuned.

### The calendar

The season runs for 24 weeks from April to September, and the week is its unit. Each week has slots:

- a four-day slot, Monday to Thursday;
- a T20 slot on Friday evening;
- a 50-over slot on Sunday;
- a midweek cup slot in cup weeks, which replaces the four-day match.

The season has room. It needs 11 four-day weeks and 9 cup weeks: two qualifying rounds, four rounds proper, the
quarter-finals, the semi-finals and the final. That's 20 of the 24 weeks. The other four are for reserve days and
rearranged washouts.

A template (`SeasonCalendar`), the same every year, fixes which weeks carry which formats:

| What | Weeks |
|------|-------|
| Four-day | 1, 2, 4, 6, 8, 9, 17, 20–23 |
| T20 | 8–18 |
| 50 overs | 1, 3, 5, 8, 10, 13, 15, 18, 21, 22, 24 |
| Cup, first qualifying round to final | 3, 5, 7, 10, 12, 14, 16, 19, 24 |
| Reserve | 11, 13, 15, 18 |

Weeks 1, 5, 8 and 21 end in holiday weekends (Easter, May Day, Whitsun and August).

The round-robin for each format comes from the circle method. The rounds are shuffled with the schedule's generator,
and home and away are balanced. The rounds with the most derbies are placed in holiday weeks where the format has one.

Non-league clubs' players have day jobs, so their four-day matches straddle the weekend (Friday to Monday), and
their T20s are on Saturday evenings. A four-day match fills the weekend, so the National League has its own weeks:

| What | Weeks |
|------|-------|
| Four-day | 2, 3, 4, 6, 7, 12, 13, 19, 20, 22, 23 |
| T20 | 5, 8–11, 14–18, 21 |
| 50 overs | 1, 5, 8–11, 14, 16, 18, 21, 24 |

### A four-day format

`MatchType` gets `FOUR_DAY`: two innings each, four days of 96 overs, and a follow-on at 150. The Javadoc of
`MatchType` already says how the follow-on scales with the match's length.

The 96 overs a day are deliberate. They're the county game's daily minimum, where a Test's is 90, and four-day sides
need the extra overs to force results. `oversPerDay` is already a parameter of `MatchType`, so it's no special case.

**Declarations.** `DeclarationRule` has a set of thresholds for each length of match (`Thresholds.TEST` and
`Thresholds.FOUR_DAY`). Generated sides score about 300 in a four-day innings, so the big-total thresholds never come
into play, and what mattered was the third-innings chase rate: at the Test's, nine matches in ten had a result.
`FourDayCalibrationTest` plays Division One sides from a generated world and prints the mix (run it with
`-DfourDayMatches=400` for the figures here). Over 400 matches:

| Chase rate (fresh pitch, fall over the match) | Home wins | Away wins | Draws | Declared in innings 1, 2, 3 |
|----|----|----|----|----|
| 4.5, 1.0 (the Test's) | 171 | 165 | 64 (16%) | 32, 39, 114 |
| 5.0, 0.5 (used) | 154 | 143 | 103 (26%) | 32, 39, 94 |

The mean first innings is 300 and a match lasts 3.7 days of play. About a quarter drawn, and three in four decided, is
what county cricket gives; the run isn't a guarantee, only a check that the thresholds are in range.

## The open cup

The Challenge Cup is a knockout of 50-over matches, open to every club.

- About 60 generated amateur town and village clubs enter in two qualifying rounds. The National League clubs join in
  the second.
- Division Three and Two enter in round 1, Division One in round 2 and the County Championship in round 3.
- The draw is open with no seeding, and the first club drawn is at home whatever its tier. So a village drawn first
  hosts a County Championship side.
- A tie, or a match washed out on the day and the reserve day, is settled by a super over or, if even that's
  impossible, a bowl-out.
- The gate is split 50/50 between the clubs, and prize money rises with each round. The final is played at a neutral
  headquarters ground.

With 60 amateur clubs the bracket needs byes in the first round only:

| Round | Joining | Clubs | Ties | Byes | Winner's prize |
|-------|---------|-------|------|------|----------------|
| First qualifying | 60 amateurs | 60 | 18 | 24 | £1,000 |
| Second qualifying | 22 National League | 64 | 32 | | £2,000 |
| First | 24 from Divisions Two and Three | 56 | 28 | | £5,000 |
| Second | 12 from Division One | 40 | 20 | | £10,000 |
| Third | 12 from the County Championship | 32 | 16 | | £20,000 |
| Fourth | | 16 | 8 | | £40,000 |
| Quarter-finals | | 8 | 4 | | £80,000 |
| Semi-finals | | 4 | 2 | | £150,000 |
| Final | | 2 | 1 | | £400,000 (£200,000 to the losers) |

The byes are drawn by lot. The gate of the neutral final is split like any other.

The cup is how a small club makes money and a name. A County Championship club drawn away at a village green plays in front of
the biggest crowd the village has seen, and half the gate goes home with the village.

The amateur clubs are generated for each career and given squads well below the National League's. They exist only for
the cup.

## Players

### Generating them

There are no real players. A seeded generator (`league.world`) makes about 1,600 professional and semi-professional
players and the amateur clubs' squads. Each player has:

- a name, an age and a nationality;
- every attribute the `player` table has now (batting, bowling, fielding and keeping);
- a potential, the ceiling their abilities grow towards.

Strength falls by tier on average, but the spread is wide. A Division Three side has a player or two who would walk into
a County Championship side, which is what the market feeds on.

Names come from lists weighted by region and nationality. A generated name is checked against the generator's list of
names to avoid, so it never matches a famous real player.

### Rosters and squads

A club's roster holds 18 to 28 players. For each match the manager picks a 15–18 player `Squad` from it (the existing
limit stays), and the XI from that.

At most two overseas players play in an XI.

### Carried between matches

- **Form** is no longer drawn fresh for each match. It's a rolling value that moves with each innings and spell, and
  falls back towards zero. `Form.draw` still gives the starting value and the small random part each match.
- **Workload** carries between matches. `Workload` already has a `carried` map. A league keeps its tiredness from one
  match to the next and lets it recover over rest days. This makes quick bowlers worth resting and rotating.
- **Career statistics** are kept per player, for each season, club, competition and format (`CareerRecord`), so they
  add up to a career's figures, a season-by-season record on the player's page, and each season's leading
  run-scorers, wicket-takers and catchers in each competition, which `SeasonReview` keeps with the season's honours.
  Figures from a save made before seasons were kept apart have no season (0): they count to the career, not to any
  season. They're kept for good, so the save writes each entry as a bare array of numbers (`CompactRecords`), which
  costs a long career about 80 KB of compressed snapshot a season.

`league.squad` holds this. Carried load is in overs of a fast bowler's effort and loses about half in five days. It is
handed to a match as each player's starting tiredness (`Workload.of(match, atStart)`). A fixture's day of the week
follows from the calendar's slots (`SeasonDays`).

### Development

Every winter each player's abilities move towards their potential, or away from it with age (`squad.Ageing`):

| | Peak | Points lost a year after it | May retire from | All retired by |
|---|---|---|---|---|
| Quick bowlers | 27 | 0.9 | 31 | 41 |
| Medium pacers | 29 | 0.7 | 32 | 42 |
| Batters | 30 | 0.55 | 33 | 43 |
| Wicketkeepers | 31 | 0.45 | 34 | 43 |
| Spinners | 32 | 0.45 | 34 | 44 |

- A player's batting and bowling each decline at their own rate. When they retire follows their bowling if it trails
  their batting by no more than 10 points, so an all-rounder needs no rule of their own.
- Matches played, the club's facilities, its coaches (see "Coaches") and professional status all speed up growth.
  Semi-professionals train less and grow more slowly.
- The chance of retiring rises each year, and is higher for the weak and for those no club has under contract.
- A player of any age who goes without a club drifts out of the game: nobody after one season, a rising chance from
  the second (the weak sooner than the good), and everybody by the fourth. `Squads.unsigned` counts the seasons. Without
  this the youngsters clubs let go piled up until they were old enough to retire.

The user is told of their players' retirements and of veterans who've faded, the season review lists the
retirements, and a player's page says where they are in their career. Academies, emergency signings and stopgaps keep
every club able to field a side.

Older players retire, and each club brings youngsters through its academy.

### Academies

Each club has an academy (`squad.Academy`, kept in `Squads.academy`): the youngsters it is bringing through, who aren't
in its squad, can't play for it and aren't paid, as the club's youth spending keeps them. They aren't in the market
either, so no other club can sign them.

- **Intake.** Every winter the academy takes two youngsters aged 16 or 17, one more at £50,000 of youth spending and
  another at £150,000, and one more for a catchment of a million (`YouthIntake.intake`). Their potential rises with
  youth spending and catchment as the old first-team intake's did. An academy holds at most twelve.
  `YoungPlayers.forCareer` gives `YouthIntake` its `YoungPlayerGenerator`: it draws the role, nationality and name as
  for any generated player, aims the ability at the prospect's, and sets the potential to the prospect's.
- **Growth.** Each winter the youngsters grow as `Development.winter` grows a player, as if a year in the academy had
  been so many appearances: half a season's at the division's standard spending, a full season's at double it. What
  counts is the club's youth spending for two thirds and its coaching for a third, against their standards
  (`Academies.backing`), so spending on youth brings both more and better youngsters and brings them on faster. The
  pavilion counts as it does for the first team, and the National League's academies train part-time.
- **Leaving.** A youngster still in the academy in the winter they turn 20 leaves it. A computer club promotes them if
  their potential is within five points of its division's typical player, and otherwise lets them go; it also promotes,
  at any age, one already better than its eleventh-best player. The user decides for their own: those they haven't
  promoted by the winter are let go, and the news says so. Those let go are free agents, whom anyone may sign.
- **Promotion.** A promoted youngster signs a youth contract: three seasons at 30% of the division's average wage,
  full-time in the League (`MarketBook.promote`, a `PROMOTION` deal). A full roster is the only bar; neither the budget
  nor an embargo stops a club bringing up its own. The academy remembers whose graduate they are for as long as they're
  in the game (`Academy.graduates`), and one of the club's own feels its derbies as if they'd been there two seasons
  more (`Temperament.loyalty`).
- **Filling gaps.** A club short of a legal roster brings up its academy's best (a keeper first if it has none) before
  it signs anyone (`Stopgaps.academy`), then the free agents at its level, and only then a stopgap. This is what keeps
  every club able to field a side, which the old intake did by going straight into the squad.

The user's academy has its own page (`/career/academy`, from the squad page): each youngster's role, age, ability and
potential, those in their last year marked, and buttons to promote one or let them go. A youngster let go is a free
agent, and costs nothing as they have no contract.

A new career's academies are founded with it, as if they had been running for years: twice a winter's intake, of every
age from 16 to 19, those who have been there longer the further on. A career saved before there were academies has
its founded in its next winter. Intakes draw from the youth generator as before, and growth from another of the same
purpose, so neither touches anything else's draws.

### Coaches

A club employs three named coaches: a head coach, a batting coach and a bowling coach. Better ones help players reach
their potential sooner and keep them in better form. Coaching was a staff cost with nothing to buy; now what it pays
for is the coaches.

**Who they are** (`Coach`, `CoachContract` in `model.league`):

- A name, an age, a role (`CoachRole`: head, batting or bowling) and a skill from 1 to 100. They're generated with
  the career, from their own generator (`Purpose.COACHES`), and their names are checked against the players' and the
  groundspeople's.
- Skill rises a little each winter until about 50, then falls, and they retire in their sixties. A few newcomers of
  each role join the pool each winter.

**What they cost.** A coach's wage follows their skill against what's usual at the club's level, as a groundsperson's
does (`CoachMarket.demand`): the role's share of the division's standard coaching spending, scaled by the square of
their skill against the usual skill. The head coach's share is 3/7 and the other two 2/7 each, so a club whose three
coaches are of the usual skill pays the standard coaching line, as every club did before. The coaching line of the
staff budget (`StaffBudget.coaching`) is kept equal to the coaches' wages, so the ledger, the forecast and anything
else that reads the line still see what the club spends; the user no longer sets it as a figure, but by whom they
hire.

**What they do.** Each role is judged by its coach's skill against the usual skill at the club's level
(`Coaching`), so a club with the usual coaches develops and plays exactly as before, at every level. Ten points of
skill above the usual are worth:

- **Development.** The batting coach speeds batting growth towards potential by 6%, the bowling coach bowling's, and
  the head coach fielding's and keeping's (`Development.winter`), up to 30% either way. Only growth is scaled: decline
  with age isn't, and the winter's luck is drawn as before, so the same numbers are drawn whatever the coaching.
  A player is coached by the club he was with when the season ended, judged against the division it played in.
- **Form.** The head coach adds 0.3 of a rating point to the form each player of the club brings to a match
  (`PlayerCondition.matchForm`), up to 1.5 either way. The lift is added before the form is rounded, so with the usual
  head coach nothing changes.

A club without a coach in a role (only possible briefly, as vacancies are filled at once) counts as having one of
the usual skill.

**Hiring.** Staff aren't bound by the transfer windows, so the user can hire from the pool on the staff page in any
week (`CoachService`, `/career/staff/coach`), which shows each role's coach and what each free one would do at the
club's level. The coaching line there can't be typed over: it shows what the coaches cost.
A hire that takes the staff's cost past what the board allows is refused, as setting the lines would be, unless it
costs less than before. The new coach replaces the one in that role, who joins the pool and is paid half their remaining wages
(`MarketRules.SEVERANCE_SHARE`), as a groundsperson is. A coach turns down a wage below their demand.

**The computer keeps the standard.** Its clubs hire the best coach whose demand is no more than the usual wage for
the role (that is, of no more than the usual skill), and the cheapest if none is that cheap. When a contract ends it
renews the coach if their skill is still within 10 of the usual for its division, and otherwise lets them go and hires
another. So promotion or a coach's decline is put right within a few seasons, and the computer's coaching spending
stays near the standard.

`league.coaches` holds the rules (`Coaches`, `CoachMarket`, `Coaching`), and `CoachingStaff` joins them to the
career: founding, the winter (after the groundspeople's), hiring, and keeping the coaching line equal to the wages.

**Saving.** The coaches (pool and contracts) are saved with the career. A career saved before there were coaches
gets them when it loads, as a new one does, and its coaching line becomes their wages.

### Stopgaps

A club that can't field a legal roster (eighteen players, a wicketkeeper and nine home players) signs whoever it
needs, whatever its budget: before the season, in the weeks of the season, and when contracts run out. It used to sign
the best free agent up to a little above its division's typical player, and failing that whoever was left. The free
agents left by then are mostly those nobody wanted, so a county side whose contracts all ran out filled its dressing
room with club cricketers, no better than a National League side's would have been.

Now a club won't go further for a free agent than it would to fill a gap in the market: eight points below its
division's typical player. If nobody that good is free, it signs a stopgap instead, a player made for it
(`market.Stopgaps`, made by `YoungPlayers.stopgap` through `career.Newcomers`). A stopgap is aged 26 to 32, a home
player of the club's region, a keeper if that's what's missing, and has no more to come. Their ability is the club's
floor, moved by its following: half a point for every five points of popularity above or below the ordinary, so the
best-supported club gets players about five points better than the least, and a little luck either side. They sign
for the rest of the season at the wage they ask, as any emergency signing does.

So the better a club, by its division first and its following second, the better the players it falls back on, but
always below its typical player: letting a squad go and leaning on stopgaps never builds a better side than the market
would. A stopgap's contract runs out with the season, and if nobody renews it they drift out of the game as any other
free agent does.

Stopgaps draw from a generator of their own (`Purpose.STOPGAPS`), one for each time in a week that clubs make up their
numbers, and are only drawn when a club needs one.

### Injuries

Injuries are rare. They are more likely for a tired quick bowler (the carried workload) and for an older player.

- **During a match.** An injured player bats if they can but doesn't bowl again, which leaves the side a bowler short.
  `FixtureSetup.injuries` (`Injuries.ON` or `OFF`) switches it on: after each over the bowler may be hurt, by
  `Injuries.injuredBowling` with how tired they are at that point of the match, drawing from the fixture's own injury
  generator only. A side is never left with fewer than six fit bowlers, so that it can finish an innings.
  `PlayedFixture.injured` holds their ids, and `Injuries.afterFixture` takes that set so that they're out for a spell
  like anyone hurt after the match, without being drawn for again.
- **Between matches.** An injury lasts some weeks. A club's medical spending shortens it.
- **Carried tiredness.** After a fixture each bowler carries its effort into the next (`AfterFixture`), and it wears
  off day by day (`PlayerCondition.restedTo`). A club's medical spending, against its division's standard
  (`StaffBudget.medicalShare`), scales what a match leaves: 20% less at twice the standard, 20% more with nothing
  (`AfterFixture.loadKept`). Physios and fitness staff can't make a spell less tiring on the day, which is the engine's
  (`Workload`), so nothing in a match changes and the simulator plays as before. At the standard the factor is exactly
  1, so a club spending it carries tiredness as every club did before; amateur clubs have no budget and count as the
  standard. Less carried tiredness means a fresher attack and a lower injury risk at the next fixture.

The risk isn't hidden. The squad page shows each bowler's tiredness and an injury-risk rating from it, so resting a
quick is a choice the user can see the price of.

The computer picks a keeper, five bowlers with a spinner among them, then the best batters, marking down tired
bowlers. Only if it can't otherwise field an XI does it call on part-timers who couldn't make it and then, in the last
resort, injured players.

Injuries draw from their own generator. With injuries off (as the simulator's neutral mode has them), nothing is drawn.

## Professional and semi-professional

League clubs give their players full-time contracts.

National League players are part-time:

- Their wages are far lower, but some aren't free for every fixture: a weekday of a four-day match, or a midweek cup
  tie.
- Each part-timer has an availability that the manager sees when picking the side.
- They train less, so they develop more slowly.

A club promoted into the League must put a minimum number of its players on full-time contracts, and its wage bill
jumps. A good non-league side has to plan for promotion before it wins it.

A club relegated from the County Championship gets parachute payments for two seasons.

The money model is in `league.finance`. `FinanceEngine` settles a week at a time. A year is 52 weeks, the season's 24
first, and every annual sum (wages, staff, central money, sponsorship, upkeep) is paid in weekly parts, so a club has
money coming in through the off-season. `TierEconomics` holds the figures that depend on the division, tuned so that
a club of typical popularity at each level pays its way, and its crowds decide whether it does better. A club can't pay its wages once it's further overdrawn than its
level allows. It's then in administration until it's back in the black, and loses the points again only if it later
falls back in. Going under in the off-season costs the next season's points.

## Finances

Each club has a bank balance and a weekly ledger. The user's club keeps two seasons of ledger lines in full and a
total by category for every season before them. A club with a women's side keeps both sides' money in its one ledger,
and each line says whose it was (`LedgerEntry.side`): the women's gates, concessions, travel, wages, central money,
sponsors, prizes and fees are theirs, and the club's own costs, its staff and its ground, are counted as the men's. A
line saved before the sides were told apart reads as the men's.

Wages and staff are paid all year but gates only come in during the season, so the finances page forecasts the balance
after the winter too. The season's merit payments and sponsors' bonuses are banked before the winter's bills.

A building loan costs 12% a year (loans in older saves keep the 7% they were agreed at). Its interest goes on the
ledger apart from the repayment.

**Income:**

- Gates: attendance × ticket price, for every day played.
- Memberships, sold before the season.
- Central money from the League's broadcasting deal. It is shared by division, with merit payments by finishing
  position that are steeply in the County Championship's favour. Division One's share is above the County Championship's, to keep it viable on
  smaller crowds (see `TierEconomics`).
- Sponsorship (see below).
- Hospitality, and what spectators spend on food and drink and in the club shop (see "Matchday concessions").
- Cup prize money and the club's share of cup gates.
- Transfer and loan fees received.

**Costs:**

- Player wages.
- Staff: coaching (the coaches' wages), medical and youth.
- Ground upkeep, which grows with capacity.
- Travel.
- Loan repayments.
- Transfer and loan fees paid.

**Wages fall steeply by tier.** As a starting point, to be tuned:

| Tier | Average player wage a year |
|------|---------------------------|
| County Championship | £400,000 |
| Division One | £150,000 |
| Division Two | £70,000 |
| Division Three | £40,000 |
| National League | £8,000 (part-time) |

**Debt has consequences.** A club that can't meet its wages goes into administration. It gets:

- a points deduction of 12, one four-day win, so that it hurts without settling the season alone;
- a transfer embargo;
- a forced sale of its most valuable players.

## Matchday concessions

A spectator spends money inside the ground as well as at the gate, and `finance.Concessions` reckons it per head, after
what it costs the club to sell. It goes on the ledger in two lines, food and drink and the programmes and the club shop,
so a full ground is worth more than its gate and a popular club more than its crowd:

| Division | Food and drink | Programmes and the shop |
|----------|---------------|-------------------------|
| County Championship | £5.00 | £2.00 |
| Division One | £4.00 | £1.50 |
| Division Two | £3.00 | £1.00 |
| Division Three | £2.50 | £0.80 |
| National League | £1.50 | £0.40 |

These are a one-day match's on a cloudy day. Food and drink sell 30% more at a T20, an evening out with a bar, and 20%
less on a day of four-day cricket, whose quieter crowd brings sandwiches; 15% more in the sun and 15% less under an
overcast sky. The shop sells 20% more at a T20, with children and casual fans to sell a shirt to, and 40% less on a day
of four-day cricket, and it follows the club's popularity factor, since a popular club's supporters buy its shirt.

Sponsors can add to them. A brewery, cider maker, food maker or dairy among the club's sponsors, in any slot, sells its
own at the ground, and food and drink sell 20% more. A sportswear maker supplying the kit stocks the shop with replica
shirts, and it sells 30% more. The sponsors page says which offers would do this, so a user can take a smaller fee from
a brewery and make it up at the bar. A sponsor's trade comes from its name (`SponsorProfile`), so nothing is saved for
it and nothing is drawn.

The shop's figures are for a club of typical popularity, and scale with the popularity factor over its typical 1.3.

Concessions used to be a flat £2 a head of food and drink at every level. When they were raised, central money was cut
(the County Championship's from £1.4m to £0.6m, Division One's from £1.7m to £1.1m, Two's from £1.0m to £0.92m,
Three's from £0.85m to £0.82m), so that more of a club's money follows its crowds and less is shared out alike. A club of
typical popularity still runs a surplus at every level, as clubs did before, but an unloved County Championship club
now loses money where a popular one makes it (`FinanceSerialisationTest`).

## Crowds

A match's attendance is:

- the club's share of its catchment;
- times its popularity;
- times a division multiplier;
- times a format multiplier (a T20 draws the most, then a 50-over match, then a day of four-day cricket);
- for a four-day match, thinning day by day from a fuller first day, and on a last day with no result to be had,
  thinner still, so each day has its own crowd (the fixtures page shows them all);
- raised for a derby or a rival, and by the opponent's own pull;
- adjusted for the day of the week and the weather forecast;
- adjusted for the ticket price for that format: each of those interested pays it with a probability that falls as it
  rises against what a club at its level usually charges (a day of four-day cricket usually costs three quarters of a
  limited-overs ticket);
- capped at the ground's capacity.

The probability is a logistic curve (`AttendanceModel.buyingChance`), 35% at the going price, where the crowd is
what the rest of the list gives. Its slope is chosen so that a ground with seats to spare takes most at the going price,
while a following bigger than its ground takes most by charging more. The ticket page shows each price's chance of a
sale and of a sell-out, and suggests the price that takes most, concessions included. Since a spectator spends several
pounds inside, a club with seats to spare does best a little under the going price: a full ground pays.

The weather comes from the existing `WeatherForecast` and `RainForecast`. A washed-out day takes the gate with it.

Popularity follows results with a lag. It rises with promotion, cup runs and stars, and falls slowly with relegation.
Winning a division or the cup lifts it by 6 more at the season's end, beyond the results that won it, on top of any
promotion's 10: a champion promoted from below gains 16 (the pre-history doesn't give this lift).

A founded world's following starts where an established club's sits. The pre-history has no players, so its popularity
comes from results and cup runs alone and leaves a club about 20 points below where the career's weekly following takes
it within a season (in one seed, divisions' means of 53 to 63 at founding against 74 to 83 two seasons on). So founding
(`CareerEngine.withStarsFollowing`, `Popularity.established`) adds what the club's own generated stars bring, 3 for each up to five, as the weekly
following does, and a settling lift of 7 for the rest: the weekly following rises faster than it falls, and cup ties
and honours lift it, where the pre-history moves a club once a season on its whole season's results. The 7 is measured:
with it, each division's mean popularity at founding is within about two points of its mean a season and two seasons on,
and its spread, which comes from the history, is kept. Before, a career's first season took noticeably less at the
gate, and its boards budgeted for less, than the seasons after it.

A crowd follows popularity exponentially (`Popularity.factor`): `1.3 * e^(1.75 * (score - 75) / 50)`, which doubles
in about 20 points. Results, cup runs and stars keep an established club's popularity at about 75 rather than 50, so the
curve is anchored there, at the 1.3 that the old factor gave it, and a typical club draws and earns what it did. Above
it, a club of 90 draws 2.2 and one of 100 3.1; below it, one of 60 draws 0.8 and an ordinary following of 50 0.5. The
factor used to be in proportion, from 0.4 to 1.6, so that within a division, whose clubs' popularity runs from the low
70s in its bottom third to the high 80s in its top, the most popular drew only 15% more than the least and couldn't
fill a bigger ground. Now they draw about 70% more, fill their grounds, charge more and sell more besides, and their
sponsors pay the square of it.

`AttendanceModel` is given each day's crowd as a `MatchDay`. A catchment counts less than in proportion to its size,
so small counties still draw and the biggest can't fill several grounds. `Catchments` shares a county with its city
clubs by their relative popularity, and the county always keeps a quarter of its people.

## Rivalries

A career's rivalries start from geography, the static data's `rivalry` table, and its seasons build them up or let them
cool. Clubs that race each other for a title, promotion or survival, finish their meetings narrowly or meet late in the
cup come to mind each other, wherever they are; neighbours who end up far apart in the pyramid mind each other less,
though never by less than half of what geography gave them.

**What changes them.** `league.competition.Rivalries` is the rule, applied at the end of each season by `Rollover`:

- each pair's heat keeps three quarters of itself, so a rivalry built in one race fades over a few seasons;
- clubs within two places of each other in a division's top three or bottom three (a race) gain 1.5, so a race kept up
  every season settles at six points, a strong rivalry by itself;
- a league meeting won by the side batting last with two wickets or fewer in hand, or by the other within 15 runs (30
  in four-day cricket), or tied, gains 0.5;
- a cup tie gains 0.4, and a semi-final or final 1.0;
- geographic rivals two or more tiers apart next season lose 0.5, down to half their geographic strength.

A rivalry's strength is geography's plus its heat, rounded and kept between 0 and 10. Only the heat is saved, on the
career's `Competition`, so a career saved before rivalries changed reads as geography alone. Only the pyramid's clubs
keep heat: the cup's amateurs make no lasting rivals. The user is told when their club gains a rival of strength 3 or
more, or loses one.

**What they change.** `Clubs.rivalry` gives the strength now, which everything that counted the static rivalries uses
instead: the crowd's demand (`MatchDay.rivalry`, unchanged in `AttendanceModel`), the visitors' share of the crowd in
3D, and the scheduler's putting derbies on holiday weekends. The pre-history still plays with geography's, as there's
no career yet to have changed it.

**Pressure.** A derby weighs on the players in it, most on those who have been at their club longest and are the
sort to feel it. `league.squad.Temperament` works it out for each player in both XIs when `Matchmaking` sets a
fixture up:

- loyalty is a quarter for a newcomer, and 0.15 more for each season they've played for the club (from their
  `CareerRecord`), so five seasons make them feel it fully. One who came through the club's own academy
  (`Academy.homeGrown`) starts as if they'd been there two seasons already;
- susceptibility, from 0 to 1, is half their nature and half their age. Their nature is drawn from a generator
  seeded by their id alone, the same every time and never saved, and their age counts from 20 (most) to 34 (least).
  A batter's composure (`league.world.FinerAttributes`, see `player-attributes.md`) is derived from the same nature,
  so the player who feels a derby is the one who feels a run of dot balls;
- nerves are a fifth, times the rivalry's strength out of 10, times loyalty, times susceptibility, so the fiercest
  derby on the most loyal and most susceptible player makes them a fifth likelier to get out.

A batter's nerves join `Pressure` (`Pressure.nerves`), multiplying the chance of a wicket by one plus them, and a
bowler's cost ten rating points for each whole of them (`PlayerMind.bowlingRatingLost`), so two at most. They're held
by `PlayerMind` from the start of the match to its end, carried by `FixtureSetup.nerves` for a simulated fixture and
`MatchFitness.nerves` (saved with the match, format 16) for the user's. Nothing is drawn for them, and a match that
isn't a derby has none, so it's decided exactly as before.

**On the pages.** A club's page lists its rivals, fiercest first, in words (neighbours up to 3, rivals up to 6,
fierce rivals up to 8, bitter rivals beyond). A fixture between clubs whose rivalry is above 3 is a derby
(`Rivalries.derby`), flagged on the fixtures and cup pages, and the team sheet for one says so and names the three of
the user's players who will feel it most.

## Sponsorship

A club sells sponsorship in slots:

- the main shirt sponsor;
- the T20 shirt;
- the kit supplier;
- the ground's name;
- each stand's name;
- boundary boards.

Offers arrive in the off-season and whenever a slot falls vacant. Each offer has:

- a length and an annual fee;
- a bonus for promotion or a trophy;
- a cut for relegation;
- sometimes a release clause.

A slot's value rises with the division, popularity, broadcast exposure and cup runs. It follows the square of the
popularity factor above, so a popular club's sponsors pay several times what an unloved one's do. Sponsor names are generated, never
real brands.

Relegation is judged against the division the club signed the deal in. The fee is cut once for each division the
club is below it, and restored when it climbs back, so going up and straight down again costs nothing. A release clause
lets the sponsor walk away from a club relegated below that division, and it always does.

## Prize money

At a season's end every club gets a merit payment for each place it finished above bottom. The champions of a division
get a prize too, and so does each promoted club (`finance.PrizeMoney`):

| Division | Per place | Champions | Promotion |
|----------|-----------|-----------|-----------|
| County Championship | £100,000 | £500,000 | — |
| Division One | £20,000 | £150,000 | £100,000 |
| Division Two | £8,000 | £75,000 | £50,000 |
| Division Three | £4,000 | £50,000 | £30,000 |
| National League | £1,000 | £20,000 | £15,000 |

The cup pays for each tie won (see "The open cup"). The tables and cup pages list the sums, the news says what the
user's club has won, and the season review totals it.

## The stadium

A ground is a set of parts:

- Stands, each with a capacity, a cost per seat and weeks to build.
- Floodlights, which allow day-night T20s and bigger crowds, and are needed for ground grading from Division One up.
- Hospitality boxes.
- The pavilion, whose standard ground grading also checks.

Building happens in the off-season, or during the season with the stand closed. It's paid for from cash or with a loan
whose repayments go on the ledger. A club whose crowds keep hitting capacity is losing money every week, and a club that
builds too soon can't pay for it.

Building is paid for when it starts. A stand being extended is closed until the work is done, and a new stand closes
nothing. A computer club builds one thing at a time: first what ground grading asks, then more seats if its crowds
keep filling the ground. A computer club with a surplus (see "Spending a surplus") improves its ground besides.

The builders work through the winter too: the 28 weeks between one season's last week and the next one's first count
towards a project, after the season's ground grading has been judged.

## Transfers, contracts and loans

**Windows.** There's a long pre-season window (the off-season, week 0) and a short one mid-season (weeks 12 and
13).

**Valuation.** A player's value comes from:

- ability and potential;
- age;
- the time left on their contract;
- the selling club's tier, since a County Championship club sells dear.

**A transfer has two stages:**

1. The clubs agree a fee: a bid, which the seller accepts, counters or rejects.
2. The player agrees personal terms: wage and length.

**Wages.** What a player asks is the division's average wage, more for a better player and less for the young and the old.
Every ten points of ability double it, up to five points above the division's typical player; past them each point adds
more than the last, twice as much ten points further on (`PlayerValuation.wage`), so the best players cost far more than the
merely good: a player twenty points above the typical asks about eight times the average, where he asked under four
before "Steeper wages for the best". Past six times the average, ability adds less and less, towards a limit of sixteen
that nobody reaches, and each player asks up to 15% more or less than the going rate. So the best don't all ask one
figure. A player good enough for a higher division asks no more than it would pay him (`MarketBook.goingRate`), since
the curve is measured against each division's typical player: a lower division's best would otherwise ask more of his
club than a division where he's ordinary would pay.
A player under contract asks at least what he's paid now to move within his division or up (`MarketBook.demand`),
since nobody moves sideways for a pay cut: a club that pays above the going rate keeps its players from those that don't.

**Haggling.** A player signs for a little less than they ask, down to somewhere between 88% and 98% of it, which they
don't say. An older player gives up wages for a longer contract, and a young one wants more to be tied down longer. To
an offer under that they come down a little (to 95%), but after three too-low offers in a week they stop haggling, and take
nothing under the full figure until the next. Computer clubs don't haggle. Both traits come from the player's own
generator, seeded by who they are, so nothing is saved for them.

A player may refuse to drop a division or to go part-time. They refuse if they're well above the typical ability of the
division they'd join, by less of a margin the younger they are. The answer depends only on the facts, so asking again
doesn't change it.

**Typical ability** is measured from the contracted players in each tier, and wages and values are set against it, so
they stay level however strong the generated players are.

**Free agents.** A player whose contract runs out is free to sign anywhere, with no fee, in any week. A career starts with
two squads' worth of them, one of about Division One's standard and one of Division Three's, since every club's players
are under contract.

**Releases.** A club can release a player at any time, unless he's out on loan or the roster can't spare him, and pays
him severance: half the wages still to come under his contract (`MarketRules.SEVERANCE_SHARE`). Those are the rest of
the money year's weeks (a week's business comes before its wages, so releasing in week 13 owes weeks 13 to 52) and
every later season's up to the one the contract runs to, so a release costs less as the contract runs down and is
always cheaper than keeping him. It goes on the ledger as `SEVERANCE` in the week of the release, and the news says what
it cost. A club that can't pay it from its cash can't release him. The squad's player page shows the cost by the
button. A computer club trimming its wage bill only releases a player nobody will buy when the severance is at most
half its cash, and a club in administration's forced sale releases with no severance, since it has nothing to pay it
with.

**Loans** happen in the windows.

- A loan has a length (some weeks, or to the end of the season), a share of the wage, an optional fee and a recall
  clause.
- A loaned player is registered with the borrowing club, counts in its roster and towards its overseas limit, and
  can be picked for its squad, except against their parent club.
- A club has a cap of four on the loans it takes in. A recall can be made from the week after the loan.
- The usual loan sends a young player down to a semi-professional club, where match time speeds their development.
- **In the books.** `MarketAccounts.apply` fills a club's `WeekAccounts` from the market: the contracts it holds (a
  lent-out player's at the full wage), what it could be made to sell, and as cash lines the week's transfer and loan
  fees (forced sales are ordinary transfers, so the seller's proceeds are `TRANSFER_FEE_IN`) and the borrower's wage
  share for each loan running that week: `LOAN_WAGE_OUT` for the borrower and `LOAN_WAGE_IN` for the parent, so the
  two clubs' wages add up to `MarketBook.wageBill`. Loans don't run in the off-season weeks.

**Roster limits.** A club's own players, less those lent out, never fall below 18 through business, and its own plus
those borrowed never exceed 28. So no loan ending or recall can break a roster. A club must also keep a wicketkeeper
and nine home players. A computer club left short when contracts run out signs free agents whatever its budget.

A promoted club needs 15 full-time contracts.

**Computer clubs:**

- buy for need (a keeper, a spinner, a quick) within their budget;
- pay above what a player asks when they have money to spare (`ComputerMarket.premium`): as far over the going rate
  as it takes for their squad, at those wages, to cost 80% of the board's budget, and at most 2.5 times (1.5 before
  "Spending a surplus"). The premium is on the going rate, not on what the player is paid now, or a player passed
  between rich clubs would cost more each time.
  Signings, renewals and the full-time contracts of a promoted club are all paid it;
- sign for an upgrade when someone is clearly better than their weakest regular: six points better for a club paying
  the going rate, and down to three for one whose premium is 1.5 or more (`ComputerMarket.upgradeMargin`), so a rich
  club spends its money on better players and not only on paying the same ones more;
- sign a free agent only to fill a role they're short of or, in the mid-season window, for someone better than their
  weakest regular, and at most one a round. The pre-season window's business is done before the user sees the market,
  so before the season a computer club signs free agents only for a gap, and the user has the first look at the
  players whose contracts have just run out;
- sell when they're over budget or are offered well above value;
- loan out their surplus young players.

## The manager's career

The user is a secretary-manager, in charge of both the cricket and the money.

### The board

Each pre-season the board sets:

- a target finish, from where the club's wage bill ranks in its division;
- a cup target;
- a wage budget.

The wage budget comes from the club's expected income and bank balance, with a floor. The gates and concessions in
that income are what the club's following should bring to its home days (`finance.HomeTakings`), at its prices and
capped by its ground, of which the board counts 60% to allow for weather and a poor run. They used to be a fixed share
of the seats, so a big ground earned a big budget whether or not anyone came, and a popular club no more than an
unpopular one with the same ground.

The manager can ask the board for more (`WageRequest`), once before the mid-season window and once after. A board that
is at least fairly happy with them (40 or more) and isn't in debt raises the budget by 5%, 10% or 15% the more
confident it is, though by no more than half the bank balance, and asks for a finish one place higher. The next
pre-season's budget is worked out afresh. Computer boards don't raise theirs.

Board confidence moves through the season with results against the target, the balance sheet and the crowds. It runs from
0 to 100, starts at 60, and below 20 the manager is sacked, though not on results before eight league matches.

### Moving between clubs

Computer clubs have named managers, who are sacked too, so there are vacancies through the season. A sacked or
restless manager:

- sees the vacancies;
- applies, once for each vacancy, or is approached;
- gets offers that depend on their reputation, which grows with promotions, trophies and over-achievement.

A club can also headhunt a computer manager who is in work, as the user can be offered jobs. When a vacancy has been
open long enough to fill (three weeks), the club approaches the most reputable computer manager at a club in a lower
division who:

- has had their eight matches in post (`Board.GRACE_MATCHES`), so has been judged there;
- has a board happier than a new manager's (confidence 65 or more), so is doing well;
- stands at least five points of reputation above both what the job wants and the best manager out of work.

The club approaches only if its bank balance covers the compensation it owes the club it takes them from, which is
worth more the higher that club plays (£100,000 from the County Championship, £60,000, £40,000, £25,000, and £10,000 from the
National League; `JobMarket.compensation`). Each vacancy makes one approach, and the manager takes it half the time,
drawn from a generator of its own (`Purpose.HEADHUNTING`, the week's), so a week with no approach draws from the
boards' generator just as before. Turned down, the club appoints as it always did. Taken, the manager starts afresh at
the new club (its board's confidence at 60 and their grace period counting again, so they can't be taken again at
once), the compensation goes through both ledgers (`MANAGER_COMPENSATION_IN` and `_OUT`), the news says who went where
and for how much, and their old job falls vacant, which the user may be offered as with any vacancy. The user is never
headhunted this way: they get offers instead. A job left behind can itself headhunt from further down three weeks
later, so a good manager's move can ripple down the pyramid. In one seeded run of five seasons (`Worlds.QUICK`) there
were none in the first season and one to three a season after, and sackings were as without headhunting (48 against
49 in all).

The user may resign and take another job. A career continues through any number of clubs.

### Starting a career

The user either:

- picks any club; or
- starts as an unknown manager with a National League club, and works up.

## The computer clubs

Computer clubs decide by rule:

- **Team selection.** By `RulebookCaptain`, plus rotation of tired bowlers by workload.
- **Ticket prices.** One for each format, set each pre-season to what a typical day of it is expected to take most
  at, between 0.7 and 2 times the division's usual price.
- **Sponsorship.** Take the best offer.
- **Stadium.** Build when crowds keep hitting capacity and the cash or credit is there, and improve the ground with a
  surplus.
- **Staff.** The division's standard, raised with a surplus.
- **Dividends.** The owners take half of what is in the bank beyond two seasons' wages each year (see "Owners'
  dividends").
- **The market.** As above.

## Pre-history

When a career starts (each career gets its own history), a fast model plays out the League's history from 1890 to
the present, about 135 seasons. It doesn't play ball by ball. It draws each result from the two sides' strengths and
the format, with odds of a win, a draw and a tie calibrated against `FixtureSimulator`'s results.

The pre-history follows the alternate history's own timeline:

- the League starts with one division and adds divisions;
- city clubs join in their founding years;
- the non-league forms;
- the 50-over game and then the T20 join the table, so the points have changed through time;
- three-day matches become four-day matches.

It produces:

- the honours lists: League champions, cup winners, promotions and relegations;
- each club's reputation and popularity;
- where each club starts;
- each ground's size;
- starting cash and debt;
- records, and fictional great players of the past for them.

It draws from its own generator, split from the career's, so the same career seed always gives the same history.
It's about 150,000 results, which the fast model draws in moments. It invents no clubs, so club ids stay stable. The
past greats it invents are generated players, checked against the same list of names to avoid.

### How the pre-history is built

`league.history.PreHistory.play(clubs, rivalries, grounds, careerSeed)` returns an immutable `History` that saves as
JSON. A second overload takes names for the past greats to avoid, such as the career's own players'. It runs on one
thread with generators split from the seed in a fixed order, so the same seed always gives the same history, and plays
all 137 seasons (1890 to 2026) in about 0.1 to 0.3 seconds.

- **Timeline.** Ten clubs in one division in 1890 and twelve from 1892; a second division in 1902; the 50-over match in
  1905; a third division in 1920; the National League in 1925; the T20 in 1935; and in 1946 a fourth division and four
  days instead of three. The points are worth different amounts in each era until `PointsSystem.STANDARD` from 1976,
  and a promoted club's ground is asked about only from 1946 (its size) and 1970 (the full grading). City clubs exist
  only from their founding year.
- **Results.** A club has a strength on the scale of `Standard.strength`, which settles at a mix of its division's and
  what its catchment supports, moves with its results and now and then jumps. `ResultOdds` draws each result from the
  two strengths and the format. A rivalry makes a derby closer.
- **Rules.** `LeagueTable` orders each division, `PromotionRelegation` moves the clubs (the caller can give the
  northing that picks the border club, `ClubRepository.northing()`), and `CupDraw` draws the cup, which starts at the
  round the entrants fit. Before 1946 there's no fourth division to take clubs from the National League, so the bottom
  club of the lowest division is voted out for the best club of its region outside, and the League only ever elects
  clubs that leave eleven in each National League region.
- **Output.** `History` holds each season's tables, cup winner and runner-up, moves, points and days; every club's
  starting division, reputation, popularity, cash, debt and honours; its ground, grown by the history and meeting the
  grading of its division; about 150 past greats (negative player ids, generated by `PlayerGenerator`); and club records.

**Calibration.** `PreHistoryCalibrationTest` plays generated sides (eleven players each, strength 55 on average, a
different pair every fixture) against each other with `FixtureSimulator.playAll`, and checks `ResultOdds` against them.
With 160 fixtures of each format and gap (a gap is how far the home side's strength is above the away side's), played
at the home side's ground, what the simulator gave (and what `ResultOdds` says):

| Format | Gap | Home win | Away win | Draw | Tie | No result |
|--------|-----|----------|----------|------|-----|-----------|
| Four-day | 0 | .33 (.31) | .31 (.27) | .36 (.41) | 0 (.003) | 0 (.01) |
| Four-day | 8 | .52 (.51) | .18 (.14) | .31 (.34) | 0 (.003) | 0 (.01) |
| Four-day | 16 | .69 (.66) | .09 (.06) | .23 (.28) | 0 (.003) | 0 (.01) |
| 50 overs | 0 | .51 (.50) | .42 (.44) | | .020 (.007) | .05 (.05) |
| 50 overs | 8 | .65 (.69) | .29 (.25) | | .006 (.007) | .05 (.05) |
| 50 overs | 16 | .81 (.82) | .13 (.12) | | .008 (.007) | .05 (.05) |
| T20 | 0 | .53 (.50) | .41 (.44) | | .016 (.007) | .05 (.05) |
| T20 | 8 | .69 (.67) | .26 (.27) | | .005 (.007) | .05 (.05) |
| T20 | 16 | .79 (.80) | .15 (.14) | | .012 (.007) | .05 (.05) |

A side at its own ground wins 53% of its decided matches against an equal side, in every format, as the engine's home
edge is tuned to (`HomeAdvantageCalibrationTest`; see `grounds.md`), and none at a neutral venue such as a cup final.
Of decided matches the stronger side's share is logistic in the gap, with scales of 7 (four-day), 9 (50-over) and 10
(T20) points, shifted by the home side's 53%. A four-day match is drawn about 41% of the time
between two sides of strength 55, falling away as the gap grows (refitted at that strength only; the slope with
strength is the earlier fit's, which had 26% at 45 and 13% at 65). The engine has no three-day match, so
the three-day era makes draws 1.7 times as likely, which is an assumption.

## Points balance

The four-day game should decide the most, but a side that ignores the short formats must lose ground.

By the maximum points, a pair's four-day match is worth 12 and the two limited-overs matches 10, so the four-day game is
about 55% of the table. Draws are common in four-day cricket, though, and a draw spreads the table less than a win. So
the true weight is lower than 55%.

The league report measures it. Over many simulated seasons it asks how much of the variation in final points each
format explains. The targets are:

- the four-day game about 50–60%;
- each short format at least 15%.

The levers are the four-day draw points, the limited-overs win points, and optional batting and bowling bonus points in
four-day matches.

## The economy report

`EconomyReport`, like `CalibrationReport`, plays twenty or more seasons headless with computer managers everywhere. It
checks:

- **No inflation.** Wages and fees stay roughly level over the years.
- **Movement.** Some clubs bounce between divisions, and not every title goes to the same few clubs.
- **A realistic money gap.** The County Championship's income is many times Division Three's.
- **Few administrations.** Only rarely does a club go under.
- **The points balance above.**
- **A live market.** Paid transfers and loans a club a season, and the share of clubs within their board's wage budget.
- **Free agents for the user.** The free agents at least as good as a typical Division Three player when the user's
  windows open (week 0, after the computer's pre-season business, and week 12). The report also prints how many as good
  as Division One's there were, and how many free agents the computer clubs signed a season and how many of them did.

### Running it and reading it

`EconomyRunner [seasons [careers]]` (default 20 seasons of 4 careers, each from its own seed, played in parallel) plays
the careers with `CareerEngine` as a computer manager of Kent everywhere, watching each week's ledgers through a
`MoneyObserver`, and prints `EconomyReport.render()`. It is the real match engine, so it is slow: about 3 CPU-minutes a
season, 15 minutes of wall time for the default on 24 cores. It is deterministic whatever order the careers finish in.
Run it from the build's classes with `java -cp <classes and dependencies> ...simulate.EconomyRunner`, in the background
with a timeout. Each line is `ok` or `FAIL`, then what was measured and its target. Inflation compares the last third
of the seasons after a burn-in of six with the first third, on the mean full-time wage and the mean fee.
`EconomyReportTest` tests the report's arithmetic on made-up seasons, not the careers.

The men's figures count only the men's lines of a club's ledger, so a club's women's money doesn't swell its men's
income or wages. The report then shows the women's sides on their own: for each women's division, a side's mean
income, wage bill and net of what it spends itself (its club's staff and ground aren't counted against it), with its
spreads. A town club has only a women's side, so all its money is theirs. Before the sides were told apart the report
counted a club's women's money with its men's, which made the lower divisions' spreads look far wider than they were:
only some of their clubs have a women's side, and a side in a higher women's division earns as a men's side there does. The report also shows, for
each division after the winter, the median and the richest club's balance, the mean and the biggest ground, and what a
club spent a season on building and staff. It shows each division's wage bill as a share of its income, a club's best-paid player's
wage and the division's highest by third of the career, and the County Championship's median and richest balance after
each winter, so that whether the balances still grow can be read season by season.

### As tuned

The last run (20 seasons, 4 careers) passes every check:

| Check | Result | Target |
|-------|--------|--------|
| Wages | last third +3% on the first | within 25% |
| Transfer fees | +16% | within 25% |
| Money gap | County Championship earns 8.1 times Division Three | 5 to 60 times |
| Administrations | 0.25% of club-seasons | at most 1% |
| Movement | 233 clubs went up and down; 19 different County Championship winners in 80 seasons, the best club winning 30% of its career's | at least 8; at most 40% |
| Transfers | 10.9 paid transfers a club a season | at least 0.25 |
| Loans | 1.76 players on loan a club | at least 0.1 |
| Wage headroom | 96% of clubs within their wage budget | at least 60% |
| Free agents | 485 as good as a typical Division Three player when a window opens, 325 as good as Division One's | at least 30 |
| Points | four-day 53.4%, 50-over 26.9%, T20 19.7% | 50 to 60%; 15% each |

What the tuning changed, without touching the match engine: central money (County Championship 1.4m, Division One 1.7m, Two 1.0m, Three
0.85m, National 0.2m, so the lower divisions are viable), overdrafts and credit, a first-year parachute of 3m and a second
of 1.5m, T20 win points 4 to 5 and the points for a tie or no result 2 to 3, and a cap on a transfer fee at an eighth of the buying club's wage bill,
which stopped rich clubs bidding ever higher.

**Free agents.** The board's wage budget was held at 65% of income, and computer clubs left a reserve of 30 free agents
unsigned, for fear that bigger budgets would let them sign every free agent before the user saw the market. The runs
never showed that: the reserve never came into play, with hundreds of free agents in the pool. What they did show is
whose look came first. On the same engine, before this change, computer clubs signed 64 free agents a season and all but
one of them at the turn of the year, in the pre-season business done before the user's window opens, taking the best of
the players whose contracts had just run out for any club below its target roster of 22; and the most successful club
won 43% of its career's County Championship titles, failing that check. Now a computer club signs a free agent only for a role
it's short of before the season, and in the mid-season window, once the user has had theirs, to make up its numbers or
for someone better than its weakest regular; at most one a round. The reserve is gone and the board's budget is 75% of
income. Computer clubs sign 62 free agents a season, 54 of them before the user looks (for a gap in a role, or to field
a legal side), and about the same share of clubs (45%, against 42%) signs one. In earlier, shorter runs a budget of 80%
passed less reliably: the richest clubs took more titles (44 to 50%) and fees rose faster (+41% in one).

The unit tests that pinned the old figures (Division Three's central money, T20 points, fixtures' ids) were updated to match.

**Popularity and concessions.** The report now also prints, for each division, how many times the poorest third's the
richest third's income and wage bill are (the spread), a club's mean takings from gates, concessions, sponsors and
central money, and the popularity of its bottom and top thirds. Runs of 16 seasons of 4 careers before and after the
steeper popularity factor, concessions and the boards' crowd-based budgets (every check passed in both):

| | Before | After |
|---|---|---|
| County Championship income a club | £19.3m | £26.1m |
| County Championship income spread | 1.87 | 2.32 |
| Division One income spread | 1.85 | 2.06 |
| Division Two income spread | 1.68 | 1.89 |
| Division Three income spread | 1.67 | 1.74 |
| County Championship concessions and hospitality a club | £1.25m | £4.75m |
| County Championship sponsors a club | £3.6m | £6.4m |
| Wage bill spread, the four divisions | 1.86 to 1.97 | 1.84 to 2.03 |
| Administrations | 0.49% | 0.31% |
| Transfer fees, last third on first | +14% | +12% |
| The most successful club's share of titles | 33% | 28% |

The money now follows popularity, but the wage bills don't yet follow the money: a computer club signs for need or for
someone clearly better than its weakest regular, and a player asks the same wage of any club in a division, so a rich
club's budget mostly goes unspent (nine clubs in ten are within theirs) and its surplus piles up. Letting money buy
quality is for the market's rules, not the economy's.

A founded world's clubs were less popular (about 45 to 80) than they became once results, cups and stars had had a
season to work (about 70 to 87), and the curve is anchored on the latter, so a career's first season took less at the
gate than it did before. Founding now gives them the following their stars bring (see "Crowds").

**Money buys quality.** Before this, a player asked every club in a division the same wage and a computer club signed
only for need or a clear upgrade, so a rich club's budget went unspent: wage bills were about a third of County
Championship income, and the top third's bill was no more than twice the bottom third's while its income was over two
times. Now a club with money to spare pays above the going rate, signs for a smaller upgrade, and keeps the players it
pays well, since they ask as much again to move sideways (see "Transfers, contracts and loans"). Runs of 16 seasons of 4
careers on the same engine, with founding at an established following and the women's money (every check passed in
both):

| | Before | After |
|---|---|---|
| County Championship wage bill a club | £15.0m | £20.2m |
| County Championship net a club | £22.0m | £15.5m |
| County Championship income spread | 2.76 | 2.92 |
| County Championship wage spread | 2.30 | 2.70 |
| Mean full-time wage, seasons 11 to 16 | £164k | £238k |
| Administrations | 0.07% | 0.33% |
| Transfer fees, last third on first | +5% | -1% |
| The most successful club's share of titles | 28% | 36% |
| Paid transfers a club a season | 15.5 | 15.6 |

The lower divisions' spreads (about 3.5 for income and 4 for wages, before and after) were the report's, which counted
a club's women's money with its men's. Counting the men's lines alone, a run of 16 seasons of 4 careers on the same
engine gives income and wage spreads of 2.18 and 2.15 in the County Championship, 2.14 and 2.02 in Division One, 1.85
and 1.84 in Division Two and 1.70 and 1.98 in Division Three, and every check passes (titles 36%, administrations 0.27%,
fees -1%). The women's sides, counted on their own, earn a Premier Division side £16.9m a season and pay £12.4m in
wages (spreads 2.28 and 2.31), and a Championship side £7.3m and £4.7m; the National Leagues' spreads (3 to 6) are wide
because some of their sides are a town club's and others a county's.

The mean wage rises once, over the first few seasons, as contracts are renewed at the premium, and then holds (the
inflation check counts only after a burn-in). Tried and dropped:

- A premium of up to 1.75 on 80% of the budget, applied to what the player is paid already rather than the going rate,
  compounded with every move and more than doubled the mean wage within a career.
- A cap of 1.75 and an upgrade of two for the richest passed every check before the women's money (wage spread 1.98 to
  2.32, titles 33%), but once it came the clubs were richer and the most successful club took 47% of the titles.
- A lower cap (1.5 on 60%) without the bigger appetite for upgrades did little.
- Letting a fee be an eighth of the bill a club means to have, rather than of what it has, took fee inflation to +23%
  without widening the wage spread.
- Letting the clubs that pay most shop first took the title share to 38% for no wider spread.

The title share moves by several points from one run to the next, so 36% is near the 40% limit.

Wage bills still don't reach the richest budgets: the premium is capped and a club can only take players who are there
to be bought, so the County Championship's clubs still end most seasons with millions to spare, and its richest bank
balances still grow (to tens of millions within a few seasons). The boards' budgets count a quarter of the balance, so a
rich club's budget grows with it. Spending it, on the ground or elsewhere, is for the economy's rules.

### Spending a surplus

A computer club counts as having a surplus whatever it has in the bank beyond a season's wages
(`ComputerClubPolicy.surplus`), and nothing while it's in administration. It spends it three ways, all in keeping with
what a club can already buy. The user's club is left alone: it does its own business, so none of this is done for it.

- **Its ground.** Each pre-season, once it has started whatever grading or a full ground needs, it improves the ground
  in cash from its surplus, and may have several works going at once (at most four started a pre-season): more seats
  if its crowds filled the ground on a quarter of its recent days (its limited-overs days selling out is enough, though
  its four-day crowds never fill it), floodlights, the pavilion up to its best, which brings its players on, and
  hospitality boxes until it has one for every 400 seats, ten at a time. A box earns its cost back in a few seasons at
  the top, so popular clubs with full grounds earn more from it, as the user wants.
- **Its staff.** Each winter its medical, youth and ground staff go from its division's standard towards twice it as
  its surplus grows, reaching twice it at five seasons' standard staff spending (£8.75m in the County Championship).
  Twice the standard is where each is worth the most already (`AfterFixture.MOST_MEDICAL_SHARE`,
  `Groundkeeping.MOST`, and an academy's growth), so nothing is spent that buys nothing. Coaching stays what its
  coaches cost, which the coaches' market decides.
- **Its players.** The premium a club pays over the going rate (see "Transfers, contracts and loans") now goes up to
  2.5 rather than 1.5, so that a wage bill can reach the board's budget, which counts a quarter of the balance. A club
  still signs for its smallest upgrade at a premium of 1.5 (`ComputerMarket.UPGRADE_PREMIUM`): beyond it, money keeps a
  side together and pays its players well, but doesn't buy it ever more of the best, which is what kept the title share
  within its limit.

Runs of 16 seasons of 4 careers before and after, on the same engine (every check passed in both):

| | Before | After |
|---|---|---|
| County Championship balance after the winter, median / richest | £102m / £268m | £65m / £176m |
| The same over the last eight seasons | £137m / £379m | £78m / £240m |
| Division One balance, median / richest | £58m / £191m | £40m / £121m |
| Division Three balance, median / richest | £8.5m / £46m | £2.9m / £27m |
| County Championship ground, mean / biggest | 36,300 / 65,400 | 47,300 / 76,000 |
| County Championship building and staff a club a season | £0.65m / £1.74m | £1.78m / £2.64m |
| County Championship income / wage bill / net a club | £26.8m / £13.5m / £10.6m | £29.0m / £17.4m / £7.7m |
| Income spread / wage spread, County Championship | 2.18 / 2.15 | 2.30 / 2.55 |
| Income spread / wage spread, Division Three | 1.70 / 1.98 | 1.73 / 2.09 |
| Women's Premier side's net of its own costs | £4.3m | £1.5m |
| Mean full-time wage, seasons 11 to 16 | £238k | £333k |
| The most successful club's share of titles | 36% | 36% |
| Administrations | 0.27% | 0.63% |
| Transfer fees, last third on first | -1% | -3% |

Bigger grounds and boxes alone (the first two ways, without the premium) earned popular clubs more than they cost:
County Championship income rose to £28.7m, building to £1.7m a season and staff to £2.7m, but the median balance
didn't move (£102m) and the richest grew (£291m). Only wages are big enough to take the money. A premium of up to 3
took the median to £60m and the richest to £135m, but the most successful club won 41% of the titles, failing that
check, and administrations rose to 0.71%, so 2.5 is the limit.

The balances are about a third lower and still grow, more slowly: a County Championship club still clears about £8m a
season, as every club's premium is at its limit and wages are about 60% of its income. What's left is that the
economy's income is high against the going rate of wages at every level (wages were about 45% of income in every
division before this), which is for the wage scale (`PlayerValuation.averageWage`) or the income side to put right,
not for more ways to spend. The boards still count a quarter of the balance in their budgets; banking less of it
there would only make the budgets look smaller, as the premium's limit, not the budget, is what holds wages.

### Steeper wages for the best

Of the two ways to put that right, the wage scale was chosen over cutting income: the best players now cost far more,
and ordinary ones what they did (see "Transfers, contracts and loans"). Up to five points above a division's typical
player a wage is what it was; past them it climbs ever faster, to about eight times the average at twenty points above
(it was under four) and towards a limit of sixteen (it was five and a half). Transfer values have their own, already
steeper, curve and are left alone; fees follow wages only through the cap of an eighth of the buyer's wage bill.

Looking at the clubs showed why the premium alone couldn't spend the money: the richest County Championship clubs
held squads no better than the division's, worth £8m to £14m at the going rate, so even two and a half times that was
far short of budgets of £50m to £100m. Their bills were too small for the fees of the best players, and the best
players asked too little to matter. With steeper wages a star costs a rich club what it can afford and a poor one more
than it can, so the stars move to the clubs with money and their wages take it.

Measured against a division's own typical player, the curve would have a lower division's best ask more of his club
than a higher division pays a player as good, since he's a star where he is and ordinary higher up: in a founded world a
free agent of the County Championship's standard would have asked £740,000 of a Division Two club and £570,000 of a
County Championship one. So a player at least as good as a higher division's typical player asks no more than it
would pay him (`MarketBook.goingRate`).

Runs of 16 seasons of 8 careers before and after, on the same engine (every check passed in both):

| | Before | After |
|---|---|---|
| County Championship balance after the winter, median / richest | £76m / £176m | £49m / £94m |
| The same in season 4 | £58m / £120m | £41m / £87m |
| The same in season 16 | £111m / £307m | £70m / £116m |
| Growth a season from season 6 to 16, median / richest | £4.3m / £17.8m | £3.0m / £3.8m |
| County Championship income / wage bill / net a club | £29.3m / £17.6m / £7.8m | £29.5m / £21.1m / £4.6m |
| Wages as a share of income, County Championship / Division One / Three | 60% / 56% / 57% | 72% / 58% / 56% |
| Wage spread, County Championship / Division Three | 2.48 / 2.11 | 3.06 / 2.07 |
| A County Championship club's best-paid player, seasons 11 to 16 / the highest wage | £3.0m / £5.0m | £5.8m / £14.6m |
| Division One's best-paid / highest | £1.1m / £2.4m | £1.2m / £2.9m |
| Mean full-time wage, seasons 11 to 16 | £339k | £377k |
| Women's Premier side's net of its own costs | £1.7m | -£0.1m |
| The most successful club's share of titles | 30% | 34% |
| Administrations | 0.77% | 0.71% |
| Transfer fees, last third on first | +1% | +16% |

The richest clubs' balances stop running away: after the first few seasons the richest County Championship club holds
about £75m to £130m where it went on to over £300m. The median still grows, by about £3m a season against £4.3m, so
the money is not yet in balance: the middle of the County Championship has few stars to pay, and a club's wage bill
follows its budget only as contracts come up, while the budget counts a quarter of a balance that keeps growing. The
lower divisions barely change, as their best players soon move up. The women's sides are paid on the same curve, so a
Premier side now spends about what it earns.

Tried and dropped, mostly on a quicker stand-in for the cricket whose money matched the real runs' closely:

- Milder curves, steepening from eight points above the typical player rather than five, or from six and doubling the
  steepness over twelve points, left the median balance about £11m higher by the sixteenth season.
- Steepening faster (from five points, twice as much eight points on, towards a limit of twenty) brought the median
  balance down a little further, but the most successful club took 45% of the titles and the best wage passed £18m.
- Lowering the premium's limit from 2.5 to 2 with that faster curve, as steeper wages might have seemed to call for, let
  fees rise by 28% and the title share reach 52%, and the median balance ended £30m higher: the limit holds back what
  the rich pay, which is the money to be spent. So it stays at 2.5.

A saved career keeps its contracts' wages; new contracts and renewals follow the new curve. Contracts run three seasons
at most (four for a founded world's), so a saved career settles within about three seasons, as a new one does: in the
runs the richest balances fell back in the fifth season and grew only slowly after it. A new career starts as before,
since a founded world's wages come from its own generator (`RosterGenerator`): the user's club has the same cash, bill
and budget, and the room in it buys ordinary players as before, though not the best.

### Owners' dividends

Steeper wages stopped the richest balances running away, but the median County Championship balance still grew. A
rich club earns more than its board can spend: it may pay at most two and a half times the going rate, there are only
so many good players, and wage bills catch up only as contracts come up. Counting less of the balance in a board's
budget wouldn't help, since it would only shrink budgets nobody reaches; less income at the top would undo part of
making the economy less balanced; and a higher premium failed the title-share check before. So the money leaves the
game: once a money year's last week is in, the owners of each computer club in the four professional divisions take
half of what it has beyond two seasons' wages, men's and women's (`ComputerClubPolicy.dividend`,
`Rollover.dividends`). It is posted to the club's ledger as a dividend, at the year's last week, and counts as neither
earnings nor a running cost, as building doesn't.

- **Two seasons' wages, and half the rest.** The reserve is a season more than the surplus a club spends on its ground
  and staff, so a club paying a dividend still has a season's wages to spare for them, more than either can use.
  Taking half rather than all lets a balance settle a little above the reserve and keeps some of a good year.
- **Not a club in debt or in administration.** The bank and the administrators come first.
- **Not the user's club.** What the user's club does with its money is theirs to decide, so its balance is left alone,
  as its ground, staff and market are. A club the user leaves pays its owners again from the next year's end.
- **Not an amateur club,** whose wages are too small a reserve to judge by.

Runs of 16 seasons of 8 careers before and after, on the same engine (every check passed in both):

| | Before | After |
|---|---|---|
| County Championship balance after the winter, median / richest | £49m / £98m | £41m / £80m |
| The same in season 10 | £53m / £90m | £50m / £89m |
| The same in season 16 | £68m / £141m | £52m / £100m |
| Median growth a season, seasons 6 to 16 / 10 to 16 | £2.3m / £2.5m | £1.5m / £0.3m |
| A club's mean dividend a season, County Championship / Division One / Three | | £1.8m / £1.9m / £0.3m |
| County Championship income / wage bill / net a club | £29.9m / £21.5m / £4.6m | £29.6m / £20.2m / £5.6m |
| County Championship building and staff a club a season | £1.68m / £2.60m | £1.78m / £2.56m |
| Division One balance, median / richest | £28m / £78m | £19m / £55m |
| The most successful club's share of titles | 27% | 38% |
| Administrations | 0.63% | 0.80% |
| Wage headroom | 94.6% | 94.5% |
| Transfer fees, last third on first | +8% | +6% |

The median County Championship balance levels off at about £50m from the tenth season, where it went on growing to
£68m: the reserve grows only as wage bills do. Building and staff spending are as they were. Wage bills are a little
lower, as a board counts a quarter of the balance in its budget, but nine clubs in ten are still within theirs. The
title share and administrations moved within their limits; with eight careers each moves by several points from one
change to the next, as the before runs here and under "Steeper wages for the best" show (27% and 34% on much the same
engine).

## Technical design

### Where the code goes

- **`model.league` (api).** `Club`, `Ground`, `Division`, `Fixture`, `LeagueTable`, `Ledger`, `Contract`, `Loan`,
  `Sponsorship`, `Career` and similar.
- **`league` (main).** The services: `SeasonScheduler`, `CupDraw`, `FixtureSimulator`, `AttendanceModel`,
  `FinanceEngine`, `TransferMarket`, `PlayerDevelopment`, `Board` and `PreHistory`.

### Playing fixtures

`InningsSimulator.playMatch` already plays a whole match between two computer sides. It is lifted into a
production `FixtureSimulator`, which adds the toss, real weather, the follow-on, the ground's pitch and injuries, and
returns a full result. `InningsSimulator` keeps its own draw order, so its pinned results don't move.

`FixtureSimulator.play` takes a `FixtureSetup` (the fixture, both XIs, the ground's pitch, a seed, and optionally
carried tiredness and whether injuries are on) and gives a `PlayedFixture` (the `FixtureResult` and who was injured). The
generators for the toss, the weather, the ground's pitch, injuries and the cup's tie-break are split in that order,
after the simulator's. `playAll` plays many at once.

Rain can delay a limited-overs match, and in a fixture can also stop it once under way or wash it out. Overs lost
revise the target (see `rain.md`). A cup tie washed out is replayed on the reserve day. In a revised match, net run
rate counts the side batting first as scoring one short of the target off the chasing side's overs.

A `FixtureResult` can also be had from a completed `Match`, which is how a fixture the user plays is recorded:
`FixtureSimulator.resultOf(setup, match)`. The match must be complete and between the setup's two XIs, either of which
may be the user's. The sides are told apart by their players' names, so they must be unique. Everything in the result
is worked out from the scorecards, and the days played from the overs and the weather's stoppages. A cup tie the match
left level is settled by a super over, seeded by the setup. A washed-out `Match` is complete with no innings.

The user's match is played as the simulation would play it. `CareerEngine.prepareOwn` gives it the setup's
`MatchFitness` (`FixtureSimulator.fitnessOf`): each player's carried tiredness, which `Workload.of(match)` starts them
with, and each one's chance per over of being hurt bowling (`Injuries.overRisk`), by name. After each over the app
draws for the bowler by `Injuries.injuredBowling` with how tired they are, from `ThreadLocalRandom`, never the ball
calculator's generator, and keeps the six-fit-bowlers floor. Someone hurt is in the innings' `unfit` set, which the
captain's bowler chooser leaves out, the user can't pick from, and each later innings starts with; `Match.injured`
is everyone hurt so far. `FixtureSimulator.playedOf(setup, match)` gives them as `PlayedFixture.injured`, which
`OwnFixture.injured` keeps until the week is played and `Injuries.afterFixture` puts them out for a spell, as for a
simulated fixture. Both are saved (`MatchMapper` version 14).

`Match` assumes one side is the user's, and a full match is large to save. So a fixture between two computer clubs keeps
only a summary:

- the result;
- the scorecard summary;
- each player's statistics.

A fixture the user plays is a real `Match` in the existing UI, linked to the fixture by id. For each of their own
fixtures the user chooses to play it or to have it simulated.

### Speed

A season has about 1,150 fixtures. The fixtures of a week are simulated in parallel, then their results are merged in
fixture order, so the outcome doesn't depend on which thread finished first.

### Saving

A `CareerStore` sits beside `MatchStore` in the writable database (or a sibling `career.db`), keyed by client id like
matches. It holds:

- JSON snapshots of the world: the last four weeks', and one from the end of each season. The latest snapshot is
  the source of truth. The older ones are for going back after a mistake, and they keep the save's size bounded over
  a long career.
- the fixture summaries, which are only ever added to. They're the history (results, statistics, records), and
  they're never replayed to rebuild the world. Each `FixtureResult` has every player's figures and each innings
  (`InningsScore`): its total and its best four batters and three bowlers, by player id and name, which the summary
  scorecard (`/career/scorecard`) reads back by fixture id. The snapshot's copy is `FixtureResult.slim`: the innings'
  totals, for the fixture lists' scores (`245 & 180/6`), without the figures. A result saved before inningses were
  kept reads back with none, and is shown by its sides' totals.
- a format version, with test fixtures of old saves.

Careers are loaded and evicted as matches are, by `MatchRepository` and `IdleClientEvictor`, so the same rule applies:
don't keep a career beyond a request.

### The UI

New Mustache pages:

- start a career;
- the club's hub, with news and the next decision;
- tables, fixtures and results, and the cup draw;
- the roster, contracts and loans;
- the transfer market;
- finances;
- sponsorship;
- the stadium;
- jobs.

"Continue" moves the world on to the next point the user has to decide something: their own fixture, a window
closing, a sponsor's offer, the season's end, or a sacking.

## Roadmap

Each step is a PR.

1. **Clubs and the generated world.** The static data, stable ids, the player generator and rosters. Club ids are
   fixed in the static data, not numbered at load. The existing national teams keep resolving as they do now, so
   matches saved through `MatchMapper` (which embeds its teams) still load.
2. **Fixtures.** `MatchType.FOUR_DAY` and `FixtureSimulator`. A test plays a seeded fixture with the new influences
   off and checks it gives the same innings as `InningsSimulator`, and `InningsSimulatorDeterminismTest` stays as it
   is.
3. **A season.** The schedule, the table and "Continue".
4. **Promotion, relegation and the cup.**
5. **Carried form, workload and career statistics.**
6. **Finances and crowds.**
7. **Sponsorship and the stadium.**
8. **Transfers and contracts.**
9. **The board and the manager's career.**
10. **Injuries and loans.**
11. **The pre-history.**
12. **`EconomyReport`, and tuning the money and the points balance.**

## Known issues

Found by playing careers end to end over HTTP (a county club and an unknown National League club, over several seasons,
with real matches in all three formats and four-day). Most were tuning; what remains is below, and how the rest was
settled is in the next section.

- **The CI timeout is 25 minutes**, a stopgap now the build takes 8 to 10 minutes.

## Boards, grounds and Continue, as tuned

- **Sackings.** A board's confidence moves with results against the target (a club within two places of it, which is
  chance, isn't marked down), the bank, the wage bill (a little over budget is a niggle, far over a worry) and crowds.
  Each board has its own patience: the confidence it sacks below is 20 give or take 6, and how hard it feels a bad week
  is 0.75 to 1.25 times the usual, both drawn from a generator of the board's own, seeded by its club and manager, so
  they're steady and use nothing from the calendar's streams. Boards then reach their verdicts in different weeks:
  over three seasons of real matches no week had more than three sackings, against seven in one week before. The target
  is about one manager in ten sacked a season (computer and user alike) as measured, with the season's end
  adding a few more with the retirements. Missing a cup target costs 3, not 6.
- **A manager's own matches.** An `Appointment` records the league matches its manager has taken charge of and how many
  the club had played at the last review, so the eight-match grace period counts from the manager's first match, not
  the club's. Accepting a job counts from the club's matches that week. A save from before this reads its managers as
  already settled.
- **Grounds.** Seats cost by band within one project: the first thousand are benches and temporary terracing (£120
  each), then £280, £450 and £600, so a National League club's 1,600 seats to Division Three's grading cost about
  £290,000 against a credit limit raised to £350,000 (Division Three's to £1,200,000). A computer club that can't pay
  for the whole stand builds it in phases of 250 seats (`BuildingProject.PHASE_SEATS`), so it works towards its
  grading instead of waiting.
- **The club picker** shows where the seed's pre-history leaves each club (`PreHistoryBeginnings` keeps the last four
  seeds' beginnings, so founding the career doesn't play the history again).
- **Posting a squad or market form** always redirects; a refusal goes back to the player's page with the reason in a
  `notice` parameter, and a counter-offer's terms go in the address too.
- **Continue.** The time is the matches' own: a profile of a season showed the match engine redoing work every over (a
  workload over every earlier over, twice; a clock stepped over by over; `Zone.values()` copied for each fielder of
  each ball). Counting the workload once, moving the clock in one step when no stoppage is ahead and not copying the
  zones made a season's Continues 30% faster (22.1 s to 15.6 s for founding and one season on the dev machine; the
  slowest week 2.2 s to 1.8 s). `ContinueSpeedTest` guards against it coming back, loosely. What's left is the
  quadratic rebuilds of the pitch's footmarks and learnt patches, and the bowler chooser's tiredness replays, each
  over; an incremental form would need the match to keep them.

## Open questions

None at present.
