# Captaincy

## Overview

Each side's captain is a player. Every player has captaincy attributes, the user chooses their side's captain, and who
captains changes how the side plays and decides. `player-minds.md` describes the captain's role.

## The attributes

`model.players.CaptaincyAttributes`, on `Player.captaincy`, each out of 100 with an average of
`CaptaincyAttributes.AVERAGE_RATING` (50):

| Attribute      | What it does                                                                     |
|----------------|----------------------------------------------------------------------------------|
| `management`   | lifts the rest of the side above themselves, or lowers them below                |
| `tactics`      | how often the captain makes the right call                                       |

How a captain handles pressure isn't a new attribute: it's their existing `composure`, measured as the other finer
attributes are, by its gap from their overall batting rating. A player whose composure nobody has rated (the tail and
the part-time batters, whose composure is their batting) handles the job as an average captain does.

## Who captains

`Team.captain` is one of the XI, or `null`. A side with no captain plays and decides by the engine's rules alone, which keeps
`InningsSimulatorDeterminismTest`, the calibrations and every match outside a career free of captaincy:

- **Outside a career** nobody captains. The static sides (`teams.sql`) have no captaincy ratings, so there's nothing
  to choose between.
- **In a career** every club's side has a captain. `Team.bestCaptain` is the selectors' choice: the highest
  management plus tactics plus composure gap, the first in the order between equals. It names nobody in a side none of
  whose captaincy is rated, so a side of unrated players still has no captain (`FixtureSimulatorParityTest`).
- **The user** chooses their captain on the team sheet (`careerPick`, `SquadDesk.pick`), beside the keeper, or appoints
  a club captain for every match (below). A
  `Selection` with no `captainId` leaves it to the selectors, as the computer's do, and as a career saved without
  captains reads.
- **A concussed captain** hands over to the best captain of the rest, not the replacement just arrived
  (`Team.withReplacement`).

### A club captain

The user can appoint a club captain for their side on the squad page, so they needn't choose one each week. It's
career state, the user's decision about their own club, so it's kept on their `Desk` (`Desk.clubCaptain`) and goes no
further than the club (`Desk.forNewClub`). It stands until the user appoints another or ends it: a season's end
doesn't, as clubs usually keep their captain.

- **They captain every fixture they're in the XI**, the selectors' side or the user's, even one saved naming another
  before the appointment (`Selection.captainedBy`, applied by `UserClubChoices.selection`). Naming another over them on
  the team sheet is refused, rather than saved and ignored. That holds whenever the side is finally played: a pick
  saved while they were out (injured, say) names a stand-in, but if it lapses and the selectors' side plays with the
  club captain back in it, or a pick with them in it plays, the club captain leads, as intended.
- **When they aren't picked**, the fixture's captain is chosen as before: by the selectors, or by the user for that
  match. The team sheet says which.
- **Only one of the club's own players at the club** can be appointed: not a borrowed one, who is another club's,
  nor one out on loan, who can't lead it. A club captain lent out afterwards stays club captain, as they're still the
  club's: the squad page still offers them, marked as out on loan, and they lead again once they're back.
- **A club captain who leaves**, sold, released, retired or out of contract, takes the appointment with them
  (`DressingRooms.forgetLeavers`, after the user's business, each week and at the start of a season), so one who
  comes back isn't club captain again unless the user appoints them.
- **Computer clubs have no club captain.** Their selectors already name the same best captain of the XI each fixture
  (`Team.bestCaptain`), which is what a club captain would mostly be, so a second rule would only add a case to keep in
  step and save. They play exactly as before, and so does a career with no appointment, which is how one saved before
  there were club captains reads (`CareerMapper`, format 10, which needs no step).

Taking the captaincy away (`docs/dressing-room.md`) is clearer with a club captain: appointing another, or ending the
appointment, costs whoever led before at once, the club captain or whoever the user last named for a fixture. Ending
an appointment when there's none changes nothing, so it takes nothing from a captain last named for a fixture: only
naming someone else, for a fixture or as club captain, does that. While a
club captain is at the club, a stand-in named for a match they miss takes nothing from them.

## What a captain does

All of it is in `engine.mind.Captaincy`.

### Management and the burden of the job

`Captaincy.lift` gives each player the rating points they play above themselves (a `PlayerMind.lift`, set by
`MatchMinds`): for the rest of the side, the captain's management, from `-MANAGEMENT_POINTS` (3) at 0 to as many
above at 100; for the captain themselves, their composure gap over `COMPOSURE_POINTS` (20), up to `BURDEN_POINTS` (4)
either way. A captain's own management doesn't lift them.

It reaches the ball as a `Leadership` component on `Delivery` (the batter's and the bowler's), which the
attribute-based calculator adds to their ratings as it adds form. `Leadership.NONE` is left out of the sums, so a match
without captains adds nothing. The probability-based calculator and `Delivering` (where the ball lands) ignore it.

### Tactics and critical moments

The rules of thumb (`RulebookCaptain`'s choosers) are the right call. A captain misses a call with
`Captaincy.lapseChance`: `MOST_LAPSES` (a quarter) at tactics 0, falling evenly to none at 100, so an average captain
misses one in eight. At a critical moment that's multiplied by their calm, as a batter's pressure is: none for a captain
whose composure is 20 or more above their batting, twice as many for one 20 or more below.

A critical moment (`Captaincy.critical`) is a collapse (two or more quick wickets, as `Pressure` counts them), or a
chase whose end is close with the result in doubt: in limited-overs cricket, the last six overs with no more than two
runs a ball wanted; in a multi-day match, once seven wickets are down. The toss and the follow-on never are.

What a missed call is:

| Call                | Missed                                                                          |
|---------------------|---------------------------------------------------------------------------------|
| Who bowls           | the bowler the rules would have turned to without the one they chose            |
| How the batters bat | normally when they should attack or defend; attack or defend when they should play normally |
| The field           | the standard field when the situation asked for another (`FieldChooser.standard`) |
| The toss            | the other choice                                                                |
| A review            | reviews when the rule wouldn't, or lets stand a decision the rule would review  |
| A declaration       | bats on another over when the rule would declare                                |
| The new ball        | once one is due, takes it while the old one is working, or keeps the old one    |
| The follow-on       | the other choice (`docs/follow-on.md`)                                          |
| The roller          | the light one instead of the heavy, or the heavy instead of either other (`docs/roller.md`) |

Only the computer's decisions can be missed. The user makes their own, so their captain's tactics count where the
computer decides for them: the suggested bowler, auto-play's stand-in (its reviews and declarations too) and advice at
the toss, on the follow-on and on the roller. The user takes their side's new balls themselves (`docs/new-ball.md`), except in an
innings saved before they could, where the rule still takes them and their captain's tactics count.

### Reviews, declarations and the new ball

These three were rules the innings kept, so they go through the captain of the side deciding, who can miss them as
they can the others. The rules themselves (`ReviewRule`, `DeclarationRule`, `NewBallRule`) are unchanged: the
captain only misses their call, and a side with no captain is given the rule itself, so it decides as before.

- **Reviews.** `Captain.review` is told the side the decision went against, which reviews. An over is bowled
  without the innings to hand, so where the innings stood when it began (a `Captaincy.Juncture`: whether it was
  critical, and the situation) comes with the reviews to be had (`OverCalculator.Reviews`), and each ball of the over
  is added to the situation, so two appeals in an over are judged apart. A missed call reviews a decision the rule
  would have let stand, wasting a review on a hopeless appeal, or lets stand one it would have reviewed. With no
  reviews left there's nothing to miss.
- **Declarations.** `RulebookCaptain.declare` wraps the rule. A captain who misses it bats on for another over when
  the rule would declare, and is asked again after it. They never declare when the rule wouldn't: a declaration
  can't be taken back, and since it's asked after every over, a poor captain would otherwise declare within a few
  overs of the start. A declaring side isn't chasing, so its only critical moment is a collapse. The answer is a
  function of the overs alone, so `MatchMapper` restores it from a `RulebookCaptain` at the match's difficulty, and
  the innings declares as the one saved would have. The computer's captain now declares for whichever side it's
  asked about, as the user's side has a `UserCaptain`, who never does, so `FixtureSimulator` and auto-play's
  declarations go through it too.
- **The new ball.** `NewBallRule` asks a `NewBallRule.Judgement` after each over once a new ball is due, and a
  captain who misses the call takes the new ball while the old one is still taking wickets, or keeps the old one when
  the rule would take the new. No captain keeps one past `NewBallRule.OLDEST_BALL`, however poor. The rule's
  judgement (`Judgement.RULEBOOK`) is never asked, so a side without a captain is spared working out the situation.
  `NewBallRule.Following` carries the captain's calls from over to over as it carries the rule's, and starts again
  for a judgement that isn't equal to the last, as a captain's calls may have been different all along. The
  judgement is a record of the side, its captain and its difficulty, so one made afresh for each over equals the last.

The win chances (`WinSimulator`) still declare, and decide on the follow-on, by the rule itself, as they assume
both sides are captained as the rules would, and the bowler chooser goes by the rule's ball, not the captain's.

### The umpire

The umpire is a little slower to give out the captain of a side batting at its own ground: a few more of their
appeals are turned down, and fewer of them are given out wrongly (`FallibleUmpiring.HOME_REPRIEVE` and
`HOME_WRONG_OUT`, through `OverCalculator.homeCaptain`). It leans towards no other batter, and outside a career, where
nobody captains, towards nobody.

### Determinism

Whether a call is missed comes from a `SplittableRandom` seeded from the innings as it stands (the sides, the overs,
the score, the balls of the over in progress), the call and the captain's name (`Captaincy.situation`), or for the toss
the match's id. So asking again about the same innings gives the same answer, as a `Captain` must (`InningsView`
suggests a bowler and the next over asks again), and nothing is drawn from any match's generators.

## Growth

A captain grows into the job. Each fixture's result says who captained each side (`PlayerPerformance.captain`: who
captained it as the match began, so one who hands over after a concussion still led it), and `AfterFixture` counts
them for the season in the player's condition (`PlayerCondition.captained`), beside their appearances. The winter
(`Development.captaincy`, called from `Development.winter`) turns that season's count into captaincy:

- Management and tactics each close `CAPTAINCY_GROWTH` (a tenth) of their gap to `CAPTAINCY_CEILING` (85) for a full
  season as captain (`Development.FULL_SEASON` fixtures, the season that counts in full for the rest of a player's
  growth), and that share of it for fewer. An average captain gains about four points in their first season, three in
  their second, and is near 65 after five. Rounding is to the nearest point, so a few games as a stand-in teach
  nothing that shows.
- The ceiling is a natural leader in a hundred (2.3 spreads above the average of 50): experience brings a captain
  close to running a side as the gifted do from the start, but not to be better than the best there are. A rating
  already at or above it stays where it is.
- Growth stops short of the ceiling, where a season's share of the gap rounds to nothing: at 81 for a captain of full
  seasons, after eighteen of them, and at 76 for one who captains half of each season. Carrying the fraction over
  from one winter to the next would reach nearer, but would need a fraction saved for every player, for points no
  captain gets until their second decade in the job.
- Captaincy never falls, from age or from a season out of the job, as what a captain has learnt isn't forgotten.
- Composure isn't captaincy: it's a batting attribute, and grows with the rest of their batting.

It's counted when each fixture is ended and applied when the season is, so it's the same however the season was
played, and it draws nothing, so it changes nothing the winter or any other generator draws. Every career side has a
captain: the user's chooses one or leaves it to the selectors, and a computer club's selection names none, so its
side is captained by `Team.bestCaptain` of its XI, whose captaincy is rated. So every club's captain grows, the
computer's as well as the user's, and a club's selectors, who choose the best captain, come to keep the one they've
had. The tests' quick fixtures (`QuickFixtures`), which stand in for the cricket, record nobody as captain, so nobody's
captaincy grows in a quick world. A side with no captain, as every one outside a career, records
nobody as captain, so nobody's captaincy grows.

## Generation and saves

- `FinerAttributes.captaincy` gives a career's player their management and tactics from their id alone, each
  Gaussian about 50 with a spread of 15, from a generator of its own, so it changes nothing the world or the other finer
  attributes draw. A fine batter is no likelier to be a fine captain. Age doesn't move captaincy, and only
  captaining does (see "Growth").
- A career saved without captaincy ratings is given them on loading (`CareerMapper`, format 9), as a new career's
  players are.
- A career saves the fixtures each player has captained this season, with their condition and in each performance
  (`CareerMapper`, format 11). An older save reads as nobody having captained yet, so its captains start to grow from
  the fixtures played after it's loaded.
- A match saves each player's captaincy and each side's captain (`MatchMapper`, format 22). A save without them reads
  with nobody captaining.

## Pages

- The team sheet has a captain column, starting at the selectors' choice, and beside it each player's
  management/tactics with how they handle pressure. Confirming the selectors' choice leaves the captaincy to them
  (`LineUp.selectorsCaptain`), so a side confirmed as it opens names nobody.
- The squad page appoints the club captain, or ends the appointment, with each player's management/tactics; the team
  sheet says whether the club captain leads the side shown.
- A match's sides mark the captain "(c)", and the captain's card shows their management and tactics.

## The market

A good captain is worth more, and a computer club without one looks for one (`career.market`).

- **Value.** `PlayerValuation.worth` is a player's ability plus the points their captaincy adds, and a player's
  transfer value and wage are reckoned from it as they were from ability. Captaincy adds nothing up to an average
  captain's `Team.captaincyScore` (`Team.AVERAGE_CAPTAINCY`, 100), since nobody makes a worse captain captain, and
  rises evenly to `Cricketer.CAPTAINCY_POINTS` for a score of 200 (`Cricketer.captaincyWorth`, which the market asks
  of a player's athlete). That's `CaptaincyAttributes.MANAGEMENT_POINTS` (3): a
  captain is worth to themselves as many points as the best captain lifts each of the others by. It's modest, about 7%
  on a wage and 9% on a fee for each point, because only one player in a side captains, and what they bring is spread over ten players
  and no more than a day's form. A player whose captaincy nobody has rated, or who'd be no better than an average
  captain, is valued exactly as before. Who a club picks, and which division a player is good enough for, still go by
  ability alone.
- **Search.** A computer club whose likely eleven (its best by ability) has nobody it judges a good captain
  (`Cricketer.GOOD_CAPTAIN`, 20 above an average captain's score, about one spread, so most sides have one)
  tries once each round, after its other business, to sign one (`ComputerMarket.seekCaptain`): the best of the good
  captains good enough to be one of its regulars, since a captain must play, that it can afford, by its usual rules. A
  free agent is wanted only as the club would take one for a place in its side, mid-season, so the user still has the
  first look at those whose contracts have just run out. It's a rule, not a chance, so it draws nothing from the
  market's generator. A club with a good captain, or whose players nobody has rated, does exactly as it did.
- **Judgement.** A club wants players in the order of their worth as it judges it (`MarketJudgement.judgedWorth`):
  at normal difficulty, ability and captaincy as they are. So at normal difficulty a better captain than average comes
  a little ahead of a player of the same ability who isn't, where before the order went by ability alone: that's the
  point of valuing captaincy, and it changes the market, never a ball's odds. On an easy game, where a club's mistake is
  a hash of who the player is, it works out each player's worth once for its turn in a round, not at every comparison
  of a sort. On an easy game a club misjudges captaincy as it does
  ability, by up to 16 either way on the whole score (twice ability's 8, as the score is two ratings and a gap), any
  amount within that as likely as another and the same each time it looks; a hard game's club sees captaincy as it is
  (`docs/difficulty.md`).
- **Pages.** The market's results and a player's page there show their management/tactics and how they handle
  pressure, as the team sheet does.

## Still open

- **Calibration.** The `@Slow` calibrations pass with captaincy in place, but the weekly balance report
  (`docs/balance-report.md`) hasn't been run since these changes. Captains in a career grow from the second season on,
  and total career wages in `SeasonRolloverDeterminismTest` rose about 3% (from 219.3m to 225.7m, in #405) with
  captaincy valued in the market, so the report should confirm later-season totals and results are still realistic.
- **Unrated captains on the team sheet.** The team sheet (`careerPick`, in `SquadPickController`) still shows an
  unrated player's captaincy as 50/50, where the market page shows a dash and "Not rated".
