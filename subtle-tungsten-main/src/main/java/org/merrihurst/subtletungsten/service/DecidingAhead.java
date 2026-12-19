package org.merrihurst.subtletungsten.service;

import org.merrihurst.subtletungsten.league.career.DecidedFixture;
import org.merrihurst.subtletungsten.league.career.CareerEngine;
import org.merrihurst.subtletungsten.league.career.Career;
import jakarta.annotation.PreDestroy;
import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.merrihurst.subtletungsten.repository.CareerRepository.Change;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Plays the other clubs' fixtures of a user's week in the background, while the user plays theirs, one job a client at
 * a time. A job reads a snapshot of the career, plays with no lock held, and takes the career's lock only to apply what
 * it played, so it never takes a match's and can't upset the lock order.
 * <p>
 * Losing a job loses nothing but time: fixtures are seeded, so the week plays whatever hasn't been decided and comes to
 * the same results.
 */
@Component
public class DecidingAhead {

    private static final Logger logger = LoggerFactory.getLogger(DecidingAhead.class);

    private final CareerRepository careers;
    private final CareerEngine engine;
    private final Executor executor;
    private final Duration patience;
    private final Map<UUID, Job> jobs = new ConcurrentHashMap<>();

    private final class Job extends FutureTask<Void> {
        private final UUID clientId;
        private volatile boolean started;

        private Job(UUID clientId, Runnable work) {
            super(work, null);
            this.clientId = clientId;
        }

        /**
         * Leaves the map only once the work has stopped, not as soon as it's cancelled, so that a client never has two
         * jobs playing at once.
         */
        @Override
        public void run() {
            started = true;
            try {
                super.run();
            } finally {
                jobs.remove(clientId, this);
            }
        }
    }

    /**
     * A pool of its own, so that the simulator's parallel stream runs in it and can't starve requests or matches of the
     * common pool.
     */
    @Autowired
    public DecidingAhead(CareerRepository careers, CareerEngine engine,
                         @Value("${subtletungsten.deciding-ahead-threads:2}") int threads,
                         @Value("${subtletungsten.deciding-ahead-wait-seconds:60}") long waitSeconds) {
        this(careers, engine, new ForkJoinPool(threads), Duration.ofSeconds(waitSeconds));
    }

    DecidingAhead(CareerRepository careers, CareerEngine engine, Executor executor, Duration patience) {
        this.careers = careers;
        this.engine = engine;
        this.executor = executor;
        this.patience = patience;
    }

    /**
     * Starts playing the client's week ahead, if their career wants it and isn't having it done already.
     */
    void submit(UUID clientId) {
        if (careers.get(clientId).filter(engine::wantsDecidingAhead).isEmpty()) {
            return;
        }
        Job[] submitted = new Job[1];
        jobs.compute(clientId, (_, existing) -> {
            // A cancelled job still here may still be playing
            if (existing != null && (!existing.isDone() || existing.isCancelled())) {
                return existing;
            }
            submitted[0] = job(clientId);
            return submitted[0];
        });
        // Outside the map's lock, as an executor may run the job on this thread
        if (submitted[0] != null) {
            executor.execute(submitted[0]);
        }
    }

    private Job job(UUID clientId) {
        Job[] self = new Job[1];
        self[0] = new Job(clientId, () -> decide(clientId, self[0]));
        return self[0];
    }

    private void decide(UUID clientId, Job job) {
        try {
            Optional<Career> snapshot = careers.get(clientId).filter(engine::wantsDecidingAhead);
            if (snapshot.isEmpty()) {
                return;
            }
            List<DecidedFixture> decided = engine.decideAhead(snapshot.get(), job::isCancelled);
            // A job cancelled during its last day still gets here, which is harmless: the results are what the week would
            // play, and withDecided drops them if it has moved on
            careers.update(clientId, current -> {
                Career updated = current.map(c -> engine.withDecided(c, snapshot.get(), decided)).orElse(null);
                return updated == current.orElse(null) ? Change.unchanged(null) : Change.of(updated, null);
            });
        } catch (RuntimeException e) {
            logger.warn("Couldn't play ahead the week of client {}, which will be played when it's continued",
                    clientId, e);
        }
    }

    /**
     * @return whether results of the client's week are still being played
     */
    boolean running(UUID clientId) {
        Job job = jobs.get(clientId);
        return job != null && !job.isDone();
    }

    /**
     * Waits for the client's job, if it has one, giving up on it after a while: the caller then plays what it would have.
     * A job still queued behind other clients' is given up on at once, as playing it here is quicker.
     * Mustn't be called with the career's lock held, which the job needs to finish.
     */
    void await(UUID clientId) {
        Job job = jobs.get(clientId);
        if (job == null) {
            return;
        }
        if (!job.started) {
            // It will never do any work, so it needn't stay to hold off the next
            job.cancel(false);
            jobs.remove(clientId, job);
            return;
        }
        try {
            job.get(patience.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            logger.warn("Gave up waiting for the week of client {} to be played ahead", clientId);
            job.cancel(false);
        } catch (InterruptedException e) {
            // The job is left to finish, as its results are still wanted
            Thread.currentThread().interrupt();
        } catch (CancellationException | ExecutionException e) {
            // Nothing was decided, so the week plays it all
        }
    }

    /**
     * Gives up on the client's job, if it has one, whose results are no longer wanted.
     */
    void cancel(UUID clientId) {
        Job job = jobs.get(clientId);
        if (job != null) {
            job.cancel(false);
        }
    }

    @PreDestroy
    void shutDown() {
        jobs.values().forEach(job -> job.cancel(false));
        if (executor instanceof ForkJoinPool pool) {
            pool.shutdown();
        }
    }
}
