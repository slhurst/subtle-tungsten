package org.merrihurst.subtletungsten.match;

import com.google.common.base.Preconditions;
import jakarta.annotation.PreDestroy;
import org.merrihurst.subtletungsten.persistence.MatchStore;
import org.merrihurst.subtletungsten.persistence.MatchStore.Progress;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

/**
 * Writes matches to the {@link MatchStore}, and counts each match's failed saves in a row, so the user can be warned
 * about a match that isn't being saved. A failure doesn't stop play: the next save that succeeds writes everything the
 * failed ones would have. That is after the next change, or a retry when the user looks at the match, which a finished
 * one depends on.
 * <p>
 * It remembers how much of each match it has stored, so that a save only writes what has changed since. A match it
 * hasn't saved since the app started is written in full the first time, which costs one large write and saves keeping
 * track of what was loaded.
 * <p>
 * Saves are written by a few worker threads rather than the request's, so a slow disk, or other users' saves, never
 * hold up play. A match has at most one write waiting at a time. Saves asked for while it waits are merged into it,
 * because its snapshot is only taken when it runs, so it writes the latest state and covers them all. A reply can
 * therefore go out before its change is written, and the warning it carries reflects the saves finished by then.
 */
@Component
public class MatchSaver {

    static final String NOT_SAVED = "This match isn't being saved, so recent play will be lost if the app restarts";

    private static final Logger logger = LoggerFactory.getLogger(MatchSaver.class);

    private final MatchStore store;
    private final int alertThreshold;
    private final Executor executor;
    private final Map<Key, Saves> saves = new ConcurrentHashMap<>();

    private record Key(UUID clientId, long matchId) {
    }

    /**
     * One match's saves. Its monitor is the match's save lock.
     */
    private static final class Saves {
        // Set while a write is waiting to run. It's cleared just before the snapshot is taken, so a change made after
        // that schedules a write of its own, and one made before it is in the snapshot
        private final AtomicBoolean queued = new AtomicBoolean();
        // Set by a change, and cleared by the write that covers it. A write with no change behind it only retries a
        // failure, so it writes nothing if another save has succeeded since it was asked for
        private final AtomicBoolean changed = new AtomicBoolean();
        // Only changed while holding the lock, but read without it, so that showing a saved match never waits for a
        // write, so it's atomic for visibility rather than because the increment could race. Above zero, the latest
        // save failed
        private final AtomicInteger failuresInARow = new AtomicInteger();
        // Every request for the same match supplies an equivalent snapshot, so whichever came last will do
        private volatile Function<Progress, MatchStore.StoredMatch> snapshot;
        // Only used while holding the lock. A write that fails leaves it as it was, so the next covers what it missed
        private Progress stored = Progress.NOTHING;
    }

    /**
     * @param alertThreshold how many saves of a match must fail in a row before the user is warned
     * @param threads        how many matches can be written at once. SQLite writes one at a time anyway, so more
     *                       than a couple only helps while the snapshots are encoded
     */
    @Autowired
    public MatchSaver(MatchStore store,
                      @Value("${subtletungsten.save-failure-alert-threshold:10}") int alertThreshold,
                      @Value("${subtletungsten.save-threads:2}") int threads) {
        this(store, alertThreshold, workers(threads));
    }

    /**
     * @param executor runs the writes. If it's an {@link ExecutorService}, it's shut down along with this, once the
     *                 writes waiting have been made. A test can pass {@code Runnable::run} to save before returning
     */
    public MatchSaver(MatchStore store, int alertThreshold, Executor executor) {
        Preconditions.checkArgument(alertThreshold >= 1,
                "subtletungsten.save-failure-alert-threshold must be at least 1, not %s", alertThreshold);
        this.store = store;
        this.alertThreshold = alertThreshold;
        this.executor = executor;
    }

    private static ExecutorService workers(int threads) {
        Preconditions.checkArgument(threads >= 1, "subtletungsten.save-threads must be at least 1, not %s", threads);
        ThreadFactory factory = Thread.ofPlatform().name("match-saver-", 1).daemon().factory();
        // The queue needn't be bounded: each match has at most one write waiting, so it can't outgrow the matches
        return Executors.newFixedThreadPool(threads, factory);
    }

    /**
     * Saves the match as {@code snapshot} describes it, soon. {@code snapshot} is given how much of the match is stored
     * already, and gives the rows to write to store the rest, or {@code null} if the match has been deleted. It's taken while holding the match's save lock, and the
     * lock is kept until it has been written, so an older snapshot can't overwrite a newer one. A caller mustn't hold
     * the match's or an innings' lock, as {@code snapshot} may take the innings', and with an executor that runs the
     * write at once, does so on the caller's thread.
     */
    void save(UUID clientId, long matchId, Function<Progress, MatchStore.StoredMatch> snapshot) {
        Saves match = saves.computeIfAbsent(new Key(clientId, matchId), _ -> new Saves());
        match.snapshot = snapshot;
        match.changed.set(true);
        schedule(match, matchId);
    }

    /**
     * Deletes the match from the store, once a write of it in progress has finished. It must be gone from memory
     * already, so that the snapshot of any write still waiting finds nothing and doesn't put it back.
     *
     * @throws MatchStore.MatchStoreException if it can't be deleted
     */
    void delete(UUID clientId, long matchId) {
        Key key = new Key(clientId, matchId);
        Saves match = saves.computeIfAbsent(key, _ -> new Saves());
        synchronized (match) {
            store.delete(clientId.toString(), matchId);
        }
        saves.remove(key, match);
    }

    /**
     * Saves the match again, soon, if its last save failed, and otherwise does nothing. A retry is a save like any
     * other, so one that fails adds to the failures in a row. It never waits for a write, so looking at a match doesn't
     * either. The same rules about locks apply as for {@link #save}.
     */
    void retry(UUID clientId, long matchId, Function<Progress, MatchStore.StoredMatch> snapshot) {
        Saves match = saves.get(new Key(clientId, matchId));
        if (match == null || match.failuresInARow.get() == 0) {
            return;
        }
        match.snapshot = snapshot;
        schedule(match, matchId);
    }

    /**
     * Queues a write of the match, unless one is waiting already, which will cover this request too.
     */
    private void schedule(Saves match, long matchId) {
        if (!match.queued.compareAndSet(false, true)) {
            return;
        }
        try {
            executor.execute(() -> run(match, matchId));
        } catch (RejectedExecutionException e) {
            // The workers have been shut down, so the app is stopping. Writing here keeps the change rather than
            // dropping it
            run(match, matchId);
        }
    }

    private void run(Saves match, long matchId) {
        synchronized (match) {
            match.queued.set(false);
            // Another save may have succeeded while a retry waited, leaving nothing for it to do
            if (match.changed.getAndSet(false) || match.failuresInARow.get() > 0) {
                write(match, matchId);
            }
        }
    }

    /**
     * Call it while holding the match's save lock.
     */
    private void write(Saves match, long matchId) {
        try {
            MatchStore.StoredMatch rows = match.snapshot.apply(match.stored);
            if (rows == null) {
                // Deleted since the save was asked for, so there's nothing left to save
                match.failuresInARow.set(0);
                return;
            }
            store.write(rows);
            match.stored = rows.after(match.stored);
            match.failuresInARow.set(0);
        } catch (RuntimeException e) {
            int failures = match.failuresInARow.incrementAndGet();
            logger.warn("Couldn't save match {}; failed saves in a row: {}", matchId, failures, e);
        }
    }

    /**
     * Makes the writes still waiting, then stops the workers, so that a clean shutdown loses no play. Saves asked for
     * after this are written on the caller's thread.
     * <p>
     * Only a shutdown that Spring carries out gets here. The workers are daemon threads, so that they never keep the
     * JVM alive, which means a {@code kill -9} or a crash loses the writes still waiting, as it lost the one in progress
     * before saves were moved off the request threads. If waiting is interrupted, the workers are left to finish rather
     * than stopped with {@code shutdownNow}, which would only drop the writes they haven't started.
     */
    @PreDestroy
    public void close() throws InterruptedException {
        if (executor instanceof ExecutorService workers) {
            workers.shutdown();
            if (!workers.awaitTermination(30, TimeUnit.SECONDS)) {
                logger.warn("Stopped with matches still waiting to be saved");
            }
        }
    }

    /**
     * @return whether every change to the client's matches has been written, so dropping them from memory would lose
     * nothing. A write in progress holds the match's save lock, so it's waited for rather than counted as done
     */
    boolean settled(UUID clientId) {
        return saves.entrySet().stream()
                .filter(entry -> entry.getKey().clientId().equals(clientId))
                .allMatch(entry -> settled(entry.getValue()));
    }

    private static boolean settled(Saves match) {
        synchronized (match) {
            return !match.queued.get() && !match.changed.get() && match.failuresInARow.get() == 0;
        }
    }

    /**
     * Forgets the client's matches once they've been dropped from memory, so this doesn't grow with every match ever
     * played. The next save of one writes it in full. A match with changes still to write is kept, in case the client
     * came back in the meantime.
     */
    void forget(UUID clientId) {
        saves.entrySet().removeIf(entry -> entry.getKey().clientId().equals(clientId) && settled(entry.getValue()));
    }

    /**
     * @return what to tell the user if enough of the match's saves have failed in a row, otherwise {@code null}
     */
    String warning(UUID clientId, long matchId) {
        Saves match = saves.get(new Key(clientId, matchId));
        return match != null && match.failuresInARow.get() >= alertThreshold ? NOT_SAVED : null;
    }
}
