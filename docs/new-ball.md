# The new ball

In a multi-day match a new ball is due once the old one has bowled 80 overs (`MatchType.OVERS_PER_TEST_BALL`), and the
fielding captain may take it then or at any over after. This is how that became a real choice: the ball's age matters
for more than the seamers, the user takes their own side's new balls, and the computer's captain weighs its spinners.

## What the ball's age does

`AttributeBasedBallCalculator.ballAgeRating` was all there was: a seamer gains up to 10 rating points with a brand-new
ball, fading over 15 overs, loses up to 4 once it has gone soft, and a fast or fast-medium bowler gains up to 6 again
once an old ball reverses (40 to 60 overs). On that alone, taking the new ball the moment it was due was nearly always
right, so the choice was hardly one.

`engine.ball.BallWear` adds what the ball's wear does beyond that, in multi-day matches only:

| Ball age (overs) | Off the bat                         | For a spinner                    |
|------------------|-------------------------------------|----------------------------------|
| 0                | 12% more of the scoring shots reach the rope | 8 rating points worse  |
| 0–15             | fading to as calibrated             | fading to nothing                |
| 15–25            | softening to 1.5% fewer boundaries  | nothing                          |
| 25–40            | 1.5% fewer boundaries               | nothing                          |
| 40–60            | 1.5% fewer boundaries               | building to 3 points better      |
| 60 on            | 1.5% fewer boundaries               | 3 points better                  |

The spin points are scaled by the bowler's movement, like every other condition that helps a bowler move the ball
(`movementFactor`). A new ball races off the bat and spinners can't grip its lacquer; an old one is soft off the bat
and rough enough to grip. So a new ball is a gamble: the seamers' best chance of wickets, at the cost of runs, and
it takes the old ball away from spinners who may be on top.

Over the 80 overs before a new ball is due, the boundaries average out (`BallWearTest`), so a side that takes each new
ball as soon as it's due scores about as before. Spinners bowl far more with an old ball than a new one, so they gain a
little overall; the gain is kept small (3 against the new ball's 8) because a worn pitch already helps them late on.

Limited-overs balls don't wear this way: a 50-over innings uses one from each end, neither older than 25 overs, a T20
is over before its ball is old, and the powerplays already give the new ball's runs. `BallWear.of` is neutral there,
so those formats play exactly as before.

`BallWear` is a component of `Delivery` and of `OverCalculator.Conditions` (it's the same for the whole over, as the
ball is). `InningsCalculator` gives `BallWear.of(type, ageInPlay)` (the age the ball plays as, after any
`BallChanges`) when every law is played, and `BallWear.NEUTRAL` as calibrated. The calculator leaves its sums alone
for a neutral wear, rather than adding 0, and nothing is drawn for it.

`BallCondition` tells the user about it on the conditions panel ("Hard enough to race off the bat, and too shiny for the
spinners to grip", "Slower off the bat, and rough enough for the spinners to grip").

## The computer's call

`NewBallRule` keeps the old ball once one is due while it has taken a wicket in the last 6 overs, unless 7 wickets are
down, and never beyond 100 overs. Where the ball's wear counts, it also keeps the old ball while the spinners are on
top (`NewBallRule.spinnersOnTop`):

- a spinner has taken a wicket in the last 12 overs (a spinner's wicket says the old ball grips, so it counts for longer
  than a seamer's); or
- spinners have bowled at least 4 of the last 6 overs for no more than 2.5 an over between them.

In a day-night match a new ball due shortly before the lights come on is kept for them, and one due under them is taken
at once (`UnderLights`, `docs/day-night.md`). What a pink ball does beyond this one is `engine.ball.PinkBall`.

The tail and the 100-over limit still win over the spinners. A captain at a difficulty other than hard may still miss
the call (`NewBallRule.Judgement`, `docs/captaincy.md`).

The bowler chooser now goes by the ball the captain has actually taken (`RulebookCaptain.chooseBowler` gives
`BasedOnPreviousSpellBowlerChooser.choose` the ball's age), so it doesn't open with seam to a new ball that was never
taken. Before, it read the rule's own call, which a captain who missed it, or the user, may not have made.

## The user's call

The user takes their side's new balls themselves. `MatchSetup` has an innings in which the user's side bowls in a
multi-day match make its own calls (`Innings.chooseNewBalls`): it keeps the old ball until the user takes a new one.
Between overs, once one is due, the bowling card offers **Take the new ball** with the computer's captain's advice
(`PlayControls.NewBall`, from `NewBallRule.advises`), at every over until they take it, as the Laws allow. The request is
`MatchCommand.TakeNewBall` (`/match/newBall`), refused unless the user's side is bowling between overs of a multi-day
match with a new ball due.

The calls are kept on the innings (`Innings.getNewBallCalls`, a `NewBallCalls` of the overs after which a new ball was
taken) and saved with it (`newBalls` on the innings row, `null` for a side whose calls the rule makes; match format
version 25, `MatchMapper.WITHOUT_NEW_BALLS` being the one before). Everything that
asks which ball is in use goes through `RulebookCaptain.takeNewBall`, which follows the side's own calls for the overs it
made them and the rule after, so the over bowled, the conditions panel, the field and the bowler suggested all agree.

- **Simulating the rest.** When the user has the rest of an innings played out for them (`MatchService.playOut`), the
  computer makes their calls as it advises, and the innings keeps them, so the ball is the one bowled with whenever the
  innings is read again.
- **Copies.** A copy of an innings (`Innings.copyAt`) keeps the calls made up to it and leaves the rest to the rule
  (`NewBallCalls.through`), as the computer plays it on: the win chances assume the user's captain takes the new ball as
  the rule would from there, as they assume it declares.
- **Older saves.** An innings saved before this has no calls, so the rule goes on making them for the user's side as it
  always did, and the new ball isn't offered in it.
- **Auto-play** (`playOvers.js`) stops when the new ball falls due to the user's side, whatever stretch it was asked
  to play, so the user makes the call. A new ball already on offer when a run starts doesn't stop it, since the user
  has chosen to bowl on without it and the offer stands at every over after; the next one due, 80 overs after a new
  ball is taken, stops it again.

## Determinism and calibration

Nothing new is drawn. The simulator's neutral mode plays exactly as before: `InningsCalculator.asCalibrated` gives
`BallWear.NEUTRAL`, and its captain takes the new ball as calibrated (`RulebookCaptain.asCalibrated`), by the wickets
alone, as spinners there don't mind how old the ball is. `InningsSimulatorDeterminismTest` is unchanged.

The detailed mode and the app play with the wear and the spinners weighed, so their results move a little in
multi-day matches: the detailed mode's Test innings average 334.65 runs against 332.79 before
(`InningsSimulatorDetailedDeterminismTest`), and its limited-overs innings are unchanged. `RainRuleCalibrationTest` fits limited-overs scoring, which `BallWear` leaves alone, so the rain
rule's constants needn't be refitted.

## Still open

- The computer's captain could weigh its own attack (taking the new ball sooner with strong seamers and no spinner,
  later with a strong spinner bowling) rather than only what the overs show.
- The commentary could note a new ball being taken, and the 3D stage could show it shining.
