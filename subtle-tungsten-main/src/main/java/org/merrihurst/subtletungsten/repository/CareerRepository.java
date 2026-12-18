package org.merrihurst.subtletungsten.repository;

import org.merrihurst.subtletungsten.league.career.Advance;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.persistence.CareerMapper;
import org.merrihurst.subtletungsten.persistence.CareerStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Each client's career, kept in memory while the client is using it, as {@link MatchRepository} keeps matches: loaded
 * from the store the first time the client is seen and dropped once it has been idle for a while.
 * <p>
 * A career is immutable, so what a caller changes is the whole of it, and the change is made under the client's lock,
 * which is held while the career is saved. It's the only lock here, and is taken before any match's (a caller reads its
 * match while holding it) and never while holding one. A save that fails doesn't lose the change: the career stays in
 * memory, marked unsaved, and the next call tries again, so an unsaved career is never dropped.
 */
@Component
public class CareerRepository {

    private static final Logger logger = LoggerFactory.getLogger(CareerRepository.class);

    private final CareerStore store;
    private final Clock clock;
    private final Map<UUID, Entry> careers = new ConcurrentHashMap<>();

    private static final class Entry {
        private final ReentrantLock lock = new ReentrantLock();
        // Guarded by the lock. Null if the client has no career
        private Career career;
        private boolean loaded;
        // Guarded by the lock. Whether the stored career was saved by an older version, which can't read it
        private boolean outdated;
        // Guarded by the lock. What has been played but not yet stored, if a save failed
        private final List<CareerStore.StoredResult> unsavedResults = new ArrayList<>();
        private boolean unsaved;
        private volatile Instant lastUsed;
    }

    /**
     * What a change to a career comes to.
     *
     * @param career the career after the change, or {@code null} to leave it as it was
     * @param played what was played, to add to the history
     * @param value  what the caller wants back
     */
    public record Change<T>(Career career, List<Advance.Result> played, T value) {
        public Change {
            played = List.copyOf(played);
        }

        public static <T> Change<T> unchanged(T value) {
            return new Change<>(null, List.of(), value);
        }

        public static <T> Change<T> of(Career career, T value) {
            return new Change<>(career, List.of(), value);
        }
    }

    @Autowired
    public CareerRepository(CareerStore store) {
        this(store, Clock.systemUTC());
    }

    public CareerRepository(CareerStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    private Entry entry(UUID clientId) {
        return careers.compute(clientId, (_, existing) -> {
            Entry used = existing == null ? new Entry() : existing;
            used.lastUsed = clock.instant();
            return used;
        });
    }

    /**
     * Runs {@code change} on the client's career, if it has one, and keeps what it returns.
     *
     * @param change given the career, or empty if the client has none
     * @throws CareerStore.CareerStoreException if the career has to be loaded and can't be. The client is forgotten, so
     *                                          the next call tries again
     */
    public <T> T update(UUID clientId, Function<Optional<Career>, Change<T>> change) {
        Entry entry = entry(clientId);
        entry.lock.lock();
        try {
            if (careers.get(clientId) != entry) {
                // Dropped while this waited for the lock, so what it changed would never be saved
                return update(clientId, change);
            }
            load(clientId, entry);
            retry(clientId, entry);
            Change<T> made = change.apply(Optional.ofNullable(entry.career));
            if (made.career() != null) {
                entry.career = made.career();
                save(clientId, entry, made);
            }
            return made.value();
        } finally {
            entry.lock.unlock();
        }
    }

    /**
     * @return the client's career, which is the client's to read, not to keep beyond a request
     */
    public Optional<Career> get(UUID clientId) {
        return update(clientId, career -> Change.unchanged(career));
    }

    /**
     * @return a fixture's full result, with every player's figures, if the client's career has played it. A result
     * not yet stored, because a save failed, is found too
     * @throws CareerStore.CareerStoreException if the store can't be read
     */
    public Optional<FixtureResult> result(UUID clientId, long fixtureId) {
        Entry entry = entry(clientId);
        entry.lock.lock();
        try {
            for (CareerStore.StoredResult unsaved : entry.unsavedResults) {
                if (unsaved.fixtureId() == fixtureId) {
                    return Optional.of(CareerMapper.decode(unsaved));
                }
            }
            return store.result(clientId.toString(), fixtureId).map(CareerMapper::decode);
        } finally {
            entry.lock.unlock();
        }
    }

    /**
     * Gives the client a new career in place of any it has.
     */
    public void start(UUID clientId, Career career) {
        start(clientId, career, true);
    }

    /**
     * Gives the client a new career, replacing the one they have only if {@code replace}. Whether there is one is
     * decided under the client's lock, so that two requests to start can't both find there is none, or both be
     * allowed to replace what the other has just started.
     *
     * @return whether the career was started, which it isn't if the client has one and mayn't replace it
     */
    public boolean start(UUID clientId, Career career, boolean replace) {
        Entry entry = entry(clientId);
        entry.lock.lock();
        try {
            if (careers.get(clientId) != entry) {
                return start(clientId, career, replace);
            }
            load(clientId, entry);
            if (entry.career != null && !replace) {
                return false;
            }
            replace(clientId, entry, career, List.of());
            return true;
        } finally {
            entry.lock.unlock();
        }
    }

    /**
     * Reads the client's career and every result of it as they are at one moment, under the client's lock.
     *
     * @param read given the career and its results, stored or not; it may read the client's matches, but not change
     *             any career
     * @return what {@code read} makes of them, or empty if the client has no career
     */
    public <T> Optional<T> snapshot(UUID clientId, BiFunction<Career, List<CareerStore.StoredResult>, T> read) {
        return update(clientId, current -> Change.unchanged(current.map(career -> {
            // The update holds the client's lock, so these can't change while they're read
            Entry entry = careers.get(clientId);
            Map<Long, CareerStore.StoredResult> results = new LinkedHashMap<>();
            store.allResults(clientId.toString()).forEach(r -> results.put(r.fixtureId(), r));
            entry.unsavedResults.forEach(r -> results.putIfAbsent(r.fixtureId(), r));
            return read.apply(career, List.copyOf(results.values()));
        })));
    }

    /**
     * Gives the client a career from a file, with its history, replacing the one they have only if {@code replace}.
     *
     * @param career  makes the career, under the client's lock and only once it's sure to be taken, so that it may add
     *                the matches the career needs
     * @return whether the career was taken, which it isn't if the client has one and mayn't replace it
     */
    public boolean restore(UUID clientId, Supplier<Career> career, List<CareerStore.StoredResult> results,
                           boolean replace) {
        Entry entry = entry(clientId);
        entry.lock.lock();
        try {
            if (careers.get(clientId) != entry) {
                return restore(clientId, career, results, replace);
            }
            load(clientId, entry);
            if (entry.career != null && !replace) {
                return false;
            }
            // Made before the old career is deleted. Should that fail, the matches just added belong to no career,
            // which costs only their rows, whereas deleting first could cost the old career
            replace(clientId, entry, career.get(), results);
            return true;
        } finally {
            entry.lock.unlock();
        }
    }

    private void replace(UUID clientId, Entry entry, Career career, List<CareerStore.StoredResult> results) {
        store.delete(clientId.toString());
        entry.loaded = true;
        entry.outdated = false;
        entry.unsavedResults.clear();
        entry.unsavedResults.addAll(results);
        entry.career = career;
        entry.unsaved = true;
        retry(clientId, entry);
    }

    /**
     * @return whether the client's stored career was saved by an older version of the app, which can't carry it on, so
     * that they have none until they start or upload another
     */
    public boolean outdated(UUID clientId) {
        Entry entry = entry(clientId);
        entry.lock.lock();
        try {
            if (careers.get(clientId) != entry) {
                // Dropped while this waited for the lock, so the client's entry is now another
                return outdated(clientId);
            }
            load(clientId, entry);
            return entry.outdated;
        } finally {
            entry.lock.unlock();
        }
    }

    /**
     * @return whether the client has a career, which is loaded if need be
     */
    public boolean has(UUID clientId) {
        return get(clientId).isPresent();
    }

    private void load(UUID clientId, Entry entry) {
        if (entry.loaded) {
            return;
        }
        try {
            Optional<CareerStore.StoredSnapshot> latest = store.latest(clientId.toString());
            // Only the latest snapshot is looked at: a client's rows are all of one version, as a career is only ever
            // saved by the version that read it, and replacing an outdated one deletes them all.
            // A career saved by an older version reads as none, rather than failing every request, so that the client
            // is told and can start another, which replaces it
            entry.outdated = latest.isPresent() && CareerMapper.isOlder(latest.get().formatVersion());
            if (entry.outdated) {
                logger.info("Client {} has a career in format {}, which is too old to read",
                        clientId, latest.get().formatVersion());
            }
            entry.career = entry.outdated ? null : latest.map(CareerMapper::decode).orElse(null);
            entry.loaded = true;
        } catch (RuntimeException e) {
            careers.remove(clientId, entry);
            throw e;
        }
    }

    private void save(UUID clientId, Entry entry, Change<?> made) {
        made.played().forEach(r -> entry.unsavedResults.add(CareerMapper.encode(r.season(), r.week(), r.result())));
        entry.unsaved = true;
        retry(clientId, entry);
        if (entry.unsaved) {
            logger.warn("Couldn't save the career of client {}, which is kept in memory until it can be", clientId);
        }
    }

    /**
     * Writes what isn't stored yet, if anything.
     */
    private void retry(UUID clientId, Entry entry) {
        if (!entry.unsaved || entry.career == null) {
            return;
        }
        try {
            store.save(clientId.toString(), CareerMapper.encode(entry.career), List.copyOf(entry.unsavedResults));
            entry.unsavedResults.clear();
            entry.unsaved = false;
        } catch (RuntimeException e) {
            logger.warn("Couldn't save the career of client {}", clientId, e);
        }
    }

    /**
     * @return whether the career's latest change hasn't been stored
     */
    public boolean unsaved(UUID clientId) {
        Entry entry = careers.get(clientId);
        if (entry == null) {
            return false;
        }
        entry.lock.lock();
        try {
            return entry.unsaved;
        } finally {
            entry.lock.unlock();
        }
    }

    /**
     * @return the clients whose careers haven't been used for at least {@code idle}, which {@link #evictIfIdle} may drop
     */
    public List<UUID> idleClients(Duration idle) {
        Instant cutoff = clock.instant().minus(idle);
        return careers.entrySet().stream().filter(e -> !e.getValue().lastUsed.isAfter(cutoff)).map(Map.Entry::getKey)
                .toList();
    }

    /**
     * Drops the client's career from memory if it still hasn't been used for at least {@code idle}, and everything in it
     * is stored, so it's loaded again when the client is next seen. A career in the middle of a call isn't dropped.
     *
     * @return whether it was dropped
     */
    public boolean evictIfIdle(UUID clientId, Duration idle) {
        Instant cutoff = clock.instant().minus(idle);
        Entry entry = careers.get(clientId);
        if (entry == null || entry.lastUsed.isAfter(cutoff) || !entry.lock.tryLock()) {
            return false;
        }
        // The entry's lock is taken outside the map's own, so that saving doesn't hold up other clients
        try {
            retry(clientId, entry);
            return !entry.unsaved && careers.remove(clientId, entry);
        } finally {
            entry.lock.unlock();
        }
    }
}
