# Plan: each player as an independent mind

## Goal

Give every player a `PlayerMind` that perceives the match and makes the decisions that belong to them, instead of
the engine's free-standing rules deciding for whole teams. This refactoring moves the existing decisions behind minds
without changing what they decide. Features that make minds differ (temperament, memory, disobeying the captain,
bowling plans) come later.

**Equivalence bar:** every step leaves `InningsSimulatorDeterminismTest` unchanged. That is stricter than "roughly the
same", but it's free to check and it proves that the refactoring changed nothing. Behaviour changes come only in later
feature PRs.

## Status

- **Step 1 (captain role) is done.** See the steps below for what it did.
- **Step 2 (player minds) is done.** See the steps below for what it did.
- **Step 3 (minds inside the over) is done.** See the steps below for what it did.
- **Step 5 (declarations, the toss and the new ball) is done**, landed ahead of steps 3–4 as it doesn't depend on
  them. `Captain` gained `declare` (one for a match's next innings, one for an innings on its own),
  `batFirst` and `takeNewBall`. `MatchService`, `InningsCalculator`, `MatchInsights` and `InningsSimulator` ask the
  captain. `MatchMapper` still restores a saved innings' declaration rule from `DeclarationRule` directly, since it's
  static and has no captain; `BowlerStrengths` still reads `NewBallRule` inside the bowler chooser.
- **Step 4 (captain decides batters and reviews) is done**, in two PRs. See the steps below for what it did.
- **Step 6 (tidy up) is done, and with it the plan.** See the steps below for what it did. What comes next is in
  "Later features", each its own PR.
- **Open questions**, listed at the end, have been answered there.

## Where decisions were made before the plan

| Decision                         | Before                                                    | Mind that owns it now         |
|----------------------------------|-----------------------------------------------------------|-------------------------------|
| How to bat this over             | `SituationalBattingApproachChooser.applyTo` (whole side)  | Captain instructs, batter acts |
| Who bowls                        | `BasedOnPreviousSpellBowlerChooser` (+ `BowlerStrengths`) | Bowling captain               |
| Who goes in next                 | `BattingOrderCaptain`, through `Captain.nextBatter`       | Batting captain               |
| Whether to review                | `ReviewRule`, through `Captain.review`                    | The appealing side's captain  |
| Whether to declare               | `DeclarationRule`                                         | Batting captain               |
| Bat or bowl first                | `TossChooser`                                             | Toss winner's captain         |
| When to take the new ball        | `NewBallRule`                                             | Bowling captain               |
| How set, tired, nervous a batter is | `BatterState`, counted from the scorecard              | The batter's own perception   |
| How to play the field            | Nobody (added later, `FieldReader`)                       | The batter, `PlayerMind.read` |
| Whether to farm the strike       | Nobody (added later, `StrikeFarming`)                     | The batter, `PlayerMind.farm` |
| How tired a bowler is            | `Workload.ratingCost`                                     | The bowler's own perception   |
| Pressure on the batting side     | `Pressure`, counted from the scorecard                    | Each batter's perception      |
| Nerves on a big occasion         | Nobody (added later, `Temperament` in a career's derbies) | Each player, `PlayerMind.nerves` |
| Confidence from earlier matches  | Nobody (added later, from a career's rolling form)        | Each player, `PlayerMind.confidence` |
| Who fields a chance, drops       | `Fielding` (own random stream)                            | `Fielding`, by fielders who tire through a session (`InTheField`) |
| Misfields and overthrows         | Nobody (added later, `Fumbling`, own random stream)       | `Fumbling`, by the same tired fielders |
| Where the keeper stands          | Nobody (added later, `StandingUp`)                        | The keeper, up to a medium pacer or back |
| The umpire's decision            | `Umpiring` (own random stream)                            | `Umpiring`, a little slower to give a home batter out |

The ball itself stays with `BallCalculator`: minds supply intent (the `Delivery`'s aggression) and state (batter
state, fatigue, pressure), and the calculator stays the neutral "world" that resolves a ball.

## Design

New package `org.merrihurst.subtletungsten.engine.mind`.

- **`PlayerMind`**: one for each player in the match, keyed by `Player` (equal by name). It holds what the player
  perceives (`BatterState`, fatigue, pressure as they see it) and exposes role methods:
  - as a batter: `BattingAggression intent(BallSituation)` (for now, it always returns the captain's instruction)
  - as a bowler: `double fatigue()` (for now, `Workload.ratingCost`)
  - `observe(BallResult)`, `observeBreak()`: these replace the `BatterState.after`/`afterBreak` and `Pressure.after`
    calls that are spread over `InningsCalculator` and `OverCalculator`.
- **`Captain`**: the captaincy role, not tied to a player for now. It has `chooseBowler`, `instructBatters`,
  `nextBatter`, `review`, `declare`, `batFirst`, `takeNewBall`. The first implementation, `RulebookCaptain`, delegates
  to the existing rule classes unchanged, so they become a captain's strategies rather than being deleted.
- **`UserCaptain`**: the user's side. Instead of the `chooseBatters`/`userSide` flags, its decisions return
  "ask the user", which becomes `OverOutcome.NeedsBatter`/`NeedsReview` as now. One captain type per side makes
  auto-mode (#117's `captainDecides`) simply "swap in a `RulebookCaptain` for a stretch".
- **`SideMinds`** (the dressing room): a side's minds plus its captain. **`MatchMinds`**: both sides.

### Constraints the design must respect

- **Determinism.** Minds only read the scorecard and the conditions. They never draw from the ball calculator's stream.
  If a later feature needs chance in a mind, it gets its own generator split from the form's, like `Fielding`.
- **No minds kept beyond a request.** `IdleClientEvictor` replaces a client's `Match` objects, so long-lived minds
  would go stale. For now minds are **rebuilt from the `Innings` at the start of each request** (as `BatterState`
  already is), so nothing new needs persisting. Memory that the scorecard can't rebuild (grudges, confidence from
  earlier matches) will need `SavedMatch`/`MatchMapper` changes. That's a later decision.
- **Locking.** Building or consulting minds happens under the innings' lock, inside `MatchService.play`, like the
  choosers today. Minds hold no reference to the `Innings` afterwards.
- **Captain identity.** Decided: the captain is a role (`engine.mind.Captain`) with no player behind it, so it decides
  the same way whoever is in the XI. Giving a player the role, and `Team` a captain, is a later, separate step.

## Steps (one PR each, determinism test green throughout)

1. **Captain role (done, #119).** `engine.mind.Captain`, with `chooseBowler` and
   `instructBatters`, implemented by `RulebookCaptain`, which wraps `BowlerChooser` and `BattingApproachChooser`.
   `MatchService`, `InningsView` and `InningsSimulator` ask the captain instead of the choosers. `Innings.setAggression`
   stays as the record of the instruction, since it's persisted.
2. **Player minds (done).** `PlayerMind`, `SideMinds` and
   `MatchMinds.of(Innings, MatchStage, Captain batting, Captain bowling)`: each side's captain is passed in, as it
   isn't on the scorecard. Each mind starts fresh and is shown every ball and break so far through its own
   `observe`/`observeBreak`, so catching up from the scorecard and following the over are the same code. Fatigue is
   `Workload.ratingCost` for the side bowling, 0 for the side batting. `intent()` takes no `BallSituation` yet, as
   nothing it would hold is used; the batter-temperament feature can add one. Nothing in the engine uses minds yet.
3. **Minds inside the over (done).** `OverCalculator.Conditions` holds a `MatchMinds` in place of the `aggression`,
   `batters`, `fatigue` and `pressure` components, and `Conditions.of` takes the minds. `Conditions.delivery` asks
   the striker's mind for intent, batter state and pressure, and the bowler's for fatigue. Each settled ball is passed
   to `observe` (a ball left waiting for a review isn't, until it's decided). `InningsCalculator` builds the minds once
   per call, with `MatchMinds.of(Innings, PartOver current, Workload, ...)` from the over being bowled, which may
   differ from the innings' part-over, and they follow the over through any wickets after that.
   `InningsCalculator.batterState` is gone. The catch-up works out each batter's state and the pressure once rather
   than showing every ball to all 22 minds, which made the batch simulator several times slower. `InningsCalculator`
   gives its `Captain` (the one step 5 gave it) to both sides' minds; step 4 gives the user's side a
   `UserCaptain`.
4. **Captain decides batters and reviews (done, #125 and the rewiring after it).** `Captain` gained `nextBatter` and
   `review`, which return a `Decision`: `Made` with the choice, or `AskUser`, which stops the over with
   `NeedsBatter`/`NeedsReview` as the flags did. `RulebookCaptain` asks `BattingOrderCaptain` and `ReviewRule`;
   `UserCaptain` asks the user, declines a review with none left, never declares and takes advice from a
   `RulebookCaptain` for the rest. `OverCalculator.review` asks the reviewing side's captain from the minds, and
   `InningsCalculator` asks the batting side's captain, but only when there's a real choice of batter, so the next in
   the order still goes in without asking otherwise. `InningsCalculator` takes `Captains` (batting, bowling) with
   each call in place of the `chooseBatters`/`userSide` flags, so each of its methods has one signature; the bowling
   side's captain also takes the new ball. `MatchService` gives the user's side a `UserCaptain` and the opposition
   the computer's captain, and asks the batting side's captain whether to declare; the simulator gives both sides a
   `RulebookCaptain`. Auto-mode (`captainDecides`) has a stand-in captain make only the decision play is waiting
   on, so the user is asked for the next as before.
5. **Captain decides declarations, the toss and the new ball.** `DeclarationRule.forCaptainOf`, `TossChooser` and
   `NewBallRule` go through the captain.
6. **Tidy up (done).** The `BowlerChooser` and `BattingApproachChooser` interfaces are gone, and their
   implementations are no longer Spring beans: `RulebookCaptain`, their only user, makes its own, and tests that
   stood a chooser in now override the captain's method. `MatchMinds.captainOf(Appeal.Side)` finds the captain who
   can review. `CLAUDE.md` says where decisions live and that minds never draw from the ball stream. The root
   `pom.xml` coverage exclusions needed no change.

Steps 2–5 can each be reviewed by checking that the determinism test and `MatchFlowIntegrationTest` didn't change.

## Sequencing with work in flight

PR #117 (auto-mode server) adds `captainDecides` to `MatchService` and `InningsCalculator`. It doesn't use the
choosers that step 1 replaced, so at most a textual conflict is expected. Step 4 overlaps more, so merge #117/#118
before it.

## Later features this enables (the roadmap, not in this plan)

- Temperament per player: a batter who ignores "defend", a nervous starter, a bowler who loses control as they tire.
- Batter and bowler intentions resolved together (done): a bowler sets a batter up over a run of balls (`SetUps`, part
  of `TargetChooser`'s plan), the batter's mind weighs how likely they are to read the ball it sets up
  (`PlayerMind.readSetUp`, by `SetUpReader`, from composure, the ability the ball tests and how set they are), and the
  attribute-based calculator resolves both from `Delivery.setUp`. Nothing is drawn for the read: the chance is weighed
  into the edges, and the set-up is worked out again from where the over's balls were aimed, so nothing new is saved.
- Fielder and umpire minds, done as rules rather than `PlayerMind`s: how tired the fielders are, whether the keeper
  stands up and whether the umpire leans to the home side are worked out for each over (`InTheField`), from the overs
  since the last break, so they need no follower. `Fielding`, `Fumbling` and `Umpiring` keep their own random streams,
  and the simulator's neutral mode plays without any of it (`InTheField.AS_CALIBRATED`).
- Minds acting in the `simulate.des` events (`BatterMeetsBallEvent` and the rest).
- Memory across matches. Confidence is the first (`PlayerMind.confidence`): a career's rolling form
  (`PlayerCondition.confidence`), which it already saved, is brought into each fixture through `FixtureSetup` and
  `MatchFitness`, which a user's match saves, so its minds rebuilt on each request keep it. A batter's counts while
  they get set and a bowler's on every ball (`BallOdds.withConfidence`). Rolling form is one number for both
  disciplines, so a bowling streak lifts an all-rounder's batting too; keeping batting and bowling form apart would
  need a new career save. Grudges and the like would go the same way.

## Open questions

1. Is "minds are rebuilt from the scorecard on each request, nothing new persisted" acceptable for the first features?
   **Yes.**
2. Should the order be to land #117/#118 before step 4? **Moot: both are merged.**
