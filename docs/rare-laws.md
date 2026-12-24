# Rare laws: short runs, penalty runs and forfeited innings

Things the Laws of Cricket (2017 Code, 3rd edition) provide for that most matches never see. They're kept because they
do happen, and are the sort of thing a scorecard is remembered for.

| Call (`model.RareCall`) | Law | What it does | Chance |
|---|---|---|---|
| `SHORT_RUN` | 18.3–18.4 | One run fewer than the batters ran | 0.15% of twos and threes |
| `HELMET_STRUCK` | 28.3 | Five to the batting side | 1 in 10,000 of a spinner's balls that beat the bat |
| `FIELDER_ON_PITCH` | 41.12 | Five to the batting side | 3 in a million dot balls |
| `DELIBERATE_SHORT_RUN` | 18.5 | No runs, and five to the fielding side | 2 in 100,000 twos and threes |
| `BATTER_ON_PITCH` | 41.14 | Five to the fielding side | 1 in 100,000 dot balls |

`engine.RareLaws` decides them, after the ball has been fielded and perhaps fumbled, and `BallResult.rareCall` keeps
the call.

## Short runs

- Only a two or a three off the bat can be short, as a single has no turn in it. Law 18 disregards short running when
  the ball reaches the boundary.
- The batters stay at the ends they ran to, so strike goes by the runs run (`BallResult.runsRun`), not the runs scored:
  a two with one short scores 1 and leaves the same batter on strike.
- When it's deliberate, nothing they ran counts and they go back to where they started.

## Penalty runs

- Five to the batting side are in the ball's `runs`, so every total adds up as it did, but they're extras (`p` on the
  card), off neither the bat nor the bowler: a maiden stays a maiden. The batters don't change ends for them, and the
  ball counts in the over. The ball's symbol is `5p`.
- Five to the fielding side open its innings, which then starts at 5/0, as England's did at Rajkot in 2024.
  `Innings.comingAfter` tells an innings what it opens with, worked out from the match and never saved. Whatever adds an
  innings up from its balls starts from `Innings.getOpeningPenalties`.
- **They're only given to a side that has yet to bat.** After that the Laws add them to its last completed innings, which
  would move a lead, a follow-on or a target already set, for something seen once in years.
- The two offences on the pitch are second ones: the commentary says there had been a warning, and the first warnings
  themselves aren't modelled.

## Forfeited innings

Law 15.2 lets a captain forfeit either innings before it starts, and counts it as completed. It's kept as a declaration
before a ball is bowled (`Innings.isForfeited`), so results, saves and career scores needed no new field. It takes no
time, not even the change of innings (`MatchClock`).

- **Which can be forfeited** (`Match.canForfeit`): the second or third innings of a multi-day match, the third only with
  a lead. Forfeiting the first sets nothing up, and the rest would concede the match. A side that can enforce the
  follow-on can't forfeit instead: enforcing it puts the other side in next too, with more to do (`follow-on.md`).
- **The user** has a quiet button between innings, and confirms it in a dialog that says what the other side will then
  need, or that they can make the user's side follow on.
- **The computer** goes by `ForfeitureRule`, beside `DeclarationRule`: it forfeits its second innings when it would
  declare that innings before a ball was bowled, which takes a match that has lost most of its time. Until now it batted
  an over first. A captain who misses declarations misses this too. It never forfeits a first innings, as that takes an
  agreement with the other captain (as at Centurion in 2000), which isn't modelled; nor for the user's side when the
  rest of a match is simulated.

## Super overs

The calls are made in a super over too, as the Laws are the same there. It's a match of its own (`super-overs.md`), so
penalty runs to the side that bats second open its reply, and count towards its target and the result of that super over.
What's owed from the match itself, or from an earlier super over, isn't carried in. One can't be forfeited.

## Determinism and older saves

- `RareLaws` has a generator of its own, worked out from the match's seed (`RareLaws.forMatch`) as `Fumbling`'s is, so no
  other draw moves. It draws once for each ball something could be called on.
- The batch simulator has none of it in either mode, as what it plays is pinned and set against the calibration targets,
  and neither does a tie-breaking over. Nor does it forfeit, as it measures each innings by its place in the match.
- A match saved before this (format 30 and earlier) is read as having had no calls. Played on, it can have them.

## How often, and what it changes

4,000 simulated career matches of each format, played with and without all of this from the same seeds. They were
measured before bowlers' variations and the time of year came in, so today's totals differ a little:

| | Four-day | One-day | T20 |
|---|---|---|---|
| Short runs | 535 | 231 | 88 |
| Helmets hit | 70 | 9 | 5 |
| Other penalties | 40 | 6 | 5 |
| Forfeited innings | 2 | – | – |
| Runs an innings, without → with | 263.07 → 263.23 | 237.10 → 237.15 | 132.39 → 132.39 |
| Wickets an innings, without → with | 8.45 → 8.45 | 7.07 → 7.07 | 6.31 → 6.30 |
| Drawn, without → with | 1,420 → 1,429 | – | – |

## Left out

- Penalties to a side that has already batted (above).
- A helmet hit on a ball that also scored runs or byes, and any call on a wicket, an appeal, an extra or a fumble: they
  can happen, but add cases to the scorebook for no one to notice.
- Other penalties (time wasting, fielding the ball with a cap, changing its condition), which would look the same on the
  scorecard, and warnings that come to nothing.
- If the first side makes under five, as one can in a super over, penalty runs alone could pass its total. The reply then
  ends with its first ball rather than before it.
