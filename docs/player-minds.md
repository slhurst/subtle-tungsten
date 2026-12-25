# Each player as an independent mind

## Overview

Every player has a `PlayerMind` that perceives the match and makes the decisions that belong to them, and every side
has a `Captain` that makes the side's. Who decides what:

| Decision                            | Rule or source                                            | Mind that owns it             |
|-------------------------------------|-----------------------------------------------------------|-------------------------------|
| How to bat this over                | `SituationalBattingApproachChooser`                       | Captain instructs, batter acts |
| Who bowls                           | `BasedOnPreviousSpellBowlerChooser` (+ `BowlerStrengths`) | Bowling captain               |
| Who goes in next                    | `BattingOrderCaptain`, through `Captain.nextBatter`       | Batting captain               |
| Whether to review                   | `ReviewRule`, through `Captain.review`                    | Captain of the side given against |
| Whether to declare                  | `DeclarationRule`, through `Captain.declare`              | Batting captain               |
| Bat or bowl first                   | `TossChooser`                                             | Toss winner's captain         |
| When to take the new ball           | `NewBallRule`, through `Captain.takeNewBall`              | Bowling captain               |
| How set, tired, nervous a batter is | `BatterState`, counted from the scorecard                 | The batter's own perception   |
| How to play the field               | `FieldReader`                                             | The batter, `PlayerMind.read` |
| Whether to farm the strike          | `StrikeFarming`                                           | The batter, `PlayerMind.farm` |
| How tired a bowler is               | `Workload.ratingCost`                                     | The bowler's own perception   |
| Pressure on the batting side        | `Pressure`, counted from the scorecard                    | Each batter's perception      |
| Nerves on a big occasion            | `Temperament`, in a career's derbies                      | Each player, `PlayerMind.nerves` |
| Confidence from earlier matches     | A career's rolling form                                   | Each player, `PlayerMind.confidence` |
| Who fields a chance, drops          | `Fielding` (own random stream)                            | `Fielding`, by fielders who tire through a session (`InTheField`) |
| Misfields and overthrows            | `Fumbling` (own random stream)                            | `Fumbling`, by the same tired fielders |
| Where the keeper stands             | `StandingUp`                                              | The keeper, up to a medium pacer or back |
| The umpire's decision               | `Umpiring` (own random stream)                            | `Umpiring`, a little slower to give the home captain out |

The ball itself stays with `BallCalculator`: minds supply intent (the `Delivery`'s aggression) and state (batter
state, fatigue, pressure), and the calculator stays the neutral "world" that resolves a ball.

## Design

The package is `org.merrihurst.subtletungsten.engine.mind`.

- **`PlayerMind`**: one for each player in the match, keyed by `Player` (equal by name). It holds what the player
  perceives (`BatterState`, fatigue, pressure as they see it) and exposes role methods, such as `intent` as a batter
  and `fatigue` as a bowler. `observe(BallResult)` and `observeBreak()` keep it up to date.
- **`Captain`**: the captaincy role, with `chooseBowler`, `instructBatters`, `nextBatter`, `review`, `declare`,
  `batFirst` and `takeNewBall`, among others. `RulebookCaptain` delegates to the rule classes, which are its
  strategies; it makes its own, and tests that stand one in override the captain's method.
- **`UserCaptain`**: the user's side. Its decisions can return "ask the user" (`Decision.AskUser`), which becomes
  `OverOutcome.NeedsBatter`/`NeedsReview`. It declines a review with none left, never declares, and takes advice from
  a `RulebookCaptain` for the rest. One captain type per side makes auto-mode (`captainDecides`) a matter of swapping
  in a stand-in captain for the one decision play is waiting on.
- **`SideMinds`** (the dressing room): a side's minds plus its captain. **`MatchMinds`**: both sides.
  `MatchMinds.sideOf(Appeal.Side)` finds the side that can review, whose captain is told which side it is.

`MatchService.play`'s `InningsCalculator` builds the minds once per call, from the over being bowled, and they follow
the over through any wickets after that. A settled ball is passed to `observe`; a ball left waiting for a review isn't
until it's decided.

### Constraints the design must respect

- **Determinism.** Minds only read the scorecard and the conditions. They never draw from the ball calculator's stream.
  If a later feature needs chance in a mind, it gets its own generator split from the form's, like `Fielding`.
- **No minds kept beyond a request.** `IdleClientEvictor` replaces a client's `Match` objects, so long-lived minds
  would go stale. Minds are **rebuilt from the `Innings` at the start of each request** (as `BatterState` is), so
  they aren't persisted. Memory that the scorecard can't rebuild (grudges, confidence from
  earlier matches) needs saving in `SavedMatch`/`MatchMapper`.
- **Locking.** Building or consulting minds happens under the innings' lock, inside `MatchService.play`. Minds hold no reference to the `Innings` afterwards.
- **Captain identity.** The captain is a role (`engine.mind.Captain`), and a side may name a player to it
  (`Team.captain`), whose captaincy then changes how the role decides and how the side plays. See `captaincy.md`.
  `MatchMapper` restores a saved innings' declaration rule from a `RulebookCaptain` at the match's difficulty, as
  the declaration is a function of the overs alone, so a restored innings declares as the one saved would have.
  `BowlerStrengths` reads `NewBallRule` inside the bowler chooser, which goes by the rule's ball, not the captain's.

## Features built on minds

- **Setting batters up.** A bowler sets a batter up over a run of balls (`SetUps`, part of `TargetChooser`'s plan),
  the batter's mind weighs how likely they are to read the ball it sets up (`PlayerMind.readSetUp`, by `SetUpReader`,
  from composure, the ability the ball tests and how set they are), and the attribute-based calculator resolves both
  from `Delivery.setUp`. Nothing is drawn for the read: the chance is weighed into the edges, and the set-up is worked
  out again from where the over's balls were aimed, so nothing is saved for it.
- **Fielders and the umpire** follow rules rather than having `PlayerMind`s: how tired the fielders are, whether the
  keeper stands up and whether the umpire leans to the home captain are worked out for each over (`InTheField`), from
  the overs since the last break, so they need no follower. `Fielding`, `Fumbling` and `Umpiring` keep their own random
  streams, and the simulator's neutral mode plays without any of it (`InTheField.AS_CALIBRATED`).
- **Memory across matches.** Confidence (`PlayerMind.confidence`) comes from a career's rolling form
  (`PlayerCondition.confidence`), brought into each fixture through `FixtureSetup` and `MatchFitness`, which a user's
  match saves, so its minds rebuilt on each request keep it. A batter's counts while they get set and a bowler's on
  every ball (`Confidence.apply`). Rolling form is one number for both disciplines, so a bowling streak lifts an
  all-rounder's batting too; keeping batting and bowling form apart would need a change to the career save.
- **Chasing in the last innings.** A multi-day chase (`SituationalBattingApproachChooser`) judges the rate it needs
  against the format's normal rate (3 an over): it plays normally up to 1.2 times that, attacks above it, and bats
  for the draw once the target is out of reach. How far it reaches depends on its wickets in hand
  (`SituationalBattingApproachChooser.reach`): 1.5 times the normal rate with five, rising to twice it with eight or
  more, so a side 98 for 1 needing 132 off 27 overs goes for them rather than blocking. With fewer than five it
  doesn't chase above 1.2 times the normal rate, and with only the tail left it blocks unless the target is easy. Before, every
  side gave up at 1.5 times, which was below the rate `DeclarationRule` sets its targets at, so most declarations were
  blocked out from the first over. Attacking scores about 4.1 an over in a four-day innings and costs a wicket every
  five overs or so, so twice the normal rate is about as much as a side with wickets to lose can hope to make up.
  `BattingOrderCaptain` promotes a hitter by the same rule, and the fielding side doesn't crowd a late chase that
  needs many runs while its batters are still attacking (`FieldChooser`). Over 300 four-day matches of
  `FourDayCalibrationTest`, draws went from 76 to 72 (the 26% `docs/league.md` tunes the declarations to is
  about kept, so they were left as they were), but the chases drawn with seven or more wickets in hand fell from 40
  to 14.

## Possible features

- Temperament per player: a batter who ignores "defend", a nervous starter, a bowler who loses control as they tire.
- Grudges and other memory across matches, carried as confidence is.
