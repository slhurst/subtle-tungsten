# Difficulty

A setting for how hard the computer is to beat: Easy, Normal or Hard (`career.model.Difficulty`). It changes how well the
computer decides and never the odds of a ball, so calibration is untouched. Normal is how the computer has always
played: it draws the same numbers and makes the same choices.

## The computer's captain

A captain already misses calls (`docs/captaincy.md`), and difficulty reuses them: the bowler, how the batters
play, the field, the toss, reviews, declarations, the new ball, the follow-on and the
roller. `RulebookCaptain.at`
(or `judging`, a difficulty for each side) gives the captain.

- **Easy:** as well as anything they'd miss anyway, each call is missed 40% of the time
  (`Captaincy.EASY_LAPSES`). The draw is seeded from the situation, like a captain's own, so asking twice gives the
  same answer.
- **Hard:** no call is ever missed, however poor the named captain's tactics. Sides outside a career have no
  captain and already miss none, so Hard would change nothing there and a single match doesn't offer it.

It applies to the user's opponents only. The captain who advises the user, or plays their side out, is the normal one.
In a career it applies to the fixtures the user plays or has simulated; the other clubs' fixtures play as ever.

## Computer clubs' market sense

`career.market.MarketJudgement` sets the order a computer club wants players in, when buying, renewing and trimming.
Prices, budgets and who is willing to sign don't change.

- **Easy:** a club is wrong about a player's ability by up to 8 either way, the same way each time it looks, and
  about their captaincy by up to 16 either way on its whole score (`docs/captaincy.md`, "The market").
- **Hard:** a club also weighs youth (a quarter of what's left to reach a player's potential, at 25 or under) and
  marks down players of 33 and over. Captaincy holds no promise of what's to come, so it judges that as it is.
- At every difficulty a club goes by the potential the pages show, which is an estimate (`docs/league.md`,
  "Development"): none sees the hidden ceiling a player really grows towards, so a shrewd club is as often wrong
  about a youngster as the user's own scouts.

## Where it's kept

- A match keeps its difficulty (`Match.difficulty`), fixed at the toss. A save from before reads as Normal.
- A career keeps one (`Career.difficulty`), chosen when it's founded and changed on the board page. A change counts
  from then on: matches already tossed for and business already done stand. A career from before reads as Normal. The
  world a seed founds is the same at every difficulty.

## Not covered

- The win chances (`docs/win-probability.md`) assume both sides are captained normally.
- Computer bowlers' targeting and batters' reading of the field are the players' own decisions, not the captain's.
- A cup tie's super over is decided as at Normal.
