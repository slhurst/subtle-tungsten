# Wind

Each match has a wind: how hard it blows and which way over the ground. It carries some hits and holds up others, helps
a ball swing one way and not the other, and makes an end worth having for one bowler and hard work for another. It isn't
seasonal, and about three matches in ten are calm.

## The model

A `model.Wind` is a strength in miles an hour and the bearing it blows *towards*, on the ground's own bearings, where 0
is beyond end A (`docs/grounds.md`). Nearly every rule asks one thing of it, `along(bearing)`: how hard it blows that
way, negative against.

- `MatchWeather.winds` has one for each day, and `Weather.wind` is the one now. It travels with the weather, so
  whatever already knew the sky (a `Delivery`, a `MatchStage`, `Conditions`) knows the wind.
- `Match.windFor` gives the wind an over of any innings was bowled in, for whatever is rebuilt from the scorecard.
- `Wind.CALM` changes nothing and draws nothing. `Weather.NEUTRAL`, the neutral simulator and every match saved before
  the wind counted are calm, and play exactly as before.

`engine.WindForecast` draws it: calm 30% of the time, otherwise about 12 mph on average and between 4 and 28, from any
direction, turning by 25 degrees or so and rising or falling by 3 mph or so from day to day. As it never drops below 4,
a windy Test's last day is on average about half a mile an hour windier than its first. Its generator comes from the
match's seed alone, as `Fumbling.forMatch`'s does, so a match has the sky, rain, pitch, coin and form it had before.
A cup tie played again on its reserve day has another wind.

## What it does

| Effect | Where | Size |
| --- | --- | --- |
| Lofted hits carry | `WindOdds` | 0.35 m for each mph along the shot, 12 m at most. Each metre is worth 5.5% on sixes and 3.5% off catches in the deep, as a metre of rope is. Fours, which run along the ground, hardly change |
| Attacking batters aim downwind | `WindOdds.aimed` | A zone straight downwind gets 1.5% more shots for each mph when attacking, 60% of that playing normally in a T20 and 30% in a 50-over match, and nothing in a longer match or when defending |
| High catches are harder | `WindOdds.dropped` | 1.5% more dropped in the deep for each mph above 10 |
| Swing | `Breeze.rating`, `Breeze.swing` | Up to 0.2 rating points for each mph blowing the way the ball swings, less as it ages, and 3% more movement on the ball's path; the reverse against it. An old ball that reverses likes the other breeze |
| Quicks with it behind them | `Breeze.rating`, `Breeze.effort` | 0.05 points (a tenth of a mile an hour of pace) and 1.2% less effort an over for each mph; the reverse into it |
| Spinners into it | `Breeze.rating` | 0.15 points of drift for each mph, by how much they move the ball; the reverse with it behind them |

Every effect but the harder catches is worth as much one way as it costs the other, and every direction is as likely, so
averages stay about where they were, but for what captains make of it (below). `WindCalibrationTest` checks that they
stay on target over thousands of windy innings.

The same sides and seeds in detail, in a calm and each with a wind (4,000 T20 innings, 2,000 of 50 overs, 1,000 of a
Test):

| | T20 calm | T20 wind | 50 overs calm | 50 overs wind | Test calm | Test wind |
| --- | --- | --- | --- | --- | --- | --- |
| Runs per innings | 169.3 | 169.1 | 314.5 | 309.0 | 357.2 | 361.4 |
| Balls per wicket | 19.6 | 19.8 | 42.9 | 41.9 | 67.0 | 67.5 |
| Runs in boundaries % | 61.5 | 61.6 | 45.2 | 45.0 | 46.8 | 47.0 |
| Extras % | 7.2 | 6.9 | 6.7 | 6.7 | 5.5 | 5.3 |
| Caught % | 66.9 | 66.2 | 61.3 | 60.9 | 54.9 | 54.9 |
| Sixes per innings | 7.11 | 7.20 | 5.45 | 5.37 | 2.43 | 2.54 |

Extras in the T20s fall because the captain bowls differently, not because the balls do: in the wind this side's
part-time spinner takes some overs from its least accurate seamer, who bowls more wides.

### Later in a Test

The wind makes the second innings of a Test about 2% harder against the first than it is in a calm. Over 55,000 Tests
each way, on five separate ranges of seeds, its runs per wicket go from 0.936 of the first innings' to 0.918 (standard
error of the difference 0.002), within its target of 0.88 to 1.03. The ranges differed by between 0.007 and 0.032, so a
few thousand Tests can mislead.

About half of it is what captains do about quicks tiring into the wind. The change in the second innings against the
first, from a calm on the same seeds:

| In the wind | Tests | Change | Standard error |
| --- | --- | --- | --- |
| Only the tiring | 44,000 | -0.010 | 0.002 |
| Only the tiring, unseen by the captain | 34,000 | 0.000 | 0.002 |
| Everything | 55,000 | -0.017 | 0.002 |
| Everything but the tiring | 34,000 | -0.005 | 0.002 |
| Everything, the tiring unseen by the captain | 20,000 | -0.008 | 0.003 |

So the tiring itself evens out, and the captain's use of it doesn't. A captain takes a bowler off once they're tired, so
a quick stays on longer with the wind behind them than into it: with only the tiring, 41% of the seamers' overs in the
second innings are downwind and 29% into it, where a captain who can't see it gives them 35% each way. The extra overs
come from the spinners, who fall from 38.4% of that innings' overs to 37.0%. These sides' seamers take a wicket every 34
runs in it and their spinners every 51, so more seam is harder to bat against, which is worth rather more than half of
that -0.010. In the first innings spinners bowl only 23% of the overs, so there's little to take from them.

The rest is small and has no single cause. Each other effect alone, over 10,000 Tests, changed the figure by no more
than chance might:

| Only this effect | Change | Standard error |
| --- | --- | --- |
| Carry | -0.002 | 0.005 |
| Pace | -0.002 | 0.002 |
| Spinners' drift | -0.002 | 0.002 |
| Swing | 0.000 | 0.004 |
| Aiming downwind, harder catches, the field chooser | 0.000 | under 0.001 |
| The bowler chooser's choice of end | +0.004 | 0.002 |

Those figures are from before bowlers' variations, the pink ball and the roller joined the engine. With them all, over
12,000 matches each way (standard error of each figure about 0.005), calm and then wind:

| Runs per wicket against the first innings' | Target | Test | Four-day | Women's Test | Women's four-day |
| --- | --- | --- | --- | --- | --- |
| Second innings | 0.88 to 1.03 | 0.939, 0.922 | 0.925, 0.909 | 0.960, 0.940 | 0.943, 0.925 |
| Third innings | 0.76 to 0.93 | 0.885, 0.868 | 0.866, 0.857 | 0.904, 0.884 | 0.886, 0.863 |
| Fourth innings | 0.65 to 0.85 | 0.784, 0.773 | 0.772, 0.765 | 0.806, 0.791 | 0.793, 0.779 |

It's kept, as captains do bowl their quicks downwind for longer, and it stays on target. It isn't a mistake in the
reckoning: the wind a bowler tires in is the one each over was bowled in, from its own end and on its own day, whichever
the innings (`WorkloadTest`).

A spinner's drift is only in the odds: the ball's path (`Trajectory`) doesn't bend for it.

### With the other conditions

- **The pink ball** (`docs/day-night.md`). What the lights do for a seamer is `PinkBall`'s and what the breeze does is
  `Breeze`'s, and they add up. The breeze asks the light only whether an old ball reverses, which a pink one doesn't, so
  a wind that helps its swing goes on helping it. On the ball's path the swing is 1.4 times as far under the lights, and
  the breeze is its share of that.
- **Variations** (`docs/bowling-variations.md`). A slower ball's worth doesn't come from its speed, so the wind's tenth of
  a mile an hour is counted once, in the bowler's rating. A slower ball or a cutter swings less, so the breeze moves it
  less too.
- **A super over** is played in its match's wind, as it is under its match's sky (`docs/super-overs.md`).
- **Forfeited innings, rain and the roller.** An over's wind is the one on the day the match's clock had reached, so an
  innings given up, which takes no time, doesn't move it.

## Who uses it

- **The bowler chooser** (`BowlerStrengths`, through `Breeze.endPreference`) counts the wind for the end the next over is
  from: what it's worth on the ball, and for a seamer what running into it costs over a spell. It counts double, because
  a bowler held back an over comes on at the other end, where the wind is the other way round. The advice given to the
  user's captain is the same.
- **The field chooser** (`FieldChooser.towardsTheShortSide`) counts the carry as rope, so the side the wind blows towards
  is the short one and a lone deep fielder goes there. It takes 4 m of difference, against 2 m on a still day.
- **The user** sees it with the conditions, in words that say what it does for the batter and the end of the next over
  (`WindCondition`), as an arrow on the picture of the ground (turned round every over with the ends), and in the forecast
  at the toss and on the team sheet. They answer it with the bowler, the field and the batters' approach.
- **The commentary** mentions it on a six or a catch in the deep that it moved by 4 m or more.
- **The win chances** (`WinSimulator`) take today's wind to blow for the rest of the match, as they do today's sky, so
  they give nothing away about later days.

## Decisions

- **Nobody chooses which end to start from.** Overs alternate from end A in every innings, as before. A captain picks an
  end for a bowler by picking the over to bring them on. Choosing the first end would have to be saved, since footmarks are
  rebuilt from it (`docs/pitch-model.md`), and would gain little over that.
- **It doesn't change during a day.** The wind in a match would back and gust, but an over's wind has to be found again
  from the scorecard, and one a day is what a captain can plan around.
- **Not in 3D.** A scene doesn't show it: flags would change how every existing scene draws.
- **Saves.** The match format went to version 34. An older match is read with no winds.
