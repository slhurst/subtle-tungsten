# Day-night matches

A Test or a four-day match can be played into the evening under floodlights with a pink ball. Play starts in the
afternoon, breaks for dinner and tea, and ends after dark, and the pink ball does the most as the light goes. A match
outside a career can be made one on the teams form, and a career's County Championship has one round of them a season.

## A property of the match

Day-night is `Match.dayNight`, not a `MatchType`. A Test is a Test whenever it's played: its overs, days and follow-on
are the same, and rules that ask whether a match is `TEST` or `FOUR_DAY` (declarations, points, records, prices) want the
same answer. A format of its own would have had to be added to each of them and to every career format's figures. Only a
multi-day match can be one, which `Match` checks. A limited-overs match under floodlights isn't one: its white ball and
its dew are as they were.

Every rule about it goes by one of three classes, and says nothing of any other match, which plays and draws exactly
as before:

- `model.DayNight` is the clock: which light an over is bowled in, and how far off the evening is.
- `engine.ball.PinkBall` is what the ball does in that light.
- `engine.UnderLights` is how a captain plays round it.

## The evening

`PlayingLight` is the light a ball is bowled in, by the share of the day's overs gone (`DayNight.lightAt`):

| Light | Test (90 overs) | Four-day match (96) |
|-------|-----------------|---------------------|
| Afternoon | 0–50 | 0–53 |
| Twilight | 50–70 | 53–75 |
| Floodlit | 70–90 | 75–96 |

So twilight is the end of the middle session and the start of the last. It's the clock's time, so overs lost to rain
bring the evening nearer. The light travels in `Weather`, which already reaches everyone who judges a ball
(`Delivery`, `Conditions`, `MatchStage`, `BowlingSituation`), as `PlayingLight.ORDINARY` in every other match.

- Lunch is dinner (`Interval`), and tea follows it.
- The day has no morning, so the moisture a first session has for the seamers isn't there (`Match.isFirstSessionOfDay`).
- **Bad light never stops play**, as the lights are on. The weather is drawn as ever, so a match draws no differently,
  and `Match` leaves the bad light out of it (`DayNight.underLights`). Rain stops play as it always does, and it's all a
  captain weighing the follow-on allows for: the match's weather expects no bad light, whatever the month.
- There's no dew. A multi-day match has never had any, and the seamers' gain is what an evening in one is known for.

## The pink ball

`PinkBall.rating` is bowling rating points on top of what a red ball of the same age gives, scaled by the bowler's
movement as every other condition is:

| For | When | Points |
|-----|------|--------|
| A seamer | Twilight | +15 |
| A seamer | After dark | +11 |
| A seamer, with a new ball | Under the lights, fading over its first 15 overs | +10 more |
| A quick bowler | An old ball | loses three quarters of the reverse swing |
| A spinner | Always | −3 |

For the landed ball, it swings 1.4 times as far under the lights, and an old one doesn't go the other way (`Delivering`).

## The captains

- **The new ball** (`NewBallRule`). One that falls due no more than 12 overs before twilight is kept for it, and one due
  under the lights is taken at once, whoever is on top with the old one. The 100-over limit still holds. The user, who
  takes their own side's, is told when their captain would wait for the lights.
- **Declaring** (`DeclarationRule`). When twilight is no more than 5 overs off and at least 12 overs would be left to
  bowl in it, a side settles for three quarters of the total it would bat on to, or in its first innings for 250 with
  its last pair in, or nine tenths of its usual lead or target. The user declares when they choose.
- **Forfeiting** (`ForfeitureRule`). It follows the declaration rule, so an evening in reach makes nine tenths of the
  usual lead enough for that too.
- **The nightwatchman** (`BattingOrderCaptain`) goes in for the last 12 overs of the day, rather than 8.
- **Bowlers and fields.** The seamers are preferred under the lights and the spinners a little less all day
  (`BowlerStrengths`), who bowl fuller with the new ball (`TargetChooser`) and keep their catchers for its first 30 overs
  (`FieldChooser`).
- **The toss** (`TossChooser`). The computer bats, even under a cloudy sky that would have it bowl first in an ordinary
  match: the evenings come to both sides, and the side batting first won 54% of decided matches under cloud (below). A
  green seamer is still bowled on while it's fresh.

`DayNight` is given to each innings by its match (`Match.withInnings`), as the rules above for a new ball and a
nightwatchman see only the innings. It follows from the match, so it isn't saved with the innings.

## In a career

The professional divisions' four-day matches of week 17, in early August, are day-night ones where the home ground has
floodlights (`league.cricket.DayNightRounds`). The fixture list isn't changed: the same clubs meet at the same grounds
in the same week, some of them later in the day.

- The League names the grounds as the season starts, and the career keeps that season's in a slot. Lights put up during
  a season wait for the next one, and a fixture played by day can't turn into a day-night one afterwards.
- A career saved before there were any has nothing in the slot, so its season plays out as it was drawn up, and its next
  one has the round.
- Each day's crowd is 35% bigger than by day (`AttendanceModel`), as people can come after work, so floodlights
  now bring something to a Championship match too.
- The National League and the women's sides, who play no professional four-day cricket, have none.

## The pages

The match is called a day-night one on the teams form, the forecast on the pages for picking a side, the toss page, the
innings page, the hub, the team sheet, the fixture lists and the press's preview. The conditions panel says how far off
twilight is, then what the light is doing (`LightCondition`), and doesn't promise reverse swing. The 3D stage draws the
ball pink, by day, at dusk and in the dark as the clock has it, with the floodlights on from twilight
(`Occasion.setting`). A ground without floodlights of its own can be chosen for a single match, which has some brought
in.

## Calibration

`DayNightCalibrationTest` plays the same four-day fixtures by day and as day-night matches, on balanced pitches between
equal sides. No time of year is set, so both have the usual weather. Runs per wicket, over 7,000 of each:

| | By day | Day-night |
|---|---|---|
| First session | 28.7 | 29.5 |
| Middle session | 29.0 | 28.3 |
| Last session | 27.7 | 24.3 |
| Afternoon (the same overs by day) | 28.8 | 29.6 |
| Twilight | 28.3 | 24.7 |
| Floodlit | 27.8 | 24.7 |
| First innings | 32.7 | 32.4 |
| Second innings | 29.0 | 27.8 |
| Third innings | 26.2 | 25.2 |
| Fourth innings | 23.1 | 22.0 |
| **Whole match** | **28.5** | **27.4** |

| | By day | Day-night |
|---|---|---|
| Wickets a match | 33.1 | 33.6 |
| Wickets in the last session | 10.1 | 11.0 |
| Balls bowled by spinners | 52% | 42% |
| Declarations a match | 0.45 | 0.69 |
| Drawn | 27.4% | 21.6% |
| Won by the side batting first, of those decided | 55.5% | 58.5% |
| The same, under cloud on the first day | 53.6% (of 898) | 53.6% (of 1,006) |

The last session is worth 18% less than the first, against 3% by day, and the match about 4% less. The points are a
judgement, chosen to make the evening plainly the bowlers' without making the match a lottery, rather than fitted to a
real figure. Batters gain a little in the afternoon, from there being no damp morning and from a spinner's poorer grip.

The toss rule rests on the last line. When the computer still bowled first under cloud, as it does in an ordinary match,
the side put in won 56.2% of 1,003 decided day-night matches; now that it bats there, the side batting first wins 53.6%.
So batting is the better choice, but not by much.

## Saving

A match saves whether it's a day-night one (`MatchMapper.FORMAT_VERSION` 32). One saved in an earlier version was played
by day.

## Possible additions

- Dew late on in a day-night match, which would help the batters against the lights' help to the bowlers.
- A choice, for the user's club, of whether its match in the round is a day-night one.
- Players who see a pink ball better or worse than others.
