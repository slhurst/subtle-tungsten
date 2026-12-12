# Plan: running the app on cloud infrastructure

## Goal

Today the app runs on a developer's machine: `spring-boot:run`, or the jar from the build, on port 8080, saving
matches and careers to SQLite files under `~/.subtle-tungsten`. The goal is a hosted copy that friends and testers can
reach over HTTPS, that survives restarts and redeploys without losing play, that is backed up, and that is deployed from
`master` by CI. The batch runners (`InningsSimulatorRunner`, `EconomyRunner`) should be able to run there too, because
an economy report takes a CPU-hour or more.

It is for up to five test users. It is not a goal to serve the public, or to run more than one instance of the web
app. The steps below keep that door open without paying for it now.

## Decisions

- **Users:** up to five testers, so a shared password at the proxy is enough protection. Rate limits and quotas wait
  until it's opened to more people.
- **Provider:** any, as long as switching is easy. So everything that runs is a plain Linux VM with Docker, and nothing
  depends on a provider's own services: the image is in GitHub's registry, backups go to S3-compatible storage, and DNS
  is managed outside the host's provider. Moving is: create a VM elsewhere, restore the backups onto it, start it,
  and point DNS at it.
- **Deploys:** a few seconds' outage per deploy is fine for now.

## What the app assumes

These shape every choice that follows, so they come first.

- **One instance.** Matches and careers live in memory (`MatchRepository`, `CareerRepository`), and their locks are
  plain Java locks. The STOMP broker is Spring's in-memory simple broker (`WebSocketConfig`), so a ball pushed to a
  browser only reaches browsers connected to the same JVM. Each SQLite file says "two instances of the app mustn't
  share one". A second replica would split clients' state and corrupt saves.
- **A local disk that persists.** `matches.db` and `careers.db` are SQLite in write-ahead-log mode, which needs a real
  local filesystem: not NFS, EFS, Azure Files or a FUSE-mounted bucket. They must survive a redeploy.
- **A clean shutdown.** `MatchSaver`'s `@PreDestroy` writes what's waiting before the workers stop. A `SIGKILL`, or a
  platform that gives the process only a moment after `SIGTERM`, loses the last few balls.
- **No accounts.** A browser is identified by a year-long `HttpOnly`, `SameSite=Lax` cookie (`ClientSession`), and the
  cookie is `Secure` only when `request.isSecure()`. Anyone with the address can start matches and careers.
- **CPU, not memory or I/O, is the cost.** Simulating a career's week plays every computer fixture.
  `CareerService.MAX_FOUNDING` caps foundings at once, but `Continue` is uncapped.
- **The static data is in the jar.** sqlite-jdbc copies `static-data.db` to a temporary file at start, so the
  temporary directory must be writable.

## Choice of platform

**One small Linux VM running Docker Compose: the app's container and a reverse proxy that terminates TLS.** A
2 vCPU / 4 GB instance is plenty for five users; take whichever provider is cheapest. Keep the data on a block-storage
volume if the provider offers one (it outlives the VM), or on the VM's own disk otherwise, since the backups are what
a move relies on.

A managed single-machine platform with volumes (Fly.io-style) would save running the proxy and OS updates, but its
config, volumes and deploy commands are its own, which makes switching harder. Not chosen.

Ruled out, for now:

| Option | Why not |
|---|---|
| Serverless containers (Cloud Run, App Runner, Azure Container Apps) | No persistent local disk; they scale to zero mid-match and out to several instances; WebSockets are cut at a request timeout. |
| Kubernetes | Works (a `StatefulSet` of one with a `ReadWriteOnce` volume), but it's a lot of machinery for one pod. Worth it only if other services join it. |
| A managed database instead of SQLite | Possible later (see "Growing past one instance"), but it means a second implementation of `CareerRepository`'s and `MatchSaver`'s store. |
| Network filesystems for the data | SQLite's write-ahead log doesn't work on them. |

## Steps

Each step is a PR of its own and leaves `master` deployable.

### 1. A container image

- A two-stage Dockerfile: a JDK 25 build stage running `./mvnw -B verify`, and a Temurin 25 JRE runtime stage that
  copies `subtle-tungsten-main.jar`. Not buildpacks (`spring-boot:build-image`): their Java 25 support may lag, and a
  Dockerfile is plainer to read and to run anywhere.
- Run as a non-root user. Set `subtletungsten.matches-db` and `subtletungsten.careers-db` to `/data/matches.db` and
  `/data/careers.db` through environment variables (`SUBTLETUNGSTEN_MATCHES_DB`, `SUBTLETUNGSTEN_CAREERS_DB`), and mount
  `/data` as a volume. Make sure `/tmp` is writable for the static data's copy.
- Size the heap from the container's memory (`-XX:MaxRAMPercentage=75`) rather than a fixed `-Xmx`.
- Add a `.dockerignore` for `target/` and `.git/`.

### 2. Production settings

An `application-prod.properties`, activated by `SPRING_PROFILES_ACTIVE=prod`:

- `server.forward-headers-strategy=framework`, so behind the TLS-terminating proxy `request.isSecure()` is true and the
  client cookie is sent `Secure`. Without it the cookie goes out without `Secure` on an HTTPS site.
- `server.shutdown=graceful` and `spring.lifecycle.timeout-per-shutdown-phase=30s`, so requests finish before
  `MatchSaver` drains. Give the container a stop grace period longer than the drain and the saves together
  (`stop_grace_period: 90s` in `compose.yaml`: 30 seconds for requests, as long again for `MatchSaver`, whose writes
  are small and merged, and 30 to spare); step 4's shutdown order depends on it.
- Actuator: expose only `health` (with liveness and readiness groups), on the app's own port, with
  `management.endpoint.health.show-details=never` so it says only `UP` or `DOWN`. It stays on the port the proxy
  forwards because the uptime check reaches it from outside (steps 6 and 7). Check what's exposed today, since
  `spring-boot-starter-actuator` is already a dependency.
- Logs to standard output in a structured format (`logging.structured.format.console=ecs`), so the host collects them.
- WebSocket origins need no setting: `WebSocketConfig` sets no allowed origins, so Spring accepts only the page's own
  origin, comparing the `Origin` header with the request's host. That holds behind the proxy because Caddy passes the
  `Host` header through. Don't add `setAllowedOrigins("*")` to get round a proxy problem.

The ball calculator profiles still work alongside `prod`, but leave the default calculator for the hosted copy.

The step is done when tests show that:

- a request with `X-Forwarded-Proto: https`, under the `prod` profile, gets a `Secure` client cookie;
- a WebSocket handshake with a different `Origin` is refused, and one with the site's own is accepted;
- only `health` is exposed by the actuator, and neither it nor its liveness and readiness groups show any details or
  components.

### 3. The host

- Keep what's provider-specific as small as possible. A `deploy/cloud-init.yaml` turns any fresh Ubuntu or Debian VM
  into the host: installs Docker, creates the app's user, mounts `/data`, turns on the firewall (80 and 443, and SSH
  from known addresses), and fetches `compose.yaml`. Every major provider accepts cloud-init as the VM's user data, so
  creating the VM by hand in the console is enough. Terraform can come later if it's worth it; it'd be a module per
  provider, which is the only part that changes when switching.
- DNS at a registrar or DNS host that isn't the VM's provider, so a move is one record change.
- A reverse proxy (Caddy is the least configuration: automatic certificates, WebSockets work without extra settings)
  forwarding to the app's port and setting `X-Forwarded-Proto`. Raise its idle timeout above the STOMP heartbeat so a
  match page left open isn't cut.
- The app container with `restart: unless-stopped`, its volume, and the stop timeout above. A single `compose.yaml` on
  the VM is enough, with Litestream (step 4) beside it.
- Unattended OS security updates.

### 4. Backups

- Stream both SQLite files to S3-compatible object storage with Litestream, its image pinned to one release in
  `compose.yaml`, since its storage layout has changed between releases (it follows the write-ahead log, so it's
  consistent while the app runs, and restores to a point in time). Run it as a third container in `compose.yaml`. Use a
  bucket with a different provider from the VM's, so backups survive losing the account and a move doesn't need to
  copy them. The alternative is a nightly `sqlite3 <file> ".backup copy.db"` uploaded
  by a cron job; never copy the live files.
- Litestream reads the databases' `-wal` and `-shm` files as well as the databases, so its container mounts the same
  `/data` volume as the app's, on the same host. It relies on the app's `PRAGMA busy_timeout`, which both stores
  already set, to wait out its brief locks. The app mustn't change `journal_mode` from WAL or force checkpoints of its
  own; nothing does today, and the restore practice below would catch it if something did.
- In `compose.yaml` the app `depends_on` Litestream. Compose stops containers in the reverse of that order, so on a
  deploy or `docker compose down` the app stops first, `MatchSaver` writes what's waiting, and Litestream replicates
  those writes before it stops in turn. That only works if the app is given long enough to finish, which is step 2's
  `stop_grace_period`; Compose would otherwise kill it and stop Litestream straight after. Give Litestream a
  `stop_grace_period` of its own, long enough to finish replicating (30 seconds), and set its retention to seven days
  in its config, since its default is much shorter and step 5 counts on the seven.
- `static-data.db` isn't backed up. It's built from `schema.sql`, `teams.sql` and `clubs.sql` and ships inside the jar,
  so every image has its own copy.
- Practise a restore onto a fresh VM and start the app on it, and write the steps in `deploy/README.md`. This is also
  the procedure for switching provider, so practising one practises the other.
- Keep the bucket in a different account or with object lock, so the host's credentials can't delete the backups.

### 5. Deployment from CI

- A workflow on pushes to `master`, after `maven.yml`'s build passes: build the image, tag it with the commit's SHA,
  push it to GitHub Container Registry, and move a `prod` tag to it. Use a GitHub environment with required reviewers
  if deploys should be approved by hand.
- Whatever `prod` points at runs on the VM, so moving it is the same as running code there. Only the deploy workflow,
  in its environment, can push to the image's package: no personal tokens with `write:packages` for it, and the
  package's access limited to this repository. The VM pulls with a read-only token. The workflow also has a manual
  run that takes a SHA and moves `prod` back to an image already built, which is how rollbacks move it. So no
  cleanup policy may delete the SHA-tagged images, or rollbacks past it would fail; at five testers' pace they cost
  little to keep.
- `compose.yaml` names the app's image by `${IMAGE:-ghcr.io/...:prod}`. `update.sh` and `rollback.sh` resolve the tag
  they want (`prod`, or a SHA) to a digest, pulling it with the VM's read-only token, set `IMAGE` to that digest
  (`...@sha256:...`), and write both the digest and the commit's SHA to `/data/running`. The SHA comes from the
  image's `org.opencontainers.image.revision` label, which the workflow sets. So what's running is always written
  down, a pin and the running version can't disagree, and snapshots can be named by SHA. They also write
  `IMAGE=<digest>` to `/data/compose.env`, which every `docker compose` command is given (`--env-file`), so a reboot or
  a hand-run `docker compose up` starts the same version rather than whatever `prod` is now.
- The VM pulls rather than CI pushing. A systemd timer on the VM runs `deploy/update.sh` every minute: it pulls the
  `prod` image, and only if that changed stops the app, snapshots the databases and runs `docker compose up -d`. The
  snapshots are taken with the app stopped, so `matches.db` and `careers.db` are in step with each other; Litestream
  keeps running throughout, and only a rollback stops it. `update.sh` checks for a pin (below) only once it holds the
  lock, so a run that started before a rollback can't deploy past it. With no `/data/running` (the first deploy, or a
  VM just restored) there's nothing to snapshot, and it skips that. A deploy can take longer than a minute, so
  `update.sh` holds a lock (`flock -n /run/subtle-tungsten-update.lock`) and a run that finds it taken exits at once.
  systemd doesn't start a timer's service again while it's still running, but the lock also keeps a hand-run
  `update.sh` or a rollback from racing the timer. The timer runs as root, and the lock is under `/run`, so run
  `update.sh` and `rollback.sh` by hand with `sudo`, or they'd fail to take the lock.
- A failed deploy doesn't leave the app down. The pull and the digest are settled before the app stops, so a failed
  pull changes nothing. If the new version doesn't report healthy within two minutes of starting, `update.sh` does
  what `rollback.sh` does with the snapshot it took moments before: puts it back, starts the previous digest (still in
  `/data/running`) and pins it, so the timer doesn't retry the broken image every minute. Putting the data back matters
  because the new version may have changed how it's stored before it failed. The pin's log line, and the uptime
  alert if it was down meanwhile, say what happened.
- Pulling means GitHub needs no SSH access to the VM and holds no secret for it, and SSH can stay open only to known
  addresses. Pushing over SSH from GitHub's runners would need the port open to all of GitHub's address ranges, or a
  self-hosted runner, or a tunnel. The timer is part of `cloud-init.yaml`, so it works the same on every provider.
- One instance means a deploy is a short outage: the old container drains and saves, then the new one loads matches as
  clients return. That's accepted for now.
- Before starting the new version, `update.sh` takes a snapshot of each database with `sqlite3 <file> ".backup ..."`
  into `/data/snapshots/deploy-<UTC time>-<SHA>/`, where the SHA is the version just stopped (from `/data/running`), and
  deletes all but the five newest `deploy-*` directories, which sort by time because the time comes first. The time
  keeps two snapshots of one version apart, as after a rollback and a redeploy. With five testers the databases are
  small, so that's little space, but the disk alert (step 7) covers the volume. The snapshots are for quick rollbacks
  only: they share the volume, so losing the disk loses them too, and Litestream's copy is what covers that.
- Changes to how `matches.db` or `careers.db` are stored should stay readable by the previous version. Then a
  rollback is only the workflow's manual run with the previous SHA, and the timer deploys it within a minute.
- If a change isn't readable by the previous version, the data has to go back too. `deploy/rollback.sh <SHA>`, given
  the SHA to go back to, does it without waiting on anyone:
  1. Takes `update.sh`'s lock, waiting for it, so a deploy under way finishes first.
  2. Finds the newest snapshot under `/data/snapshots/deploy-*-<SHA>/`: the one taken as that version was replaced. If
     there isn't one, it stops here, having changed nothing.
  3. Writes `<SHA>` and the digest it's rolling back from to `/data/pinned`, as `KEY=value` lines, written to a
     temporary file and renamed into place so it's never read half-written. While that file exists, `update.sh`
     deploys nothing and logs that it's pinned, so the timer, which keeps running, can't pull the broken `prod` back.
  4. Stops the app, then Litestream.
  5. Takes a snapshot of the current databases into `/data/snapshots/before-rollback-<UTC time>/`, so a wrong or damaged
     snapshot can be undone, and records its path in `/data/pinned`. A rerun that finds a path there skips this step, so
     it never takes the undo copy of a half-restored database. `update.sh`'s pruning matches only `deploy-*`;
     `rollback.sh` itself keeps the three newest `before-rollback-*`.
  6. Puts the snapshot from step 2 in place, deleting each database's `-wal` and `-shm` files first, as a stale log
     would be replayed over the restored file, and Litestream's local metadata (`.<db>-litestream/`) with them.
  7. Starts Litestream, then the app on the `<SHA>` image, records it in `/data/running`, and lets go of the lock.

  Every step can be repeated, and the pin is written before anything is stopped, so a rollback that's interrupted is
  finished by running it again. Afterwards, move `prod` to a good version (the workflow's manual run with `<SHA>`, or a
  fix merged to `master`) and remove the pin with `rollback.sh --unpin`. That refuses while `prod` still has the digest
  the pin rolled back from, which would deploy the broken version again, and also refuses if it can't look `prod`
  up; `--unpin --force` is for someone who has checked by hand. Until then nothing deploys, and the logs say
  why every minute.

  What a rollback loses:
  - Everything players did since `<SHA>` was replaced. Going back more than one deploy (A to B to C, back to A) loses
    B's time too. Litestream sees the databases were replaced and replicates them afresh. Its earlier copy stays in the
    bucket for its retention period (seven days), so the lost play can still be restored by hand.
  - Snapshots older than the five newest are pruned, so `rollback.sh` reaches back about five deploys, and fails at
    step 2 beyond that. Further back, restore from Litestream to a point in time, which `deploy/README.md` describes.
    It also says why the scripts need `sudo`: the lock is a root-owned file under `/run`.

The step is done when, on a test VM:

- a second `update.sh` exits at once while one holds the lock;
- a deploy snapshots the databases, and the sixth deploy prunes the oldest `deploy-*` snapshot only;
- `update.sh` deploys nothing while pinned, even with a new `prod`;
- a rollback restores the data and the image, and one killed after it stops the app finishes when run again;
- a new version that never reports healthy is replaced by the previous one, and pinned;
- a rollback to a SHA with no snapshot changes nothing, and `--unpin` refuses while `prod` is the broken digest;
- killing the app container during a deploy loses no saved play, and Litestream's copy restores onto a fresh VM.

### 6. Protecting it

Nothing in the app stops a stranger from using it, so:

- Put it behind the proxy's basic authentication: one shared password for the testers, or one each so they can be told
  apart in the logs. The browser sends it on the WebSocket's handshake too. `/actuator/health` and its liveness and
  readiness groups are the one exception, matched as those three exact paths rather than `/actuator/*`, so the uptime
  check needs no password; they say only `UP` or `DOWN` (step 2).
- The password and the client cookie are the only identity. Anyone with the password can open the site, and a
  tester's matches and careers belong to their browser's cookie, not to them: a different browser or a cleared cookie
  starts afresh. That's fine for five testers who know it.
- Later, before it's opened to more people: rate-limit `POST`s per client and per IP address at the proxy, above all
  career founding and `Continue`, which cost the most CPU; and cap the careers and matches per client, aging out
  abandoned ones, so the data files don't grow without bound.

### 7. Watching it

- An uptime check on `/actuator/health`, which the password leaves open (step 6), alerting by email.
- Alerts on the host's disk (the data volume and `/tmp`), memory and CPU.
- Surface the save-failure count that already drives the user-facing warning
  (`subtletungsten.save-failure-alert-threshold`) as a Micrometer metric or health indicator, so a failing disk is
  noticed by more than the player.

### 8. Batch runs

- Run `EconomyRunner` and `InningsSimulatorRunner` as one-off container jobs from the same image, with the main class
  overridden, on a short-lived compute-optimised instance (spot or preemptible is fine, because a run can simply be
  started again). They don't need the data volume.
- A manually triggered GitHub workflow that starts a job with the arguments (`seasons`, `careers`) and uploads the
  report as an artifact. GitHub's own runners time out at 6 hours and have only a few cores, so they suit short runs
  only.

## Growing past one instance

Not planned, but what it would take, so that nothing done now makes it harder:

- The matches and careers moved from SQLite to a shared database (PostgreSQL), behind the existing repository and store
  types.
- The in-memory locks replaced, or each client pinned to one instance by a sticky cookie at the load balancer, with
  that instance the only one that loads the client's state. Sticky routing is the smaller change, as the lock order in
  `CLAUDE.md` stays as it is.
- The simple broker replaced with a relay to an external STOMP broker, or kept per instance under sticky routing.
- Founding and `Continue` moved off request threads to a job queue, if CPU becomes the limit.
