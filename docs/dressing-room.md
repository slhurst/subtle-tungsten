# The dressing room

How the players of the user's side feel about it (`career.squad.DressingRoom`, carried into a career by
`career.DressingRooms`). It gives selection and contracts a cost beyond money.

Only the user's side has one. The computer's clubs play as they did, and nothing is drawn for it, so the rest of a
career is unchanged by it.

## What moves a mood

A mood runs from -1 to 1, starting at 0 (content).

| Cause | Effect |
|---|---|
| Playing a fixture | +0.04 |
| Left out when fit and free, among the best eleven at the club | -0.1 (half for 12th and 13th, and half again at 21 or under) |
| Paid under 70% of the median wage of team-mates within 4 points of ability (ages 22 to 33, at least 3 peers) | -0.08 a week |
| Captain last named by the user, who then names another | -0.5, once |
| Club captain replaced or the appointment ended | -0.5, at once |
| A week passing | keeps 95% |
| A winter | keeps half |

Being underpaid outweighs playing, on purpose: left as it is, such a player asks to leave within a few months.
Team-mates out on loan count as peers, as the club pays them.

### Just signed

A player who has just agreed a wage, joining the user's club (a transfer or a free signing) or renewing with it,
doesn't resent it for the season the contract starts in (`DressingRoom.signed`, `DressingRooms.signed`): the next
season, if it's signed after the season's last week. They resent it after all if their peers' middle wage rises more
than a quarter beyond the larger of what it was when they signed and the one at which they'd have begun to resent
their own (`DressingRoom.Signing.tolerates`). That's what happens when a team-mate of their standing is signed on much
more, or when they come on so far that their peers are better paid ones. A player signed with too few peers to
compare with bears as much once they arrive.

The grace is kept through the winter, as a renewal at the season's end is for the next season, and the first week of
a season after it forgets it. It's forgotten too when the player leaves. Signing doesn't undo a resentment already
felt, which fades as any mood does. A youth contract isn't a signing, as the young don't compare their pay. Only the
user's own business signs anyone for the user's club, so only `UserMarket` records it.

A captain left to the selectors takes nothing from anyone, and confirming the selectors' captain on the team sheet,
as it opens, leaves it to them. Losing it is felt hard, on purpose: enough on its own to
make a player unhappy though not to ask to leave, and giving it back doesn't undo it. Those injured, at work or out on
loan don't mind missing a match.

Who could have been picked is kept with what the user decides about a fixture, as its match is made or it's handed over
to be simulated (`OwnFixture.ready`), and the dressing room goes by that. Asking again once the week is played isn't
enough: who is at work is drawn player by player over the squad, so a signing, a sale or even a renewal in between
would draw it afresh, and blame the user for leaving out somebody who was at work. It also means a player who joins
after the match was made doesn't mind having missed it. A simulated fixture's side is settled only as it's played, so
there a player must have been free then as well. In a career saved before this was kept, a fixture already decided is
judged as the week finds it.

A club captain (`docs/captaincy.md`) counts as named by the user: appointing another or ending the appointment takes it
from whoever led before, there and then, as the whole club hears of it. While they're at the club, a stand-in for a
match they miss takes nothing from them. A captain who leaves the club is forgotten, so a player who comes back is
neither club captain again nor owed anything for losing it.

## What it does

- **Unhappy** (-0.3 or less): form for a match is down by four points for each point of mood, so up to four.
- **Happy squad** (average 0.3 or more): everyone not unhappy gets a point of form.
- **Wants to leave** (-0.6 or less, until back to -0.2): the news says so, they refuse a new contract, and in a men's
  side's mid-season window a club that would have them bids, drawn from the `DRESSING_ROOM` generator. A women's
  side gets no bids for any of its players.

The squad page and a player's page show each one's morale, with the last cause of unhappiness.

## Older careers

A career saved before there was a dressing room reads as one in which everyone is content, and one saved before
signings were remembered as one in which nobody has lately signed.

## Choices and what's left open

- Only the user's side: a computer club's selection is by rule, so its morale would only add noise and change how
  every career plays.
- Changing club starts the dressing room afresh.
- A borrowed player has no mood: they're another club's.
- The board and reputation don't weigh an unhappy squad. There's no way to talk to a player, or to promise them games.
