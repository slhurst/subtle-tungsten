# Property tests for the scorebook

`Innings`, `Match` and the over-by-over rules are mostly tested by example. These tests add properties: things that
must be true whatever is bowled, checked over many random matches.

## What plays

`RandomMatch` plays a match through the real `InningsCalculator` and `OverCalculator`, with everything they're told
chosen at random from a seed: the format, the balls (every kind of extra and dismissal), rain, declarations, reviews,
who goes in, concussions and their replacements, and injured bowlers. A quarter of matches land their balls and set
fields, as the app does. It starts each innings as `MatchSetup` does, so a change there needs making here too.

It caps how many players can be hurt. The engine has no guard against knocks leaving a side with nobody fit to bowl,
which takes odds hundreds of times a career's.

## What's checked

- `ScorebookPropertiesTest`, after every over and stop: runs and wickets are the sums of the balls; overs have the format's
  number of legal balls; nobody out bats again and the right batter is on strike; the scorecard adds up; a result's margin agrees
  with the scores.
- `MatchSavePropertiesTest`: a match saved step by step through `SqliteMatchStore`, as the app saves it, loads as the
  same match, and play goes on from the loaded copy.
- `CareerSavePropertiesTest` (`@Slow`): a career round trips through `CareerMapper` at stops of Continue into a second season, with
  stand-ins for the cricket.

## Running them

The seeds are fixed, so a build tries the same cases every time. To search further, `-Dproperty.scale=20` tries
twenty times as many. A failure names its seed, and `-Dproperty.seed=N` replays it alone.

## Why not jqwik

The idea named jqwik. Since 1.10 it has had a clause saying AI coding agents aren't to use it, and prints a line
aimed at them into test output. Much of this project is written with such agents, so it isn't used, in any version.
`Properties` is the small runner used instead. It has no shrinking: a failing case is as long as the match that found
it, so start from the message and the last over.

## Found so far

A chase could be won "by 0 wickets": a batter was run out after completing the winning run. The match is over as soon
as that run is completed, so `OverCalculator` now gives no run out then, and counts only the runs needed.

## Still open

- Off the bat or as byes, runs completed beyond the winning one still count, as they always have. A boundary should,
  but a two with one needed shouldn't.
- The generator plays no career features beyond knocks and reserves: no nerves, confidence or home side.
