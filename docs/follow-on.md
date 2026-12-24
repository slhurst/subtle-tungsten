# The follow-on

A side that leads by enough on first innings (200 in a Test, 150 in a four-day match) may make the other bat again
straight away. The computer used to do so every time. Now its captain decides, by `engine.FollowOnRule`, as real ones
do: most still enforce it in a four-day match, where time is short, and about half in a Test.

## The rule

Time comes first. The rule works out the overs left over if the side bats until `DeclarationRule` would have it declare
(at 3.7 runs an over), then bowls the other side out (90 overs, fewer for a strong attack and more for a weak one).
With fewer than 15 to spare it always enforces. The time left allows for what the forecast's skies usually cost
(`RainForecast.expectedLoss`), with the bad light its time of year brings in a career, but never for the stoppages
drawn, which nobody in the match knows of.

With time in hand it adds up what's left to weigh, and enforces if the sum isn't negative:

| What         | Leans towards enforcing                              | Leans towards batting again             |
|--------------|------------------------------------------------------|-----------------------------------------|
| The lead     | above 260 in a Test, 240 in a four-day match          | below it                                |
| The bowlers  | fresh                                                | tired (`Workload`, tiredness brought into the match included) |
| The pitch    | a road                                               | a dustbowl, and slightly a balanced one |
| The attack   | much better than the other side's batters            | no better than them                     |

The main bowlers are the best five who are fit, the keeper left out. The heaviest thing on the side chosen is the
reason given.

## Who asks it

- `Captain.followOn` gives the call and its reason. `RulebookCaptain` can miss it, by the captain's tactics and the
  difficulty, as at the toss (`docs/captaincy.md`, `docs/difficulty.md`); a missed call is the other choice.
- `MatchService.followOn` asks the captain of the side ahead, for the page between innings, `MatchSetup` (which refuses
  any other side the next innings) and a match being played out, where the user's captain decides for them.
- `FixtureSimulator` asks it for a career's fixtures, unless `Influences.followOn` is off.
- `WinSimulator` goes by the rule itself, as it does for declarations.
- `Match.nextBattingTeam` no longer decides it: it's `null` while the follow-on is available.
- The batch simulator (`InningsSimulator`) never enforces it, as before.

The answer is worked out afresh from the match each time and draws nothing, so the page and the next innings agree,
and nothing is saved.

## What the user sees

The page between innings says whether the computer enforces it or bats again, and why. When the choice is the user's it
says what their captain would do and why, and leaves both buttons. The first ball of the third innings calls out what
came of it, from the scorecard.

## Figures

From 1,600 four-day matches and 1,600 Tests between generated sides, each position where the follow-on was available was
played out 80 times both ways:

|                                    | Four-day     | Test         |
|------------------------------------|--------------|--------------|
| Available                          | 379 (24%)    | 270 (17%)    |
| Enforced, by the rule              | 79%          | 53%          |
| Then won / drawn / lost, always enforcing | 80.8 / 16.5 / 2.8% | 94.4 / 1.6 / 4.1% |
| Then won / drawn / lost, by the rule      | 80.6 / 16.6 / 2.8% | 93.9 / 1.4 / 4.8% |
| All matches drawn, always enforcing | 26.2%       | 3.1%         |
| All matches drawn, by the rule      | 26.2%       | 3.1%         |

The Tests were played in neutral weather, so with no rain, and few are drawn.

In this engine enforcing is never much worse than batting again, and much better when time is short (17 points more wins
when it is 10 to 30 overs short), which is why time comes first. With time in hand the two are within a point or
two, so the rest of the rule costs almost nothing, and rests the bowlers for the matches to come, which these figures
don't count.
