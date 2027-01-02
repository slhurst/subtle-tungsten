package org.merrihurst.subtletungsten.repository;

import org.merrihurst.career.Advance;
import org.merrihurst.career.Career;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.store.CareerStore;
import org.merrihurst.career.store.CareerStore.StoredCareer;
import org.merrihurst.subtletungsten.persistence.CareerMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * Each client's careers, of which the current one is kept in memory while the client is using it, as
 * {@link MatchRepository} keeps matches: loaded from the store the first time the client is seen and dropped once it has
 * been idle for a while. The others are only listed until one is opened in its place.
 * <p>
 * The current career is the one last opened or changed, so nothing else says which it is. Everything but
 * {@link #careers}, {@link #open}, {@link #delete} and the adding of another is about the current one.
 * <p>
 * A career is immutable, so what a caller changes is the whole of it, and the change is made under the client's lock,
 * which is held while the career is saved and covers all of the client's careers, so none can change which is current
 * in the middle of a call. It's the only lock here, and is taken before any match's (a caller reads its match while
 * holding it) and never while holding one. A save that fails doesn't lose the change: the career stays in memory,
 * marked unsaved, and the next call tries again, so an unsaved career is never dropped, nor another opened in its
 * place.
 */
@Component
public class CareerRepository {

    /**
     * The most careers a client may have. Each is a few megabytes on the server's disk, growing as it's played.
     */
    public static final int MAX_CAREERS = 5;

    /**
     * The career that the page behind a request was showing, by its id, or blank if the page didn't say. While it's
     * bound, the current career is only read or changed if it's that one, so that a form left open in another tab
     * can't act on a career opened since. It's checked here rather than before the request is handled, as the current
     * career can change until the client's lock is held.
     */
    public static final ScopedValue<String> SHOWN = ScopedValue.newInstance();

    private static final Logger logger = LoggerFactory.getLogger(CareerRepository.class);

    private final CareerStore store;
    private final Clock clock;
    private final Map<UUID, Entry> entries = new ConcurrentHashMap<>();

    private static final class Entry {
        private final ReentrantLock lock = new ReentrantLock();
        // Guarded by the lock. Every career the client has, or null until they've been read
        private List<StoredCareer> careers;
        // Guarded by the lock. The current career, or null if the client has none that can be carried on
        private Career career;
        private boolean loaded;
        // Guarded by the lock. Whether the current career was saved by an older version, which can't be read
        private boolean outdated;
        // Guarded by the lock. What has been played but not yet stored, if a save failed
        private final List<CareerStore.StoredResult> unsavedResults = new ArrayList<>();
        private boolean unsaved;
        private volatile Instant lastUsed;

        /**
         * @return the career last opened or changed, if there are any. One that can be read comes before any that
         * can't, so that a career from another version doesn't keep the client from theirs
         */
        private Optional<StoredCareer> current() {
            return careers.stream().max(Comparator.comparing((StoredCareer c) -> CareerMapper.reads(c.formatVersion()))
                    .thenComparingLong(StoredCareer::lastPlayed));
        }

        private Optional<StoredCareer> listed(UUID careerId) {
            return careers.stream().filter(c -> c.id().equals(careerId)).findFirst();
        }

        /**
         * Lists the career in place of what was listed of it.
         */
        private void list(StoredCareer career) {
            careers.removeIf(c -> c.id().equals(career.id()));
            careers.add(career);
        }

        /**
         * Holds this as the current career, with nothing of the last one's.
         */
        private void hold(Career held) {
            career = held;
            loaded = true;
            outdated = false;
            unsaved = false;
            unsavedResults.clear();
        }

        /**
         * Forgets which career is current, so that it's read again.
         */
        private void release() {
            hold(null);
            loaded = false;
        }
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

    /**
     * Thrown when the client has {@link #MAX_CAREERS} careers and would have another.
     */
    public static final class TooManyCareers extends RuntimeException {
        public TooManyCareers() {
            super("You have " + MAX_CAREERS + " careers, which is the most you can keep. Delete one to make room");
        }
    }

    /**
     * Thrown when another career can't be opened because the current one's latest play isn't saved, and would be lost.
     */
    public static final class CurrentUnsaved extends RuntimeException {
        public CurrentUnsaved() {
            super("Your current career couldn't be saved just now, so it can't be left; try again in a moment");
        }
    }

    /**
     * Thrown when a career can't be opened because another version of the app saved it.
     */
    public static final class Unopenable extends RuntimeException {
        public Unopenable() {
            super("That career was saved by another version of the game, which this one can't carry on");
        }
    }

    /**
     * What is left to clear up once a career has been deleted.
     *
     * @param career   the career, or empty if it couldn't be read
     * @param matches  the ids of the client's matches it was being played in
     * @param fixtures the ids of its fixtures that had been played
     */
    public record Deleted(Optional<Career> career, List<Long> matches, List<Long> fixtures) {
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
        return entries.compute(clientId, (_, existing) -> {
            Entry used = existing == null ? new Entry() : existing;
            used.lastUsed = clock.instant();
            return used;
        });
    }

    /**
     * Runs {@code work} on the client's entry under its lock, with the client's careers listed but the current one not
     * necessarily loaded.
     */
    private <T> T locked(UUID clientId, Function<Entry, T> work) {
        while (true) {
            Entry entry = entry(clientId);
            entry.lock.lock();
            try {
                // Otherwise it was dropped while this waited for the lock, so what it changed would never be saved
                if (entries.get(clientId) == entry) {
                    list(clientId, entry);
                    return work.apply(entry);
                }
            } finally {
                entry.lock.unlock();
            }
        }
    }

    /**
     * Runs {@code change} on the client's current career, if it has one, and keeps what it returns.
     *
     * @param change given the career, or empty if the client has none
     * @throws CareerStore.CareerStoreException if the career has to be loaded and can't be. The client is forgotten, so
     *                                          the next call tries again
     * @throws StaleCareer                      if the page this is for was showing another career ({@link #SHOWN})
     */
    public <T> T update(UUID clientId, Function<Optional<Career>, Change<T>> change) {
        return locked(clientId, entry -> {
            refuseIfStale(entry);
            load(clientId, entry);
            retry(clientId, entry);
            Change<T> made = change.apply(Optional.ofNullable(entry.career));
            if (made.career() != null) {
                entry.career = made.career();
                save(clientId, entry, made);
            }
            return made.value();
        });
    }

    private static void refuseIfStale(Entry entry) {
        if (!SHOWN.isBound()) {
            return;
        }
        String shown = SHOWN.get();
        // A page that doesn't say which career it's of, such as one open since before they did, can only be told apart
        // from another's if there's no other
        boolean stale = shown.isEmpty() ? entry.careers.size() > 1
                : entry.current().filter(c -> c.id().toString().equals(shown)).isEmpty();
        if (stale) {
            throw new StaleCareer();
        }
    }

    /**
     * @return the client's current career, which is the client's to read, not to keep beyond a request
     */
    public Optional<Career> get(UUID clientId) {
        return update(clientId, career -> Change.unchanged(career));
    }

    /**
     * @return the client's careers, the current one first and then the last played. None of them is loaded, so they can
     * be listed even if the current one can't be read
     */
    public List<StoredCareer> careers(UUID clientId) {
        return locked(clientId, entry -> {
            Optional<StoredCareer> current = entry.current();
            return Stream.concat(current.stream(), entry.careers.stream().filter(c -> !c.equals(current.get()))
                    .sorted(Comparator.comparingLong(StoredCareer::lastPlayed).reversed())).toList();
        });
    }

    /**
     * @return the career a match is being played for, if it's one of the client's other than the current one
     */
    public Optional<StoredCareer> elsewhere(UUID clientId, long matchId) {
        return locked(clientId, entry -> {
            Optional<StoredCareer> current = entry.current();
            return entry.careers.stream().filter(c -> !c.equals(current.get()) && c.matches().contains(matchId))
                    .findFirst();
        });
    }

    /**
     * Makes one of the client's careers the current one.
     *
     * @return whether the client has it
     * @throws Unopenable     if another version of the app saved it
     * @throws CurrentUnsaved if the current career can't be saved, which opening another would lose
     */
    public boolean open(UUID clientId, UUID careerId) {
        return locked(clientId, entry -> {
            Optional<StoredCareer> found = entry.listed(careerId);
            if (found.isEmpty()) {
                return false;
            }
            StoredCareer opening = found.get();
            if (!CareerMapper.reads(opening.formatVersion())) {
                throw new Unopenable();
            }
            if (opening.equals(entry.current().orElseThrow())) {
                return true;
            }
            leave(clientId, entry);
            // Read first, so that a career that can't be doesn't take the place of one that can
            Career career = read(opening);
            StoredCareer opened = opening.openedAt(time(entry, careerId));
            store.opened(clientId.toString(), careerId, opened.lastPlayed());
            entry.list(opened);
            entry.hold(career);
            return true;
        });
    }

    /**
     * Makes sure that the current career can be let go of.
     */
    private void leave(UUID clientId, Entry entry) {
        retry(clientId, entry);
        if (entry.unsaved) {
            throw new CurrentUnsaved();
        }
    }

    /**
     * @return now, or just after the client's other careers were last opened if the clock has gone back since
     */
    private long time(Entry entry, UUID careerId) {
        return Math.max(clock.millis(), entry.careers.stream().filter(c -> !c.id().equals(careerId))
                .mapToLong(StoredCareer::lastPlayed).max().orElse(0) + 1);
    }

    /**
     * Deletes one of the client's careers for good. If it's the current one, the last played of the others is current
     * in its place.
     *
     * @param after given what was deleted, under the client's lock, to clear up what else belonged to it. It may change
     *              the client's matches, but not any career
     * @return whether the client had it
     */
    public boolean delete(UUID clientId, UUID careerId, Consumer<Deleted> after) {
        return locked(clientId, entry -> {
            Optional<StoredCareer> found = entry.listed(careerId);
            if (found.isEmpty()) {
                return false;
            }
            StoredCareer going = found.get();
            boolean held = entry.loaded && going.equals(entry.current().orElseThrow());
            List<Long> fixtures = new ArrayList<>(store.fixtures(going.key()));
            Optional<Career> career;
            if (held) {
                career = Optional.ofNullable(entry.career);
                entry.unsavedResults.forEach(r -> fixtures.add(r.fixtureId()));
            } else {
                career = readIfPossible(going);
            }
            store.delete(clientId.toString(), going);
            entry.careers.remove(going);
            if (held) {
                entry.release();
            }
            after.accept(new Deleted(career, going.matches(), fixtures));
            return true;
        });
    }

    private Optional<Career> readIfPossible(StoredCareer career) {
        if (!CareerMapper.reads(career.formatVersion())) {
            return Optional.empty();
        }
        try {
            return Optional.of(read(career));
        } catch (CareerStore.CareerStoreException e) {
            logger.warn("Deleting career {}, which can't be read", career.id(), e);
            return Optional.empty();
        }
    }

    private Career read(StoredCareer listed) {
        Career career = CareerMapper.decode(store.latest(listed.key()).orElseThrow(
                () -> new CareerStore.CareerStoreException("The saved career is missing")));
        // A career saved before careers had ids is known by the one it was listed with
        return career.id() == null ? career.withId(listed.id()) : career;
    }

    /**
     * @return a fixture's full result, with every player's figures, if the client's career has played it. A result
     * not yet stored, because a save failed, is found too
     * @throws CareerStore.CareerStoreException if the store can't be read
     */
    public Optional<FixtureResult> result(UUID clientId, long fixtureId) {
        return locked(clientId, entry -> {
            for (CareerStore.StoredResult unsaved : entry.unsavedResults) {
                if (unsaved.fixtureId() == fixtureId) {
                    return Optional.of(CareerMapper.decode(unsaved));
                }
            }
            return entry.current().flatMap(c -> store.result(c.key(), fixtureId)).map(CareerMapper::decode);
        });
    }

    /**
     * Gives the client another career, which is then the current one.
     *
     * @param career given an id if it has none
     * @throws TooManyCareers if the client has as many as it may
     * @throws CurrentUnsaved if the current career can't be saved, which would lose it
     */
    public void start(UUID clientId, Career career) {
        restore(clientId, () -> career, List.of());
    }

    /**
     * Gives the client another career, with its history, which is then the current one.
     *
     * @param career  makes the career, under the client's lock and only once it's sure to be taken, so that it may add
     *                the matches the career needs
     * @throws TooManyCareers if the client has as many as it may
     * @throws CurrentUnsaved if the current career can't be saved, which would lose it
     */
    public void restore(UUID clientId, Supplier<Career> career, List<CareerStore.StoredResult> results) {
        locked(clientId, entry -> {
            if (entry.careers.size() >= MAX_CAREERS) {
                throw new TooManyCareers();
            }
            leave(clientId, entry);
            Career made = career.get();
            Career added = made.id() == null ? made.withId(UUID.randomUUID()) : made;
            if (entry.listed(added.id()).isPresent()) {
                throw new IllegalArgumentException("The client already has career " + added.id());
            }
            entry.hold(added);
            entry.unsavedResults.addAll(results);
            entry.unsaved = true;
            entry.list(CareerMapper.describe(added, added.id(), added.id().toString(), time(entry, added.id())));
            retry(clientId, entry);
            return null;
        });
    }

    /**
     * @throws TooManyCareers if the client has as many careers as it may, for saying so before doing the work of
     *                        making another
     */
    public void requireRoom(UUID clientId) {
        if (careers(clientId).size() >= MAX_CAREERS) {
            throw new TooManyCareers();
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
            Entry entry = entries.get(clientId);
            Map<Long, CareerStore.StoredResult> results = new LinkedHashMap<>();
            store.allResults(entry.current().orElseThrow().key()).forEach(r -> results.put(r.fixtureId(), r));
            entry.unsavedResults.forEach(r -> results.putIfAbsent(r.fixtureId(), r));
            return read.apply(career, List.copyOf(results.values()));
        })));
    }

    /**
     * @return whether the client has careers, but only ones saved by an older version of the app, which can't carry
     * them on
     */
    public boolean outdated(UUID clientId) {
        return locked(clientId, entry -> {
            load(clientId, entry);
            return entry.outdated;
        });
    }

    private void list(UUID clientId, Entry entry) {
        if (entry.careers != null) {
            return;
        }
        try {
            entry.careers = new ArrayList<>(store.careers(clientId.toString()));
        } catch (RuntimeException e) {
            entries.remove(clientId, entry);
            throw e;
        }
    }

    private void load(UUID clientId, Entry entry) {
        if (entry.loaded) {
            return;
        }
        Optional<StoredCareer> current = entry.current();
        // A career saved by an older version reads as none, rather than failing every request, so that the client is
        // told and can start another
        boolean outdated = current.isPresent() && CareerMapper.isOlder(current.get().formatVersion());
        if (outdated) {
            logger.info("Client {} only has careers too old to read, the latest in format {}", clientId,
                    current.get().formatVersion());
        }
        try {
            entry.hold(outdated || current.isEmpty() ? null : read(current.get()));
            entry.outdated = outdated;
        } catch (RuntimeException e) {
            entries.remove(clientId, entry);
            throw e;
        }
    }

    private void save(UUID clientId, Entry entry, Change<?> made) {
        made.played().forEach(r -> entry.unsavedResults.add(CareerMapper.encode(r.season(), r.week(), r.result())));
        entry.unsaved = true;
        StoredCareer before = entry.current().orElseThrow();
        entry.list(CareerMapper.describe(entry.career, before.id(), before.key(), time(entry, before.id())));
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
            store.save(clientId.toString(), entry.current().orElseThrow(), CareerMapper.encode(entry.career),
                    List.copyOf(entry.unsavedResults));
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
        Entry entry = entries.get(clientId);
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
        return entries.entrySet().stream().filter(e -> !e.getValue().lastUsed.isAfter(cutoff)).map(Map.Entry::getKey)
                .toList();
    }

    /**
     * Drops the client's careers from memory if it still hasn't been used for at least {@code idle}, and everything in it
     * is stored, so it's loaded again when the client is next seen. A career in the middle of a call isn't dropped.
     *
     * @return whether it was dropped
     */
    public boolean evictIfIdle(UUID clientId, Duration idle) {
        Instant cutoff = clock.instant().minus(idle);
        Entry entry = entries.get(clientId);
        if (entry == null || entry.lastUsed.isAfter(cutoff) || !entry.lock.tryLock()) {
            return false;
        }
        // The entry's lock is taken outside the map's own, so that saving doesn't hold up other clients
        try {
            retry(clientId, entry);
            return !entry.unsaved && entries.remove(clientId, entry);
        } finally {
            entry.lock.unlock();
        }
    }
}
