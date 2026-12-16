# Screenshot comparison of the 3D stage

The browser tests (`browser-tests.md`) see that each scene draws. This sees that it draws what it did before, so that
a bat in the wrong hand fails the build.

## What's compared

Every frame `e2e/tests/moments.spec.js` takes of `/dev/moments`: two for each kind of scene, and one each for the other
grounds and players. Each is the whole page at 960 by 540, so the verdict and ball-tracking panels are compared with
the picture. The scripts are seeded and the page shows a paused frame, so a frame is the same from run to run.

The baselines are in `e2e/baselines/`, named for the page's query.

## Where

Only CI compares them. Another machine's fonts and processor draw a little differently, so the baselines are what CI's
runner (`ubuntu-24.04`, software WebGL) draws, and `npm test` elsewhere skips the comparison.

## Tolerance

A pixel counts as different beyond Playwright's `threshold` of 0.2, which forgives shading that differs slightly from
one processor to another. A frame fails on more than 50 such pixels, of about half a million. It has to be that tight
because a bat is small: swapping the batter's hands on it changes as few as 83 pixels of a frame.

## Updating the baselines

When the drawing is meant to change, or a new scene or a Playwright upgrade comes along:

1. Push. The `browser` job fails, and uploads two artifacts: `browser-report`, which shows each old frame, new frame
   and the difference, and `baselines`, the whole directory as the runner now draws it.
2. Look through the report: every difference should be one that was meant.
3. Put the new baselines in place, commit and push:

   ```sh
   rm -rf e2e/baselines
   gh run download <run-id> -n baselines -D e2e/baselines
   ```

Removing a scene leaves its baselines behind, so delete them with it.

To compare while working on the drawing, without CI:

```sh
cd e2e
E2E_SCREENSHOTS=1 npx playwright test moments --update-snapshots=all   # before the change
E2E_SCREENSHOTS=1 npx playwright test moments                          # after it
```

That overwrites the committed baselines with this machine's, so finish with `git checkout baselines`.
