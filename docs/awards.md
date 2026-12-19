# Awards

## Player of the match

`league.cricket.records.PlayerOfTheMatch` chooses it from what each player did: runs, wickets (worth 22), catches (8) and
stumpings (10), with quick scoring and tight bowling counting in limited overs, and a fifth more for the winning side.
It's worked out from the figures, so nothing is drawn or saved for the page at the end of a match or a career's
scorecard, which come to the same choice. A career counts each player's awards as its weeks are played.

## A season's awards

As a season ends, `league.cricket.SeasonAwards` names for each division of both pyramids, from the figures in that
division's matches:

- the player of the season: runs, wickets, fielding and match awards together;
- the young player of the season: the same, of those aged 23 or under;
- the team of the season: five batters, the wicketkeeper and five bowlers.

Only those who played at least half as many of the division's matches as anyone did are considered. The winners are
kept in `Squads.accolades` (shown on a player's page), in the season's review, and in the news for the user's side.

## What they're worth

- **Value and wages.** A winner gains `LeaguePlayer.acclaim` (player 10, young player 6, a place in the team 4, at most
  15), which adds 2% a point to their value and 1% a point to the wage they ask. It halves each winter.
- **Reputation.** Each player or young player of the season at a side adds a point to its manager's reputation after the
  season, at most two.

Acclaim doesn't touch a player's abilities, so the cricket plays as it did.

## Older careers

A career saved before there were awards reads with none, and its first are given at the end of the season being played,
from all of that season's figures. Match awards are counted only from the week it's next played.

## Left open

- The user's board and the computer's market don't weigh awards other than through value and wages.
- Matches outside a career name a player of the match and keep nothing.
