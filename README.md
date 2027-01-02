# subtle-tungsten

A cricket simulator.

## Requirements

- JDK 25+
- Maven is provided via the wrapper (`./mvnw`)

## Building

```sh
./mvnw verify
```

The build creates the SQLite database `subtle-tungsten-main/src/main/resources/db/static-data.db` from
`schema.sql` and `teams.sql`, then generates the jOOQ classes from it into `target/generated-sources/jooq`.
Neither is checked in, so run a build before opening the project in an IDE.

`MatchFlowIntegrationTest` starts the app on a random port and plays an innings end to end over HTTP and STOMP,
so `./mvnw verify` doubles as a smoke test. It also writes a JaCoCo coverage report to
`target/site/jacoco/index.html` in each module, and fails if a module's coverage drops below 90% of lines or 85% of
branches. The DTOs, the generated jOOQ code and the `main` entry points aren't counted. Run `./mvnw clean verify` when
you care about the numbers: JaCoCo adds to the data from earlier runs.

Coverage doesn't say whether a test would notice a change, so the rule packages can also be mutation tested, on demand
(see `docs/mutation-testing.md`):

```sh
./mvnw -Pmutation process-test-classes
```

Some of the pages' JavaScript has tests of its own, which Maven doesn't run. With Node 22 or later, and nothing to
install (see `docs/js-tests.md`):

```sh
node --test 'subtle-tungsten-main/src/test/js/*.test.js'
```

## Browser tests

The Playwright tests in `e2e/` check the 3D stage and the page flow in a headless browser. They need Node 22 or later and
run the built jar:

```sh
./mvnw package -DskipTests
cd e2e
npm ci
npx playwright install chromium-headless-shell
npm test
```

CI runs them in their own job. `docs/browser-tests.md` says what they cover. CI also compares screenshots of the 3D
stage with stored ones; `docs/screenshot-comparison.md` says how to update them.

## Running

```sh
./mvnw install -DskipTests
./mvnw -pl subtle-tungsten-main spring-boot:run
```

The install is needed once (and after changing the `career-core` or `subtle-tungsten-api` module) so the main module can find it;
`spring-boot:run` can't run from the parent pom, which has no main class, so don't add `-am` to it. After changing
only the main module, `./mvnw -pl subtle-tungsten-main -am install -DskipTests` is a shortcut (`-am` is fine with
`install`).

Then open http://localhost:8080.

It runs only on your own machine for now; `docs/cloud.md` plans a hosted copy for a few testers.

The app writes each change to a match to a SQLite file, `~/.subtle-tungsten/matches.db` by default
(`subtletungsten.matches-db`), and reads it when it starts, so matches survive a restart. A failed save is tried again after the next change, or when
you next open the match or the main menu. If saving a match fails 10 times in a row
(`subtletungsten.save-failure-alert-threshold`, at least 1), its pages and the main menu warn you; play carries on.

The file is in write-ahead-log mode, so while the app is running, recent saves are in `matches.db-wal` next to it. To
back it up, stop the app first, or use `sqlite3 matches.db ".backup copy.db"`: copying the files while it runs can give
an inconsistent copy. Keep it on a local disk, as SQLite can't use the log on a network filesystem.

To check the League's economy and points balance, run `org.merrihurst.subtletungsten.simulate.EconomyRunner` with
`[seasons [careers]]` (default 20 seasons of 4 careers). It plays computer-managed careers headless, in parallel, and
prints each check against its target. It is slow (a CPU-hour or more); `docs/league.md` says how to read it.

A weekly workflow runs that and the innings simulator's calibrations, and records what's off target in an issue
(`docs/balance-report.md`).

To time how long a match takes to simulate, run `org.merrihurst.subtletungsten.simulate.FixtureBenchmark` with
`[matches [rounds [formats]]]` (default 40 matches of each format, best of 7 rounds). It plays the same fixtures every
time on one thread, and prints a checksum of their results, which a change meant only to be faster must leave alone.

To time a whole career instead, run `org.merrihurst.subtletungsten.simulate.CareerBenchmark` with `[seasons [seed]]`
(default 3 seasons, seed 1000), and `--ahead` to decide each of the user's weeks ahead first, as the app does. It
plays a career headless, as the economy runner does, and prints how long founding it and each season took, with a
checksum of every result. Nothing is warmed up, so the first season is the slowest. With
`-Dsubtletungsten.native-library=` and the path of the Rust library, the port plays the fixtures.

The simulator's neutral innings are also written in Rust, in `subtle-tungsten-native` (see "The engine in Rust"
below), which plays each seed ball for ball as this one does and far faster.

To run the batch innings simulator instead, run `org.merrihurst.subtletungsten.simulate.InningsSimulatorRunner`.
For each format it also prints a calibration report: runs per innings, balls per wicket, the share of runs in
boundaries and the dismissal mix against rough target ranges, then each player's batting and bowling figures.

Each format is then simulated again in detail, as the app plays: each innings draws a pitch, taken half way through a
match, and every ball is aimed, landed and judged by where it landed. That report adds how often bowlers hit their
target, and what came of each length and of balls on cracks, low patches, high spots and rough.

Last, each format is played as whole matches, with each innings on the pitch the earlier ones left: worn by the time
gone and scuffed by every follow-through. That report compares innings by their place in the match, with runs per
wicket against the first innings' and the spinners' share of the wickets.

### Ball calculators

The app decides each ball with `AttributeBasedBallCalculator` by default. It weighs the batter's seam, spin,
aggressive and defensive abilities against the bowler's style and speed. To use a different calculator, activate one
of these Spring profiles (only one at a time):

| Profile            | Calculator                                                        |
|--------------------|-------------------------------------------------------------------|
| `probabilityBased` | `ProbabilityBasedBallCalculator`: overall ratings only (the default before attribute-based calculation) |
| `wicketOnly`       | `WicketOnlyBallCalculator`                                        |
| `wicketLikely`     | `WicketLikelyBallCalculator`                                      |

For example: `./mvnw -pl subtle-tungsten-main spring-boot:run -Dspring-boot.run.profiles=probabilityBased`.

The batch simulator always uses the attribute-based calculator. The profiles don't apply to it.

### Single matches

By default the app is about careers. A single match between two of the international teams, outside a career, is only
offered with the `singleMatch` profile, which can be combined with the others:

```sh
./mvnw -pl subtle-tungsten-main spring-boot:run -Dspring-boot.run.profiles=singleMatch
```

The main menu then has New match, and its pages (`/teams` and `/selectXI`) are served; without the profile they're
404s. A match already started, in a career or before the profile was turned off, is played and listed as before.

### Key moments in 3D (development)

`docs/3d-moments.md` describes the few seconds of 3D that the balls that matter get, and a career's title, cup or
promotion. To look at its stage (`static/moments3d.js`) without playing until one turns up, run the app with the
`dev` profile, which can be combined with a calculator's:

```sh
./mvnw -pl subtle-tungsten-main spring-boot:run -Dspring-boot.run.profiles=dev
```

Then open http://localhost:8080/dev/moments. It plays a made-up moment of each kind (bowled, LBW, three catches, a
four, a six, the reviews, run outs, milestones and so on) to a right- or left-hander, from a right- or left-arm bowler
of pace or spin. The scripts are the server's director's, of made-up balls (`DevMomentBalls`), at
`/dev/moments/script/{kind}`, so what is shown is what a match would send. A season's moments are the director's too, at
`/dev/moments/season/{kind}`. The page and its script (`src/main/resources/dev/moments.js`) aren't served without the
profile.

Query parameters choose what is played and show single frames, which is how the drawing is checked with a headless
browser:

| Parameter | Meaning |
|---|---|
| `moment` | `bowled`, `lbw`, `caughtSlip`, `caughtDeep`, `caughtBehind`, `four`, `six`, or a review: `reviewOut`, `reviewOverturned`, `reviewLeg`, `reviewOff`, `reviewMissing`, `reviewCall` or `reviewCatch`; or `stumped`, `missedStumping`, `runOut`, `runOutDirect`, `runOutSecond`, `dropped`, `droppedSlip`, `hitWicket`, `fifty`, `hundred`, `fiveFor`, `winningRuns`, `finalWicket`, `ramp`, `reverseSweep`, `switchHit`, `noBall`, `hitOnBody`, `hitOnHead` or `hitOnGlove`; or a season's: `seasonLeague`, `seasonCup` or `seasonPromotion` |
| `seed=1988` | Another of the same season's moment; an even one is in the evening |
| `hand=left`, `arm=left`, `bowler=spin`, `wrist` or `medium` | A left-handed striker, a left-arm bowler, and the bowler's pace |
| `name=Jones` | Who bowls the ball, as each bowler's action is their own |
| `category=women` | A women's match: the players drawn as women, the ball a little smaller, and bowled at women's speeds inside the women's rope |
| `w=3.5` | Shows the one frame that many seconds into watching the moment, as an image |
| `t=2600` | Shows the frame at that time in the script, in milliseconds, as an image |
| `camera=SIDE_ON` | Films everything with one camera: `BEHIND_ARM`, `SIDE_ON`, `STUMP`, `FOLLOW_BALL`, `WIDE`, `CATCH`, `UMPIRE`, `CELEBRATION`, `STRIKER` or, for an LBW review, `TRACKING` |
| `from=3,1.1,8.2&at=0,0.8,8.9&fov=30` | Films everything from a camera placed anywhere, in metres |
| `stroke=PULL` | Has the striker play that stroke, whatever the ball |
| `reach=1.7` | Has a catch taken that far from the catcher, which makes it a dive |
| `sky=rain` | Another sky than the ground's: `clear`, `cloudy`, `overcast` or `rain` |
| `ball=pink` | A day-night match's pink ball |
| `salute=1` | Has the striker raise the bat after a six, which is the easiest place to look at the bat |
| `played=1` | Plays the moment through, then shows its last frame and how it ended |
| `script=/some.json` | Plays a `MomentScript` fetched from there instead of a made-up one |

For example:

```sh
firefox --headless --screenshot bowled.png --window-size=1280,720 \
    'http://localhost:8080/dev/moments?moment=bowled&t=2900&camera=STUMP'
```

### Main menu, and between innings

The app opens on a main menu: start a new match, or pick an earlier one from the list to carry on with it or look back at
its result. Every other page has a **Main menu** button. Matches belong to your browser, which a cookie identifies for a
year after its latest visit, so closing the browser doesn't lose them, and nor does restarting the server.

The toss page lists both XIs. The page after an innings shows its score and best players, and the target when the chase
is next; the result page shows each side's scores and the match's best batting and bowling.

### Choosing the ground

A match is played at the neutral ground unless you pick one of the clubs' grounds, or the cup final's, on the form
where you choose the teams. The list gives each ground's boundary and the sort of pitch it tends to produce: a club's
ground usually prepares its own sort, and the neutral ground any sort as before. Neither side is at home. The pages
for picking the XI and the toss name the ground, and the 3D replay shows its rope and stands, half full of a neutral
crowd. The boundary doesn't yet change how the match plays.

### Picking your XI

Choose 11 of the squad, including a wicketkeeper, and put them in batting order. With more than one wicketkeeper in the
XI, choose which of them keeps; the others can bowl. Confirming the XI takes you to the match's own address, so a
refresh or a second click doesn't start another match. Going back and changing the XI changes that match until the coin
is tossed.

### Careers

The main menu's Career card starts a career in the League: choose a club, or start as an unknown manager with a
National League club, and a seed (the same seed makes the same world). The hub shows where your club stands, the news
and what the world is waiting for, with a press preview of your next fixture (see `docs/press.md`). Continue plays on through the weeks to your next fixture, the end of the mid-season window,
the end of the season or the next pre-season, and the hub then shows every result and all the news of the weeks it
played. Your own fixture can be played as a real match, which Continue then waits for, or simulated, which goes
straight on to the next stop with its result on the hub.
A fixture you play has the form your players carry, the home ground's pitch, and the weather and coin that its
simulation would have had.
There are pages for the tables, the fixtures and results, and the Challenge Cup. A manager without a club can apply
for jobs and accept offers. You can keep up to five careers, listed from the main menu ("Switch career or start another"), where you carry
on with any of them or delete one ([how it works](docs/several-careers.md)). The server founds only a couple at once. Bids and picks belong to the club they were made at, so they go when you move on, and
clubs make no bids for your players in a window's last week, when you couldn't answer. A season on your CV belongs to
the stint you held it in, even if you returned to the club the same year.

The club picker shows the division each club starts the career in for the seed on the form (the pre-history moves clubs
about, so it can differ from where a club began that history); after changing the seed, press "show the divisions for
it". Refused squad and market forms come back as a redirect with the reason on the player's page, so refreshing never
sends one twice. Boards judge a manager by the matches they have taken charge of (a manager hired in week 16 gets the
same eight-match grace as one hired in week 1), differ in patience, and are tuned so that about one manager in ten
is sacked in a season, spread across the weeks. A club filling a vacancy may headhunt a successful computer manager
from a lower division, paying their old club compensation (see `docs/league.md`).

The manager's pages: Board (targets, wage budget, the board's confidence and what is moving it, your reputation), Jobs
(offers, vacancies with your chance, who manages every club, and your CV through any number of clubs). Being sacked
stops Continue on a page that explains it and leads to the jobs. History pages: Season review (final tables, movement,
the cup, the top run-scorer and wicket-taker, and each competition's leading run-scorers, wicket-takers and
catchers, and each division's player, young player and team of the season, which raise what their winners are worth and
ask (see `docs/awards.md`), shown when a season ends), Honours (champions and cup winners by
season, back through the pre-history), Records (the career's best scores, figures, partnerships and chases, and each
club's all-time run-scorers and wicket-takers; see `docs/record-books.md`), Achievements (goals the manager has earned and those still to try; see
`docs/achievements.md`), and Clubs (each club's honours, records, past greats and ground).

The Squad page lists your players with their contracts, form, tiredness, injury-risk rating and whether a part-timer
can get the day off, with each player's career figures, season by season, who has got them out and whom they've got out (see
`docs/head-to-head.md`), their morale (leaving out, underpaying or de-captaining players unsettles them; see
`docs/dressing-room.md`), and the means to renew, release (paying half the wages left on
the contract in severance, shown before you confirm), lend and recall. Before each
match you confirm your side on its team sheet (short of eleven fit and free, you play with as few as eight, and with
fewer you concede): the XI in batting order, the wicketkeeper, the captain and the reserves
from those fit and free (at most two overseas players), starting from the selectors' side or your last side in the
match's format, as you prefer, with whoever can't play replaced, the ratings and figures that matter in the format,
and the pitch report and forecast for the match. The side you confirm is the one your match is played with, or
simulated with. Either way it carries its tiredness from earlier matches into the match, and a
bowler may be injured in it: they bat on if they can but bowl no more in the match, and are out for a spell after it.
The Market page searches the players of the League and the free agents, takes your
offers (a fee to their club, then terms to the player, each of which can be countered), arranges loans, and shows the
transfer window, which is open in the pre-season and in weeks 12 and 13; free agents can be signed at any time. Clubs bid
for your players in those windows, and you accept, refuse or ask for more. Continue stops when a bid arrives, when the
window's last week comes, and two weeks before the season's end if contracts are running out, since players you haven't
renewed leave. A computer club never trades for you. Before the season the computer clubs sign free agents only for a
role they're short of, so the players whose contracts have just run out are yours to look at first.

Careers are saved in `~/.subtle-tungsten/careers.db` (`subtletungsten.careers-db`), the last four weeks and the start
of each of the last ten seasons, so a restart picks up where you were. A career saved, or downloaded, by an older version
of the app can't be carried on: the app says so on the page that starts a career, and it's listed with
your others until you delete it.

A browser's open career can be downloaded from the list of careers, and uploaded on the page that starts a career, so that
clearing cookies needn't lose it. The file is signed with `career-files.key`, kept beside the careers database, and only
uploads to a server with that key ([how it works](docs/career-download.md)).

The Money tab has four pages for your club's finances. Finances shows the balance, the ledger by category for this
season and last, the wage bill against the board's budget, a forecast of the season's end, warnings when the club nears
administration, and bank loans (which can be paid off early). Ticket prices lets you set a price for each format
(four-day, one-day and T20), with an estimate of what each price would draw; the hub and Finances show the current
prices too. Sponsors shows your deals and the offers for each vacant slot, which arrive in the
off-season and whenever a slot falls vacant: accept one, ask for more (a sponsor may raise its fee, hold, or walk away),
or turn down a slot's offers. Offers left alone are settled by the club's commercial staff when you carry on. Stadium
lets you build or extend stands, floodlights, hospitality boxes and the pavilion, paid from cash or a bank loan, and
shows what the next division up asks of a ground. Offers coming in, building finishing and a loan nearly paid off are in the
news and on the hub, without stopping Continue, and the fixtures page shows the crowd at each home match.

### The League

A career plays in an alternate-history county pyramid of 70 clubs: four League divisions of twelve (the County
Championship at the top, then Divisions One to Three, with four-day and limited-overs fixtures each week) under two
National League regions. Each season the top two of a division go up and the bottom two come down, and the National
League champions swap with Division Three's bottom two; a club whose ground doesn't meet the grading of the division
above stays where it is. The world has a history before you arrive, so the clubs start with grounds, followings and
bank balances that history gave them, and the biggest
grounds already meet the grading of the division above. Everyone also plays the Challenge Cup. Clubs have finances (gate
money, sponsors, wages, loans and building work), squads that tire, get injured, develop and retire, a transfer market
with windows, and managers who are hired and sacked. Only Continue moves the world, a week at a time, as many weeks as it takes to reach the next thing for you.

### Ball-by-ball replay

The server bowls an over at once, and the innings page then plays it back a ball at a time. The score, the batters and
the balls of the over change with each one. The scorecard, the match summary, any break and the choice of the next
batter wait until the replay ends. The controls below the over buttons skip the rest of a replay or set its speed
(instant, normal or slow), which the browser remembers. It starts as instant if the system asks for reduced motion.
Refreshing or reconnecting shows where play has got to without replaying it.

### Commentary

The innings page keeps a commentary feed of the latest 10 overs, newest first, such as "Anderson to Smith, FOUR,
beautifully timed". It calls out wickets, dropped catches, missed stumpings, maidens, and each fifty a batter or a
partnership passes, and notes the dot ball that starts to build the [pressure](#pressure). It also remembers: a
hat-trick ball, the first boundary in 40 balls, a drop that proved costly, or the bowler who had the batter in the
first innings ([docs/commentary.md](docs/commentary.md)). A line appears when the replay reaches its ball, and
refreshing the page brings the feed back. The wording is picked from the match, innings, over and delivery numbers, so
a ball always reads the same, and it doesn't touch the random numbers that decide play.

### Match insight

As well as the score, the innings page shows the partnership at the crease, the last five overs, and how the pitch, ball and weather
are for the next delivery, e.g. a new ball, a soft one or one that's reversing (see [The ball](#the-ball)), or an
overcast sky (see [Weather](#weather)), and in a limited-overs match which phase the innings is in (see
[Powerplays and phases](#powerplays-and-phases)). These describe what the attribute-based calculator does; the other calculators
ignore them. The scorecard has tabs for the
batting, the bowling, the fall of wickets, a worm (total runs over by over, every innings of the match) and the run
rate. Each chart can also be read with a pointer or the arrow keys, or as a table. Like the scorecard, all of this
waits for a replay to end.

### Controls

Auto-play bowls overs one after another, replaying each as usual, for 2, 5, 10 or 20 overs, or until a wicket, the
next break, a bowling change (stopping before the new bowler's over) or an expensive over. It also stops at the end of
the innings, when you press Stop (or Esc), or if an over is refused. With "Captain decides wickets and reviews" ticked
(the default), the computer's captain sends in the next batter and decides any [review](#reviews) for your side, and
says so; unticked, play stops for you to decide. "Until a wicket" always stops at a wicket. Play goes on through breaks
after a longer pause, except when playing until the next break. Milestones are shown but don't stop it. When your side
is bowling, your chosen bowler takes the first over and the computer's captain picks for the rest.

The bowler list shows each bowler's figures, the overs they have left in a limited-overs innings, how tired they are
(and what that takes off their bowling rating, counting any tiredness a league match's players brought into it),
who is injured, and who the captain would bowl. On a narrow screen it opens from
"Choose a bowler".

The innings page has keyboard shortcuts, e.g. N for the next over, P to start or stop auto-play and S to skip a
replay. Press ? to see them all, or to switch the single keys off. On the career's hub N presses the main button
(Continue, Pick your side, Play it or Back to the match).

### Atmosphere

A picture of the ground shows the fielders and where each ball of the over went, with the latest picked out. The commentary
names the same places, and says when the field changes. Where each ball went is the engine's: it aims the shot at a
part of the ground by the ball's line and length, judges the field there, and places the shot by the result
(`Strokeplay`, see `docs/shot-direction.md`). A ball saved before that has its direction made up by `ShotDirection`,
from the match, innings, over and delivery numbers, so it's the same after a refresh. Its title hides or
shows the picture, which starts hidden on a narrow screen. Wickets, fours and sixes light up the scoreboard, without
movement if the system asks for reduced motion. The Sound switch by the picture, off until you turn it on, adds bat,
crowd and stumps noises, synthesised in the browser. The browser remembers it.

The balls that matter are played in 3D for a few seconds, over the picture of the ground (or over the scoreboard when
the picture is hidden), before their result is shown. "3D moments" beside the Sound switch chooses how many: off, big
moments (the default), or every wicket and six. Skip, or the S key, ends one, and its own buttons make it fill the
window. They're played at every replay speed: at instant, the rest of the over is shown at once around them. None is
played when the system asks for reduced motion, or in a browser without WebGL, where the page plays as it did before.
`docs/3d-moments.md` has the plan.

### Batting aggression

When your side is batting, each batter at the crease can be told to attack, play neutral or defend (and a new batter
can be sent in with a choice). Attacking scores more, with a bigger share of 4s and 6s, but gets out more; defending
the reverse. The batter's aggressive ability (when attacking) or defensive ability (when defending) decides how much
they gain and how little it costs; `Approach` has the numbers. The probability-based calculator uses the
overall rating instead.

The computer's side, and both sides in the batch simulator, choose their approach before each over from the match
situation (`SituationalBattingApproachChooser`). They attack when a chase needs well above a normal rate for the
format and in the death overs (the last fifth) of a limited-overs innings. In a T20 the openers also attack the
powerplay, until one of them is out. They defend when only the tail is left with plenty of overs to bat, and in a Test
when the target is out of reach or the wickets to chase it are gone, to save the draw.

### The computer's captain

When a wicket falls and the computer's side is batting, its captain usually sends in the next in the order, but:

- **Nightwatchman.** With 8 overs or fewer left in a day of a multi-day match (not the last), and a specialist next in
  while another is at the crease, the best defender in the lower order goes in instead.
- **Hitters.** In the death overs, or chasing well above a normal rate (in a Test, only while the target is in reach),
  it promotes the biggest power hitter (see [Batter traits](#batter-traits)) who isn't much worse a batter.

It declares a Test innings once it has a big total, which shrinks as the match goes on. With two days' overs or fewer
left, it declares a first innings of 300, or a second one that leads by 150. Setting a target in the third innings, it
declares once the chase would take a rate the other side can't expect to reach in the time left. `DeclarationRule` has
the numbers.

The batch simulator uses the same captain.

### Getting set

A new batter is more likely to get out and less likely to score: on their first ball, about twice as likely to get out
and four-fifths as likely to score as once set. The effect fades over their first 30 balls, most of it in the first 15.
A set batter is a little better than the format's average odds, so innings totals stay about where they were before
getting set counted. `Temperament` has the numbers.

### Concentration and nerves

How long a batter has been in, and how near a milestone, matter too. All of it is worked out from the scorecard, so
seeded simulations draw the same numbers as before:

- **Breaks.** Lunch, tea and stumps unsettle a set batter, who starts again as if they'd faced 20 balls, so is a
  little more vulnerable for the first ten or so balls after it. A batter still getting set gains nothing from the
  break. Only multi-day matches have breaks, which include
  [stoppages for the weather](#rain-and-bad-light).
- **Long innings.** After 150 balls a batter's concentration starts to go: they're a tenth more likely to get out for
  every hundred balls beyond that, up to three tenths.
- **Nervous nineties.** Within ten runs of a hundred (or two hundred, and so on), a batter is 15% more likely to get
  out and 10% less likely to score off a ball. In the five runs before a fifty, it's half that.

To keep innings totals where they were, a set batter in a Test or a 50-over match is a little harder to get out than
before these counted.

### Pressure

A run of dot balls puts the batting side under pressure, and a batter is then a little more likely to get out. The run
counts every legal ball the side scores nothing off, whoever faced it, and carries on through a wicket, as the new
batter walks in to the same pressure; any run ends it, extras included. A run of dots is ordinary in a Test, so the
pressure only starts after 8 in a row there, and after 4 in a 50-over match and 3 in a T20. Each dot after that adds 4%
to the chance of a wicket, up to 20% after five more. A partnership that has lasted a while takes the edge off: the
chance falls evenly to 10% lower once the pair have faced 60 balls together in a Test, 36 in a 50-over match or 18 in a
T20. Settled partnerships are commoner than long runs of dots, so the wicket odds are 6% higher to start with, which
keeps innings totals where they were before pressure counted.

The pressure is worked out from the balls bowled so far, not drawn, so it doesn't change how many random numbers a ball
uses. Both the attribute-based and probability-based calculators apply it; `PressureOdds` has the numbers. The commentary
says when the pressure starts to build.

### The ball

Each innings starts with a new ball, which helps seamers for its first 15 overs. Over the next 10 it goes soft, which
helps the batters. Once a Test ball is 40 overs old it starts to reverse swing for fast and fast-medium bowlers,
fully so by 60 overs. A 50-over innings uses a new ball from each end, so each is only 25 overs old by the end, and
neither reverses. In a multi-day match a new ball also races off the bat, and spinners can't grip it, while an old
one is slower off the bat and grips for the spinners (`BallWear`).

In a multi-day match another new ball is due after 80 overs, and the fielding captain may take it then or at any over
after. When your side is bowling, the bowling card offers it between overs, with your captain's advice. The
computer's captain keeps the old one while it has taken a wicket in the last 6 overs, or while its spinners are on
top, unless 7 wickets are down, and never beyond 100 overs. `docs/new-ball.md` has the design.
`AttributeBasedBallCalculator` has the numbers; the other calculators ignore the ball.

### The roller

In a multi-day match the side about to bat chooses a heavy roller, a light one or none, before each innings but the
first and before each day's play after the first. The heavy roller flattens the pitch for about the first 20 overs, but
early in a match it brings up moisture for the seamers, and on a dry, cracked pitch it hastens the break-up. The light
one does half as much of each. You're offered the choice between innings and before the day's first over, with your
captain's advice, which is what's used if you simply play on. `docs/roller.md` has the design.

### Weather

Each match draws its weather when it's made, from its own random numbers rather than those that decide the balls, and
keeps it, so it survives a restart. The XI is picked knowing the forecast and the pitch, as the pages for picking a
side report both before the match is made: a career's come from the fixture's seed, and a single match's from the
selection form's token, so the match gets the ones the form showed. The toss page gives the forecast again, and the
innings page's conditions say what it's doing now.

- **The sky.** Each day is clear (40%), cloudy (40%) or overcast (20%); in a Test, a day keeps the day before's sky
  half the time. Under cloud cover the ball swings, which gives seamers 6 bowling rating points. Under clear skies it
  doesn't, which costs them 3. Overcast days come half as often as clear ones, so seamers do about as well over many
  matches as before the weather counted. Spinners don't care about the sky.
- **Dew.** Some limited-overs matches are played into the night: 40% of T20s and 30% of 50-over matches get dew under
  the lights, and a Test never does. It settles for the second innings, and the wet ball is hard to grip: spinners lose
  8 rating points and seamers 4, so a side chasing in the dew scores about 5% more.
- **The wind.** About 70% of matches have one, shifting a little from day to day. Hits with it carry further and hits into
  it are held up, it helps the ball swing one way and hinders the other, quicks like it behind them and spinners in
  their face. An arrow on the picture of the ground shows which way it blows for each over
  ([docs/wind.md](docs/wind.md)).
- **The time of year.** In a career the chances above are a whole season's average. April is cloudier and wetter with
  green pitches, July clear and dry with roads, and by September the squares are worn and turn, while the light goes
  early (`docs/time-of-year.md`). The selectors lean to seamers in spring and spinners late on, and the team sheet
  says what the month usually brings.

The computer's captain bowls first on winning the toss when dew is forecast, on a green seamer, or on a balanced pitch
under an overcast first day. Otherwise it bats, in a T20 too: it used to chase in every T20, as real captains like to,
but the side chasing without dew wins only 48% (below), so it no longer does. Bowling first in the dew doesn't make the toss decide the
match: between equal sides (`DewTossCalibrationTest`, 2,000 fixtures of each format), the side that won the toss and
chased in the dew won 54% of the decided 50-over matches and 56% of the T20s (of about 600 and 750, so within about 4
points), against 49% (50 overs) and 48% (T20) for the side chasing without dew. A super over to settle a cup tie comes after the
match, so it's played in any dew that was forecast for it (`Match.weatherAfterPlay`).

Cloudy with no dew is the neutral weather, which plays exactly as matches did before the weather counted; matches saved
before then load in it. The batch simulator plays every innings in it too, as it plays them on a midway pitch, so its
results don't change. `AttributeBasedBallCalculator` has the numbers; the other calculators ignore the weather.

### Day-night matches

A Test or a four-day match can be a day-night one, ticked on the teams form. It starts in the afternoon, breaks for
dinner and tea, and ends under floodlights with a pink ball, which swings and seams more from twilight on, most of all
when it's new. It seldom reverses and gives spinners a little less. Bad light never stops play, though rain does. The
computer's captain keeps a new ball for the lights, declares to bowl under them and sends in a nightwatchman earlier. In
a career, one round of the County Championship a season is day-night at the grounds with floodlights, which draws bigger
crowds. `docs/day-night.md` has the design.

### Rain and bad light

Rain and bad light cost overs, whichever ball calculator is in use. They're drawn with the weather, from the skies, and
saved with the match; neither you nor the computer's captain knows of a stoppage before it comes. Clear days are never
interrupted, and the batch simulator never stops.

- **Multi-day matches.** A day sees rain with a 20% chance if it's cloudy and 50% if it's overcast, starting at any time
  and lasting up to the rest of the day. It may also close up to 15 overs early for bad light (10% cloudy, 25%
  overcast). The overs are gone for good, with no extra time to make them up, so a draw is likelier: a Test loses about
  25 overs on average. Play only stops between overs. The page says what was lost, and that counts as a break: it rests
  the bowlers and unsettles set batters. A change of innings made during a stoppage costs nothing extra.
- **Limited-overs matches.** Rain only delays the start (10% of cloudy days, 30% of overcast ones), and both sides lose
  the same number of overs, so the target is still one more than the first innings' score. Each keeps at least 5 overs
  in a T20 and 20 in a 50-over match, with short delays much the commonest. The bowlers' allowance and the powerplay
  shrink with the innings. Once play starts it isn't stopped, as that would need a revised target. No match is abandoned.

### Reviews

Umpires sometimes get LBWs and catches behind wrong. About one batter in ten who's really out that way is given not
out, and about as many are wrongly given out, so innings totals stay where they were. Other appeals are rightly turned
down. Each side can review a decision that goes against it: the batting side when given out, the bowling side when its
appeal is turned down. A review shows what really happened, with no "umpire's call". Each side has 3 unsuccessful
reviews an innings in a Test and 2 in a limited-overs match; a successful one is kept.

When your side can review, play stops, part way through the over if need be, until you review or accept the decision
(R or A). All you have to go on is how sure your player is that the umpire is wrong. It tends to be right, but not
always. The computer's captain decides for its side by the same measure, asking more of its last review, and always
reviews a wicket that would end its innings. It decides for both sides in the batch simulator.

The umpire draws from a generator of their own, like fielding, and is perfect if the app is started with
`subtletungsten.umpiring-errors=false`. `FallibleUmpiring` has the numbers.

### Powerplays and phases

A limited-overs innings has three phases (`InningsPhase`). The powerplay is the first 10 overs of a 50-over innings and
the first 6 of a T20 (3 overs of a T10, the first 25 balls of the
hundred; see [match formats](docs/match-formats.md) for those and for setting the overs), with only two fielders allowed outside the circle: 30% more of the scoring shots go for 4 or 6,
a few more balls are scored off, and 15% fewer batters get out, as a ball hit over the ring lands safe: the wickets
lost are all catches. In the middle overs the field spreads, so boundaries are harder to find and scoring slows a
little. The death overs, the last fifth, keep the middle overs' field; the batters attack (see
[Batting aggression](#batting-aggression)), and 65% more of them get out, all of the extra ones caught, mostly on the
rope. So wickets fall fastest at the death and runs come dearest there, as in the real game, and a side that wins a
chase early has missed the costliest overs rather than the cheapest. A shortened innings has a powerplay in
proportion. A Test has no phases. `Approach` has the numbers; only the attribute-based calculator uses them. A T20's
base odds give a wicket 1 ball in 18, which the probability-based calculator shares.

### Handedness

A spinner turning the ball away from the bat is a little harder to face: an off-spinner or left-arm wrist spinner to a
left-hander, a slow left-armer or leg-spinner to a right-hander. It's worth 5 bowling rating points in the
attribute-based calculator. When the computer brings on a new bowler, it credits a spinner with half that for each
batter at the crease the ball turns away from.

### Accuracy and movement

Besides their overall rating, each bowler has an accuracy and a movement rating on the same scale. Accuracy is how
consistently they hit their line and length; movement is how much they swing and seam the ball, or turn it for a
spinner. Each counts for half its difference from the overall rating, on its own side of the ball in the
attribute-based calculator:

- An accurate bowler is harder to score off, so builds pressure (see [Pressure](#pressure)), and bowls fewer wides and
  no-balls: a fifth fewer for every 10 points of accuracy above their overall rating, and a fifth more for every 10
  below, between a quarter and twice as many. When the ball is landed, as in the app, accuracy instead makes it harder
  to score off by landing more balls on the target: the scoring edge's accuracy term is only for a neutral landing.
  Its wides come from where it goes too: an accurate bowler's line strays less, so fewer of their balls pass the
  batter beyond the wide line, and the wide rate's accuracy term is only for a neutral landing as well.
- A bowler who moves the ball is harder to stay in against, and makes more of the conditions that help movement: the
  new ball, reverse swing, cloud cover and a seaming pitch for a seamer, a turning pitch and turning it away from the bat
  for a spinner. Each 10 points of movement above their overall rating adds a fifth to what those are worth to them,
  and each 10 below takes a fifth away, between none and double. They lose more when the ball goes soft or the sky
  clears, too. Uneven bounce and dew are the same for everyone.

The regular bowlers in the squads are rated so that their two ratings average out near their overall one; anyone else
is as accurate, and moves the ball as much, as their overall rating says, and bowls exactly as before. The other
calculators ignore both.

The computer's captain plays to these strengths when bringing on a new bowler (`BowlerStrengths`). With the new ball or
under an overcast sky it favours its biggest swinger; when there's a run of dot balls to keep going, or a settled
partnership to tie down, its most accurate bowler. It credits a bowler who moves the ball with more of what the ball and
the pitch it expects can offer, and it picks to suit the weather: seamers under cloud, and away from the spinners in the
dew. It doesn't take a bowler off mid-spell for any of this. A bowler whose accuracy and movement equal their overall
rating is judged by them as before.

### Variations

A bowler picked to bowl also has more than one kind of ball: a wrist spinner the googly and the top-spinner, a finger
spinner the arm ball, and a seamer the slower ball and the cutter. They decide when to bowl it, by the format, the phase
and the batter, so slower balls come mostly at the death. A batter who doesn't pick it is likelier to be out and scores
less; one who does is better off than against the stock ball. Better batters, set ones, and those who have seen a lot of
it lately pick it more often. On average it helps neither side. The commentary names each one, and a player's card says
which they bowl. `docs/bowling-variations.md` has the design.

### Batter traits

Besides their other ratings, each batter has three traits on the same scale, so two of the same overall rating can score
in different ways:

- **Running.** A run needs both batters, so what counts is the pair's average gap between running and overall rating.
  Each 10 points of it above level gives the striker a fifth fewer run outs, and a fifth more of their scoring shots'
  share of 2s and 3s, at the expense of singles. Below level, the reverse. So one batter's running counts for half.
- **Power.** A batter with more power than their overall rating hits more 4s and 6s but scores off fewer balls; one with
  less rotates the strike. The two about cancel out in runs.
- **The short ball.** Only seamers quicker than 75mph test it, fully so from 90mph, where half the gap between the trait
  and the overall rating is added to the batter's edge.

When the computer brings on a new bowler, it favours a quick one if a batter at the crease is weak against the short
ball, by half of what the weakness is worth against that bowler for each such batter.

The batters in the squads rated 55 or more have their own traits; anyone else's equal their overall rating, and they bat
exactly as before. The other calculators ignore all three.

### Form

Each match draws every player's form: a few rating points up or down, added to all their batting abilities and their
bowling rating for that match. It's centred on zero with a spread of 6 points and never goes beyond 15, so the same XI
plays a little differently from one match to the next. The batch simulator draws form for each innings from its own
seeded generator, so its results are still the same every run. The wicket-only and wicket-likely calculators
ignore form. `Form` has the numbers.

### How wickets fall

Whether a ball takes a wicket and how the wicket falls are decided separately, so the mix of dismissals can change
without changing how often wickets come. The mix depends on the bowler, the batter and the conditions:

- Fast bowlers hit the stumps more often. Spinners get more LBWs, catches and stumpings, and only spinners and medium
  pacers, to whom the keeper may stand up, get stumpings.
- An attacking batter is caught, stumped and run out more often and bowled or LBW less; a defending one the reverse.
- Uneven bounce on a worn pitch brings more bowleds and LBWs for every bowler, and turn brings more for spinners, as
  the ball that skids on beats a batter playing for turn.
- Seam movement and the new ball find the edge rather than the stumps, so seamers' wickets go more to the keeper and
  slips. A brand-new ball turns a quarter of a seamer's bowleds and LBWs into catches, fading over its first 15 overs.
  An old ball reversing does the opposite for fast and fast-medium bowlers, with up to 15% more bowleds and LBWs.
- Batters in limited-overs cricket play at more balls rather than padding them away, so a T20 has about half a Test's
  LBWs and a 50-over match about three quarters, with catches making up the difference.

A neutral batter in a Test on a midway pitch with a ball 15 overs old gets the mix there was before conditions counted.
The probability-based calculator takes account of the format but not the ball, and the wicket-likely one of neither.
`DismissalMix` has the numbers. Each format's
caught, bowled and LBW shares land in the calibration report's target ranges.

### Fielding

Every player has a fielding rating out of 100, a speed in the field on the same scale, and wicketkeepers a keeping
rating too; 70 is an average international fielder or keeper, and anyone the database doesn't rate is average. The
ball calculator decides when a catch, stumping or run out comes; `Fielding` then decides who it goes to and whether
they take it:

- The keeper takes a quarter of the catches and every stumping. With a field set, the other catches go to a position,
  mostly close in and where the shots go. The best catchers stand closest and the quickest of the rest in the deep.
  Run outs go to better fielders more often, or with a field set, to quicker ones.
- An average fielder drops about one catch in eight, and an average keeper misses about one stumping in seven. The
  chance falls evenly to none for a 100-rated fielder and rises at the same rate below 70. Run outs are never missed.
  A dropped catch or missed stumping is a dot ball.
- The keeper's rating scales the byes in the same way: a 100-rated keeper lets none through, a 40-rated one twice as
  many as average.

The wicket odds are a little higher than they were before chances could be missed, so the rated squads score about
what they did before.

### The engine in Rust

`subtle-tungsten-native` is a Rust crate (no dependencies, and not part of the Maven build) that plays the batch
simulator's neutral innings: the ball calculator, the over and the innings, the computer captain's rules, the
bowlers' tiredness, the fielders and the umpire. It draws from copies of Java's generators and does its sums in
the Java's order, so a seed's innings is the same ball for ball. Set fields and careers are still the Java engine's
alone, and balls that land somewhere and whole matches are too but for the win chances below. Only the batch simulator can use the crate,
and the app's ball calculator, and each only when it's told to.

```
cd subtle-tungsten-native
cargo test --release
cargo run --release -- run --format TEST --innings 100000
cargo run --release -- bench
```

`run` plays seeds 1 to `--innings` on every core (`--threads` for fewer) between the determinism test's sides, or
`--bowling` and `--batting` files of a player a line (as in `tests/golden`), and `--women` plays the women's game.
`bench` times each format on one thread and on all of them. `NativeEngineHarness` (in the main module's tests)
times the same innings in Java with `bench`, and its checksums are the crate's when the two play alike.

The crate also finds the app's win chances (`src/playout.rs` and `src/landing.rs`, called by `NativeWinSimulator`) when
the app is given its library, as below. It plays whole matches on from a position, with their pitch,
weather, wind, tiredness and captains, but its matches agree with the Java's on average and not ball for ball.
`NativeWinChanceComparison` (in the main module's tests) measures how far its chances are from the Java's and how long
each takes, and with `rates` what `playout::tuning` should be after a change to how the engine scores.

Java draws form with McFarland's ziggurat, so the crate does too: `src/ziggurat.rs` follows his fast_prng (MIT,
`LICENSE-fast_prng`), and `tools/zig_tables.py` works its tables out from the mathematics.

To have the batch simulator's neutral innings (`massAnalysis`, so the innings simulator's first report of each format
and the balance report's odds) played by the crate, build it and give its program's path as
`subtletungsten.native-engine`, for example `--subtletungsten.native-engine=subtle-tungsten-native/target/release/innings-sim`
or the `SUBTLETUNGSTEN_NATIVE_ENGINE` environment variable. `NativeEngine` runs the program, which prints every ball,
and writes them into the same scorebooks the Java engine would have, so the reports are the same. Left blank, as it is
by default, the Java engine plays them. Innings in detail or in a wind, whole matches, sides that are captained or short
of eleven, and the app's own matches are never this program's.

To have the app decide the balls of its matches with the crate, and work out its win chances, give the path of its library as
`subtletungsten.native-library` (an absolute path, as `spring-boot:run` runs in the module's directory):

```sh
(cd subtle-tungsten-native && cargo build --release)
./mvnw -pl subtle-tungsten-main spring-boot:run \
  -Dspring-boot.run.jvmArguments=--enable-native-access=ALL-UNNAMED \
  -Dspring-boot.run.arguments=--subtletungsten.native-library=$PWD/subtle-tungsten-native/target/release/libsubtle_tungsten_native.so
```

The app then logs "Balls are decided by the native library" as it starts, and `NativeBallCalculator` takes the place
of whichever calculator the profile chose. It calls the library in the app's own process (`java.lang.foreign`), a ball
at a time, and with the same seed decides every ball as `AttributeBasedBallCalculator` does. Where a ball lands, the
field, the ground, the wind, the ball's wear, the light, bowlers' variations and unorthodox shots are still modelled in
Java, which passes what they come to across with the delivery. It's no faster: deciding a ball is a small part of
playing one in the app.

A career's other fixtures are played whole in the crate (`src/full/fixture.rs`), a few times faster than in Java.
`NativeFixtureSimulator` gives it everything in a `FixtureSetup` and rebuilds the match it played, which is the one
`FixtureSimulator` would have played, in every field of every ball, so the results, the scorecards and the seasons after
them are the same. A fixture it can't play is played by the Java engine, with a warning in the log. `FixtureBenchmark`
times it with `-Dsubtletungsten.native-library=` and the library's path, and its checksums are the Java engine's.

The win chances are: `NativeWinSimulator` plays each position out five times as often as the Java would, in about a
quarter of the time, and its chances are within about three points of the Java's. The positions that playout has no
rules for are played out by the crate's whole engine (`src/full/chances.rs`), twice as often as the Java would: women's
and day-night matches, matches of a set number of overs, super overs, sides with somebody hurt or missing, a review
waiting to be decided, and a limited-overs first innings after which rain has left the second a different length. It
draws what `WinSimulator` draws, so as many runs give exactly the Java's chances (`NativePositions`, in the main
module's tests, compares and times them). Only a match with two players of one name is left to the Java engine.

`NativePortGoldensTest` fails when the Java engine no longer plays what the crate's whole engine is tested against
(`tests/golden/full`), and says which class writes the file again. It needs no crate, so CI runs it.

The crate's tests check it against innings the Java engine wrote to `tests/golden`, and `NativeEngineGoldensTest`
fails when the Java engine no longer plays them (`NativeEngineTest` checks every ball of the scorebooks,
`NativeBallCalculatorTest` the calculator ball for ball over innings in detail and deliveries of every kind, and
`NativeMatchFlowIntegrationTest` the app's matches end to end, but only where the crate has been built, as
CI's "Rust engine" workflow does). After a change to how the engine plays, write them again with
`NativeEngineHarness goldens subtle-tungsten-native/tests/golden` and change the crate until its tests pass.

## Plans

- expose API such that a front-end could be a cricket game
