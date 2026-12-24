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
   been. `Delivery.shot` carries the kind and `Delivery.towards` the zone.
4. **`engine.ball.UnorthodoxOdds`** is everything the shot does to the odds, applied at one point in
   `AttributeBasedBallCalculator`. The other calculators ignore it, as they do the aim, but the ball is still fielded and
   placed as the shot it was.
5. **The ball keeps it** (`Shot.kind`), even when the shot missed and went nowhere. A wide was never played at.

Only a ball that lands somewhere can be played one at, so the simulator's neutral mode and a super over the computer
settles (`TieBreaker`) play exactly as before. In a super over the user plays, they come out as in any T20's.

## When

| Goes by      | Rule                                                                                              |
|--------------|---------------------------------------------------------------------------------------------------|
| The occasion | most attacking at the death of a T20; less in the middle overs and the powerplay, in a one-day match and by a batter told to play normally; never by one told to defend; in a multi-day match only when attacking. A free hit counts as attacking |
| The bowler   | pace of 70 mph or more (as a man's) is ramped; spin is reverse-swept, and now and then switch-hit |
| The ball     | full and good lengths best; a bouncer is only ramped over the slips; nothing down leg             |
| The field    | an empty zone tempts most, a ring fielder is one to go over, a fielder on the rope puts them off  |
| The batter   | see below; and fewer than six balls in, half as often                                             |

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

The shots are meant to move runs and wickets about, not add any. So each one's risk is set for a batter to get out to it
about as often as to what the same batters play in the same phase to the same kind of bowling, for a few more runs.
`UnorthodoxShotsCalibrationTest` prints this, and holds it loosely:

| T20, 1,500 matches | Of the balls it could be played at | Runs per 100 balls (instead) | Balls per wicket (instead) | To the rope (instead) |
|--------------------|------|---------------|-------------|---------------|
| Ramp or scoop      | 2.0% | 139.2 (128.8) | 16.3 (17.2) | 22.1% (17.9%) |
| Reverse sweep      | 4.3% | 170.0 (153.4) | 28.7 (29.2) | 28.5% (21.7%) |
| Switch hit         | 0.3% | 153.5 (152.8) | 21.5 (27.7) | 24.8% (22.0%) |

The switch hit's are of 258 balls, so they're rough. A Test sees one about every other match.

What the formats come to without and with the shots, over 10,000 innings each with every ball landed:

| Format        | Runs per innings | Balls per wicket | Runs in boundaries | Bowled           |
|---------------|------------------|------------------|--------------------|------------------|
| T20           | 148.2 and 148.0  | 16.40 and 16.30  | 60.2% and 60.4%    | 19.7% and 19.7%  |
| 50 overs      | 274.8 and 275.0  | 36.44 and 36.41  | 43.8% and 44.1%    | 20.6% and 20.7%  |
| The Hundred   | 128.8 and 129.0  | 16.35 and 16.29  | 60.2% and 60.4%    | 19.8% and 19.9%  |
| Women's T20   | 133.3 and 133.4  | 16.28 and 16.24  | 50.0% and 50.3%    | 26.7% and 26.8%  |
| Women's 50    | 229.9 and 230.1  | 33.79 and 33.76  | 40.6% and 40.9%    | 25.4% and 25.5%  |

A women's T20 may have no more than 27% bowled, so there's little room to make any of them bowled more often.

A T20's balls per wicket were short of their target (17) without these shots, and still are. The balance report's 1,000
innings are few enough for a figure that sits on the edge of its range, as the chasing side's runs per wicket does, to
fall either side of it by chance.

## The captain

`engine.UnorthodoxThreat` is what a captain has seen of a batter in the last eight overs: two to the same place, or one
for a boundary, against the same kind of bowling. In a limited-overs match `FieldChooser` then guards that place. It
brings a fielder into the ring there if nobody covers it, taking a slip first, and sends one who has been beaten back to
the rope, bringing somebody else up if as many are out as may be. A captain who misses the call sets the standard field
and doesn't guard. The batter reads the new field and goes elsewhere, which is the point of guarding.

**The user** decides nothing new. They have the instruction to attack, which brings the shots out, and the field editor,
which stops them: the field panel says when the striker is "looking for the scoop". Asking the user to call each shot was
turned down, as how to play a ball is the batter's own decision (`player-minds.md`).

## What shows it

The commentary names the shot before what came of it, the ground picture's caption names it too, and in 3D there are
strokes for each (`RAMP`, `REVERSE_SWEEP`, `SWITCH_HIT`; `3d-moments.md`). One that missed is drawn as any miss is.

## Saving

`SavedShot.kind` is the shot, or null for an orthodox one. Saves from before (`MatchMapper.WITHOUT_SHOT_KINDS`) have
none, and all their shots are read as orthodox.

## Not done

- A batter has no memory of how the shot went last time.
- Career figures don't count them.
