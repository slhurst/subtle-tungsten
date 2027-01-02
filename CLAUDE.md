# CLAUDE.md

A cricket simulator: a Spring Boot web app plus a batch innings simulator. See `README.md` for running it and for the
ball calculator profiles.

## Layout

- `career-core`, under `org.merrihurst.career`: the career's core (`docs/sports-framework.md`), a manager's career in
  any sport. It depends on no other module, nor on Spring or jOOQ, so the compiler keeps cricket out of it, and its
  `CouplingTest` what the compiler can't (names in comments, the core using `career.versus`). Most of it is tested
  through cricket's career in `subtle-tungsten-main`, which also checks its coverage (with its own tests). Its test-jar
  is shared with the other modules.
- `subtle-tungsten-api`: the domain model (`model`) and the client DTOs (`api.dto`). Despite the name it isn't only the
  API. Its test-jar is shared with the main module.
- `subtle-tungsten-main`, under `org.merrihurst.subtletungsten`: ball calculators (`engine.ball`: `BallCalculator`,
  `BallOdds` and the four calculators) are chosen by Spring profile. `BallOdds`
  holds each format's tables (`RunOdds`, `ExtraOdds`, `Temperament`, `PressureOdds`), and an `Approach` is what
  shifts them.
  Everything a calculator is told about a ball is in one `Delivery` record, passed to the single
  `BallCalculator.calculateBall`: a new influence on the ball is a new component there (and, if it's the same for a
  whole over, on `OverCalculator.Conditions`), not a new overload. Tests start from `Delivery.of` and
  `Conditions.of` and change what they need with the `with` methods.
- The pitch is a surface with places that play differently, and each ball a `Trajectory` that lands
  somewhere (`model.pitch`, `Delivery.landing`). `docs/pitch-model.md` has the design and what's still open.
- In a multi-day match the batting captain chooses a roller before an innings or a day's play (`Captain.rollIfDue`, by
  `engine.RollerChooser`), which whoever plays a match calls before each over. The choices are saved on the innings
  (`Innings.getRollings`), and `model.pitch.RollerEffect` is what they do to the pitch, worked out from them alone. An
  innings not started with `offerRollers` is never rolled, and plays exactly as before. `docs/roller.md` has the design.
- A match format is data (`model.MatchType`, a record), not an enum: rules with tables go by its `tempo()`, and
  anything counting an over's balls asks `ballsPerOver()`, which is five in the hundred. `docs/match-formats.md`
  has the design.
- A multi-day match may be a day-night one with a pink ball (`Match.dayNight`, a property of the match and not a format).
  `model.DayNight` is its clock (the light reaches the engine as `Weather.light`), `engine.ball.PinkBall` what the ball
  does and `engine.UnderLights` how captains play round it; none says anything of another match, which plays exactly as
  before. A career's are `league.cricket.DayNightRounds` (a slot). `docs/day-night.md` has the design.
- A tied match's super over is a `Match` of its own (`MatchType.SUPER_OVER`, which `MatchType.values()` leaves out,
  and `Match.superOver()`), so nothing in it counts towards the match it settles. `model.SuperOvers` puts the two together, and `Match.battingSide` and
  `Match.keepingToItsRules` hold it to three batters and a new bowler wherever an innings is started, restored or
  copied. Ties the user didn't play are still settled by `league.cricket.TieBreaker`. `docs/super-overs.md` has the
  design.
- A bowling side's field is nine `model.field.Position`s, relative to the batter (`Field`, `FieldPreset`,
  `FieldRestrictions`). `model.field.Position` isn't `api.dto.Position`. `docs/field-settings.md` has the design.
- `model.RainRule` revises a rain-hit limited-overs target, DLS-style, with constants fitted to this engine by
  `RainRuleCalibrationTest`, so a change to how the engine scores may need them refitted. `docs/rain.md` describes
  the rain and the targets.
- A match's wind (`model.Wind`, one a day in `MatchWeather`, the current one on `Weather`) is drawn by
  `engine.WindForecast`. `engine.ball.WindOdds` is what it does to hits, `engine.ball.Breeze` to bowlers, by end; every
  effect but swirling catches is worth as much one way as it costs the other, so averages hold. A calm plays exactly as
  before. `docs/wind.md` has the design.
- `engine.mind` is where decisions live. A `Captain` makes a side's: who bowls, how to bat, who goes in next,
  the field, reviews, declarations, the toss, the new ball, the follow-on and the roller. `RulebookCaptain` (the computer) asks
  the engine's rule classes
  (`BasedOnPreviousSpellBowlerChooser`, `SituationalBattingApproachChooser`, `BattingOrderCaptain`, `ReviewRule`,
  `DeclarationRule`, `TossChooser`, `NewBallRule`, `FollowOnRule`, `FieldChooser`). Where to aim is the bowler's own decision (`PlayerMind.plan`, by `TargetChooser`, which sets batters up with `SetUps`), whether the batter reads a set-up their own (`PlayerMind.readSetUp`, by `SetUpReader`), and how to play the field
  the batter's (`PlayerMind.read`, by `FieldReader`, judged against the standard field so that it changes nothing).
  The user takes their own side's new balls in a multi-day match, which the innings keeps (`Innings.getNewBallCalls`),
  and `RulebookCaptain.takeNewBall` follows those calls where a side made them; a new ball's wear beyond the seamers'
  help is `engine.ball.BallWear` (`docs/new-ball.md`).
  Whether to enforce the follow-on is `Captain.followOn`, by `FollowOnRule`, never the `Match`'s, whose
  `nextBattingTeam` is `null` while it's available: ask `MatchService.followOn` (`docs/follow-on.md`).
  `UserCaptain` answers `Decision.AskUser` for what the user
  decides (and leaves the field as the user set it), and takes a `RulebookCaptain`'s advice for the rest. A `PlayerMind` holds what one player perceives
  (intent, batter state, fatigue, pressure, and in a career the nerves and confidence they bring to the match);
  `SideMinds` is a side's minds and captain, `MatchMinds` both sides'.
  `docs/player-minds.md` has the plan and the features it enables.
- A batter's mind may play a ramp, a reverse sweep or a switch hit (`model.field.ShotKind`, kept on `Shot.kind`):
  `engine.UnorthodoxShots` has when, `Improvising` draws it from a generator of its own, `engine.ball.UnorthodoxOdds` is
  all it does to the odds, and `UnorthodoxThreat` how `FieldChooser` guards against it. A ball that isn't landed is never
  played one at. `docs/unorthodox-shots.md` has the design.
- A player who captains (`Team.captain`, chosen by the user or `Team.bestCaptain`) brings their `CaptaincyAttributes`:
  `engine.mind.Captaincy` turns their management and composure into rating points for the side (`Delivery.leadership`)
  and their tactics into calls `RulebookCaptain` misses. A side with no captain, as every one outside a career, plays
  exactly as before. `docs/captaincy.md` has the design.
- A career's batter may prefer a place in the order (`Player.preference`, a `BattingPreference` of a `BattingRole` and a
  strength, derived by `league.cricket.BattingPreferences`, never for a place below seven): `MatchMinds` finds where
  each came in, and the fit (`PlayerMind.roleFit`, `Delivery.roleFit`) is added to their ratings as form is. The
  selectors arrange their XI by it (`league.cricket.PreferredOrder`). Everyone outside a career has
  `BattingPreference.NONE`, which plays exactly as before. `docs/batting-roles.md` has the design.
- A bowler's finer detail (`model.players.BowlingDetail`: a seamer's swing, seam and bounce, a spinner's flight and
  variation, and anyone's composure) is held as gaps from the ratings each is measured against, which
  `BowlingAttributes` reads only for the kind of bowler it belongs to; `engine.ball.BowlerCraft` is what each does.
  A bowler with none, as every static side's and every one in a save from before, plays exactly as before.
  `docs/player-attributes.md` has the design.
- What kind of ball a bowler bowls (`model.pitch.Variation`, on the ball's `Trajectory`: a googly, an arm ball, a slower
  ball) is part of their plan, by `VariationChooser`; `VariationReader` says how likely the batter is to pick it, and
  `engine.ball.VariationOdds` is all it does to the odds beyond its movement. It must help neither side on average
  (`VariationBalanceTest`). `docs/bowling-variations.md` has the design.
- `career.model.Difficulty` (on `Match` and `Career`) makes the computer's captain miss more of those calls, or none, and
  computer clubs judge players worse or better (`MarketJudgement`). It never touches the odds, and `NORMAL` must play
  exactly as before. `docs/difficulty.md` has the design.
- A career remembers who has got whom out in the user's side's matches (`league.cricket.records.Matchups`), which a match
  is given as `MatchFitness.history`: the bowler chooser (through `MatchStage`) and a bowler's mind go by it, and no
  ball's odds do. `docs/head-to-head.md` has the design.
- `engine.RareLaws` calls short runs and penalty runs (`BallResult.rareCall`), and a side may forfeit an innings, which is a
  declaration before a ball is bowled (`Innings.isForfeited`, `Match.canForfeit`, `ForfeitureRule`). A side given penalty
  runs before it bats opens its innings with them, so a total added up from the balls starts at
  `Innings.getOpeningPenalties`, and a new innings of a match needs `Innings.comingAfter`. `docs/rare-laws.md` has the
  design.
- `engine.moment` decides which balls are worth stopping for: `MomentRule` gives each ball of an innings a
  `Moment` (kind and weight) or none, from the scorecard alone, and `MomentThreshold` is the user's setting its
  weights are tuned against. `InningsView` puts it on each `MatchState.Ball`, and `atmosphere.js` takes the flourish
  from it. `docs/3d-moments.md` is how they're shown in 3D.
  `MomentDirector.script` scripts a ball for the page to play in 3D: a pure function of a `MomentBall` (the saved
  ball, the field, the boundary and the numbers that seed it) that gives a `MomentScript` (`api.dto.toclient`), whose
  shape is the contract with the page's JavaScript. A new kind of ending is a new `Scene` record, and the compiler
  then points at `Flight`, `Movement`, `Cues` and `Cameras`. A reviewed appeal has its review added by `Reviewing`,
  and an LBW's ball-tracking is chosen by `BallTracking` to give the verdict the engine recorded, since the engine
  doesn't model why. A ball that hurt the batter (`BallResult.retired`) is shown hitting them, where `Hurt` says: a
  concussion always on the helmet. A milestone or a win is a `Party` laid over the scene, from the `Moment.Celebration` that
  `MomentRule` finds and `MomentBall.withMoment` passes on. Scripts are never saved and draw from no engine generator.
  What a match is beyond its cricket (ground, crowd, kits, stakes) is an `Occasion`, which `MatchService` gets from
  `Occasions` before it takes any lock: `CareerOccasions` reads the career for it, and the career's lock comes before
  a match's. It reaches the page once a reply (`MatchState.setting`), not in every script.
- `engine.chance.WinSimulator` finds the chances of each result from any ball by playing the rest of the match out on
  copies, with generators of its own; `match.WinChances` keeps them, works the chart's points out in the background
  as the user plays each over (`warm`), and tells `MomentRule` which balls swung the match.
  `docs/win-probability.md` has the design.
- `static/moments3d.js` is the 3D stage those moments are shown on (`docs/3d-moments.md`): the page's only ES
  modules, it and its parts in `static/moments3d/` (ground, figures, poses, cameras and so on, imported by relative
  paths), imported with `import()` when a moment is played, which find three.js (a webjar) through
  the import map in `partials/head.mustache`. It only draws a `MomentScript`; anything that decides where something
  goes belongs in the script. The browser tests (`e2e/`) check that each kind of scene draws without errors, and in
  CI that it draws as before. Whether that looks right is checked by eye on the development page, `/dev/moments`
  (`DevMomentsController`, `dev/moments.js`, only under the `dev` profile; the README has its
  parameters). Its scripts are the director's own, of made-up balls (`DevMomentBalls`), so a new kind of scene
  is added there.
- The pages wear a look chosen in the header (`static/looks`, one stylesheet each under `html[data-st-look=...]`;
  Classic is the pages without one), and in every look but Classic they move (`static/motion.css`, `motion.js`, which
  only watches the page and never changes what it says). A look needs a hook in a template, not a script.
  `docs/looks.md` has the design.
- The commentary (`match.Commentator`) is rebuilt from the scorecard on each request and draws nothing at random.
  What a ball recalls of earlier ones is `CommentaryMemory`'s, told every ball of every innings in order, so a new
  callback is added there and must look only backwards. `docs/commentary.md` has the design.
- A finished match's end page plays its moments again as a reel (`match.Highlights`, `HighlightsController`,
  `static/highlights.js`). A highlight is rebuilt by `InningsView.overBalls`, which also describes the over being
  played, so whatever changes how a ball or its moment is described changes both alike.
- A manager's achievements (`league.cricket.records.Achievements`, `docs/achievements.md`): those of a season are found from the
  CV; those of a match are saved in `league.cricket.records.Feats` (a slot on the career) as a week is played, since a
  season's matches aren't kept.
- `docs/awards.md` has the awards: a player of the match (`league.cricket.records.PlayerOfTheMatch`, worked out, never saved
  for a match) and each division's season awards (`league.cricket.SeasonAwards`), which raise `LeaguePlayer.acclaim` and
  through it values and wages.
- A career has moments that aren't balls: a title, a cup or promotion, celebrated on the hub in the pre-season that
  follows. `SeasonMoments` (`league.cricket`) finds them from the user's CV, so nothing is saved for them, and
  dresses the ground as `CareerOccasions` does; `SeasonDirector` (`engine.moment`) scripts the club's side
  (`squad1` to `squad11`) and the trophy; `/career/moment` serves the script and `static/seasonMoments.js` plays
  it once, remembering in `localStorage` that it has.
- A player's page adds their `CareerRecord` up by format, with each competition folded beneath, and shows their splits
  (`league.cricket.records.Splits`, another slot): by batting position, innings of the match and pitch type, counted
  from the `Knock`s and `Spell`s a fixture's `CricketFigures` carry until the week is played. `docs/player-splits.md`
  has the design.
- A career's record book is `league.cricket.records.RecordBook`, offered each day's full results by cricket's
  `CareerHooks` (`league.cricket.Chronicle`);
  what a ball must pass to break a record reaches `MomentRule` as `Occasion.records`, and every reach's records (the
  game's, the competition's, each club's) reach `RecordBreaks` as `Occasion.reaches`, which words each ball's for a toast
  (`recordToasts.js`); the hub shows the club's broken records once (`BrokenRecords`, `recordsBroken.js`). The best few of each season,
  side, fixture and competition are kept as they're played in `league.cricket.records.Bests` (another slot), and a
  season's are copied into its review as it ends. `docs/record-books.md` has the design.
- Nobody injured or at work is ever picked. A club with fewer than eleven who can play fields eight to ten (`Team.FEWEST`),
  so ask a side's size (`Innings.getWicketsToLose`, `Team.fielders`) and never assume eleven, and one with fewer concedes
  (`league.cricket.ConcededMatch`, docked by `WeeklyConcededMatches`), whose result has no innings or performances.
  `docs/league.md` ("Short of players") has the design.
- `docs/league.md` plans an alternate-history county pyramid: divisions, promotion and relegation, an open cup,
  finances, transfers and a manager's career. Its shared records are in `career.model`. The clubs are static data
  (`clubs.sql`, `ClubRepository`, which the career sees only as a `career.world.ClubDirectory`), whose ids must never change, and `career.world` generates a career's players and
  amateur clubs. Under `org.merrihurst.career`: the career's `event.EventPlayer` sets up and plays a
  day's fixtures but the user's own, never showing the core how (cricket's, `league.cricket.CricketEvents`, picks
  elevens with `Matchmaking` and has a `FixturePlayer`, `FixtureSimulator` in the app, play them); `competition` (calendar, tables and standings), `finance`, `squad`, `market` and `board` are pure rules over the shared records; `history` is
  the record of the seasons before a career, which a sport's `career.Beginnings` makes up (cricket's is
  `cricket.history`: `PreHistory` and `WomensPreHistory` play them out); `versus` is what only a sport of two sides at a home ground needs (`Sides`, `Outcome`; the scheduler, promotion
  and relegation, cup draw, shared grounds and rivalries are written for the county pyramid, so they're cricket's), which
  the core packages may use only as `CouplingTest` allows; and `career` joins them. A `Career` is an immutable
  aggregate (world, competition, money, squads, market, management), `CareerEngine.advance` moves it on a week at a
  time (`Weekly`, `Rollover`), playing through weeks that bring only news, until a `Decision` that `stops()` (the user's
  fixture, a deadline, the season's end) needs the user, and `service.CareerService` (with `CareerFiles`, the app's and
  not the career's) is what the web pages call. The user's side has a dressing room (`squad.DressingRoom`, `docs/dressing-room.md`): leaving players out,
  underpaying them or taking the captaincy away unsettles them, which `Matchmaking` turns into form for their side
  only, so a content side and every computer side play as if there were none. Every match of the user's is played with a side
  they confirm on its team sheet, which starts from the selectors' side or their last side in the format
  (`SquadDesk.sheet`, `Desk.lastSides`; `docs/league.md`, "The user's team sheet"). The user's club's choices go through `choices.ClubChoices` (`UserClubChoices`, falling back to `ComputerChoices`), and `Career.userClubs()` is the set of clubs the computer's market and renewals
  leave alone because the user does their own business. Careers are saved by `CareerRepository` and `SqliteCareerStore`.
- A career fixture's week gives it a time of year (`engine.TimeOfYear`, `docs/time-of-year.md`), a table of each month's
  chances that the weather and pitch draws are compared with; the draws themselves don't move, and the months average to
  the usual chances, so a change to one month needs another to balance it. The selectors lean by it too. A match outside
  a career has `UNKNOWN`, which must play exactly as before.
- Every men's league club has a 2nd XI (`league.cricket.seconds`, `docs/second-eleven.md`): picked each week from the
  squad's players the first team didn't use and the academy's youngsters, playing one-day matches in its first team's
  division, by `SecondElevenWeek` (a weekly step that plays them with the week's own fixture player,
  `WeeklyStep.Week.events`). Its fixtures, results and figures are a slot (`SecondElevens`), kept apart from the first
  team's records, and a 2nd XI match changes nothing else, so the first teams play as they did without them.
- The League changes a rule now and then over a winter (`league.cricket.rules`, `docs/rule-changes.md`): the overseas
  limit, the pitch inspector's points, a draw's points or a format's rounds. Only the changes are kept (`Rulebook`, a
  slot); a season's `SeasonRules` follow from them, and a seam whose answer they change has a `forSeason(Career)` (on
  `LineUp`, `PointsRule` and `CompetitionStructure`) that the core calls and cricket's answers.
- The press (`league.cricket.Press` and `league.cricket.SeasonWriteUp`, `docs/press.md`) previews the user's side's next fixture,
  reacts to its results in the news and reviews a finished season. It only words what the career already holds, draws
  nothing and saves nothing but the news.
- A career is downloaded and uploaded as a signed file (`CareerFiles`, `persistence.CareerFile`,
  `docs/career-download.md`), which holds what `CareerMapper` and `MatchMapper` write. An upload is untrusted: nothing
  is parsed before its signature is checked, and its matches get new ids.
- `docs/sports-framework.md` plans making the career a framework another sport (motorsport first) can use, in
  phases with a status table to keep up to date. Read it before reshaping `career-core` or `league.cricket`. Its proof, a
  minimal motorsport founded as a career and played on the core's seams alone, is `career.motorsport` in
  `career-core`'s test tree, and `CouplingTest.MOTORSPORT` keeps it off cricket and the versus layer. A career page
  that isn't cricket's own takes the sport's words from the `career.sport.Glossary` on its menu
  (`CareerPages.Menu.glossary`), and its ratings, figures and table columns from the sport's `StatBook` and
  `TableRules`; `CareerWordsTest` fails on any cricket word in such a page's template. A feature only
  cricket has keeps its state in a slot of the career's (`career.extension.Extension`, `Career.extension`), not in a
  component of its own; a save reads back only the slots its sport lists. It acts at the fixed points of the
  career's year (founding, each day's results, the week's end, the season's verdicts, the winter, a new season) and
  pays its staff through the sport's `career.CareerHooks` (`Sport.hooks`), so the core never names it.
  A career is founded with a `career.sport.Sport` (cricket's is `league.cricket.CricketSport.SPORT`, also the Spring bean)
  holding the sport's rules, and the core asks `career.sport()` for them rather than naming cricket's: among them
  its `CompetitionStructure` (fixtures, the cup, promotion, rivalries, which days an event takes), cricket's built from
  its own rules in `league.cricket` (its calendar is `CricketCalendar`). A format carries what the money and calendar
  ask of it (`CompetitionFormat.Traits`), so those rules name no sport's formats. The sport isn't
  saved: `CareerMapper` gives a career it reads back the app's.
  A career's player (`LeaguePlayer`) holds an `Athlete` the career doesn't look inside; cricket's is
  `league.cricket.Cricketer`, and cricket's code reaches the `Player` through `Cricketer.player`. `league.cricket` is
  cricket's side of the career's seams, so `CouplingTest` lets it use cricket. A mapper that reads a part of a career
  holding players needs `persistence.AthleteCodec`. What a sport decides about its players is a seam of its own:
  `squad.PlayerModel` (winters), `squad.LineUp` (who plays), `squad.Conditioning` (form, tiredness, injuries) and
  `world.AthleteGenerator` (a new player's attributes, and how big a club's roster is made), which cricket answers
  with `CricketPlayerModel`, `CricketLineUp`, `CricketConditioning` and `CricketAthletes`; so cricket's rules for these
  go there, not in `squad` or `world`. How big a squad is, which the market's limits go by, is the sport's too
  (`Sport.squads`, a `market.SquadSizes`; cricket's is `CricketSport.SQUADS`).
- `docs/womens-cricket.md` plans women's cricket beside the men's: women's odds, a women's pyramid at shared clubs, and
  women in 3D. A match's `career.model.Category` (on `Match`, `Conditions` and `Delivery`) says whose game it is, and `MEN`
  must play exactly as every match did before.

- `subtle-tungsten-native` is a Rust port of the simulator's neutral innings (`InningsSimulator.massAnalysis`), outside
  the Maven build, and of the ball calculator in full. Neither is used unless asked for: the batch simulator plays its
  neutral innings with it when `subtletungsten.native-engine` is the path of its program (`simulate.NativeEngine`,
  which rebuilds each `Innings` from the balls it prints), and the app decides its balls with it when
  `subtletungsten.native-library` is the path of its library (`engine.ball.NativeBallCalculator`, which passes a
  `Delivery` across as a row of numbers that `ffi.rs` reads in the same order, so a new component of `Delivery` the
  calculator uses is added to both). With that library a career's other fixtures are played whole in the port too
  (`league.cricket.NativeFixtureSimulator`, `ffi/fixtures.rs`, `full/fixture.rs`), equal to `FixtureSimulator`'s in
  every field of every ball: so a change to how a fixture plays, or a new thing in a `FixtureSetup`, is made in
  `src/full` as well, or `NativeFixtureSimulatorTest` fails where the library is built, and `fixtures_*.txt` are written again
  with `NativeFixtures`. With that library the app's win chances are the port's too
  (`engine.chance.NativeWinSimulator`): most from an approximate playout (`playout.rs`), which agrees with the Java's only
  on average, so after a change to how the engine scores, measure it with `NativeWinChanceComparison` and set
  `playout::tuning` again. What that has no rules for (women's and day-night matches, super overs, anybody hurt,
  replaced or missing, a review awaited) the port's whole engine plays out (`full/chances.rs`) exactly as `WinSimulator`
  does, given the match by `NativePosition` as `ffi/positions.rs` reads it: so a new thing on a ball, an `Innings` or a
  `Match` that changes how play goes on is added to both. Otherwise it plays each seed ball for ball as the Java does, with copies of Java's
  generators and its sums in the Java's order, so a change to how a neutral innings is played or drawn fails
  `NativeEngineGoldensTest` until the goldens are written again and the crate changed to match (README, "The engine
  in Rust").

## Building and testing

- **Static analysis.** SpotBugs runs in `verify` on every module and fails the build on Medium-or-higher bugs. Its
  exclusions, each with a reason, are in `spotbugs-exclude.xml`. `-Pfast` leaves it out, so run
  `./mvnw spotbugs:check` after a compile.
- **Build first.** `./mvnw verify` generates the SQLite database
  (`subtle-tungsten-main/src/main/resources/db/static-data.db`, from `schema.sql`, `teams.sql` and `clubs.sql`) and the jOOQ
  classes. Neither is checked in, so nothing compiles in an IDE before a build.
- **Browser tests:** `e2e/` has Playwright tests of the 3D stage and the page flow, run against the built jar in a CI
  job of their own (`docs/browser-tests.md`). A new kind of scene on `/dev/moments` needs adding to
  `e2e/tests/moments.spec.js`, or its first test fails. A change to how the 3D stage draws fails CI until the
  screenshot baselines are updated from the run (`docs/screenshot-comparison.md`).
- **Quick build:** while working, build with `./mvnw verify -Pfast` (about 1.5 minutes, against 4 for a full build).
  It leaves out tests marked `@Slow` (the calibrations), coverage and SpotBugs. Run a full `./mvnw clean verify` once before
  pushing, because CI runs both and fails on either. Mark a test `@Slow` when it plays enough cricket to take more than a
  few seconds.
- **Mutation testing:** `./mvnw -Pmutation process-test-classes` runs PIT on the rule packages, on demand only
  (`docs/mutation-testing.md`).
- **Parallel tests:** test classes run in four JVMs (`test.forkCount`), each with a 768 MB heap
  (`test.jvmArgs`, which `-Dtest.jvmArgs` replaces, as `-DargLine` does nothing); CI runs them serially. If a test fails only
  locally, try `-Dtest.forkCount=1` to see whether two forks are interfering.
- **One test:** `./mvnw -pl subtle-tungsten-main -am test -Dtest=X -Dsurefire.failIfNoSpecifiedTests=false`.
- **JavaScript tests:** `node --test 'subtle-tungsten-main/src/test/js/*.test.js'` tests `replay.js`,
  `commentary.js`, `insight.js`, `winChance.js`, `playOvers.js`, `shortcuts.js`, `careerShortcuts.js`,
  `fieldEditor.js`, `teamSheet.js`, and of `moments3d/` `cameras.js`, `sums.js`, `script.js`, `poses.js` and
  `skeleton.js` with no packages, so none of those may import three.js; CI runs it apart from Maven. `docs/js-tests.md` has how.
- **Coverage gates:** JaCoCo fails `verify` below 90% lines or 85% branches per module. `career-core`'s is checked by
  `subtle-tungsten-main` with both modules' tests, so building the main module alone needs `-am`. Use `clean verify` for accurate
  numbers, because JaCoCo adds to the data from earlier runs. The root `pom.xml` lists what's excluded.
- **Running the app:** `spring-boot:run` fails from the parent pom. Install first; the README has the commands.

## Things that aren't obvious

- **Determinism.** `InningsSimulatorDeterminismTest` pins seeded simulator results, so changes must not alter how
  random numbers are drawn.
  - A neutral batting approach must draw exactly as it did before approaches existed (`RunOdds.runs`).
  - Fielders, dropped catches and missed stumpings come from `Fielding`, which draws from its own generator so it
    doesn't use up the ball calculator's stream: `ThreadLocalRandom` in the app, and one split from the form's seeded
    generator in the simulator.
  - The weather (`WeatherForecast`) is drawn with the form, never from the ball calculator's stream. The simulator
    plays in `Weather.NEUTRAL`, which changes nothing.
  - The wind (`WindForecast.forMatch`) is worked out from the match's seed alone, so it moves no other draw, and a calm
    (`Wind.CALM`, as in `Weather.NEUTRAL`) draws nothing. `InningsSimulator.inTheWind` plays with it.
  - A career draws each fixture's injuries from a generator of its own (`Streams.of` with the fixture's id), so they
    don't depend on which other fixtures have been played.
  - Where a ball lands and what it does come from `Delivering`, which has its own generator too. Where the batter
    hits it comes from `Strokeplay`, with another, split off last; neither is drawn when balls aren't landed.
  - The pitch's type and features (`PitchPreparation`) are drawn with the form too. The simulator's neutral
    mode plays on the balanced curve with no features; its detailed mode draws a pitch and lands every ball, with
    generators split off the form's after fielding's and umpiring's.
  - The ground (`GroundEffect`) draws nothing, and the reference ground (`GroundEffect.NEUTRAL`) changes nothing. The
    simulator's detailed mode draws each innings' boundary, shape and all, from a generator split off the form's
    last. A round rope's distances are exact (`Boundary.circular`), so a round ground plays as a single distance did.
  - Free hits (`model.FreeHit`) and over rates (`OverRate`, the only measure of time in minutes) draw nothing, and a
    change of ball (`BallChanges`) is drawn from a generator seeded from the over it follows, so it's never saved
    and the whole innings always finds the same changes. The simulator's neutral mode plays without any of them
    (`InningsCalculator.asCalibrated`).
  - Whether a ball hurts the batter, who retires hurt, comes from `Knocks`, with a generator of its own: split off the
    form's last in a fixture. Only a career's matches have a chance of a knock (`MatchFitness.knockRisk`), and with
    none nothing is drawn.
  - Misfields and overthrows come from `Fumbling`, whose generator is worked out from the match's seed alone
    (`Fumbling.forMatch`), so the simulator and a career's fixture fumble alike. The neutral mode plays with the
    fielders, keeper and umpire as calibrated (`InTheField.AS_CALIBRATED`), which draws nothing more and changes no
    chance; a test's `OverCalculator` never fumbles unless it's given a `Fumbling`.
  - Short runs and penalty runs come from `RareLaws`, seeded from the match's seed alone as `Fumbling` is. The batch
    simulator has none in either mode.
  - Minds (`engine.mind`) never draw from the ball calculator's stream. A mind that needs chance gets its own
    generator, split from the form's like `Fielding`'s.
- **Simulating fast.** The app works out the pitch's wear, the minds and the bowlers' tiredness from the whole match
  on each request. A simulator plays a whole match on one thread, so it carries them from over to over instead:
  `PitchWear.Tracker`, `MatchMinds.Following` (`InningsCalculator.following`), and `Workload.Following` and
  `NewBallRule.Following` (`RulebookCaptain.followingTheInnings`). `MatchMinds.Following` keeps an innings' minds as
  well, and `PlayerMind.settle` leaves each as one built afresh before every over, so a new thing a mind holds is a
  new parameter to it. Each must give exactly what reading the whole match gives, and none may reach anything shared
  between matches, such as the app's `InningsCalculator` or `RulebookCaptain`. `FixtureBenchmark` times a simulated
  match and prints a checksum of every ball, which a change meant only to be faster must leave alone.
- **Equality.** `Player` equality is by name only; `Team` by id only.
- **Concurrency.** `Innings` is mutable, and `MatchService.locked` is the only place that locks one. `MatchSetup`, which
  creates matches and starts innings, locks through it too. The lock order is the match's (via
  `MatchRepository.update`), then the innings'. Saving takes the match's save lock (in `MatchSaver`), then the innings',
  so never save while holding the match's or an innings' lock. `InningsView` is a snapshot, safe to read after the lock
  is released.
- **Careers.** A client has up to five careers, one of them open, which is all that's in memory and what every
  `CareerRepository` call but those on the list is about. A form on a career's page must include
  `partials/careerField`, or it's refused once the client has two (`web.CareerShown`, `docs/several-careers.md`).
  `CareerRepository` is the only place that locks careers, one lock per client for all of theirs, and a `CareerService`
  call reads the client's matches while holding it. So the lock order is the career's, then the match's (via
  `MatchRepository.update`), and never take a career's lock while holding a match's. Saving happens under the career's
  lock. Don't keep a `Career` beyond a request, as with matches below: after an eviction it's no longer the one being
  saved. A `Career` is immutable, so a change returns a new one. Nothing derived from it (minds included) is saved:
  rebuild it from the career. Founding a career is capped at `CareerService.MAX_FOUNDING` at once. When Continue stops
  at the user's fixture, `CareerService` plays the rest of that week in the same call, under the career's lock
  (`CareerEngine.decidedAhead`), so nothing runs in the background and every page shows all that has been played.
  `docs/background-weeks.md` has the design.
- **Matches in memory.** `MatchRepository` loads a client's matches the first time it sees the client, and
  `IdleClientEvictor` drops them once the client has been idle for a while and `MatchSaver` has nothing left to write
  for it. Don't keep a `Match` or `Innings` beyond a request: after an eviction it's no longer the one being saved.
  Minds aren't saved either: `MatchMinds.of` rebuilds them from the scorecard on each request, so don't keep them
  beyond one.
- **Tests.** A whole season of real matches takes minutes, so a test of what a season does to the world (tables,
  promotion, money, contracts) uses `Worlds.QUICK`, whose `QuickFixtures` (a `FixturePlayer`) stands in for the
  cricket. One that isn't about cricket can instead play a motorsport career's real races, which take under a second
  a season (`career.motorsport.Careers`, in the test tree). Only tests of the cricket itself play real fixtures, and a
  few weeks of them. Build innings with
  `InningsFixtures` (api module test-jar), which bowls real overs. `Innings` has no setters for runs, wickets or
  status. `RandomMatch` plays random matches for property tests of the scorebook and
  saves (`docs/property-tests.md`); it starts innings as `MatchSetup` does.
- **Moments on the page.** `app.js`'s `showBalls` may hand a ball to `moments.js`, which plays it in 3D and only
  then shows its result (`revealBalls`), while `replay.js` holds the over. So anything that must follow a ball
  being shown belongs in `revealBalls` or on the `ballsShown` event, and anything that follows an over in
  `finishReply`. `docs/3d-moments.md` ("The page") has the rest.
- **Database.** Opened read-only (`open_mode=1`) with a single pooled connection. `application.properties` explains
  why and what to change before ever writing to it.
- **Pages.** A page's Mustache model is a record, turned into the model by `PageModel` (a component per key, a null
  one left out, a `PageModel.Part` such as the career menu flattened into the page). Mustache shows a missing key as
  blank, so a page put together key by key can lose part of itself without failing. `docs/ui-polish.md` has the pages'
  principles and what's left to do on them.
- **Domain.** A part-over together with `needsBatter` means a wicket, or a batter retiring hurt, has stopped the over
  until the batting side chooses who goes in. A concussed batter's side first chooses a replacement from its reserves
  (`Match.reserves`), who takes their place in the side (`Innings.battingSide`, `Match.asItStands`), so an innings'
  side isn't always the eleven it started with. In the field, a reserve fields for each player hurt (`Innings.getUnfit`,
  but not the keeper) while there are reserves, though only the XI bowl: so the fielding side
  (`Innings.fieldingSide`, which is what a `FieldPlacement` of an innings is made from) isn't always the bowling side,
  and a catch may be a substitute's (`c sub (Name) b Bowler`). When each one left isn't saved: it follows from the
  overs. Multi-day matches have sessions (lunch, tea, stumps).

## CI and pull requests

- The Java CI workflow runs on pull requests into `master` and on pushes to `master`.
- The balance report workflow (`docs/balance-report.md`) sets the engine against its targets each week.
- The Claude review action fetches the PR's base branch. With stacked PRs, point the next PR at `master` before
  pushing to it and before deleting the merged base branch, or the review run fails and CI doesn't run.
- Changing a PR's base doesn't trigger CI; a new push does.
- PRs are squash-merged.

## Style

- Comments and Javadoc are full sentences that explain why, not what.
- Java 25 features are fine: records, sealed types, pattern `switch`, unnamed `_` patterns.
- Four-space indentation. There's no formatter or line-length check, so match the surrounding code.
- Spring components take their dependencies through the constructor, into `final` fields.
- Test method names are short sentences about behaviour (`wicketkeeperCannotBowl`, `openersBatFirst`). Tests use
  JUnit's `Assertions` by default.
