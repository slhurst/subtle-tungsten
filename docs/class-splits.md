# Splitting the largest classes

`Match`, `BallOdds`, `Rollover` and `MarketBook` had each grown to hold several jobs. A split is a pure refactor:
same behaviour, draws and saves.

## Match

`model.Match` stays the record that's saved and the only thing callers see. Its components and public methods are
unchanged; the longer rules behind them are package-private classes beside it, each a function of the match:

- `MatchClock`: overs gone, days, sessions and breaks in play.
- `RainAllotment`: what rain leaves each side, the target, the par score and cutting an innings short.
- `MatchOutcome`: whether the match is over, and the result.
- `MatchSituation`: who leads, what the chase needs and the required rate.

The methods delegate rather than making callers ask these classes, so that `Match` remains the one place to ask.
