# Ideas

Ideas not yet taken on, and not planned in any other document here. Each was checked against the source when it was
written down, so check again before starting one. One that's taken on gets its own plan in `docs/` and leaves this
list.

An idea that touches the engine should keep `InningsSimulatorDeterminismTest` meaningful: a new random effect draws
from its own generator (as `Fielding` does), and a neutral setting draws exactly as before. Re-run `CalibrationReport`
after each, as getting set and fielding did, so totals stay realistic.

## Where to start

1. **Win probability (A1)**: the highest value for the least new machinery, since the fast simulator exists.
2. **Scenarios (A2)**: a new way to play that needs no career, built from the same pieces.
3. **Browser smoke tests (C1)**: the 2,900-line `moments3d.js` and the page flow have no automated check at all.

## A. New ways to play

- **A1. Win probability and "what the sim thinks".** From any ball, play the rest of the match a few hundred times
  with the carried-forward simulator (`InningsCalculator.following`, `MatchMinds.Following`, as `FixtureSimulator`
  does) on a copy of the match, and show the win/draw/loss split. Uses: a line on the insight worm
  (`MatchInsights`, `insight.js`), a new input to `MomentRule` (a ball that swings the chance by 20 points is a
  moment), and "turning point" in the end-of-match page. Must draw from its own generator and never touch the
  match's streams.
- **A2. Scenarios.** Start a match from a set position: "defend 9 off the last over", "bat out 40 overs on day five
  with four wickets left", "chase 280 from 30 for 3". A scenario is a small record (format, sides, score, overs,
  pitch, target) that `MatchSetup` plays up to with a seeded simulator, then hands over. A fixed seed gives everyone
  the same puzzle, so results are comparable, and a daily one is a seed from the date.
- **A3. Take over a finished or simulated match.** In a career, any simulated fixture of the user's is seeded, so it
  can be replayed to a chosen over and played from there as a "what if", without changing the career's result.
- **A4. International cricket in a career.** National sides call up the best players during the season (the club
  loses them for weeks, earns a fee and reputation), and a manager with a strong CV can be offered a national job.
  `Team`s for nations already exist in `teams.sql`; nothing links them to a career's generated players.
- **A5. Tournaments for standalone play.** A World Cup or a Test series of national sides outside a career: groups,
  net run rate (already in `league.competition`), knockouts. Reuses `competition`'s scheduler and tables.
- **A6. Two players on one match.** `UserCaptain` already answers for one side; let each side have one, by a second
  client id joining over the existing STOMP channel (`web.stompwebsocket`), or hot-seat on one screen.
- **A7. Difficulty.** There's none: the computer plays one way. A setting that changes only the computer captain's
  quality (reusing `Captaincy`'s "calls `RulebookCaptain` misses") and the computer clubs' market sense, never the
  odds, so calibration and determinism are untouched.

## B. Depth and story

- **B1. Record books.** Career-wide records: highest scores, best figures, partnerships by wicket, a club's
  all-time run scorers, a ground's highest chase. `SeasonStats` and `CareerCv` keep seasons; nothing keeps all-time
  bests. Breaking one is a natural `Moment.Celebration` and news item.
- **B2. Batter-against-bowler history.** Who has dismissed whom, kept across a career, shown on player cards and
  available to `TargetChooser` and `BasedOnPreviousSpellBowlerChooser` ("bring on the bowler who has him four
  times"). It's the "memory across matches" route that confidence already took.
- **B3. Player of the match and season awards.** `TopPerformers` exists for a match; no award is named or kept. A
  season's awards (player, young player, team of the season) feed value, wage demands and reputation.
- **B4. A dressing room.** Players who aren't picked, are underpaid against peers or are dropped as captain become
  unsettled, ask to leave, or play worse; a happy squad gets a small lift. No morale exists today (only a mention in
  `captaincy.md`). It gives squad rotation and contracts a cost beyond money.
- **B5. The press.** `NewsItem`s report results. Add previews and reaction written from the stakes
  (`FixtureStakes`), form and rivalries, and a season-end written review. Pure text from existing facts.
- **B6. Commentary with memory.** `Commentator` describes each ball alone. Let it refer back: "that's the third
  time he's played and missed this over", "his first boundary in 40 balls", "same bowler who had him in the first
  innings".
- **B7. Format variety.** `MatchType` is a four-value enum. A hundred-ball format, a T10, or user-set overs would
  need the format to be data (overs, powerplay, bowler limit) rather than enum constants: a worthwhile refactor on
  its own, as several rules switch on the enum.

## C. Engineering

- **C1. Browser smoke tests.** There are no JavaScript tests and the 3D stage is checked by eye. A small Playwright
  suite under the `dev` profile: load `/dev/moments` for each scene kind and assert no console error and a
  non-blank canvas; play one T20 over on the real page. It'd run as its own CI job, so the Maven build isn't slowed.
- **C2. Screenshot comparison for 3D.** On top of C1: `/dev/moments` is seeded, so a paused frame per scene is
  stable and can be compared with a stored image, with a tolerance. Catches "the bat is in the wrong hand".
- **C3. Unit tests for the plain JavaScript.** `replay.js`, `commentary.js` and `insight.js` hold logic with no DOM
  need; Node's built-in test runner covers them with no bundler.
- **C4. Property-based tests for the scorebook.** `Innings` and `Match` are 1,800 lines of rules with example
  tests. jqwik-generated sequences of balls would check invariants: runs equal the sum of balls, wickets never pass
  ten, an over has six legal balls, save-then-load gives the same match (`MatchMapper`, `CareerMapper`).
- **C5. Mutation testing on the rule packages.** Coverage is gated at 90%, but coverage isn't assertion. PIT on
  `league.competition`, `league.finance` and `model.scorekeeping`, run on demand rather than in `verify`, shows
  which tests would notice a change.
- **C6. Old-save tests.** Saves change shape often ("a save from before this reads..."). Check in a few real saved
  matches and careers from earlier versions as test resources and assert they still load, so a mapper change that
  breaks old saves fails the build.
- **C7. A balance report for the cricket in CI.** `CalibrationReport` and `EconomyReport` are run by hand. A
  scheduled workflow that runs them weekly and posts the drift against targets would catch an engine change that
  passes the pinned tests but shifts totals.
- **C8. Decide what `simulate.des` is.** Seven files, untouched since #121, kept alive by two docs' "would go
  here". Either give it a first real use or delete it and its profile.
- **C9. Split the largest classes.** `Match` (1,017 lines), `BallOdds` (992), `Rollover` (880) and `MarketBook`
  (808) each hold several jobs. `Rollover` already has `Weekly*` steps as a model for its split.

## D. For the player

- **D1. Learn the game.** No glossary or tutorial exists, and the page assumes cricket knowledge. Tooltips on terms
  from one glossary file, and a guided first match (a scenario from A2 with prompts).
- **D2. Save export and import.** Saves live in the server's SQLite, keyed by a client cookie, so clearing cookies
  loses a career. A download and upload of a career (the mapper's JSON already exists) fixes that without accounts.
- **D3. Share a scorecard.** A read-only link or an image of a finished match's card and its highlights reel.
- **D4. Achievements.** Goals that reward trying things: win by an innings, take a National League club to the top
  division, defend under 120 in a T20. They'd be found from the CV and records, as `SeasonMoments` are, so nothing
  new is saved.
