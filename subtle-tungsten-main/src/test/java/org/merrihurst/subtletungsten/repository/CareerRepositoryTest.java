package org.merrihurst.subtletungsten.repository;

import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.junit.jupiter.api.Test;
import org.merrihurst.career.Advance;
import org.merrihurst.career.Career;
import org.merrihurst.career.Worlds;
import org.merrihurst.career.versus.Outcome;
import org.merrihurst.subtletungsten.league.cricket.SideScore;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.subtletungsten.persistence.CareerMapper;
import org.merrihurst.career.store.CareerStore;
import org.merrihurst.career.store.CareerStore.StoredCareer;
import org.merrihurst.subtletungsten.repository.CareerRepository.Change;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

class CareerRepositoryTest {

    private static final Duration IDLE = Duration.ofMinutes(30);

    /**
     * A store in memory that can be made to fail, and counts its saves.
     */
    private static final class Memory implements CareerStore {
        final Map<String, List<StoredCareer>> careers = new HashMap<>();
        final Map<String, StoredSnapshot> latest = new HashMap<>();
        final Map<String, List<StoredResult>> results = new HashMap<>();
        final AtomicBoolean failing = new AtomicBoolean();
        final AtomicBoolean unreadable = new AtomicBoolean();
        int saves;

        @Override
        public synchronized List<StoredCareer> careers(String clientId) {
            if (unreadable.get()) {
                throw new CareerStoreException("can't read");
            }
            return List.copyOf(careers.getOrDefault(clientId, List.of()));
        }

        private void list(String clientId, StoredCareer career) {
            List<StoredCareer> listed = careers.computeIfAbsent(clientId, _ -> new ArrayList<>());
            listed.removeIf(c -> c.id().equals(career.id()));
            listed.add(career);
        }

        @Override
        public void opened(String clientId, UUID careerId, long lastPlayed) {
            refuseIfFailing();
            list(clientId, careers.get(clientId).stream().filter(c -> c.id().equals(careerId)).findFirst()
                    .orElseThrow().openedAt(lastPlayed));
        }

        private void refuseIfFailing() {
            if (failing.get()) {
                throw new CareerStoreException("can't write");
            }
        }

        @Override
        public Optional<StoredSnapshot> latest(String key) {
            return Optional.ofNullable(latest.get(key));
        }

        @Override
        public synchronized void save(String clientId, StoredCareer career, StoredSnapshot snapshot,
                                      List<StoredResult> toAdd) {
            refuseIfFailing();
            saves++;
            list(clientId, career);
            latest.put(career.key(), snapshot);
            results.computeIfAbsent(career.key(), _ -> new ArrayList<>()).addAll(toAdd);
        }

        @Override
        public List<StoredResult> results(String key, int season) {
            return allResults(key);
        }

        @Override
        public List<StoredResult> allResults(String key) {
            return List.copyOf(results.getOrDefault(key, List.of()));
        }

        @Override
        public List<Long> fixtures(String key) {
            return allResults(key).stream().map(StoredResult::fixtureId).toList();
        }

        @Override
        public Optional<StoredResult> result(String key, long fixtureId) {
            return allResults(key).stream().filter(r -> r.fixtureId() == fixtureId).findFirst();
        }

        @Override
        public void delete(String clientId, StoredCareer career) {
            refuseIfFailing();
            careers.get(clientId).removeIf(c -> c.id().equals(career.id()));
            latest.remove(career.key());
            results.remove(career.key());
        }

        /**
         * Keeps a career as if a version of the app with this format had saved it.
         */
        void keep(UUID client, Career career, int formatVersion, long lastPlayed) {
            StoredSnapshot saved = CareerMapper.encode(career);
            String key = career.id().toString();
            list(client.toString(), new StoredCareer(career.id(), key, career.userName(), null, lastPlayed,
                    saved.season(), saved.week(), formatVersion, List.of()));
            latest.put(key, new StoredSnapshot(saved.season(), saved.week(), saved.seasonStart(), formatVersion,
                    saved.data()));
        }
    }

    private static final class Ticking extends Clock {
        Instant now = Instant.parse("2027-04-01T10:00:00Z");

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private final Memory store = new Memory();
    private final Ticking clock = new Ticking();
    private final CareerRepository repository = new CareerRepository(store, clock);
    private final UUID client = UUID.randomUUID();
    private final Career career = Worlds.founded().withId(UUID.randomUUID());
    private final Career other = Worlds.founded().withId(UUID.randomUUID()).at(2027, 3);

    private static CareerStore.StoredResult result(long fixtureId) {
        return new CareerStore.StoredResult(fixtureId, 2027, 1, CareerMapper.FORMAT_VERSION, "{}");
    }

    private List<UUID> ids() {
        return repository.careers(client).stream().map(StoredCareer::id).toList();
    }

    private <T> T showing(Career shown, Supplier<T> work) {
        return ScopedValue.where(CareerRepository.SHOWN, shown == null ? "" : shown.id().toString()).call(work::get);
    }

    @Test
    void aSnapshotHasResultsStoredAndStillWaitingToBe() {
        assertTrue(repository.snapshot(client, (c, results) -> results).isEmpty());
        repository.restore(client, () -> career, List.of(result(1)));
        assertEquals(List.of(result(1)), repository.snapshot(client, (c, results) -> results).orElseThrow());
        store.failing.set(true);
        repository.restore(client, () -> other, List.of(result(2)));
        assertEquals(List.of(result(2)), repository.snapshot(client, (c, results) -> results).orElseThrow(),
                "a restored career that couldn't be saved keeps its history");
        store.failing.set(false);
        repository.get(client);
        assertEquals(List.of(result(2)), store.allResults(other.id().toString()));
        assertEquals(List.of(result(1)), store.allResults(career.id().toString()), "the other career's are its own");
    }

    @Test
    void anotherCareerJoinsTheFirstAndEitherIsOpened() {
        repository.start(client, career);
        repository.start(client, other);
        assertEquals(other, repository.get(client).orElseThrow(), "the new one is open");
        assertEquals(List.of(other.id(), career.id()), ids());

        assertTrue(repository.open(client, career.id()));
        assertEquals(career, repository.get(client).orElseThrow());
        assertEquals(List.of(career.id(), other.id()), ids());
        Career later = career.at(2027, 5);
        repository.update(client, _ -> Change.of(later, "x"));

        CareerRepository fresh = new CareerRepository(store, clock);
        assertEquals(later, fresh.get(client).orElseThrow(), "the one open stays so, though the clock hasn't moved");
        assertTrue(fresh.open(client, other.id()));
        assertEquals(other, fresh.get(client).orElseThrow(), "the other is as it was left");
        assertFalse(fresh.open(client, UUID.randomUUID()), "nobody's");
        assertFalse(fresh.open(UUID.randomUUID(), career.id()), "another client's");
    }

    @Test
    void openingTheCareerThatIsOpenChangesNothing() {
        repository.start(client, career);
        List<StoredCareer> before = repository.careers(client);
        assertTrue(repository.open(client, career.id()));
        assertEquals(before, repository.careers(client));
    }

    @Test
    void aClientKeepsOnlySoMany() {
        for (int i = 0; i < CareerRepository.MAX_CAREERS; i++) {
            repository.requireRoom(client);
            repository.start(client, career.withId(UUID.randomUUID()));
        }
        assertThrows(CareerRepository.TooManyCareers.class, () -> repository.requireRoom(client));
        assertThrows(CareerRepository.TooManyCareers.class,
                () -> repository.restore(client, () -> fail("nothing should be made for it"), List.of()));
        assertEquals(CareerRepository.MAX_CAREERS, ids().size());
        repository.delete(client, ids().getLast(), _ -> { });
        repository.start(client, career);
        repository.start(UUID.randomUUID(), other);
    }

    @Test
    void racingStartsCantGoPastTheMost() throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(4)) {
            List<Future<?>> starts = new ArrayList<>();
            for (int i = 0; i < CareerRepository.MAX_CAREERS * 2; i++) {
                starts.add(pool.submit(() -> repository.start(client, career.withId(UUID.randomUUID()))));
            }
            int refused = 0;
            for (Future<?> start : starts) {
                try {
                    start.get();
                } catch (ExecutionException e) {
                    assertInstanceOf(CareerRepository.TooManyCareers.class, e.getCause());
                    refused++;
                }
            }
            assertEquals(CareerRepository.MAX_CAREERS, refused);
        }
        assertEquals(CareerRepository.MAX_CAREERS, ids().size());
    }

    @Test
    void aCareerThatCantBeSavedIsntLeft() {
        repository.start(client, other);
        repository.start(client, career);
        store.failing.set(true);
        Career later = career.at(2027, 1);
        repository.update(client, _ -> Change.of(later, "x"));
        assertThrows(CareerRepository.CurrentUnsaved.class, () -> repository.open(client, other.id()));
        assertThrows(CareerRepository.CurrentUnsaved.class,
                () -> repository.start(client, career.withId(UUID.randomUUID())));
        assertEquals(later, repository.get(client).orElseThrow());
        store.failing.set(false);
        assertTrue(repository.open(client, other.id()));
        assertEquals(later, CareerMapper.decode(store.latest(career.id().toString()).orElseThrow()));
    }

    @Test
    void aCareerThatCantBeOpenedLeavesTheOneThatIs() {
        repository.start(client, other);
        repository.start(client, career);
        store.latest.remove(other.id().toString());
        assertThrows(CareerStore.CareerStoreException.class, () -> repository.open(client, other.id()));
        assertEquals(career, repository.get(client).orElseThrow());
        store.failing.set(true);
        store.latest.put(other.id().toString(), CareerMapper.encode(other));
        assertThrows(CareerStore.CareerStoreException.class, () -> repository.open(client, other.id()));
        assertEquals(career, repository.get(client).orElseThrow());
    }

    @Test
    void aPageOfAnotherCareerThanTheOneOpenIsRefused() {
        repository.start(client, career);
        assertEquals(career, showing(career, () -> repository.get(client)).orElseThrow());
        assertEquals(career, showing(null, () -> repository.get(client)).orElseThrow(),
                "a page that doesn't say can only be of the one career");
        repository.start(client, other);
        assertThrows(StaleCareer.class, () -> showing(career, () -> repository.<String>update(client,
                _ -> fail("a stale page changes nothing"))));
        assertThrows(StaleCareer.class, () -> showing(null, () -> repository.get(client)));
        assertEquals(other, showing(other, () -> repository.get(client)).orElseThrow());
        repository.delete(client, other.id(), _ -> { });
        assertThrows(StaleCareer.class, () -> showing(other, () -> repository.get(client)), "it's been deleted");
    }

    @Test
    void deletingACareerLeavesTheOthersAndSaysWhatWentWithIt() {
        repository.restore(client, () -> career, List.of(result(1), result(2)));
        repository.restore(client, () -> other, List.of(result(3)));
        AtomicReference<CareerRepository.Deleted> gone = new AtomicReference<>();

        assertTrue(repository.delete(client, career.id(), gone::set));
        assertEquals(career, gone.get().career().orElseThrow());
        assertEquals(List.of(1L, 2L), gone.get().fixtures());
        assertEquals(other, repository.get(client).orElseThrow(), "the one open isn't the one deleted");
        assertFalse(repository.delete(client, career.id(), _ -> fail("it's gone already")));

        repository.start(client, career);
        assertTrue(repository.delete(client, career.id(), _ -> { }));
        assertEquals(other, repository.get(client).orElseThrow(), "the last played of the rest is opened");
        assertTrue(repository.delete(client, other.id(), _ -> { }));
        assertTrue(repository.get(client).isEmpty());
        assertEquals(List.of(), repository.careers(client));
    }

    @Test
    void aDeleteThatFailsKeepsTheCareer() {
        repository.start(client, career);
        store.failing.set(true);
        assertThrows(CareerStore.CareerStoreException.class,
                () -> repository.delete(client, career.id(), _ -> fail("nothing was deleted")));
        assertEquals(career, repository.get(client).orElseThrow());
        assertEquals(List.of(career.id()), ids());
    }

    @Test
    void aMatchOfACareerThatIsntOpenIsKnownToBeItsOwn() {
        StoredCareer listed = new StoredCareer(other.id(), "key", "Sam", 18, 1, 2027, 3, CareerMapper.FORMAT_VERSION,
                List.of(7L));
        store.list(client.toString(), listed);
        assertEquals(Optional.empty(), repository.elsewhere(client, 7), "it's the one open");
        repository.start(client, career);
        assertEquals(listed, repository.elsewhere(client, 7).orElseThrow());
        assertEquals(Optional.empty(), repository.elsewhere(client, 8));
    }

    @Test
    void aRestoreThatFailsLeavesTheCareerThere() {
        repository.start(client, career);
        assertThrows(IllegalStateException.class, () -> repository.restore(client, () -> {
            throw new IllegalStateException("no matches");
        }, List.of()));
        assertEquals(career, repository.get(client).orElseThrow());
        assertEquals(List.of(career.id()), ids());
        assertThrows(IllegalArgumentException.class, () -> repository.start(client, career), "it's there already");
    }

    @Test
    void careersSavedByAnOlderVersionReadAsNoneUntilOneIsStarted() {
        store.keep(client, other, CareerMapper.FORMAT_VERSION - 1, clock.millis());

        assertTrue(repository.get(client).isEmpty(), "the request doesn't fail");
        assertTrue(repository.outdated(client));
        assertThrows(CareerRepository.Unopenable.class, () -> repository.open(client, other.id()));
        repository.start(client, career);
        assertFalse(repository.outdated(client));
        assertEquals(career, repository.get(client).orElseThrow());
        assertEquals(2, ids().size(), "the old one is there until it's deleted");
        AtomicReference<CareerRepository.Deleted> gone = new AtomicReference<>();
        assertTrue(repository.delete(client, other.id(), gone::set));
        assertTrue(gone.get().career().isEmpty(), "it can't be read");
    }

    @Test
    void aCareerThatCanBeReadIsOpenedBeforeOneThatCantThoughItWasPlayedEarlier() {
        store.keep(client, career, CareerMapper.FORMAT_VERSION, 1);
        store.keep(client, other, CareerMapper.FORMAT_VERSION + 1, 2);
        assertEquals(career, repository.get(client).orElseThrow());
    }

    @Test
    void aDamagedCareerCanStillBeLeftOrDeleted() {
        store.keep(client, career, CareerMapper.FORMAT_VERSION, 1);
        store.keep(client, other, CareerMapper.FORMAT_VERSION, 2);
        store.latest.put(other.id().toString(), new CareerStore.StoredSnapshot(2027, 1, false,
                CareerMapper.FORMAT_VERSION, "damaged"));
        assertThrows(CareerStore.CareerStoreException.class, () -> repository.get(client));
        assertEquals(2, ids().size(), "they're listed all the same");
        assertTrue(repository.open(client, career.id()));
        assertEquals(career, repository.get(client).orElseThrow());
        assertTrue(repository.delete(client, other.id(), deleted -> assertTrue(deleted.career().isEmpty())));
    }

    @Test
    void aCareerSavedByANewerVersionIsAnErrorNotOutdated() {
        store.keep(client, career, CareerMapper.FORMAT_VERSION + 1, 1);
        assertThrows(CareerStore.CareerStoreException.class, () -> repository.get(client));
        assertThrows(CareerStore.CareerStoreException.class, () -> repository.outdated(client));
    }

    @Test
    void aCareerWithoutAnIdIsGivenOne() {
        repository.start(client, career.withId(null));
        UUID id = repository.get(client).orElseThrow().id();
        assertEquals(List.of(id), ids());
        store.latest.put(id.toString(), CareerMapper.encode(career.withId(null)));
        assertEquals(id, new CareerRepository(store, clock).get(client).orElseThrow().id(),
                "one saved without is known by the id it's listed with");
    }

    @Test
    void aCareerOfThisVersionIsNotOutdated() {
        assertFalse(repository.outdated(client), "there's none");
        repository.start(client, career);
        assertFalse(new CareerRepository(store, clock).outdated(client));
    }

    @Test
    void aClientWithoutACareerHasNone() {
        assertTrue(repository.get(client).isEmpty());
        assertFalse(repository.unsaved(UUID.randomUUID()));
    }

    @Test
    void aCareerStartedIsKeptAndSaved() {
        repository.start(client, career);
        assertEquals(career, repository.get(client).orElseThrow());
        assertEquals(1, store.saves);
        assertFalse(repository.unsaved(client));
    }

    @Test
    void aChangeIsSavedWithTheFixturesPlayed() {
        repository.start(client, career);
        FixtureResult played = new FixtureResult(5, Outcome.DRAW.between(1, 2), List.of(), "Drawn", 4,
                new ScoreSummary(SideScore.NONE, SideScore.NONE));
        Career later = career.at(2027, 1);
        String answer = repository.update(client, current -> new Change<>(later,
                List.of(new Advance.Result(2027, 1, played)), "changed " + current.isPresent()));
        assertEquals("changed true", answer);
        assertEquals(later, repository.get(client).orElseThrow());
        assertEquals(2, store.saves);
        assertEquals(1, store.fixtures(career.id().toString()).size());
    }

    @Test
    void aChangeThatKeepsTheCareerSavesNothing() {
        repository.start(client, career);
        assertEquals("same", repository.update(client, _ -> Change.unchanged("same")));
        assertEquals(1, store.saves);
    }

    @Test
    void aCareerThatCantBeLoadedIsTriedAgain() {
        store.keep(client, career, CareerMapper.FORMAT_VERSION, 1);
        store.unreadable.set(true);
        assertThrows(CareerStore.CareerStoreException.class, () -> repository.get(client));
        store.unreadable.set(false);
        assertEquals(career, repository.get(client).orElseThrow());
    }

    @Test
    void aFailedSaveIsRetriedAndTheCareerIsKeptUntilItWorks() {
        repository.start(client, career);
        store.failing.set(true);
        Career later = career.at(2027, 1);
        repository.update(client, _ -> Change.of(later, "x"));
        assertTrue(repository.unsaved(client));
        assertEquals(later, repository.get(client).orElseThrow());
        clock.now = clock.now.plus(IDLE.multipliedBy(2));
        assertFalse(repository.evictIfIdle(client, IDLE), "unsaved play isn't dropped");
        store.failing.set(false);
        assertEquals(later, repository.get(client).orElseThrow(), "asking again saves it");
        assertFalse(repository.unsaved(client));
        assertEquals(later, CareerMapper.decode(store.latest(career.id().toString()).orElseThrow()));
    }

    @Test
    void aFixtureLostToAFailedSaveIsStoredWithTheNextOne() {
        repository.start(client, career);
        store.failing.set(true);
        FixtureResult played = new FixtureResult(5, Outcome.DRAW.between(1, 2), List.of(), "Drawn", 4,
                new ScoreSummary(SideScore.NONE, SideScore.NONE));
        repository.update(client, _ -> new Change<>(career.at(2027, 1),
                List.of(new Advance.Result(2027, 1, played)), "x"));
        store.failing.set(false);
        repository.get(client);
        assertEquals(1, store.fixtures(career.id().toString()).size());
    }

    @Test
    void aFixturesFullResultIsReadBackWhetherOrNotItsBeenStored() {
        repository.start(client, career);
        store.failing.set(true);
        FixtureResult played = new FixtureResult(5, Outcome.DRAW.between(1, 2), List.of(), "Drawn", 4,
                new ScoreSummary(SideScore.NONE, SideScore.NONE));
        repository.update(client, _ -> new Change<>(career.at(2027, 1),
                List.of(new Advance.Result(2027, 1, played)), "x"));
        assertEquals(played, repository.result(client, 5).orElseThrow(), "from what's waiting to be saved");
        store.failing.set(false);
        repository.get(client);
        assertEquals(played, repository.result(client, 5).orElseThrow(), "from the store");
        assertTrue(repository.result(client, 6).isEmpty());
    }

    @Test
    void anIdleClientsCareerIsDroppedAndLoadedAgain() {
        repository.start(client, career);
        assertEquals(List.of(), repository.idleClients(IDLE));
        clock.now = clock.now.plus(IDLE.plusMinutes(1));
        assertEquals(List.of(client), repository.idleClients(IDLE));
        assertTrue(repository.evictIfIdle(client, IDLE));
        assertEquals(List.of(), repository.idleClients(IDLE));
        assertEquals(career, repository.get(client).orElseThrow(), "it's in the store");
    }

    @Test
    void aClientUsedAgainIsntDropped() {
        repository.start(client, career);
        clock.now = clock.now.plus(IDLE.plusMinutes(1));
        repository.get(client);
        assertFalse(repository.evictIfIdle(client, IDLE));
        assertFalse(repository.evictIfIdle(UUID.randomUUID(), IDLE));
    }

    @Test
    void aCareerInTheMiddleOfACallIsntDropped() throws Exception {
        repository.start(client, career);
        clock.now = clock.now.plus(IDLE.plusMinutes(1));
        AtomicReference<Boolean> evicted = new AtomicReference<>();
        repository.update(client, _ -> {
            Thread other = new Thread(() -> evicted.set(repository.evictIfIdle(client, IDLE)));
            other.start();
            try {
                other.join();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return Change.unchanged("x");
        });
        assertFalse(evicted.get());
    }
}
