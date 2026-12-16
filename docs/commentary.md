# Commentary with memory

`match.Commentator` words each ball. `match.CommentaryMemory` sets it against earlier ones: the commentator tells it
every ball of the match in order, the earlier innings included, and it answers each with at most one sentence, which
goes after the ball's line.

## What it recalls

The first that applies, in this order:

| Ball       | Remark                                                                                             |
|------------|----------------------------------------------------------------------------------------------------|
| Wicket     | a hat-trick (or four in four); a pair; on a hat-trick; a golden duck                               |
| Wicket     | what a drop or missed stumping cost; the same bowler as in the first innings; two or more in an over |
| No wicket  | the hat-trick ball survived                                                                        |
| Chance     | a second or later life                                                                             |
| Boundary   | three or more in a row; third or later of the over; the first after a long wait                    |
| Runs       | off the mark at last                                                                               |
| Appeal     | second or later big appeal of the over                                                             |
| Any        | the first meeting with the bowler who had the batter in the first innings                          |
| First ball | the bowler's last over took two wickets or more, or went for 15                                    |

A long wait for a boundary is 40 balls in a multi-day match, 25 in a one-day one and 12 at a T20's tempo. A slow start
is over 15, 10 and 6 balls.

## Rules

- **Only backwards.** A line depends on its ball and those before it, so it gives nothing away.
- **Nothing saved, nothing drawn.** It's rebuilt from the scorecard on each request and uses no random generator. A
  ball reworded by a review is remembered as the review left it.
- **This match only.** A hat-trick may span innings. What happened in earlier matches would need saving (`ideas.md`,
  B2).
- **Names, not pronouns,** so it reads the same in men's and women's cricket.
- A hat-trick goes by the bowler's deliveries one after another: a wide, a no-ball or a run out breaks it.

## Not done

- Play-and-miss isn't recorded on a ball, so it can't be counted.
