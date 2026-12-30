# Unorthodox shots

A batter may play a ramp (a scoop when it goes to leg), a reverse sweep or a switch hit (`model.field.ShotKind`). They
send runs to places that are otherwise quiet, get batters out in ways of their own, and make a captain guard places
they'd rather not.

## How a ball becomes one

1. **The batter's mind** (`PlayerMind.improvise`, by the rules in `engine.UnorthodoxShots`) gives the chance of each
   shot to each zone, from the occasion, the batter, the ball and the field. It draws nothing.
2. **`engine.Improvising`** draws whether one is played, with a generator of its own worked out from the match's seed, as
   `Fumbling`'s is, so no other stream moves. `Improvising.never()` is what a caller gets who doesn't ask for them.
3. **The shot replaces the aim.** `Strokeplay.aim` is still drawn first, so later shots are aimed as they would have
   been. `Delivery.shot` carries the kind and `Delivery.towards` the zone. The wind sways where other shots are aimed
   but not where these go; it carries them as it does any ball hit to that zone, once, through `GroundOdds`.
4. **`engine.ball.UnorthodoxOdds`** is everything the shot does to the odds, applied at one point in
   `AttributeBasedBallCalculator`. The other calculators ignore it, as they do the aim, but the ball is still fielded and
   placed as the shot it was.
5. **The ball keeps it** (`Shot.kind`), even when the shot missed and went nowhere. A wide was never played at.

Only a ball that lands somewhere can be played one at, so the simulator's neutral mode and a super over the computer
settles (`TieBreaker`) play exactly as before. In a super over the user plays, all of it is the death
and nobody has time for a look first, so they come out as they do from set batters at a T20's.

## When

| Goes by      | Rule                                                                                              |
|--------------|---------------------------------------------------------------------------------------------------|
| The occasion | most attacking at the death of a T20; less in the middle overs and the powerplay, in a one-day match and by a batter told to play normally; never by one told to defend; in a multi-day match only when attacking. A free hit counts as attacking |
| The bowler   | pace of 70 mph or more (as a man's) is ramped; spin is reverse-swept, and now and then switch-hit |
| The ball     | full and good lengths best; a bouncer is only ramped over the slips; nothing down leg             |
| The field    | an empty zone tempts most, a ring fielder is one to go over, a fielder on the rope puts them off  |
| The batter   | see below; and fewer than six balls in, half as often, but for in a super over                                             |

**Nobody is rated at these shots.** Ability follows from what a batter has already: attacking and pace for the ramp,
attacking and spin for the reverse sweep, and power as well for the switch hit. How willing they are adds how much more
they like to attack than defend, and whether they place the ball (ramps, reverse sweeps) or hit it (switch hits). So
nothing new is saved, and tailenders never try.

## What comes of it

- Of itself a shot scores off fewer balls and gets the batter out more often, less so the better they are at it. What
  makes it worth playing is the field: `FieldOdds` judges it on the zone aimed at, so into an open one it goes for four far more often.
- A ramp is more often bowled, and a reverse sweep or a switch hit LBW, the front pad being in the way.
- One that is mistimed goes to a fielder near where it was meant (`UnorthodoxOdds.mishits`), not where the ball's line
  and length would have sent it: short third, fine leg or point.
- A ramped four always goes through the air; the others do more than an orthodox shot's.

## Figures

The shots are meant to move runs and wickets about, not add any. So their risk is set for an innings to lose its wickets as
often as it would without them. This is what each came to against what the same batters play in the same phase to the
same kind of bowling, which `UnorthodoxShotsCalibrationTest` prints and holds loosely:

| T20, 1,500 matches | Of the balls it could be played at | Runs per 100 balls (instead) | Balls per wicket (instead) | To the rope (instead) |
|--------------------|------|---------------|-------------|---------------|
| Ramp or scoop      | 2.0% | 139.8 (129.0) | 18.4 (17.2) | 22.2% (17.9%) |
| Reverse sweep      | 4.3% | 170.3 (153.4) | 30.1 (29.3) | 28.5% (21.7%) |
| Switch hit         | 0.3% | 151.0 (152.3) | 19.9 (27.6) | 24.3% (22.0%) |

The switch hit's are of 259 balls, so they're rough. A Test sees one about every other match.

That comparison isn't quite like with like, as these shots are played more by batters who take risks and at the moments
that ask for them, so what decides the shots' risk is what whole innings come to. These are the same seeded innings
without the shots and with them, every ball landed. In brackets is the standard error of the change, which is smaller
than either figure's own, as the innings have the same players, form, pitch and ground:

| Format      | Innings | Runs per innings               | Balls per wicket             | Runs in boundaries          | Bowled                       |
|-------------|---------|--------------------------------|------------------------------|-----------------------------|------------------------------|
| T20         | 60,000  | 148.08 and 148.18: +0.11 (0.08) | 16.43 and 16.42: -0.01 (0.02) | 60.2% and 60.4%: +0.20 (0.02) | 19.70% and 19.67%: -0.03 (0.03) |
| T20, windy  | 40,000  | 148.27 and 148.44: +0.17 (0.09) | 16.47 and 16.45: -0.02 (0.02) | 60.2% and 60.4%: +0.24 (0.02) | 19.80% and 19.73%: -0.07 (0.04) |
| 50 overs    | 20,000  | 274.89 and 275.45: +0.56 (0.36) | 36.47 and 36.56: +0.09 (0.08) | 43.8% and 44.1%: +0.27 (0.04) | 20.67% and 20.64%: -0.03 (0.09) |
| The Hundred | 40,000  | 128.73 and 129.07: +0.34 (0.06) | 16.38 and 16.41: +0.02 (0.02) | 60.1% and 60.3%: +0.26 (0.02) | 19.80% and 19.83%: +0.04 (0.04) |
| Women's T20 | 60,000  | 133.79 and 134.21: +0.41 (0.06) | 16.38 and 16.38: +0.00 (0.02) | 50.0% and 50.4%: +0.33 (0.02) | 26.72% and 26.68%: -0.04 (0.04) |
| Women's 50  | 20,000  | 229.60 and 229.84: +0.24 (0.31) | 33.76 and 33.74: -0.02 (0.07) | 40.6% and 40.9%: +0.29 (0.04) | 25.27% and 25.33%: +0.07 (0.08) |

So they cost no wickets, and are worth at most a third of a percent more runs. A women's T20 may have no more than 27%
bowled, so there's little room to make any of them bowled more often.

A T20's balls per wicket were short of their target (17) without these shots, and still are. The balance report's 1,000
innings are few enough for a figure that sits on the edge of its range, as the chasing side's runs per wicket does, to
fall either side of it by chance.

## The captain

`engine.UnorthodoxThreat` is what a captain has seen of a batter in the last eight overs: two to the same place, or one
for a boundary, against the same kind of bowling. In a limited-overs match `FieldChooser` then guards that place. It
brings a fielder into the ring there if nobody covers it, taking a slip first, and sends one who has been beaten back to
the rope, bringing somebody else up if as many are out as may be. A captain who misses the call sets the standard field
and doesn't guard. A deep fielder guarding the place stays there, whichever side the wind or a short boundary
would have them on; anybody else may still be moved for those. The batter reads the new field and goes elsewhere, which is the point of guarding.

**The user** decides nothing new. They have the instruction to attack, which brings the shots out, and the field editor,
which stops them: the field panel says when the striker is "looking for the scoop". Asking the user to call each shot was
turned down, as how to play a ball is the batter's own decision (`player-minds.md`).

## What shows it

The commentary names the shot before what came of it, the ground picture's caption names it too, and in 3D there are
strokes for each (`RAMP`, `REVERSE_SWEEP`, `SWITCH_HIT`; `3d-moments.md`). One that goes for four or six is shown again in slow motion from beside the stumps, unless it also
brings up a milestone or wins the match. For a switch hit the batter jumps
round and bats the other way, and for a reverse sweep their hands change places on the bat. One that missed is drawn as any miss is.

## Saving

`SavedShot.kind` is the shot, or null for an orthodox one. Saves from before (`MatchMapper.WITHOUT_SHOT_KINDS`) have
none, and all their shots are read as orthodox.

## Not done

- A batter has no memory of how the shot went last time.
- Career figures don't count them.
