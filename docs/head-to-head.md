# Head to head

A career remembers who has got whom out, shows it on player cards, and the computer's captains and bowlers go by it.

## What's kept

`league.cricket.records.Matchups`, in a slot on the career (`Matchups.EXTENSION`): for each batter and bowler by id, a
`model.Dismissals` (how many times, and how many of those bowled or lbw). Only wickets the bowler is credited with count. A save writes each pair
as two numbers.

- It's kept of the matches of the side the user manages (men's or women's), both sides' wickets. Every fixture in the
  game would add thousands of pairs a season to the save.
- A week's wickets are added when the week is played (`Records.after`), from `InningsScore.dismissals`, which like
  partnerships is dropped from the slim and stored results.
- Pairs of anyone who leaves the game are dropped at the season's end.

A career saved before it starts with none, as nothing earlier says who got whom out.

## Into a match

`Matchmaking` gives a fixture of the user's side the `model.HeadToHead` between its two XIs, by name, which the match
keeps in `MatchFitness.history` (saved, so it doesn't change as the match is played). Other fixtures get none, and
play exactly as before. It never changes a ball's odds, only two choices, and draws nothing:

- **Who bowls.** `BasedOnPreviousSpellBowlerChooser` credits a new bowler with rating points for each time after the
  first that they've got a batter at the crease out, up to three times.
- **Where they aim.** A bowler's mind tells `TargetChooser` what they've done to the batter. One who has got them out
  twice or more, at least half bowled or lbw, bowls at the stumps.

## Shown

- A match's player cards list whom of the two XIs the player has got out, and who has got them out.
- A career's player and market pages list the five who have got the player out most, and the five they've got out most.

## Left open

- Dismissals of the match being played don't count until it's over.
- Runs and balls between a pair aren't kept, so nobody is known to score freely off a bowler.
- Commentary doesn't mention it (that's commentary with memory, in `ideas.md`).
