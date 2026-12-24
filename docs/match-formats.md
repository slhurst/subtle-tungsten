# Match formats

A format is data: `model.MatchType` is a record of what differs between formats (overs, balls an over, powerplay,
the fewest overs for a result, innings, days and follow-on). Its constants are `TEST`, `FOUR_DAY`, `FIFTY_OVER`,
`TWENTY_OVER`, `T10` and `HUNDRED`, and `MatchType.limitedOvers(n)` makes one of 5 to 50 six-ball overs for a
single match. A bowler's limit is a fifth of the innings, as before.

## Tempo

The odds, the rules of thumb and the constants fitted to the engine go by `MatchType.Tempo` (`LONG`, `ONE_DAY`,
`TWENTY20`) rather than by format, so a new format needs no tables. A set number of overs is played at a T20's tempo
up to 25 overs and a 50-over match's above, with a powerplay in the same proportion. A rule that depends on the
format's length reads it from the record: a format of 72 balls or fewer (T10 and short set overs) is attacked from
the first ball, and `RainRule` scales its fitted curves to the innings' length.

## The hundred

Twenty overs of five balls. Anything counting balls in an over asks the format (`ballsPerOver()`), and overs and run
rates are shown in the format's own overs, so a run rate is runs per five balls. Ends change after every five balls
and no bowler bowls ten in a row, unlike the real competition.

## Day-night matches

Whether a Test or a four-day match is a day-night one is a property of the match (`Match.dayNight`), not a format, as
its rules are the same. `docs/day-night.md` has the design.

## Saving

A format is saved by its name alone (`TWENTY_OVER`, `OVERS_15`), as the enum it replaced was, so old saves load.
`MatchMapper` has the serialiser. A name mustn't change.

## Not done

- A career still plays only four-day, 50-over and T20 cricket (`CompetitionFormat`, data whose values are
  `league.cricket.CricketFormats`). What the career's money and calendar ask of a format (days, usual day, crowd,
  spending, ticket price) is on the format itself (`CompetitionFormat.Traits`), so a new one needs only its traits.
- T10 and the hundred have no rain or odds constants of their own, only a T20's, and no calibration targets beyond
  `CalibrationReport`'s.
