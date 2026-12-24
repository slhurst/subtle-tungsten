# Bowling variations

A bowler used to choose where to aim, which side of the wicket to bowl from and when to spring a set-up
(`docs/pitch-model.md`, `docs/player-minds.md`), but every ball of theirs was the same kind of ball. Now what to bowl is
a choice as well:

| Bowler         | Variation   | Skill that hides it | What the ball does                                                 | Pace |
|----------------|-------------|---------------------|--------------------------------------------------------------------|------|
| Wrist spinner  | googly      | `variation`         | turns the other way, 85% as far as the stock ball                  | 98%  |
| Wrist spinner  | top-spinner | `variation`         | goes straight on (the flipper is counted with it)                  | 102% |
| Finger spinner | arm ball    | `variation`         | goes straight on, quicker                                          | 108% |
| Seamer         | slower ball | `death`             | swings and seams less                                              | 80%  |
| Seamer         | cutter      | `seam`              | goes the way the bowler's fingers roll, rather than either way     | 93%  |

`model.pitch.Variation` is one ball's: its `Kind`, and whether the batter picked it. It's kept on the ball's
`Trajectory`, as only a ball whose path is modelled can vary, so the simulator's neutral mode, whose balls never land
anywhere, plays exactly as before.

Only a bowler whose accuracy and movement are rated has variations (`Variation.repertoire`): the ones picked to bowl in a
career or in the static squads. A part-timer bowls their stock ball and hopes.

## Who chooses, and when

The bowler does (`PlayerMind.plan`, by `TargetChooser`, which asks `VariationChooser`), as they do where to aim. A captain
can tell a bowler to mix it up but not when, and the pitch model's design leaves the plan to the bowler, so the user sees
variations (below) rather than calling them.

How often a good bowler of each bowls it, before the adjustments that follow:

| Variation   | Multi-day        | One-day                               | T20 and the hundred                   |
|-------------|------------------|---------------------------------------|---------------------------------------|
| Googly      | 12%              | 18%                                   | 25%                                   |
| Top-spinner | 8%               | 8%                                    | 10%                                   |
| Arm ball    | 10%              | 12%                                   | 16%                                   |
| Slower ball | 1%               | 3%, 8%, then 28% at the death         | 8%, 20%, then 36% at the death        |
| Cutter      | 4%, 8% old ball  | 3% in the powerplay, then 10%         | 3% in the powerplay, then 10%         |

- A bowler bowls it more or less often by how good at it they are (0.3 to 1.3 times).
- Each of the same kind in their last 12 balls takes 12% off, down to a fifth, as it's best kept a surprise.
- A wrist spinner bowls the googly more to a batter whom it turns away from.
- Tail-enders get fewer: straight stock balls are enough.
- It's aimed where the stock ball would have been, so as not to give it away. A bouncer is never a variation, nor is a
  ball bowled wide of the crease into the rough, nor any ball of a set-up being sprung, which is a trick of its own.

## Whether it's picked

`VariationReader` gives the chance: 45% for a batter new to the crease against a bowler as good at the ball as they are at
playing that kind of bowling, a point for each rating point between them, up to 12 more over the first 30 balls faced,
and 5 for each of the same kind in the bowler's last 12 balls; always from 10% to 90%. So overusing one is its own
punishment, and a bowler's `RecentBalls` are both what they hold back by and what the batter has learnt from. They're
counted from the scorecard with the minds, and never saved.

Unlike a set-up's read, which is weighed into the odds, this is drawn, because what happened is worth telling: the
commentary can say that a batter was beaten by a googly they never picked.

## What it does to the odds

`engine.ball.VariationOdds` is the one place, added to the two edges at one point of `AttributeBasedBallCalculator`. A
batter who misses it is likelier to be out and mistimes it; one who picks it is better off than against the stock ball.
The movement does the rest through `LandingEffect`, as for any ball. A googly also gives back the edge for turning away
from the bat, or earns it, as it turns the other way from what the bowler's rating counts.

The two sides are balanced so that varying is worth as much to the batters as to the bowlers over everyone who bowls and
faces it. `VariationBalanceTest` (`@Slow`) plays the same attack with and without its variations for each kind of bowler
and format and holds runs and wickets a ball together, since the static squads have no wrist spinner to show it.

The change that varying makes to an attack of eleven equal bowlers (75, against a top order of 74 to 82):

| Attack         | Format | Balls varied | Runs a ball | Wickets a ball |
|----------------|--------|--------------|-------------|----------------|
| Wrist spin     | Test   | 14.6%        | -0.2%       | 0.0%           |
| Finger spin    | Test   | 7.1%         | 0.0%        | -0.1%          |
| Seam           | Test   | 5.7%         | -0.2%       | +0.5%          |
| Wrist spin     | 50 overs | 19.7%      | -0.1%       | -0.5%          |
| Finger spin    | 50 overs | 8.9%       | -0.1%       | +0.3%          |
| Seam           | 50 overs | 14.0%      | -0.1%       | -0.1%          |
| Wrist spin     | T20    | 26.9%        | -0.5%       | -1.9%          |
| Finger spin    | T20    | 12.1%        | -0.4%       | +0.6%          |
| Seam           | T20    | 20.3%        | -0.3%       | +0.4%          |

What a single ball is worth moves much more. In a T20, a googly that isn't picked takes a wicket every 17.2 balls at 7.1 an
over, and one that is, every 24.1 at 7.9.

The calibration of the static squads, every ball landed, before and after (1,500 innings of a multi-day format, 4,000 of
50 overs, 10,000 of the shorter ones):

| Format      | Runs per innings | Balls per wicket | Spinners' wickets |
|-------------|------------------|------------------|-------------------|
| Test        | 308.9 → 310.7    | 59.0 → 59.3      | 29.6% → 29.8%     |
| Four-day    | 311.0 → 309.3    | 59.8 → 59.4      | 29.8% → 29.3%     |
| 50 overs    | 276.6 → 276.0    | 36.9 → 36.6      | 24.9% → 24.8%     |
| T20         | 148.7 → 148.2    | 16.47 → 16.41    | 20.5% → 20.3%     |
| T10         | 95.6 → 95.3      | 12.41 → 12.39    | 23.4% → 23.2%     |
| The Hundred | 129.3 → 128.8    | 16.32 → 16.36    | 21.4% → 21.3%     |

The T20's balls per wicket were already below their target (17 to 24) without variations, as were the second innings of
50 overs, T20 and the Hundred against the first; no target is missed that was met before.

The women's formats, with 1,000 innings of a multi-day one and the rest as above, stay on every target too: a T20 goes
from 134.2 runs an innings and 16.42 balls a wicket to 133.3 and 16.29, and 50 overs from 230.3 and 33.9 to 229.0 and
33.8. A women's T20 has little room in its bowled share (26.6% before and 26.7% after, against at most 27%), so
`WomensCalibrationTest` judges it over 3,000 innings rather than 300.

## Chance

`Variations` draws whether the bowler feels like one (a whim, given to their mind, which draws nothing) and whether it's
picked, from a generator of its own: `ThreadLocalRandom` in the app, one worked out from the match's seed in the simulator
and a career's fixtures (`Variations.forMatch`, as `Fumbling` has), and one split off last in `WinSimulator`. Nothing is
drawn for a bowler with only a stock ball, so the determinism tests, whose bowlers are unrated, are unchanged. A career's
matches do change, as their bowlers now vary it.

## Where it shows

- **Commentary**: "the googly and not picked, OUT ...", "a slower ball, picked early, SIX". Whether it was picked is only
  said where it shows: a wicket or a dot ball for one that wasn't, a boundary for one that was.
- **Pitch map**: the caption counts an over's variations, and `MatchState.Landing.variation` names each.
- **Player card**: what a bowler also bowls.
- **3D**: the ball already follows its trajectory, so a googly turns the other way; `Flight` and `BallTracking` also bowl
  it at its own pace, which makes a slower ball loop. There's no new scene, nor a new bowling action.

## Saves

A ball's trajectory saves its variation, or null for a stock ball, from format 28. An older match's balls are all
stock balls.

## Not done

- The user can't ask for a variation, or set how often a bowler uses one.
- A knuckle ball, a doosra and a carrom ball aren't told apart from those above.
- A batter doesn't remember a bowler's variations from earlier matches or innings.
