# Tests for the plain JavaScript

The pages' scripts are served as they are written, with no bundler and no `package.json`. The logic that needs no
real page is tested with Node's built-in runner (Node 22 or later), and nothing to install:

```sh
node --test 'subtle-tungsten-main/src/test/js/*.test.js'
```

CI runs them in their own job (`javascript` in `.github/workflows/maven.yml`); Maven doesn't.

- `load.js` runs a script in a `node:vm` context holding only the stand-ins a test gives it, so the scripts need no
  exports.
- `fakeQuery.js` stands in for the little of jQuery the tested functions use, over a page of plain objects. It throws
  on a selector it doesn't know, and lacks every method it hasn't been taught, so extend it when a script starts to use
  one. An element asked for by id is made the first time, as an empty `div`; a test that needs a button, a list or a
  hidden or disabled control adds it with `page.add`. Handlers bound with `on` run on `trigger` or `page.dispatch`
  (which can give an event a key), bubbling as a browser's do, and what a script leaves until the document is ready
  runs on `page.ready()`.

## What's covered

- `replay.js`: the speed and how it's remembered, what has been seen, playing, skipping and cancelling an over,
  holding up for a moment, and how a ball is described.
- `commentary.js`: adding, rewording and trimming the feed, and what a screen reader is told.
- `insight.js`: the partnership, conditions, last overs, fall of wickets, and the charts' series and axis steps.
- `moments3d/script.js`: when a match's crowd gets up, and that a figure is eased into and out of each change of pace
  on its track, takes strides that suit its pace, and turns at the crease by degrees. It's imported as it is, as it
  needs no three.js.
- `atmosphere.js`: which sounds a 3D moment's cues make, and that a ball heard there isn't sounded again.
- `ground.js`: the arrow for the wind.
- `moments3d/cameras.js`: that each camera of the 3D stage has who it's of in its picture, and nobody in the way, and
  that the one that follows the play keeps the ball in the picture, goes back to the batters while the ball is only
  held, closes in on a catch, never turns faster than a camera can, and has the whole of the batters' running in one
  picture. It's an ES module with no need of three.js, so
  the test imports it.
- `moments3d/sums.js`: the turn that takes a bat from how one pose holds it to how another does, the short way
  round, and half a turn, the easing that goes past where it's going and settles, and the keeping of a hand out of
  the figure's own trunk and head. Imported as the cameras are.
- `moments3d/poses.js` and `moments3d/skeleton.js` (`batting.test.js`): that through the whole of every stroke, at each
  ball it's played to, a batter's front elbow stays bent, points out in front of the chest, goes through neither the
  chest nor the face and never jumps, and that the bat still meets the ball. Neither module needs three.js.
- `winChance.js`: when the chances are asked for, the readout, legend, table and turning point, the plotted lines, and
  redrawing on a resize.
- `playOvers.js`: the line under the controls, and when a run of overs plays on, stops or leaves a decision to the
  captain.
- `shortcuts.js`: what each key presses, the keys left alone, and switching them off.
- `careerShortcuts.js`: what N presses on the career's hub, and when it's left alone.
- `fieldEditor.js`: moving fielders by clicking and from the lists, the restrictions' counts, zooming, resetting and
  applying.
- `pitchMap.js`: the caption, which counts an over's lengths and variations.
- `teamSheet.js`: the team sheet's summary of the side, and what would stop it being saved.
- `recordToasts.js` and `recordsBroken.js` (`records.test.js`): which records the balls just shown broke, and which of
  the hub's broken records haven't been seen.

## What isn't

Drawing an insight chart (`drawPlot`, the legend and table, resizing and the pointer and keyboard readout) depends on
layout and real events, so it belongs in a browser test (`browser-tests.md`), as do the other scripts. Where the
field editor puts each place on the picture is `ground.js`'s, which its tests stand in for.
