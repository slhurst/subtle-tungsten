# The League

## Goal

A match outside a career stands alone: two sides, one format, and nothing carried to the next.

The League sets every match of a career inside an alternate history in which county cricket went the way of English football. There's
a pyramid of divisions with promotion and relegation every year, an open cup that any club can enter, big crowds and
sponsors at the top, and wages that fall away as you go down the tiers until the clubs are semi-professional. Players
move between clubs for fees. The user is a club's manager who runs both the cricket and the money, and can be sacked
and hired elsewhere.

A career carries form and workload from match to match, and has career statistics, choosing the squad between matches, and injuries.

## Overview

The world, fixtures, season, cup, finances, market, board, pre-history, career pages and `EconomyReport` described here
are built. "Known issues" lists what is left, and "The economy report" has what the money is tuned to.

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
  size (see `grounds.md`). The ground with club id 0 is the headquarters, for the cup
  final.
- `rivalry`: pairs of clubs and how strong the rivalry is, from geography. A career starts from these, and its seasons
  change them ("Rivalries").

Counties have ids 1 to 52 (England 1 to 39, then Wales 40 to 52), cities 53 to 70, and a career's amateur clubs 1001
upwards.

Stable ids matter. `TeamRepository` numbers squads as it loads them, so those ids can change between restarts. A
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

### Each format's table

Beside the division's table, the tables page shows each format's own (`Tables.of(career, division, format)`): the same
clubs, points and tie-breaks, counting only that format's matches, with a points deduction left to the whole table.
The division's standing stays the one combined table: a club is promoted, relegated or crowned on all three formats,
as the points balance is tuned for, and a format's table decides nothing but its own small prize (see "Prize money").
So a format's table marks no promotion or relegation places and has no week-by-week chart, and a club's form on it is
its last results in the format. Lots in a format's table are drawn from a generator of the format's own, so the whole
table's draw as they always did. A division played in a single format, as a race series' is, has no format tables
(`Tables.formats`), since each would be the whole table again.

### The calendar

The season runs for 24 weeks from April to September, and the week is its unit. Each week has slots:

- a four-day slot, Monday to Thursday;
- a T20 slot on Friday evening;
- a 50-over slot on Sunday;
- a midweek cup slot in cup weeks, which replaces the four-day match.

The season has room. It needs 11 four-day weeks and 9 cup weeks: two qualifying rounds, four rounds proper, the
quarter-finals, the semi-finals and the final. That's 20 of the 24 weeks. The other four are for reserve days and
rearranged washouts.

A template (`league.cricket.CricketCalendar`), the same every year, fixes which weeks carry which formats:

| What | Weeks |
|------|-------|
| Four-day | 1, 2, 4, 6, 8, 9, 17, 20–23 |
| T20 | 8–18 |
| 50 overs | 1, 3, 5, 8, 10, 13, 15, 18, 21, 22, 24 |
| Cup, first qualifying round to final | 3, 5, 7, 10, 12, 14, 16, 19, 24 |
| Reserve | 11, 13, 15, 18 |

Weeks 1, 5, 8 and 21 end in holiday weekends (Easter, May Day, Whitsun and August). Week 17's four-day matches are
day-night ones at grounds with floodlights (`docs/day-night.md`).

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

`MatchType.FOUR_DAY` is two innings each, four days of 96 overs, and a follow-on at 150. The Javadoc of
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
  impossible, a bowl-out. The user plays the super over of their own tie (`docs/super-overs.md`).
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

There are no real players. A seeded generator (`career.world`) makes about 1,600 professional and semi-professional
players and the amateur clubs' squads. Each player has:

- a name, an age and a nationality;
- every attribute the `player` table has (batting, bowling, fielding and keeping);
- a potential, what their abilities are expected to grow towards. It's an estimate: see "Development".

Strength falls by tier on average, but the spread is wide. A Division Three side has a player or two who would walk into
a County Championship side, which is what the market feeds on.

Names come from lists weighted by region and nationality. A generated name is checked against the generator's list of
names to avoid, so it never matches a famous real player.

### Rosters and squads

A club's roster holds 18 to 28 players. For each match the manager picks a 15–18 player `Squad` from it (the existing
limit stays), and the XI from that.

At most two overseas players play in an XI, or three in a season the League has raised the limit for
(`docs/rule-changes.md`).

### Carried between matches

- **Form** isn't drawn fresh for each match. It's a rolling value that moves with each innings and spell, and
  falls back towards zero. `Form.draw` still gives the starting value and the small random part each match.
- **Workload** carries between matches. `Workload` already has a `carried` map. A league keeps its tiredness from one
  match to the next and lets it recover over rest days. This makes quick bowlers worth resting and rotating.
- **Career statistics** are kept per player, for each season, club, competition and format (`CareerRecord`), so they
  add up to a career's figures, a season-by-season record on the player's page, and each season's leading
  run-scorers, wicket-takers and catchers in each competition, which `SeasonReview` keeps with the season's honours.
  Figures in a save that doesn't keep seasons apart have no season (0): they count to the career, not to any
  season. They're kept for good, so the save writes each entry as a bare array of numbers (`CompactRecords`), which
  costs a long career about 80 KB of compressed snapshot a season.

`career.squad` holds this. Carried load is in overs of a fast bowler's effort and loses about half in five days. It is
handed to a match as each player's starting tiredness (`Workload.of(match, atStart)`). A fixture's day of the week
follows from the calendar's slots (`league.cricket.SeasonDays`, and in the core the structure's `days`).

### Development

Every winter each player's abilities move towards their potential, or away from it with age (`cricket.Ageing`, cricket's `PlayerModel`):

| | Peak | Points lost a year after it | May retire from | All retired by |
|---|---|---|---|---|
| Quick bowlers | 27 | 0.9 | 31 | 41 |
| Medium pacers | 29 | 0.7 | 32 | 42 |
| Batters | 30 | 0.55 | 33 | 43 |
| Wicketkeepers | 31 | 0.45 | 34 | 43 |
| Spinners | 32 | 0.45 | 34 | 44 |

- A player's batting and bowling each decline at their own rate. When they retire follows their bowling if it trails
  their batting by no more than 10 points, so an all-rounder needs no rule of their own.
- **Potential is an estimate.** Each player grows towards a ceiling of their own (`Development.ceiling`): their
  potential plus a gap nobody sees, rounded from a normal spread of 4 points about -1 and kept within 10 either way.
  So some fall short of their potential, most come near it, and a few go past it. The gap is worked out from the
  player's id and name by a generator of its own, so it's the same every winter, draws nothing from the career's
  generators and needs nothing saved. Its mean is -1, not 0, because growth is lopsided: a ceiling above
  the potential gives a player more to grow into, while one below it takes nothing from a player already there.
  Everyone else, the computer clubs' scouts (`MarketJudgement`), valuations, academies and the market's search, goes
  by the potential the pages show, so nobody knows more than the user.
- Matches played, the club's facilities, its coaches (see "Coaches") and professional status all speed up growth.
  Playing counts for most while young (`Development.playing`): up to 21, from 0.4 times the usual for a season
  without a game to 1.2 for a full season's 24, and a regular (18 appearances or more, three quarters of a season)
  gets 0.1 more, so a young regular grows over three times as fast as one left out. From 26, from 0.6 to 1.0, with
  nothing for being a regular. Between 21 and 26 the difference tapers a fifth a year (`Development.youth`), so no
  birthday halves what a season is worth. Half a season's, which a year at an academy of the standard spending is
  worth, grows anyone at 0.8, as it did before playing time counted for more for the young. Nothing new is drawn,
  so the winter draws as it did.
  The user is told after the winter which of their young players (23 or under after it, where `youth` is at least
  half) came on for regular cricket, with their ability before and after, and which grew slowly for playing fewer
  than 6 matches (`PlayerModel.playingTime`, worded by the core's `PlayingTimeNews`, one item each, men's and
  women's alike). A sport that keeps the default says nothing.
  Only first-team appearances count, as they're all `PlayerCondition` counts. 2nd XI matches are played
  (`docs/second-eleven.md`), and `SecondElevens.appearances` counts a player's, but they don't count yet. They're
  meant to count partly: their appearances added to the first team's at a weight of about a half before
  `Development.playing` takes the share of a season, so a youngster in the seconds grows faster than one in neither
  but slower than a first-team regular, and never earns the regular's bonus, which goes by first-team appearances
  alone.
  The facilities do from 0.85 times the usual at the first standard to 1.15 at the fifth, the best ground grading asks
  for, and each standard beyond it half as much as the last, towards 1.225 (see "The stadium").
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
age from 16 to 19, those who have been there longer the further on. A career saved without academies has
its founded in its next winter. Intakes draw from the youth generator as before, and growth from another of the same
purpose, so neither touches anything else's draws.

The academy's youngsters and the squad's players the first team doesn't pick play for the club's 2nd XI
(`docs/second-eleven.md`).

### Coaches

A club employs three named coaches: a head coach, a batting coach and a bowling coach. Better ones help players reach
their potential sooner and keep them in better form. The coaching spending is what the coaches cost.

**Who they are** (`Coach`, `CoachContract` in `career.model`):

- A name, an age, a role (a `CoachRole` of the sport's `CoachRoles`, cricket's `CricketCoaches`: head, batting or
  bowling) and a skill from 1 to 100. They're generated with
  the career, from their own generator (`Purpose.COACHES`), and their names are checked against the players' and the
  groundspeople's.
- Skill rises a little each winter until about 50, then falls, and they retire in their sixties. A few newcomers of
  each role join the pool each winter.

**What they cost.** A coach's wage follows their skill against what's usual at the club's level, as a groundsperson's
does (`CoachMarket.demand`): the role's share of the division's standard coaching spending, scaled by the square of
their skill against the usual skill. The head coach has three shares and each other coach two, so 3/7 and 2/7 each, so a club whose three
coaches are of the usual skill pays the standard coaching line. The coaching line of the
staff budget (`StaffBudget.coaching`) is kept equal to the coaches' wages, so the ledger, the forecast and anything
else that reads the line still see what the club spends; the user sets it not as a figure but by whom they
hire.

**What they do.** Each role is judged by its coach's skill against the usual skill at the club's level
(`Coaching`), so a club with the usual coaches develops and plays as if coaching made no difference, at every level. Ten points of
skill above the usual are worth:

- **Development.** The batting coach speeds batting growth towards potential by 6%, the bowling coach bowling's, and
  the head coach fielding's and keeping's (`Development.winter`), up to 30% either way. Only growth is scaled: decline
  with age isn't, and the winter's luck is drawn as before, so the same numbers are drawn whatever the coaching.
  A player is coached by the club he was with when the season ended, judged against the division it played in.
- **Form.** The head coach adds 0.3 of a rating point to the form each player of the club brings to a match
  (`Conditioning.matchForm`), up to 1.5 either way. The lift is added before the form is rounded, so with the usual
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

`career.coaches` holds the rules (`Coaches`, `CoachMarket`, `Coaching`), and `CoachingStaff` joins them to the
career: founding, the winter (after the groundspeople's), hiring, and keeping the coaching line equal to the wages.

**Saving.** The coaches (pool and contracts) are saved with the career. A career saved without coaches gets them
when it loads, as a new one does, and its coaching line becomes their wages.

### Stopgaps

A club that can't field a legal roster (eighteen players, a wicketkeeper and nine home players) signs whoever it
needs, whatever its budget: before the season, in the weeks of the season, and when contracts run out.

A club won't go further for a free agent than it would to fill a gap in the market: eight points below its division's
typical player. If nobody that good is free, it signs a stopgap instead, a player made for it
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
  (`Medical.loadKept`). Physios and fitness staff can't make a spell less tiring on the day, which is the engine's
  (`Workload`), so nothing in a match changes and the simulator plays as before. At the standard the factor is exactly
  1; amateur clubs have no budget and count as the
  standard. Less carried tiredness means a fresher attack and a lower injury risk at the next fixture.

The risk isn't hidden. The squad page shows each bowler's tiredness and an injury-risk rating from it, so resting a
quick is a choice the user can see the price of.

The computer picks a keeper, five bowlers with a spinner among them, then the best batters, marking down tired
bowlers. Nobody who is hurt or can't get away from work is ever picked. It picks for the format (`SquadSelector`): batters by their defence in a four-day match and
their attack in a T20, bowlers by their stamina in a four-day match and their death bowling in the shorter ones.

### Short of players

A club that can't find eleven who are fit and free, whoever manages it, makes do (`SquadSelector`):

- **No keeper.** Whoever would do it best stands in. The user has to choose who does for their own side. A stand-in keeps
  half as well as they catch close to the bat (`FieldingAttributes.standInKeeping`), for the match alone
  (`Player.withTheGloves`), and the engine makes them pay as it does any poor keeper: byes, dropped catches and missed
  stumpings. They can't bowl either. While a keeper can play, only a keeper may be chosen.
- **Eight to ten players** (`Team.FEWEST`) play as they are. The side is all out for one wicket fewer than it has
  players, has fewer bowlers to share the overs and no reserves, and sets its fields without those it can best spare
  (`Field.thinnedTo`, see `docs/field-settings.md`), so more shots find a gap and fewer edges a catcher. The form of those
  missing is still drawn (`Form`), so the weather and pitch are the same however many play.
- **Fewer than eight** concede the match before it begins (`ConcededMatch`): the other side wins, nobody's figures or
  fitness change, nobody travels and there's no gate. A league match also costs the club half what a win is worth in the
  format, rounded up (`WeeklyConcededMatches`): six points in a four-day match and three in a one-day match or T20. A
  cup tie costs only the tie. If neither side can play, a league match is abandoned and both are docked, and the hosts
  go through in the cup.

It's rare for the computer's clubs. In a season played through from a new career (seed 42), no league side
was short, 12 of the cup's 432 were, and nobody conceded. Somebody stood in as keeper for 25 of the cup's sides and
about one in a hundred of the league's four-day and T20 sides. A user who runs a small squad risks more.

### The user's team sheet

Every match of the user's is played, or simulated, with a side they have confirmed on its team sheet (`careerPick`,
`SquadPickController`, `SquadDesk.sheet`). Continue stops at the fixture (`Decision.OwnFixture`), and the hub offers only
the team sheet until a side for it is saved; playing or simulating it from the hub without one goes to the sheet
(`CareerHubController.needsSide`). A match already started, simulated or waiting for its reserve day has had its side.

- **Where it starts.** The sheet opens with the side the user saved for the fixture, or else with the default they
  prefer (`Desk.startFrom`, remembered from match to match): the selectors' side, or their last side in the
  fixture's format (`Desk.lastSides`, kept by format when a fixture is played, `Desk.afterPlaying`). So a user can keep
  a four-day XI, a one-day XI and a T20 XI, each with its own batting order, keeper and captain.
- **Who can't play.** Starting from the last side, whoever of it is injured, can't get away from work or has left is
  replaced in their place by the best of the selectors' side who isn't in it, and a keeper by the selectors' keeper;
  the sheet lists the changes. A last side that still can't be fielded (too many gone, too many overseas players)
  gives way to the selectors' side, saying why. Those in the side shown who are exhausted or at a high injury risk are
  flagged rather than dropped, as resting them is the user's choice.
- **A stand-in keeper.** When none of the user's keepers can play, the sheet leaves the gloves to nobody
  (`SquadDesk.selectorsSide`) and won't be confirmed until the user gives them to somebody.
- **Too few to play.** A side must have as many players as can play, up to eleven, so nobody plays short by choice. The
  sheet says how short a side is. With fewer than eight, or against a side with fewer, it offers only to carry on
  without playing (`OwnMatches.conceded`).
- **The format's figures.** Beside the overall ratings the sheet shows what the format asks most of, as the selectors
  weigh it (defence or attack, stamina or death bowling), and each player's figures in the format.
- **Confirming.** The sheet's buttons save the side and play or simulate the match with it, or only save it (all a
  later fixture's sheet offers). `teamSheet.js` says how the side stands as it's changed: how many bat, the keeper,
  the captain and the overseas players, and what would stop it saving, such as another captain than the club captain.
- **A side that's refused.** Whatever refuses a side (the captain or keeper isn't in it, two in one place, too many or
  too few, too many from overseas, somebody hurt, at work or gone since the sheet was opened, or a match that isn't
  next), the sheet comes back with why and every choice as the user sent it
  (`SquadPickController.Shown`, which unlike a `Selection` can hold a side that isn't one), and says that it isn't
  saved. Only whoever can't be picked any more loses their place, as the sheet has none to offer them.
- **The captain.** The sheet shows the selectors' captain chosen until the user chooses another, and confirming them
  saves no captain (`LineUp.selectorsCaptain`), as before every match had a sheet: a captain left to the selectors
  takes nothing from anyone in the dressing room.

Injuries draw from their own generator. With injuries off (as the simulator's neutral mode has them), nothing is drawn.

## Professional and semi-professional

League clubs give their players full-time contracts.

National League players are part-time:

- Their wages are far lower, but some aren't free for every fixture: a weekday of a four-day match, or a midweek cup
  tie.
- Each part-timer has an availability that the manager sees when picking the side. It's drawn for the player and the
  fixture alone (`league.cricket.Availability`), so no business with the rest of the squad changes it. One who turns
  professional is free at once.
- They train less, so they develop more slowly.

A club promoted into the League must put a minimum number of its players on full-time contracts, and its wage bill
jumps. A good non-league side has to plan for promotion before it wins it.

A club relegated from the County Championship gets parachute payments for two seasons.

The money model is in `career.finance`. `FinanceEngine` settles a week at a time. A year is 52 weeks, the season's 24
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
line saved without a side reads as the men's.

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
| County Championship | £4.50 | £1.80 |
| Division One | £3.00 | £1.13 |
| Division Two | £2.50 | £0.80 |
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

Central money is set (see `TierEconomics`) so that much of a club's money follows its crowds. A club of typical
popularity runs a surplus at every level, but an unloved County Championship club loses money where a popular one makes
it (`FinanceSerialisationTest`).

## Crowds

A match's attendance is:

- the club's share of its catchment;
- times its popularity;
- times a division multiplier;
- times a format multiplier (a T20 draws the most, then a 50-over match, then a day of four-day cricket);
- for a four-day match, thinning day by day from a fuller first day, and on a last day with no result to be had,
  thinner still, so each day has its own crowd (the fixtures page shows them all);
- raised for a derby or a rival, and by the opponent's own pull;
- raised under floodlights, by 15% for a limited-overs match and 35% for a day-night four-day one;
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
and its spread, which comes from the history, is kept.

A crowd follows popularity exponentially (`Popularity.factor`): `1.3 * e^(1.75 * (score - 75) / 50)`, which doubles
in about 20 points. Results, cup runs and stars keep an established club's popularity at about 75 rather than 50, so the
curve is anchored there, at 1.3. Above it, a club of 90 draws 2.2 and one of 100 3.1; below it, one of 60 draws 0.8 and
an ordinary following of 50 0.5. Within a division, whose clubs' popularity runs from the low 70s in its bottom third
to the high 80s in its top, the most popular draw about 70% more than the least, fill their grounds, charge more and
sell more besides, and their sponsors pay the square of it.

`AttendanceModel` is given each day's crowd as a `MatchDay`. A catchment counts less than in proportion to its size,
so small counties still draw and the biggest can't fill several grounds. `Catchments` shares a county with its city
clubs by their relative popularity, and the county always keeps a quarter of its people.

## Rivalries

A career's rivalries start from geography, the static data's `rivalry` table, and its seasons build them up or let them
cool. Clubs that race each other for a title, promotion or survival, finish their meetings narrowly or meet late in the
cup come to mind each other, wherever they are; neighbours who end up far apart in the pyramid mind each other less,
though never by less than half of what geography gave them.

**What changes them.** The sport's structure (`CompetitionStructure.afterSeason`) is the rule, cricket's
`league.cricket.RivalryHeat`, applied at the end of each season by `Rollover` to the career's
`career.competition.Rivalries`:

- each pair's heat keeps three quarters of itself, so a rivalry built in one race fades over a few seasons;
- clubs within two places of each other in a division's top three or bottom three (a race) gain 1.5, so a race kept up
  every season settles at six points, a strong rivalry by itself;
- a league meeting won by the side batting last with two wickets or fewer in hand, or by the other within 15 runs (30
  in four-day cricket), or tied, gains 0.5;
- a cup tie gains 0.4, and a semi-final or final 1.0;
- geographic rivals two or more tiers apart next season lose 0.5, down to half their geographic strength.

A rivalry's strength is geography's plus its heat, rounded and kept between 0 and 10. Only the heat is saved, on the
career's `Competition`, so a career saved without heat reads as geography alone. Only the pyramid's clubs
keep heat: the cup's amateurs make no lasting rivals. The user is told when their club gains a rival of strength 3 or
more, or loses one.

**What they change.** `Clubs.rivalry` gives the strength now, which everything that counted the static rivalries uses
instead: the crowd's demand (`MatchDay.rivalry`, unchanged in `AttendanceModel`), the visitors' share of the crowd in
3D, and the scheduler's putting derbies on holiday weekends. The pre-history still plays with geography's, as there's
no career yet to have changed it.

**Pressure.** A derby weighs on the players in it, most on those who have been at their club longest and are the
sort to feel it. `career.squad.Temperament` works it out for each player in both XIs when `Matchmaking` sets a
fixture up:

- loyalty is a quarter for a newcomer, and 0.15 more for each season they've played for the club (from their
  `CareerRecord`), so five seasons make them feel it fully. One who came through the club's own academy
  (`Academy.homeGrown`) starts as if they'd been there two seasons already;
- susceptibility, from 0 to 1, is half their nature and half their age. Their nature is drawn from a generator
  seeded by their id alone, the same every time and never saved, and their age counts from 20 (most) to 34 (least).
  A batter's composure (`league.cricket.FinerAttributes`, see `player-attributes.md`) is derived from the same nature,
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

The T20 shirt and boundary boards are cricket's (`CricketSponsors`); the rest are the core's (`finance.SlotType`).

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

The club on top of each format's table in a division (see "Each format's table") gets a tenth of the champions'
prize for it (`PrizeMoney.formatWinner`): £50,000 in the County Championship down to £2,000 in the National League. It's
a reward for a side that is good at one game, and small beside the title and promotion so that it's never worth
chasing at their cost. A club that tops two or three formats is paid for each, and the women's sides are paid for
theirs as for their other prizes. It's found from the season's results before they're cleared
(`Tables.formatWinners`), paid with the other prizes into the ledger as "Four-day table" and so on, and the news
tells the user which their side topped. A club that hasn't a single match of the format with a result tops nothing.
A sport whose divisions are played in one format pays no such prize, so the core names no format: it asks the
fixtures which formats a division plays and labels each with its `CompetitionFormat.Traits.label`. The format winners
aren't yet kept as honours or in the manager's CV; that would need them saved with the season's `Honour`, since the
results go when it ends.

The cup pays for each tie won (see "The open cup"). The tables and cup pages list the sums, the news says what the
user's club has won, and the season review totals it.

## The stadium

A ground is a set of parts:

- Stands, each with a capacity, a cost per seat and weeks to build.
- Floodlights, which allow evening T20s, a day-night Championship match in the season's day-night round
  (`docs/day-night.md`) and bigger crowds at both, and are needed for ground grading from Division One up.
- Hospitality boxes.
- The pavilion, whose standard ground grading also checks. It can be raised beyond the fifth standard, the best any
  grading asks for: each standard beyond costs twice the last (£6m for the sixth, then £12m and so on), costs 5% of
  that a year to keep up, and brings the club's players on by half as much as the last (`BuildingProject`,
  `Development.facilities`). It buys less and less but never nothing, so a club always has something to spend on.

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
- captaincy, for a better captain than average (`docs/captaincy.md`, "The market");
- age;
- the time left on their contract;
- the selling club's tier, since a County Championship club sells dear.

**A transfer has two stages:**

1. The clubs agree a fee: a bid, which the seller accepts, counters or rejects.
2. The player agrees personal terms: wage and length.

**Wages.** What a player asks is the division's average wage, more for a better player and less for the young and the old.
Every ten points of ability double it, up to five points above the division's typical player; past them each point adds
more than the last, twice as much ten points further on (`PlayerValuation.wage`), so the best players cost far more than the
merely good: a player twenty points above the typical asks about eight times the average (see "Steep wages for the
best"). Past six times the average, ability adds less and less, towards a limit of sixteen
that nobody reaches, and each player asks up to 15% more or less than the going rate. So the best don't all ask one
figure. A player good enough for a higher division asks no more than it would pay him (`MarketBook.goingRate`), since
the curve is measured against each division's typical player: a lower division's best would otherwise ask more of his
club than a division where he's ordinary would pay.
A player under contract asks at least what he's paid now to move within his division or up (`MarketBook.demand`),
since nobody moves sideways for a pay cut: a club that pays above the going rate keeps its players from those that don't.

**Rich clubs pay more.** Everyone knows what a club has in the bank, so players ask a rich club more and selling clubs
want more from it (`market.Wealth`). A club holding more than one and a half seasons of a typical squad's wages at its
level (twenty-two players at the division's average wage) is asked a quarter more for each season's beyond that, up to
twice the going rate, in wages and in fees alike. The middle club of a professional division holds about two to three
seasons', so it's the richer half who pay more. It goes on the going rate, so renewals pay it too, and the user's club
pays it as the computer's do; the transfer market says how much more the user is asked. National League players are
part-timers, paid too little for a club's savings to be measured against, so they ask no more of anyone.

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
  as it takes for their squad, at those wages, to cost 80% of the board's budget, and at most 2.5 times (see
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
- sign a captain good enough to play when their side has no good one (`ComputerMarket.seekCaptain`,
  `docs/captaincy.md`);
- loan out their surplus young players.

## The manager's career

The user is a secretary-manager, in charge of both the cricket and the money.

### The board

Each pre-season the board sets:

- a target finish, from where the club's wage bill ranks in its division;
- a cup target;
- a wage budget.

The wage budget comes from the club's expected income and bank balance, with a floor. A computer club's sponsors
have signed by then, but the user's offers come in afterwards, so each deal the user signs adds to the budget what
the board would have allowed for it (`Board.withIncome`). The gates and concessions in
that income are what the club's following should bring to its home days (`finance.HomeTakings`), at its prices and
capped by its ground, of which the board counts 60% to allow for weather and a poor run. A share of the
seats would give a big ground a big budget whether or not anyone came.

The manager can ask the board for more (`WageRequest`), once before the mid-season window and once after. A board that
is at least fairly happy with them (40 or more) and isn't in debt raises the budget by 5%, 10% or 15% the more
confident it is, though by no more than half the bank balance, and asks for a finish one place higher. The next
pre-season's budget is worked out afresh, with two exceptions for the user's club:

- A budget the board raised is kept (`Board.keepingRaise`), since the wages it agreed to are still being paid. It
  keeps no more of it than it would grant now: the fresh budget plus half the bank balance, and nothing in debt.
- While the club's books are forecast, as the finances page shows them, to be in credit when the coming winter is over,
  the budget is no lower than last season's (`Board.notCut`).

Computer boards don't raise theirs.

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
boards' generator for it. Turned down, the club appoints from the other candidates. Taken, the manager starts afresh at
the new club (its board's confidence at 60 and their grace period counting again, so they can't be taken again at
once), the compensation goes through both ledgers (`MANAGER_COMPENSATION_IN` and `_OUT`), the news says who went where
and for how much, and their old job falls vacant, which the user may be offered as with any vacancy. The user is never
headhunted this way: they get offers instead. A job left behind can itself headhunt from further down three weeks
later, so a good manager's move can ripple down the pyramid.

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

`league.cricket.history.PreHistory.play(clubs, rivalries, grounds, careerSeed)` returns an immutable `History` that saves as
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
spreads. A town club has only a women's side, so all its money is theirs. A side in a higher women's
division earns as a men's side there does. The report also shows, for
each division after the winter, the median and the richest club's balance, the mean and the biggest ground, and what a
club spent a season on building and staff. It shows each division's wage bill as a share of its income, a club's best-paid player's
wage and the division's highest by third of the career, and the County Championship's median and richest balance after
each winter, so that whether the balances still grow can be read season by season. It also shows the user's club, which the runner
leaves alone (it does no business and builds nothing), season by season: what a user who leaves the money alone would
have.

### As tuned

A run of 20 seasons of 4 careers checks:

| Check | Target |
|-------|--------|
| Wages, last third on the first | within 25% |
| Transfer fees, likewise | within 25% |
| Money gap, County Championship over Division Three | 5 to 60 times |
| Administrations | at most 1% of club-seasons |
| Movement: clubs that go up or down | at least 8 |
| The most successful club's share of its career's County Championships | at most 40% |
| Paid transfers a club a season | at least 0.25 |
| Players on loan a club | at least 0.1 |
| Clubs within their wage budget | at least 60% |
| Free agents as good as a typical Division Three player when a window opens | at least 30 |
| Points from the four-day game / each short format | 50 to 60% / at least 15% |

The title share moves by several points from one change to the next and runs close to its limit, so a short run can
fail it by chance. The mean wage rises over a career's first few seasons, as contracts are renewed at the premium, and
then holds, which is why the inflation checks count only after a burn-in.

What the figures rest on, besides the tables above:

- **The lower divisions are viable** through central money (`TierEconomics`), overdrafts and credit, and parachute
  payments of £3m and then £1.5m.
- **A transfer fee is capped** at an eighth of the buying club's wage bill, which stops rich clubs bidding ever higher.
- **The user has the first look at free agents.** A computer club signs one before the user's window only for a role
  it's short of or to field a legal side, and at most one a round. The board's wage budget is 75% of income.
- **Money follows popularity** through the crowd's steep popularity factor (see "Crowds"), concessions and the boards'
  crowd-based budgets.
- **Money buys quality:** a club with money to spare pays above the going rate, signs for a smaller upgrade, and keeps
  the players it pays well, since they ask as much again to move sideways (see "Transfers, contracts and loans").
- **But less of it the more a club has:** players and sellers ask a rich club more, and a pavilion beyond the graded
  best costs ever more, so a rich club's balance levels off (see "Where the money goes").

The report counts each side of a club separately: the men's figures take only the men's lines of a ledger, and the
women's sides are shown on their own. Their lower divisions' spreads are wide because some sides are a town club's and
others a county's.

### Spending a surplus

A computer club counts as having a surplus whatever it has in the bank beyond a season's wages
(`ComputerClubPolicy.surplus`), and nothing while it's in administration. It spends it three ways, all in keeping with
what a club can already buy. The user's club is left alone: it does its own business, so none of this is done for it.

- **Its ground.** Each pre-season, once it has started whatever grading or a full ground needs, it improves the ground
  in cash from its surplus, and may have several works going at once (at most four started a pre-season): more seats
  if its crowds filled the ground on a quarter of its recent days (its limited-overs days selling out is enough, though
  its four-day crowds never fill it), floodlights, the pavilion, which brings its players on, beyond the graded best
  as its surplus covers each standard's doubling cost, and hospitality boxes until it has one for every 400 seats, ten
  at a time. A box earns its cost back in a few seasons at
  the top, so popular clubs with full grounds earn more from it, as the user wants.
- **Its staff.** Each winter its medical, youth and ground staff go from its division's standard towards twice it as
  its surplus grows, reaching twice it at five seasons' standard staff spending (£8.75m in the County Championship).
  Twice the standard is where each is worth the most (`Medical.MOST_MEDICAL_SHARE`, `Groundkeeping.MOST`, and an
  academy's growth), so nothing is spent that buys nothing. Coaching is what its coaches cost, which the coaches'
  market decides.
- **Its players.** The premium a club pays over the going rate goes up to 2.5, so that a wage bill can reach the
  board's budget, which counts a quarter of the balance. A club still signs for its smallest upgrade at a premium of
  1.5 (`ComputerMarket.UPGRADE_PREMIUM`): beyond it, money keeps a side together and pays its players well, but doesn't
  buy it ever more of the best, which is what keeps the title share within its limit. Bigger grounds and boxes alone
  earn popular clubs more than they cost, so only wages are big enough to take the money. A premium of up to 3 takes
  the most successful club past the title-share limit and raises administrations, so 2.5 is the limit.

### Steep wages for the best

Wages are steep at the top (see "Transfers, contracts and loans"), so that a star costs a rich club what it can afford
and a poor one more than it can, the stars move to the clubs with money, and their wages take it. Up to five points
above a division's typical player a wage climbs gently; past them ever faster, to about eight times the average at
twenty points above and towards a limit of sixteen. Transfer values have their own, already steeper, curve; fees
follow wages only through the cap of an eighth of the buyer's wage bill.

Measured against a division's own typical player, the curve would have a lower division's best ask more of his club
than a higher division pays a player as good, since he's a star where he is and ordinary higher up. So a player at
least as good as a higher division's typical player asks no more than it would pay him (`MarketBook.goingRate`).

A saved career keeps its contracts' wages; new contracts and renewals follow the curve. Contracts run three seasons at
most (four for a founded world's), so a saved career settles within about three seasons. A founded world's wages come
from its own generator (`RosterGenerator`).

The richest County Championship club holds about £50m to £60m after the first few seasons (see "Where the money goes"). The middle of the
division has few stars to pay, and a club's wage bill follows its budget only as contracts come up.

### Where the money goes

A rich club earns more than it can spend on a better side: it may pay at most two and a half times the going rate,
there are only so many good players, and wage bills catch up only as contracts come up. Computer clubs' owners once
took half of anything beyond two seasons' wages as a dividend, which kept balances level but left the user's club, which
paid none, piling up money with nothing to spend it on. Instead, three things now take a rich club's money, the user's
and the computer's alike:

- **Less income at the top.** Sponsors pay 40% less in the top three divisions than they did, and concessions 10% to
  25% less (`TierEconomics`). Sponsors were cut most, as they pay the square of a club's popularity and so are most of
  what the richest clubs have to spare; Division Three, whose clubs have little to spare, is as it was.
- **Rich clubs pay more** for players, in wages and fees (`market.Wealth`, see "Transfers, contracts and loans"), so
  that money still buys a better side, but less of one the more a club has. It also drains a rich club's bank as its
  players' contracts come up.
- **A pavilion beyond the graded best** (see "The stadium"), each standard costing twice the last and a share of that
  every year, so that a club always has something to spend on, which buys a little more however much it has spent.
  Computer clubs build it as their surplus covers it.

The money a club pays its owners in older saves stays on its ledger as a dividend, which counts as neither earnings nor
a running cost.

In a run of 20 seasons of 4 careers the median County Championship balance after the winter is about £17m in the
first third, £21m in the second and £30m in the last, against £33m, £55m and £80m with neither the dividend nor these,
so its growth slows to a little over £1m a season by the end and the richest club holds about £50m to £60m. A
computer club spends about £3.3m a season on building in the County Championship, twice what it did, most of it on
the pavilion. A runner of 20 seasons is short and its figures move by several million from one change to the next.

### Alternatives dismissed

- **Cutting income alone**, sponsors by 40% and more, slows the growth of balances by about a third but doesn't stop it:
  a club's wage budget is three quarters of its income, so a cut comes back partly as lower wages, and cutting until
  the richest stop gaining pushes the poorest into administration. Deeper cuts also raised fee inflation to +42%.
- **Measuring riches from one season's wages, in every division,** sent National League clubs into administration:
  their wages are so small that modest savings had them asked twice the going rate.
- **Upkeep of 8% of a standard's cost** beyond the graded best, rather than 5%, gave no flatter balances than the
  noise between runs.

- **A premium on the player's own wage** (up to 1.75 on 80% of the budget) compounds with every move and more than
  doubles the mean wage within a career.
- **A premium cap of 1.75 with an upgrade of two points for the richest** gives the most successful club 47% of titles.
- **A lower premium cap** (1.5 on 60% of the budget) without a bigger appetite for upgrades does little.
- **A transfer fee cap of an eighth of the bill a club means to have**, rather than of what it has, takes fee inflation
  to +23% without widening the wage spread.
- **Letting the clubs that pay most shop first** raises the title share for no wider spread.
- **Board budgets above 75% of income** (80%) give the richest clubs more titles and raise fees faster.
- **Milder wage curves** (steepening from six or eight points above the typical player) leave the median balance about
  £11m higher by the sixteenth season.
- **Steeper ones** (a limit of twenty) give the most successful club 45% of titles and a best wage past £18m, and with
  a premium limit of 2 fees rise by 28% and the title share reaches 52%, since the limit holds back what the rich pay.
- **Cutting income at the top** instead of steepening wages would undo part of making the economy unequal.
- **Banking less of the balance in board budgets** would only shrink budgets nobody reaches.

## Technical design

### Where the code goes

- **`career.model` (api).** `Club`, `Ground`, `Division`, `Fixture`, `LeagueTable`, `Ledger`, `Contract`, `Loan`,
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

The user's match is played as the simulation would play it. `league.cricket.OwnMatches.prepare` gives it the setup's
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
  totals, for the fixture lists' scores (`245 & 180/6`), without the figures. A result saved without inningses reads back with none, and is shown by its sides' totals.
- a format version. Only saves of the current one are read: older careers are refused rather than brought up to
  date, and the client is told on the page that starts a career.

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
closing, a bid, contracts running out, the season's end, a new season, a job offer or a sacking. Weeks that bring only
news (a sponsor's offer, building finished, a loan nearly paid) are played through, and the hub shows what they
brought (`docs/background-weeks.md`).

## Known issues

- **The CI timeout is 25 minutes**, generous against a build of 8 to 10.

## Boards, grounds and Continue

- **Sackings.** A board's confidence moves with results against the target (a club within two places of it, which is
  chance, isn't marked down), the bank, the wage bill (a little over budget is a niggle, far over a worry) and crowds.
  Each board has its own patience: the confidence it sacks below is 20 give or take 6, and how hard it feels a bad week
  is 0.75 to 1.25 times the usual, both drawn from a generator of the board's own, seeded by its club and manager, so
  they're steady and use nothing from the calendar's streams. Boards therefore reach their verdicts in different weeks.
  The target is about one manager in ten sacked a season (computer and user alike), with the season's end adding a few
  more with the retirements. Missing a cup target costs 3.
- **A manager's own matches.** An `Appointment` records the league matches its manager has taken charge of and how many
  the club had played at the last review, so the eight-match grace period counts from the manager's first match, not
  the club's. Accepting a job counts from the club's matches that week. A save without this reads its managers as
  settled.
- **Grounds.** Seats cost by band within one project: the first thousand are benches and temporary terracing (£120
  each), then £280, £450 and £600, so a National League club's 1,600 seats to Division Three's grading cost about
  £290,000 against a credit limit of £350,000 (Division Three's is £1,200,000). A computer club that can't pay for the
  whole stand builds it in phases of 250 seats (`BuildingProject.PHASE_SEATS`), so it works towards its grading instead
  of waiting.
- **The club picker** shows where the seed's pre-history leaves each club (`PreHistoryBeginnings` keeps the last four
  seeds' beginnings, so founding the career doesn't play the history again).
- **Posting a squad or market form** always redirects; a refusal goes back to the player's page with the reason in a
  `notice` parameter, and a counter-offer's terms go in the address too.
- **Continue.** The time is the matches' own, and `ContinueSpeedTest` guards it, loosely. The remaining costs are the
  quadratic rebuilds of the pitch's footmarks and learnt patches, and the bowler chooser's tiredness replays, each
  over; an incremental form would need the match to keep them.
