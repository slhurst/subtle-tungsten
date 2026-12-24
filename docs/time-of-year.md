# The time of year

A career's season runs for 24 weeks from April to September, and a fixture's week shapes its conditions: cool, cloudy,
wet springs with green pitches; a dry high summer that's good for batting; and dry, worn squares that turn at the end,
when September's days are damper and the light goes early.

## Principles

- **A table of chances, in one class.** `engine.TimeOfYear` holds each month's chances and draws nothing. The weather
  (`WeatherForecast`, `RainForecast`) and the pitch (`PitchPreparation`) draw the same numbers as ever and compare them
  with the month's chances instead of the usual ones, so no other draw of a fixture moves.
- **No time of year changes nothing.** `TimeOfYear.UNKNOWN` holds the usual chances. A match outside a career, the
  simulators and a `FixtureSetup` nobody gives a time have it, and play exactly as before.
- **A season averages out.** The six months' chances average to the usual ones, and the overs lost to bad light to
  within a few per cent of the usual (`TimeOfYearTest` holds them to it), so
  the engine's calibration stands, and `TimeOfYearCalibrationTest` plays a season's fixtures both ways to check.
- **Hardly anything is saved.** The month follows from the fixture's week, and a match keeps the weather and pitch it
  was drawn. Its weather also keeps how much bad light to expect (`MatchWeather.badLight`), as the match doesn't know its
  week. One saved before format 30 has the usual, 1. A super over is a match of its own (`docs/super-overs.md`) and
  keeps its match's sky, dew, wind and bad light.

## The months

Four weeks each, so weeks 1 to 4 are April and 21 to 24 September.

| | Usual | April | May | June | July | August | September |
|---|---|---|---|---|---|---|---|
| Clear sky | 40% | 26% | 36% | 44% | 50% | 48% | 36% |
| Overcast sky | 20% | 30% | 22% | 16% | 12% | 14% | 26% |
| Dew, against the usual | 1 | 0.9 | 0.9 | 0.8 | 0.9 | 1.15 | 1.35 |
| Bad light, against the usual | 1 | 1.3 | 0.8 | 0.5 | 0.5 | 0.9 | 1.5 |
| Most overs lost to bad light | 15 | 17 | 14 | 10 | 10 | 14 | 20 |
| Green seamer | 15% | 38% | 22% | 10% | 5% | 5% | 10% |
| Dustbowl | 15% | 4% | 7% | 11% | 17% | 24% | 27% |
| Road | 15% | 6% | 13% | 21% | 24% | 18% | 8% |
| Selectors' lean to seam, rating points | 0 | 4 | 2 | 0 | -1 | -2.5 | -2.5 |

- **Rain** has no factor of its own. It comes only from cloudy and overcast skies, so a cloudier month is a wetter one:
  a four-day match's day sees rain with a chance of 24% in April and 14% in July.
- **Bad light** has one, because it depends on the length of the day as well as the cloud.
- **September's damp** is its cloud, dew and light, with a few more green seamers than August. The engine has no state
  of the pitch for a damp first hour, only the seam each morning gets back overnight, so there's nothing finer to move.

## Pitches, leanings and requests

The table's pitch chances are for a pitch the ground's leaning doesn't decide. How much likelier than usual a type is
that month (`TimeOfYear.shift`) is also added to:

- the chance that a ground which leans to it is true to its leaning, so a dry ground's April dustbowls are fewer and its
  September ones more;
- the chance that the groundsperson prepares it when asked (`PitchPreparation.chance`). A good one can still give a
  dustbowl in April, but less often.

The computer's rule for asking (`PitchRequestRule`) doesn't look at the month: a request that fails costs nothing, as
the pitch then comes as it would have.

## Who sees it

- **The selectors** (`SquadSelector`) lean to seamers in spring and spinners late on (`TimeOfYear.seamLean`), half the
  lean added to one kind of bowler and half taken off the other. It's about what the month's pitches and skies are worth
  to a seamer over a spinner. It settles who is the last bowler in, since a side still has a spinner if one is fit. It
  goes by the month and not the pitch itself, for both the computer's sides and the user's suggested one.
- **The captain** already goes by the pitch and the weather there are, at the toss and in the bowling. Deciding on the
  follow-on (`docs/follow-on.md`), they allow for the month's bad light as well as the forecast's rain.
- **The user** reads what the month usually brings, and whom the selectors lean to, above the pitch report and the
  forecast on the team sheet (`Outlook.during`). The season's fixture list names each fixture's month, and the choice of
  pitch there says which are easier or harder to prepare in it. The stadium page's standing requests say so in general.
- **Crowds** go by the forecast the fixture is played in, which is the month's (`MatchDayTakings`), so April's are a
  little smaller and July's a little bigger.

The toss page doesn't repeat the month, as the team sheet comes just before it.

## What a season comes to

`TimeOfYearCalibrationTest` with `timeOfYearMatches=1100`: 1,100 fixtures of each format between generated sides, in the
professionals' weeks at the home clubs' grounds, played with no time of year and then with it. They were played before
bowlers had variations (`docs/bowling-variations.md`), so today's figures differ a little in both columns.

| | Four-day | 50 overs | T20 |
|---|---|---|---|
| Runs a wicket | 30.4, now 29.7 | 31.8, now 31.5 | 19.5, now 19.9 |
| Runs an over | 3.16, now 3.13 | 5.69, now 5.68 | 7.47, now 7.52 |
| First innings | 324, now 317 | 245, now 246 | 135, now 136 |
| Draws, or no result | 30%, now 27% | 4.2%, now 4.3% | 3.8%, now 3.2% |
| Overs lost a match | 20.1, now 23.5 | 6.4, now 6.6 | 2.7, now 2.3 |
| Spinners' share of the wickets | 34%, now 34% | 28%, now 27% | 23%, now 24% |

Four-day cricket loses about three more overs a match, because most of it is played in spring and September.

| Four-day, by month | April | May | June | August | September |
|---|---|---|---|---|---|
| Runs a wicket | 28.9 | 30.0 | 31.6 | 30.4 | 29.2 |
| Overs lost a match | 28.0 | 21.6 | 13.0 | 18.7 | 26.9 |
| Spinners' share of the wickets | 31% | 34% | 37% | 37% | 34% |
| Spinners a side | 1.20 | 1.19 | 1.31 | 1.34 | 1.34 |

A month has only 100 to 300 of the matches, so its figures are rough.

## A career under way

A save from before loads and plays on, with the time of year from then on. A match of the user's that was under way when
the app was updated keeps the weather and pitch it was made with, but its week's gate and its groundsperson's record,
which are worked out again from the seed, go by the new chances, that week only.

## Alternatives dismissed

- **A smooth curve by week.** Months are a table anyone can read and check, and can be named to the user.
- **Balancing each format apart.** The T20s are nearly all in high summer, so they have fairer weather and flatter
  pitches than before. That's the point of a time of year; the season as a whole is what's kept level.
- **Selectors who know the pitch.** They'd need the career's requests and forecast, which `LineUp.select` isn't given,
  and would pick very different attacks from week to week.
