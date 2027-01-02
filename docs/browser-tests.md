# Browser tests

Playwright tests (`e2e/`) for what the Java tests can't see: the 3D stage (`static/moments3d.js`) and the pages'
JavaScript. Mostly they're smoke tests, which ask whether the thing works at all. Whether the 3D stage still looks as it did is
the screenshot comparison's question (`screenshot-comparison.md`). Logic that needs no real page
is unit tested instead (`js-tests.md`).

## What's covered

- **Every kind of scene** on `/dev/moments`: a frame early on and one after the last shot each draw something (more
  colours than a background alone has). A few more draw the made-up grounds, a left-hander, spin and a women's match.
  One moment is played through.
- **A single match:** the sides, the XI and the toss, one T20 over on the match page with every moment on (answering
  whatever stops play), the rest of the match simulated, and one highlight played in 3D on the end page. The chart of win
  chances is checked to draw on both pages.
- **The field editor:** in a match the user's side bowls (new matches are started until the toss gives one), the
  fielders' dots land where their positions say (the slips and fine leg behind the batter on opposite sides, everyone
  inside the rope), and a fielder clicked and put somewhere empty stands there on the ground once applied.
- **Batting:** in a match the user's side bats, how each batter plays is chosen in the action card and comes back from the
  server, and Bowl next over is where it was after an over.
- **Simulating the rest:** a reply saying the innings is over, arriving while the server plays the match out, doesn't
  take the page anywhere but the end of the match.
- **The look:** each look can be chosen from the header's list, the choice outlasts the page, Classic has nothing
  moving, and the development page of 3D moments keeps to Classic whatever is chosen (`looks.md`). In each look that
  moves, nothing does for someone who has asked for less motion. An over is played on the match page with everything
  moving, and a figure on the scoreboard leaves one ghost of its old value as it changes. A page gives way to the
  next with a transition only in a look that moves, one too slow in being drawn for its transition reports no error,
  and a celebration on the hub (a made-up one, on another page) is greeted with confetti once, and never in Classic.
- **The career hub's shortcut:** N presses Continue, which is sent once however often the key is pressed, then follows
  Pick your side, and does nothing on the team sheet. Switched off in the list of shortcuts, it does nothing.

Any uncaught exception or console error fails a test, as does `moments.js` giving up on 3D, which the page otherwise
survives silently.

## How they run

`playwright.config.js` starts the built jar with the `dev` and `singleMatch` profiles on a random port, with saves in a
new temporary directory, so they never touch `~/.subtle-tungsten`. WebGL is drawn in software (SwiftShader), so a
machine with no GPU can run them and one with a GPU draws the same picture. CI runs them in the `browser` job of the
Java CI workflow, apart from the Maven build, and uploads the report when they fail.

Every test but the looks' own (`looks.spec.js`) opens the pages in the classic look, which the configuration leaves
in the browser's storage. SwiftShader draws the whole page, not only the 3D, and it's slow at what moves in the
other looks: on four cores, which is what CI has, a page in the default look took seconds to answer a click after it
loaded. On CI the suite took two to four times as long, and tests of other things failed now and then for want of
time. A browser left to draw the pages its own way is several times quicker at it. `E2E_LOOK=pavilion npx
playwright test` runs them in another look all the same, which is worth doing after a change to a look that might
get in a page's way.

## Choices

- **Node, not Playwright for Java:** the screenshot comparison (`screenshot-comparison.md`) is built into
  Playwright's own test runner, and the Maven build is left alone.
- **Frames, not playback,** for the scenes: `?w=` shows one frame as an image without waiting for the moment to play.
- **The match isn't seeded,** so its test takes whatever the over brings. A failure that doesn't recur may be real:
  read the trace in the report.
