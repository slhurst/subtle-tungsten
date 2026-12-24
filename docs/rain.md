# Rain and revised targets

Rain can stop either innings of a limited-overs fixture, whether it's played or simulated, and a DLS-style rule revises
the target and decides abandoned matches. Multi-day matches share their stoppages and need no target.

## The rain

- `RainForecast` draws all of it into `MatchWeather`, so it's saved and is the same however the fixture is played.
- A limited-overs `Stoppage.from` is the overs bowled in the match, both innings together, when rain arrives. `overs`
  is the match time lost.
- Play stops only between overs, as `Innings.cutShort` requires.
- Lost time is shared out when it arrives:
  - in the first innings, evenly between the two sides;
  - in the second, all from the chasing side;
  - if nothing is left to bowl, the match is over.
- Nobody, user or computer, hears of a stoppage before it comes, so `Match` counts only those reached.
- Under cloud, rain ends a fixture with a chance of 4% (15% overcast), and 30% of those are washouts. Rain that doesn't
  end it stops play with a chance of 6% (20% overcast). This is on top of the delayed start.
- Friendlies have only the delayed start: rain that ends a match is for league and cup fixtures.
- In a career the time of year decides how often the sky is cloudy or overcast, and how early bad light comes
  (`docs/time-of-year.md`).

## The revised target

`model.RainRule`, in the api module.

- **Resources.** The share of an innings' scoring still to come, given overs left and wickets lost:
  `Z(u, w) = Z0(w) * (1 - exp(-b(w) * u))`, the published shape of the Standard Edition. The constants are our own,
  fitted to this engine for 50 and 20 overs, men's and women's, by `RainRuleCalibrationTest`. It isn't the official DLS
  table.
- **R1 and R2** are the resources each side actually had: what it started with, less what each stoppage took.
- **Target**, with S the first innings' score:
  - `R2 <= R1`: `floor(S * R2 / R1) + 1`;
  - `R2 > R1`: `floor(S + G * (R2 - R1)) + 1`, where G is a fitted average first innings score.
- **Abandoned chase.** With at least 5 overs (T20) or 20 (50 overs) faced, the side is compared with the par score:
  ahead wins, level ties, behind loses. With fewer, there's no result.
- **Wording.** "won by 12 runs (DLS method)"; a chase that passes its target wins by wickets.

The ground and pitch are ignored, as in the real method.

## Related behaviour

- A mid-innings cut leaves the bowling allowance as it is, since it never strands a side.
- A washed-out cup tie, played or simulated, goes to the reserve day before any super over. Players hurt in the first
  attempt can still bowl then.
- Net run rate in a revised match credits the side batting first with the target less one, from the chasing side's
  overs.
