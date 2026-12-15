# Deciding the week in the background

While the user plays their own fixture, the rest of the week's fixtures, men's and women's, are played in the
background, and the week takes their results as they are when it ends. Deciding ahead changes only when a fixture is
played, never its result: every fixture is seeded.

## What can be decided ahead

A fixture waits only if one of its clubs is the user's, or has already played a fixture that waits. Each fixture draws
its injuries from a generator of its own (`Streams.of(seed, INJURIES, season, week, fixture.id())`), so the order
fixtures are played in doesn't matter.

## Engine (`CareerEngine`)

- `advance` returns the decision that blocks the week, with `decided()` empty.
- `wantsDecidingAhead(career)` is true when the user has their own fixture waiting this week and nothing is decided.
- `decideAhead` runs outside any lock, on the immutable snapshot, and checks for cancellation between days
  (`parallelStream` ignores interrupts).
- `withDecided(current, snapshot, decided)` applies the results only if `current` still matches the snapshot, and
  otherwise returns it unchanged. This covers the week moving on, a job change and a replaced career.

## The job (`DecidingAhead`)

- It runs in a `ForkJoinPool` of its own (`subtletungsten.deciding-ahead-threads`, 2), so the simulator's parallel
  stream can't starve requests or matches.
- A client has at most one job. The job takes the career's lock only to apply its results, through
  `CareerRepository`, so eviction and saving work as usual, and it never takes a match's lock.
- Before the week ends, `CareerService` waits for the client's job without holding the career's lock, for at most
  `subtletungsten.deciding-ahead-wait-seconds` (60). A job still queued behind other clients' is cancelled at once, as
  playing the fixtures in the request is quicker.
- A lost or abandoned job costs only time: the week plays whatever isn't decided, with the same results.
- A job holds one career snapshot until it finishes, so memory is bounded by the pool and the one-job-per-client rule.

## The pages

Career pages are server-rendered with no live connection, so the hub, season, tables and fixtures pages show what had
been decided when they loaded, with a note while results are still coming in (`partials/othersPending`). A poll that
reloads the page once they're all in is a possible addition.
