package org.merrihurst.subtletungsten.repository;

import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.career.Advance;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Worlds;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.league.versus.Outcome;
import org.merrihurst.subtletungsten.league.cricket.SideScore;
import org.merrihurst.subtletungsten.persistence.CareerMapper;
import org.merrihurst.subtletungsten.persistence.CareerStore;
import org.merrihurst.subtletungsten.repository.CareerRepository.Change;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class CareerRepositoryTest {

    private static final Duration IDLE = Duration.ofMinutes(30);

    /**
     * A store in memory that can be made to fail.
     */
    private static final class Memory implements CareerStore {
        final List<StoredSnapshot> snapshots = new ArrayList<>();
        final List<StoredResult> results = new ArrayList<>();
        final AtomicBoolean failing = new AtomicBoolean();
        final AtomicBoolean unreadable = new AtomicBoolean();
        int deleted;

        @Override
        public Optional<StoredSnapshot> latest(String clientId) {
            if (unreadable.get()) {
                throw new CareerStoreException("can't read");
            }
            return snapshots.isEmpty() ? Optional.empty() : Optional.of(snapshots.getLast());
        }

        @Override
        public void save(String clientId, StoredSnapshot snapshot, List<StoredResult> toAdd) {
            if (failing.get()) {
                throw new CareerStoreException("can't write");
            }
            snapshots.add(snapshot);
            results.addAll(toAdd);
        }

        @Override
        public List<StoredResult> results(String clientId, int season) {
            return results;
        }

        @Override
        public List<StoredResult> allResults(String clientId) {
            return List.copyOf(results);
        }

        @Override
        public Optional<StoredResult> result(String clientId, long fixtureId) {
            return results.stream().filter(r -> r.fixtureId() == fixtureId).findFirst();
        }

        @Override
        public void delete(String clientId) {
            deleted++;
            snapshots.clear();
            results.clear();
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
    private final Career career = Worlds.founded();

    private static CareerStore.StoredResult result(long fixtureId) {
        return new CareerStore.StoredResult(fixtureId, 2027, 1, CareerMapper.FORMAT_VERSION, "{}");
    }

    @Test
    void aSnapshotHasResultsStoredAndStillWaitingToBe() {
        assertTrue(repository.snapshot(client, (c, results) -> results).isEmpty());
        assertTrue(repository.restore(client, () -> career, List.of(result(1)), false));
        assertEquals(List.of(result(1)), repository.snapshot(client, (c, results) -> results).orElseThrow());
        store.failing.set(true);
        assertTrue(repository.restore(client, () -> career, List.of(result(2)), true));
        assertEquals(List.of(result(2)), repository.snapshot(client, (c, results) -> results).orElseThrow(),
                "a restored career that couldn't be saved keeps its history");
        store.failing.set(false);
        repository.get(client);
        assertEquals(List.of(result(2)), store.results);
    }

    @Test
    void aCareerIsOnlyRestoredOverAnotherWhenItMayReplaceIt() {
        repository.start(client, career);
        assertFalse(repository.restore(client, () -> fail("nothing should be made for it"), List.of(), false));
        assertEquals(career, repository.get(client).orElseThrow());
    }

    @Test
    void aRestoreThatFailsLeavesTheCareerThere() {
        repository.start(client, career);
        assertThrows(IllegalStateException.class, () -> repository.restore(client, () -> {
            throw new IllegalStateException("no matches");
        }, List.of(), true));
        assertEquals(career, repository.get(client).orElseThrow());
        assertEquals(1, store.deleted, "only by the start");
    }

    @Test
    void aCareerSavedByAnOlderVersionIsRefusedAsNoneUntilAnotherReplacesIt() {
        CareerStore.StoredSnapshot saved = CareerMapper.encode(career);
        store.snapshots.add(new CareerStore.StoredSnapshot(saved.season(), saved.week(), saved.seasonStart(),
                CareerMapper.FORMAT_VERSION - 1, saved.data()));

        assertTrue(repository.get(client).isEmpty(), "the request doesn't fail");
        assertTrue(repository.outdated(client));
        assertFalse(repository.has(client));
        assertTrue(repository.start(client, career, false), "there's nothing the user can carry on to replace");
        assertFalse(repository.outdated(client));
        assertEquals(career, repository.get(client).orElseThrow());
        assertEquals(CareerMapper.FORMAT_VERSION, store.snapshots.getLast().formatVersion());
    }

    @Test
    void aCareerSavedByANewerVersionIsAnErrorNotOutdated() {
        CareerStore.StoredSnapshot saved = CareerMapper.encode(career);
        store.snapshots.add(new CareerStore.StoredSnapshot(saved.season(), saved.week(), saved.seasonStart(),
                CareerMapper.FORMAT_VERSION + 1, saved.data()));

        assertThrows(CareerStore.CareerStoreException.class, () -> repository.get(client));
        assertThrows(CareerStore.CareerStoreException.class, () -> repository.outdated(client));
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
        assertEquals(1, store.snapshots.size());
        assertEquals(1, store.deleted, "any career it replaces is forgotten");
        assertFalse(repository.unsaved(client));
    }

    @Test
    void aCareerIsReplacedOnlyIfTheCallerSaysSo() {
        assertTrue(repository.start(client, career, false), "there was none to replace");
        Career other = career.at(2027, 1);
        assertFalse(repository.start(client, other, false));
        assertEquals(career, repository.get(client).orElseThrow());
        assertTrue(repository.start(client, other, true));
        assertEquals(other, repository.get(client).orElseThrow());
        assertTrue(repository.has(client));
    }

    @Test
    void aStoredCareerCountsAsOneToReplace() {
        repository.start(client, career);
        CareerRepository fresh = new CareerRepository(store, clock);
        assertFalse(fresh.start(client, career.at(2027, 1), false), "it's loaded from the store first");
    }

    @Test
    void ofTwoRacingStartsOnlyOneWins() throws Exception {
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> repository.start(client, career, false));
            var second = pool.submit(() -> repository.start(client, career.at(2027, 1), false));
            assertEquals(1, (first.get() ? 1 : 0) + (second.get() ? 1 : 0));
        } finally {
            pool.shutdown();
        }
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
        assertEquals(2, store.snapshots.size());
        assertEquals(1, store.results.size());
    }

    @Test
    void aChangeThatKeepsTheCareerSavesNothing() {
        repository.start(client, career);
        assertEquals("same", repository.update(client, _ -> Change.unchanged("same")));
        assertEquals(1, store.snapshots.size());
    }

    @Test
    void aCareerIsLoadedFromTheStoreTheFirstTimeItsClientIsSeen() {
        store.snapshots.add(CareerMapper.encode(career));
        assertEquals(career, repository.get(client).orElseThrow());
        assertEquals(career, new CareerRepository(store, clock).get(UUID.randomUUID()).orElseThrow(),
                "a store holds one career for the test, whoever asks");
    }

    @Test
    void aCareerThatCantBeLoadedIsTriedAgain() {
        store.snapshots.add(CareerMapper.encode(career));
        store.unreadable.set(true);
        assertThrows(CareerStore.CareerStoreException.class, () -> repository.get(client));
        store.unreadable.set(false);
        assertTrue(repository.get(client).isPresent());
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
        assertEquals(later, CareerMapper.decode(store.snapshots.getLast()));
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
        assertEquals(1, store.results.size());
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
