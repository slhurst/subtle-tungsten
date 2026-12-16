# Achievements

Goals that reward a manager for trying things, listed on `/career/achievements` (History) with those earned, and told
of in the news when first earned. Each is earned once. The list, and each one's rule, is `league.records.Achievement`
and `Achievements`.

## Where they come from

- **Season achievements** (titles, promotion, the cup, taking a National League club to the top, ten seasons at a
  side) are found from the manager's CV (`ManagementState.seasons`), so nothing is saved for them, and a career from
  before there were achievements has them already. `Rollover` tells of new ones.
- **Match achievements** (a win by an innings, a T20 total under 120 defended) can't be found later: a career drops a
  season's fixtures at its end, and the stored results don't say their format. So `Career.feats` keeps the first time
  each was done (`Feat`: which, when, for and against whom). `Records.after` adds them as a week is played, from the
  fixtures of the side the user manages, played or simulated. An older career starts with none.

## Rules worth knowing

- A tie settled afterwards (a super over) isn't a win for any margin.
- A defence under 120 needs the first innings to have had its 20 overs or been bowled out.
- Batting and bowling feats count even in a lost match.
- "Record breakers" is breaking a record of the book (`docs/record-books.md`), not setting its first.

## Left open

- Matches outside a career earn nothing.
- Achievements change nothing: not reputation, money or the board.
