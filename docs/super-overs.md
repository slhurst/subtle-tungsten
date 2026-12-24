# Super overs

A tied cup match needs a winner. When it's the user's own, they play the super over on the match page: they name three
batters, choose their bowler, set the field and tell the batters how to play, as in any over. A tied limited-overs
match outside a career may be settled the same way. Every other tied cup tie is settled by simulation, in
`league.cricket.TieBreaker`, exactly as before.

## A super over is a match of its own

A super over is a `Match` of `MatchType.SUPER_OVER` whose `tieBreak().superOver()` says which match it settles. The
tied match isn't touched. So nothing in a super over can reach that match's scorecards, commentary, highlights,
partnerships, player of the match or chances, nor the career's figures, records, achievements, awards and net run
rate, because everything that reads a match's inningses reads only its own. The alternative, two more inningses on the
tied match marked as not counting, would have needed every such reader, now and later, to remember to leave them out.

It also gets the rest for nothing: it's played, locked, saved, evicted and brought back as any match is, so it
survives a reload or a restart part-way through.

- `TieBreak` (on `Match`) is what happens to a tie: `STANDS`, `MAY_BE_SETTLED` (a single match) or `MUST_BE_SETTLED`
  (a career's cup tie). It's set as the match is made, and only until the toss. A match of more than a day always has
  its tie stand.
- `SuperOver` is what makes a match a super over: whose it is, which number, who bats first, and for each side the
  batters named, who may not bat, who's hurt and who has already bowled one.
- `SuperOvers` puts a match together with its super overs, and answers whether there's one to play, who won and what
  the result is called ("Match tied (Kent won the super over)"). None of that is saved, as it follows from the matches.

A `Team` always has eleven players, so a side's three batters are the top of its order (`Match.battingSide`), and
`Innings.limitedTo` stops anyone after them going in and ends the innings at the second wicket. It also bars whoever
bowled an earlier super over. The match applies both whenever an innings is started, restored or copied
(`Match.keepingToItsRules`), so they aren't saved with the innings.

## The rules

They follow the playing conditions, and `TieBreaker` where those leave a choice:

- Six balls a side, in the hundred too, and two wickets end it. Each side has one review.
- The side that batted second in the match bats first. If the super over is tied there's another, in which the side
  that batted second in the last one bats first.
- Nobody out in an earlier super over bats again, and nobody who bowled one bowls again, unless that would leave a side
  with fewer than three batters or nobody to bowl.
- Anyone who retired hurt doesn't bat, and anyone hurt doesn't bowl. Nobody is hurt in a super over, so it can't cost a
  career a player.
- After three tied super overs a cup tie goes to a bowl-out, which `TieBreaker` simulates. A single match stays tied.
- It's played on the match's pitch, fully worn, in the weather after the match: its dew if it had any and its wind, but no rain. The
  players keep their form, tiredness, nerves and confidence. A batter's preferred place in the order counts for nothing.

`TieBreaker` differs in that the same side bats first in every super over and the same players may be used again. It's
left alone so that every simulated tie comes out as it did.

A cup tie washed out on both its days is still settled by `TieBreaker`, as there's no tied match to follow.

## The computer's side

It sends in its three best batters by overall rating, as `TieBreaker` does, and its bowler is chosen by the usual
rules from those who may bowl. It attacks, except when chasing so few that it needn't, when it plays normally: with a
ball for every wicket there's no tail to protect, so it never defends.

## In a career

The career waits for the super over as it waits for the match (`OwnMatches.seen`, `SuperOvers.awaited`), and its pages
know a super over as the match it settles. `FixtureSimulator` takes the winner from it, worded as a simulated one is
("Match tied: Kent won the super over"), which is what the achievements and record book know such a win by. "Have it
simulated" on the hub keeps the tied match and plays only the super over.

The super over can be simulated from the match's end page, from the page where batters are named, or by playing it out
from the innings page. Playing out the tied match itself stops at its end page, which offers the super over.

A career file carries a match's super overs with it, and an upload points them at the match's new id.

## How it's bowled

A super over is played by the engine as any over is. Its one over has a T20's tempo and is the death of its innings, so
a seamer mixes in slower balls as in a T20's last over (`docs/bowling-variations.md`).

## Moments

Every ball of a super over is weighed as one that could decide the match, and `MomentRule.SUPER_OVER` adds as much
again, so a four is a big moment, as well as a six or a wicket. It breaks no records, and a day/night match's is under
lights.

## Older saves

A match saved before format 29 has its tie stand, so a cup tie in progress then is settled by simulation when it's
over, as it would have been.
