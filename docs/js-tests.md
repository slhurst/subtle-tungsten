# Tests for the plain JavaScript

The pages' scripts are served as they are written, with no bundler and no `package.json`. The logic that needs no
real page is tested with Node's built-in runner (Node 22 or later), and nothing to install:

```sh
node --test 'subtle-tungsten-main/src/test/js/*.test.js'
```

CI runs them in their own job (`javascript` in `.github/workflows/maven.yml`); Maven doesn't.

- `load.js` runs a script in a `node:vm` context holding only the stand-ins a test gives it, so the scripts need no
  exports.
- `fakeQuery.js` stands in for the little of jQuery the tested functions use. It throws on a selector it doesn't
  know, and lacks every method it hasn't been taught, so extend it when a script starts to use one.

## What's covered

- `replay.js`: the speed and how it's remembered, what has been seen, playing, skipping and cancelling an over,
  holding up for a moment, and how a ball is described.
- `commentary.js`: adding, rewording and trimming the feed, and what a screen reader is told.
- `insight.js`: the partnership, conditions, last overs, fall of wickets, and the charts' series and axis steps.

## What isn't

Drawing a chart (`drawPlot`, the legend and table, resizing and the pointer and keyboard readout) depends on layout
and real events, so it belongs in a browser test (`browser-tests.md`), as do the other scripts.
