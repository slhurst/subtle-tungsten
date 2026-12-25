# Field settings

## Overview

The bowling side sets a field: nine fielders (the bowler and keeper are fixed) on named positions, or as few as six for
a side short of players. The user can pick a
preset with one click, as they set batting aggression, or move single fielders on a picture of the ground. The
computer's captain chooses fields from the situation. The field changes the odds of each ball, who takes a catch, and
where the ball goes on the page, and the commentary names the fielder's position.

Save the single barely differs from a Test's standard field, which has most of its fielders in the ring and hardly
anyone back: it saves a few percent of the scoring shots and gives away no more boundaries. That's how the two fields
are, not a fault in the odds.

## Principles

- **The standard field changes nothing.** Each phase has a standard field, which gives exactly the phase's odds
  (`inPhase`'s). A field's effect is measured *relative to the standard field for the phase*, then multiplied by
  `inPhase`, which keeps the calibration and `InningsSimulatorDeterminismTest` free of fields. The simulator's
  `massAnalysis` plays standard fields.
- **No new draws on the ball calculator's stream.** The field scales thresholds that are already drawn against, as
  aggression does. Where a field adds chance (which close catcher a catch goes to), that's `Fielding`'s own generator.
- **Positions are relative to the batter.** A position is an angle and a depth, measured as `ShotDirection` measures
  them: from straight past the bowler, positive to the off side. So a field mirrors itself for a left-hander, as captains
  do, without being set again.
- **Rules are enforced, not suggested.** A field that breaks the fielding restrictions is refused with a reason, for
  the user and the computer alike.
- **Rebuilt where possible, saved where not.** Field changes are saved as they happen (see Saving). Minds
  are rebuilt per request.

## Design

### Model (`model.field`, in the api module)

- `Depth`: `CLOSE` (within about 15 yards), `RING` (inside the 30-yard circle), `DEEP` (on or near the rope).
- `Position`: an enum of named positions, each with an angle and a `Depth`: the slips (first to fourth), gully, leg
  slip, leg gully, short leg, silly point, silly mid-off and mid-on, point, cover point, cover, extra cover, mid-off,
  mid-on, midwicket, square leg, fine leg (short and long), third man (short and deep), deep point, deep cover, long
  off, long on, deep midwicket, deep square leg, cow corner. Each knows which of `ShotDirection`'s zones it covers.
  A position also has a label for the page and the commentary ("second slip", "deep square leg").
- `Field(List<Position>)`: nine positions, no two the same, or as few as six for a side of eight. `Field.thinnedTo` is any
  field as a short side sets it: extra catchers go first, then those who double up. It's still judged against the full
  standard field, so the gaps cost the side runs and catches. `Field.mirrored()` isn't needed, as positions are already
  relative to the batter.
- `FieldPreset`: a named `Field` with a short description, as `InningsPhase` has. Presets (pace / spin variants where
  it matters):

  | Preset          | When                                  | Shape                                                                   |
  |-----------------|---------------------------------------|-------------------------------------------------------------------------|
  | Attacking       | New ball, new batter, Test morning    | Three slips, gully, short leg; ring in front; one deep                  |
  | Standard        | Default                               | Two slips, gully, ring set evenly; fine leg and third man up or back by phase |
  | Defensive       | Set batter, runs to defend            | One slip; sweepers at deep point and deep midwicket; long on, long off |
  | Short-ball trap | Pace at a batter weak to the short ball | Leg gully, short leg, deep square, long leg, fine leg                 |
  | Spin attacking  | Spinner into the rough, new batter    | Slip, short leg, silly point, leg slip; ring saving one               |
  | Spin defensive  | Spinner against a set attacker        | Long on, long off, deep midwicket, deep cover                          |
  | Powerplay       | Limited overs, powerplay              | Two out, slips while the ball swings                                    |
  | Death           | Limited overs, death overs            | Five out: long on, long off, deep midwicket, deep point, fine leg; no slip |
  | Save the single | Last balls, a run or two needed       | Everyone in the ring                                                    |

  Standard is defined per phase (Test, powerplay, middle, death), and is the reference for the odds.
- `FieldRestrictions.check(field, matchType, phase)`: returns the broken rule, if any. At most two fielders behind
  square on the leg side (every format); at most five on the leg side (limited overs); at most two outside the circle in
  the powerplay, four in a 50-over match's middle overs and five at the death and in a T20 after the powerplay; none
  in a Test.

### Engine

- **Odds** (`engine.ball.FieldEffect`): turns a `Field` into an `Approach` (wicket, scoring, boundary factors), by
  weighting each zone's share of shots (`ShotZones`, so the odds and the drawing use the same
  numbers) by how well it's covered at each depth:
  - close catchers add wickets, all of them catches, and leave gaps in the ring (more scoring);
  - ring fielders save singles (less scoring) and catch the mistimed shot;
  - deep fielders save boundaries (lower boundary factor) but give away singles.

  The odds are `inPhase(phase) × raw(field) / raw(standard(phase, style))` (`FieldOdds`), so the standard field gives
  `inPhase` exactly. A `Delivery.field` component carries a `FieldEffect` (`FieldEffect.of(field)`, or
  `FieldEffect.STANDARD` from `Delivery.of`), with the same on `OverCalculator.Conditions` (`withField`) for the
  (part-)over. To change it between balls, bowl on from the part-over with new conditions.
- **Fewer wickets.** For a factor below 1 (a defensive field), `BallOdds.wicket` compares the same single draw with
  `usual × factor`, so the number of draws doesn't change; the wickets lost
  are catches, which the dismissal mix shows by scaling its caught weight by the field's catchers.
- **Direction, when the ball has landed.** With a `Landing.Pitched`, the zone weights already follow line, length and
  hand. The field's effect is then worked out for that ball's zones, so an off-side field with a leg-stump line
  leaks runs, and a leg trap only works with short balls. With a neutral landing it uses the average zone weights.
  This is what makes moving single fielders mean something.
- **Who catches it** (`Fielding`): when a field is set, a catch first picks a catching position, weighted by its zone's
  share and its depth, then the player standing there. Players are put on positions by the captain: best catchers in
  the slips and close in, the quickest of the rest in the deep (by `FieldingAttributes.speed`; between equally quick
  fielders the weaker catcher goes back). The quickest also make more of the run outs. The keeper and
  caught-and-bowled are picked without regard to the field. With no field (the simulator's neutral mode), the catcher
  is picked without positions.
- **Where it went**: the engine aims each landed ball at a zone and places the shot itself (`Strokeplay`, see
  `shot-direction.md`): a catch or dropped catch goes to the fielder's position; a four goes through the zone past
  anyone on the rope; a single goes to the zone's ring or deep fielder; a dot ball, when hit, to its close or ring
  fielder. `ShotDirection` only makes one up for a ball saved without one.

### Decisions (`engine.mind`)

- `Captain.setField(Innings, PartOver, MatchStage)`, called by `InningsCalculator` before each over and after each wicket,
  when asked to (`settingFields`). `RulebookCaptain` asks a rulebook class, `FieldChooser`, which picks a preset from: format and
  phase, the bowler's style and the ball's age, the new batter (attack) or set batter (defend), the batter's
  weaknesses (the short-ball trap), the pitch's rough (spin attacking), runs to defend or a declaration to force,
  and the last balls of a close chase (save the single). In a limited-overs match it then moves a fielder to where a
  batter has been ramping or reverse-sweeping (`UnorthodoxThreat`, `unorthodox-shots.md`). It must give the same
  answer when asked again, as captains do.
- `UserCaptain` leaves the user's field as it is, unless auto-play hands the decision to the adviser. A field the user
  set for a bowler is kept for that bowler (see below), so the user isn't asked every over.
- `MatchStage` shows the field to both sides, and batters read it (see "Batters reading the field" below).
- Bowlers bowl to the field (`BowlingSituation.field`). A quick seamer bowls short to a field set for it (a close
  catcher on the leg side and two out at square or behind), and only then, so whether to bounce a batter is the
  captain's call through the field. A field with six or more on the leg side brings the stock ball's line a step
  towards the pads, and one with seven or more on the off side takes it to the off channel. No preset is packed that
  much, so the line only moves for a field the user has adjusted.

### The user's control

Three levels, each building on the one before:

1. **Presets.** A button group under the bowler panel, like the aggression buttons, with the presets that suit the
   bowler and phase, and keyboard shortcuts. Applies from the next ball.
2. **Adjust.** "Edit field" shows the ground (`ground.js` already draws it) with the nine fielders as dots and every
   position as a target. Click a fielder, then a target, to move them. Breaking a restriction is shown at once (circle
   count, leg side count) and the field can't be applied until it's legal. The adjusted field is shown as
   "Custom (from Attacking)".
3. **Per bowler.** "Keep for this bowler" stores the field against the bowler, so it comes back each time they bowl,
   as captains set fields with each bowler. While it's kept, changing that bowler's field changes what's kept. A bowler
   with no field kept has whatever is set. The restrictions only loosen as an innings goes on, so a kept field stays
   legal and needs no message.

Any of the three can be changed between any two balls, mid-over included: moving a fielder for a new batter, or for
the last balls of an over, is normal. The computer's captain sets its field before each over and after each wicket.

### Saving

A match saves each innings' field changes (ball index, field as position names, preset name if any, whether it was
adjusted) and the fields kept per bowler. Positions are saved by name, so renaming one needs a new format. A save
without fields loads with the standard field throughout, chosen by the computer from then on.

### The page

The match state has the current field (preset name and positions) and, for each ball, the position of the fielder
it went to. The ground picture shows the fielders, the circle and gaps. The commentary names positions ("edged, and
taken at second slip", "pierces the gap at extra cover", "straight to deep midwicket"), and says when the field
changes ("Defensive field: sweepers out for the set batter").

## Every calculator

The attribute-based calculator judges a field on each ball's landing and aimed zone. The probability-based calculator
ignores phases and landings, so it takes only the field's effect relative to the phase's standard field
(`FieldOdds.relative`), judged against the usual spread of shots. The wicket-likely calculator scales its chance of a
wicket by that effect, and the wicket-only one has the batter caught rather than bowled when the field adds wickets.
The standard field changes nothing in any of them.

With the computer's fields in the detailed mode, every measure of the innings is in range, and wickets come about as
fast as to standard fields in each format (within about 1%). Close catchers' worth (`FieldOdds`) and `FieldChooser`'s
thresholds are what set this.

## Batters reading the field

How to play the field is the batter's own decision, as where to bowl is the bowler's: `PlayerMind.read` asks
`FieldReader`, which gives a `FieldReading` that the `Delivery` carries (`reading`). Like the field's odds, a field is
read against the standard one for the phase and bowler, so the standard field reads as nothing and changes nothing,
and the simulator's neutral mode is unchanged.

| Field, against the standard one | Batter                                     | Reading        |
|---------------------------------|--------------------------------------------|----------------|
| Two or more extra catchers      | Told to attack, or set and not told to defend | Take on: hit over the top |
| Two or more extra catchers      | Anyone else                                | Soft hands     |
| Two or more extra men on the rope | Not told to attack                       | Work the singles |
| Fewer on the rope, no extra catchers | Told to attack, or set and not told to defend | Take on |
| Set for the short ball (below), to a quick bowler | Told to attack, or as good against the short ball as overall, and not told to defend | Hook |
| Set for the short ball, to a quick bowler | Anyone else                             | Duck           |
| A packed off or leg side (below) | Not told to defend                          | Into the open side |

The rows are tried from the short ball down, then in the order shown. A field is set for the short ball, and a side is
packed, as the bowler judges it (`TargetChooser`: a close catcher on the leg side and two out at square or behind, or
six on the leg side or seven on the off), and only when the standard field isn't, so the batter reads the field as the
bowler bowls to it. The short ball comes first because a quick bowler bowls short to that field, as often as the
format's bouncers an over allow, whatever else it says, and only a bowler quick enough to bowl short (80 mph) is read
for it. A batter weak against the short ball, whom the computer sets the trap for, ducks, so the trap stops runs more
than it takes wickets, unless they've been told to attack. No preset packs a side, so only a field the user has moved
fielders in is read that way.

"Set" is as `FieldChooser` counts it (60 balls in a multi-day match, 20 otherwise). Each reading trades something
for what it gains (`Approach.of(FieldReading, ...)`), more so for a batter good at what it asks of them:
working the singles (running) scores off more balls but finds the rope less; taking on (aggression) finds more
boundaries and is caught more; soft hands (defence) get out less and score less; hooking (short-ball ability) finds more boundaries and is caught
more, the more so the worse the batter is at it; ducking (short-ball ability) gets out less and scores much less; and
hitting into the open side (aggression) scores off more balls and gets out a little more, playing against the line.
When the ball lands, a batter working
the singles aims twice as often at zones with nobody in the ring, and one taking on at zones with nobody on the rope
(`Strokeplay.gaps`, drawn from `Strokeplay`'s own generator), which is what makes leaving or closing a gap matter.
One hitting into the open side aims twice as often at that side's zones. Hooking and ducking leave the aim alone, as the
short ball already sends shots square and behind on the leg side.

The page says what the striker makes of the next ball's field under their name (`MatchState.FieldView.reading`). It's
worked out again for the page rather than saved, so a ball's own field says nothing of it.

With the computer's fields in the detailed mode, reading the field barely moves Test totals and slows wickets by
2–3%; every measure of the innings stays in range. The attacking field takes fewer wickets (soft hands) and concedes
less, and the defensive fields concede more singles and fewer boundaries. In a T20 the computer's presets have at most
one more man on the rope than the standard field, except at the death, where the batters are told to attack and keep
swinging, so they read nothing into them.

Reading the short-ball trap takes its economy from about 3.5 to 3.0 an over in a Test and from 7.2 to 6.2 in a T20,
as the batters it's set for duck, while it takes about as many wickets (within the sample's noise). Packed sides aren't
played by the computer, so they don't show.

## Alternative dismissed: placing named players

The user can't choose which player stands where: it would be a lot of clicking for little difference, so it's left to
the captain.
