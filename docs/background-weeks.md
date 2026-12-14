# Deciding the week in the background

`Weekly.decideAhead` (#261) plays the week's fixtures that don't wait on the user's own, and `Weekly.play` takes
their results as they are. Today it runs synchronously: `CareerEngine.advance` calls `decidedAhead` inside the
request, holding the career's lock, so the user waits for it before reaching their fixture. This plan moves it to a
background job that runs while the user plays, in three PRs. None of it changes how a match plays or how the simulator
draws.

## PR 1: Draw injuries per fixture

This makes much more of the week decidable ahead, and it is the only change to how careers draw.

A day's injuries are drawn from one generator in fixture order, so a fixture on the user's day with a higher id than
theirs can't be decided ahead, and neither can those clubs' later fixtures that week.

- `Streams`: add `of(seed, purpose, season, week, long extra)`, which mixes in the long fixture id. The existing
  `int extra` is added into `week * 1_009 + extra`, so large ids could collide across weeks.
- `Weekly.play` and `Weekly.decideAhead`: draw each fixture's injuries from
  `Streams.of(seed, INJURIES, season, week, fixture.id())` instead of one generator per day.
- `Weekly.decideAhead`: remove the `inOrder` rule. A fixture then waits only if one of its clubs is the user's, or has
  already played a fixture that waits.
- Tests: `DecidedAheadTest.theWeekPlaysAsItWouldHaveWithoutDecidingAhead` must still pass; it's the guarantee that
  matters. New: a fixture on the user's day with a higher id is now decided ahead.
- Effect: saved careers draw injuries differently from their next week. Nothing breaks, but say so in the PR.

## PR 2: Decide ahead in the background

### Engine (`CareerEngine`)

- `advance` stops calling `decidedAhead`, and returns the blocking decision with `decided()` still empty.
- `boolean wantsDecidingAhead(Career)`: true when the user has their own fixture waiting this week and `decided()` is
  empty.
- `List<DecidedFixture> decideAhead(Career)`: runs outside any lock, on the immutable snapshot.
- `Career withDecided(Career current, Career snapshot, List<DecidedFixture>)`: applies the results only if `current`
  still matches the snapshot (the same `id()`, season, week and `userClub()`, and `decided()` still empty), and
  otherwise returns `current` unchanged. This covers the week moving on, a job change (which already clears `decided`,
  see `takingAnotherJobTakesBackWhatWasDecided`) and a replaced career.

### `DecidingAhead` (new component)

- A dedicated `ForkJoinPool` of a few threads, set by a property. Running `decideAhead` with `pool.submit(...)` makes
  `FixtureSimulator.playAll`'s `parallelStream` use that pool rather than the common one, so it can't starve requests
  or the match engine.
- One job per client: a `ConcurrentHashMap<UUID, Future<?>>`. A second submission for the same client is a no-op.
- The job takes a snapshot, calls `decideAhead` with no lock held, then
  `careers.update(clientId, c -> engine.withDecided(c, snapshot, decided))`. Going through `CareerRepository` means
  eviction and saving work as they already do. It takes only the career's lock and never a match's, so the lock order
  holds.
- `parallelStream` ignores interrupts, so add a cancellation check between days in `Weekly.decideAhead`.

### `CareerService`

- After `continueCareer`, `pending`, `playOwn` and `simulateOwn`, submit a job if `wantsDecidingAhead(career)` is
  true. Submitting from `pending` also covers a restart or an eviction that lost a job in flight.
- Before `continueCareer` or `simulateOwn` takes the lock to end the week, wait on the client's job, with a timeout.
  The week then takes the decided results rather than playing them again.
- If the wait times out, carry on: `Weekly.play` plays whatever isn't decided, with the same results because fixtures
  are seeded, and the stale job's result is discarded by the guard in `withDecided`.
- Take the `Executor` in the constructor, so tests can run jobs synchronously.

### Tests

- Results are applied once, and a second submission is a no-op.
- A stale result is dropped when the week has moved on, when the user has taken another job, and when the career has
  been replaced.
- With jobs run synchronously, Continue gives the same week as now (reuse the checks from `DecidedAheadTest`).
- Continue while a job is in flight waits, then plays the week identically.
- `simulateOwn` during a job.
- A `CareerService` test with a latch-controlled executor, for the ordering.

## PR 3: Show results as they arrive

Career pages are server-rendered with no live connection, so tables and fixtures show only what had been decided when
the page loaded.

- Minimal: put a flag (`othersPending`) on the fixtures, tables and hub page models, with a "Results still coming in"
  note and a link to refresh.
- Optional: a small poll of a `/career/decided` endpoint that reloads the page when the flag flips. The match page
  already uses STOMP, but polling is simpler and enough here.

## Docs and risks

- CLAUDE.md, "Careers": the background job takes the career's lock only to apply its results, and never holds a
  `Career` beyond that, because it rereads the career under the lock.
- A note on `Weekly`: injuries are drawn per fixture.
- Memory: each job holds one career snapshot until it finishes, bounded by the pool and the one-job-per-client rule.
- The `@Slow` career tests won't get faster, because they call the engine directly, which still decides synchronously
  when nothing is decided.
