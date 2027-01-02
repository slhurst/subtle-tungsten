package org.merrihurst.subtletungsten.repository;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.persistence.MatchMapper;
import org.merrihurst.subtletungsten.persistence.MatchStore;
import org.merrihurst.subtletungsten.persistence.MatchStore.MatchStoreException;
import org.merrihurst.subtletungsten.persistence.MatchStore.StoredMatch;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class MatchRepositoryLoadTest {

    private final Team you = team("You", 1);
    private final Team them = team("Them", 2);
    private final UUID client = UUID.randomUUID();

    private static Team team(String name, long id) {
        return Teams.numbered(name, id, name, (i, b) -> b.keeper(i == 1));
    }

    private StoredMatch row(long id, String formToken) {
        Match match = new Match(id, ImmutableList.of(), you, them, MatchType.TEST);
        return MatchMapper.encode(client.toString(), formToken, match, MatchStore.Progress.NOTHING);
    }

    /**
     * Holds rows for the repository to load, counts the loads, and fails the test if anything is written back.
     */
    private static final class Rows implements MatchStore {
        private final List<StoredMatch> rows;
        private final List<String> loaded = new ArrayList<>();
        private boolean failing;

        Rows(StoredMatch... rows) {
            this.rows = List.of(rows);
        }

        @Override
        public List<StoredMatch> load(String clientId) {
            if (failing) {
                throw new MatchStoreException("Disk unreadable", null);
            }
            loaded.add(clientId);
            return rows.stream().filter(row -> row.clientId().equals(clientId)).toList();
        }

        @Override
        public void delete(String clientId, long matchId) {
            // No test of these deletes a match
        }

        @Override
        public void write(StoredMatch match) {
            fail("Loading mustn't write");
        }
    }

    /**
     * A clock that only moves when the test moves it.
     */
    private static final class TestClock extends Clock {
        private Instant now = Instant.parse("2026-12-05T12:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private static MatchRepository load(StoredMatch... rows) {
        return new MatchRepository(new Rows(rows));
    }

    private static Set<Long> ids(MatchRepository repository, UUID client) {
        return repository.getMatches(client).stream().map(Match::id).collect(Collectors.toSet());
    }

    private long nextId(MatchRepository repository) {
        return repository.createMatch(client, you, them, MatchType.TEST).id();
    }

    @Test
    void loadsEachClientsMatchesAndCarriesOnNumberingThem() {
        UUID other = UUID.randomUUID();
        StoredMatch theirs = row(1, null);
        MatchRepository repository = load(row(7, null), row(2, null),
                new StoredMatch(other.toString(), 1, null, theirs.formatVersion(), theirs.json(), List.of()));

        assertEquals(Set.of(2L, 7L), ids(repository, client));
        assertEquals(Set.of(1L), ids(repository, other));
        assertEquals(8, nextId(repository));
        assertEquals(2, repository.createMatch(other, you, them, MatchType.TEST).id());
    }

    @Test
    void aFormThatStartedAMatchStillCantStartAnother() {
        UUID form = UUID.randomUUID();
        MatchRepository repository = load(row(3, form.toString()));

        assertEquals(3, repository.createMatchOnce(client, form, you, them, MatchType.TEST).id());
        assertEquals(form, repository.formToken(client, 3));
        assertEquals(Set.of(3L), ids(repository, client));
    }

    @Test
    void remembersWhichFormStartedANewMatch() {
        MatchRepository repository = load();
        UUID form = UUID.randomUUID();

        long started = repository.createMatchOnce(client, form, you, them, MatchType.TEST).id();

        assertEquals(form, repository.formToken(client, started));
        assertNull(repository.formToken(client, nextId(repository)));
        assertNull(repository.formToken(UUID.randomUUID(), started));
    }

    @Test
    void theLaterOfAFormsTwoMatchesIsTheOneItStarted() {
        UUID form = UUID.randomUUID();

        MatchRepository repository = load(row(5, form.toString()), row(4, form.toString()));

        assertEquals(5, repository.createMatchOnce(client, form, you, them, MatchType.TEST).id());
    }

    @Test
    void skipsRowsThatCantBeReadButKeepsTheirIds() {
        UUID form = UUID.randomUUID();
        StoredMatch good = row(1, null);
        String id = client.toString();

        MatchRepository repository = load(good,
                new StoredMatch(id, 2, form.toString(), MatchMapper.FORMAT_VERSION, "not JSON", List.of()),
                new StoredMatch(id, 3, null, MatchMapper.FORMAT_VERSION + 1, good.json(), List.of()),
                // The JSON is for match 1, not this row's match
                new StoredMatch(id, 4, null, MatchMapper.FORMAT_VERSION, good.json(), List.of()),
                new StoredMatch(id, 5, "not a token", MatchMapper.FORMAT_VERSION, row(5, null).json(), List.of()),
                new StoredMatch(id, 6, null, MatchMapper.FORMAT_VERSION, "null", List.of()),
                // Saved in an older format, which isn't read
                new StoredMatch(id, 10, null, 1, "{}", List.of()));

        assertEquals(Set.of(1L), ids(repository, client));
        // The form whose match can't be read may start another
        assertEquals(11, repository.createMatchOnce(client, form, you, them, MatchType.TEST).id());
        assertEquals(12, nextId(repository));
    }

    @Test
    void aMatchSavedBeforeTheGroundWasIsLoaded() {
        StoredMatch current = row(3, null);
        String withoutGround = current.json()
                .replaceFirst(",\"ground\":\\{[^}]*},\"category\":\"MEN\",\"reserves\":\\[],\"dayNight\":false}$", "}")
                .replace(",\"nerves\":{},\"knockRisk\":0.0,\"confidence\":{},\"history\":{\"byBatter\":{}}", "")
                .replace(",\"badLight\":1.0,\"winds\":[]", "");
        assertNotEquals(current.json(), withoutGround);
        // Twenty versions back, as nerves, the category, finer attributes, retirements, fumbles, confidence, captains, the
        // history between the players, the difficulty, the user's new balls, batting preferences, the bowlers'
        // detail, their variations, what happens to a tie, the bad light to expect, the umpires' rare calls, day-night
        // matches, the rollers, the wind and then the kinds of shot were saved after the ground
        StoredMatch older = new StoredMatch(current.clientId(), 3, null, MatchMapper.FORMAT_VERSION - 20,
                withoutGround, current.inningses());

        MatchRepository repository = load(row(1, null), older);

        assertEquals(Set.of(1L, 3L), ids(repository, client));
    }

    @Test
    void aMatchSavedInAFormatTooOldToReadIsSkippedButKeepsItsId() {
        StoredMatch current = row(3, null);
        StoredMatch older = new StoredMatch(current.clientId(), 3, null, 13,
                current.json(), current.inningses());

        MatchRepository repository = load(row(1, null), older);

        assertEquals(Set.of(1L), ids(repository, client));
        assertEquals(4, nextId(repository));
    }

    @Test
    void aClientsMatchesAreLoadedWhenItsFirstSeen() {
        UUID other = UUID.randomUUID();
        StoredMatch theirs = new StoredMatch(other.toString(), 1, null, MatchMapper.FORMAT_VERSION, row(1, null).json(),
                List.of());
        Rows rows = new Rows(row(1, null), theirs);
        MatchRepository repository = new MatchRepository(rows);
        assertEquals(List.of(), rows.loaded, "nothing is loaded at startup");

        assertEquals(Set.of(1L), ids(repository, client));
        assertNotNull(repository.getMatch(client, 1));
        assertEquals(List.of(client.toString()), rows.loaded, "only once");
        assertEquals(Set.of(1L), ids(repository, other));
        assertEquals(List.of(client.toString(), other.toString()), rows.loaded);
    }

    @Test
    void aClientWhoseMatchesCantBeLoadedIsTriedAgain() {
        Rows rows = new Rows(row(3, null));
        MatchRepository repository = new MatchRepository(rows);
        rows.failing = true;

        assertThrows(MatchStore.MatchStoreException.class, () -> ids(repository, client));
        assertThrows(MatchStore.MatchStoreException.class, () -> nextId(repository),
                "a new match mustn't take the id of one that couldn't be loaded");
        rows.failing = false;

        assertEquals(Set.of(3L), ids(repository, client));
        assertEquals(4, nextId(repository));
    }

    @Test
    void anIdleClientIsDroppedAndLoadedAgainWhenItComesBack() {
        Rows rows = new Rows(row(1, null));
        TestClock clock = new TestClock();
        MatchRepository repository = new MatchRepository(rows, clock);
        Duration idle = Duration.ofMinutes(30);
        Match first = repository.getMatch(client, 1);

        clock.advance(Duration.ofMinutes(29));
        assertEquals(List.of(), repository.idleClients(idle));
        assertFalse(repository.evictIfIdle(client, idle));
        clock.advance(Duration.ofMinutes(1));
        assertEquals(List.of(client), repository.idleClients(idle));
        assertTrue(repository.evictIfIdle(client, idle));
        assertEquals(List.of(), repository.idleClients(idle));
        assertFalse(repository.evictIfIdle(client, idle), "it's gone already");

        Match reloaded = repository.getMatch(client, 1);
        assertEquals(2, rows.loaded.size());
        assertNotSame(first, reloaded);
        assertEquals(first, reloaded);
    }

    @Test
    void aClientUsedAgainIsntDropped() {
        TestClock clock = new TestClock();
        MatchRepository repository = new MatchRepository(new Rows(), clock);
        Duration idle = Duration.ofMinutes(30);
        nextId(repository);
        clock.advance(Duration.ofHours(1));
        assertEquals(List.of(client), repository.idleClients(idle));

        repository.getMatches(client);

        assertFalse(repository.evictIfIdle(client, idle));
        assertEquals(Set.of(1L), ids(repository, client), "the match it made is still there");
    }

    @Test
    void aRequestWaitingOnALoadThatFailsLoadsTheMatchesItself() throws InterruptedException {
        CountDownLatch loading = new CountDownLatch(1);
        CountDownLatch fail = new CountDownLatch(1);
        List<String> loads = new CopyOnWriteArrayList<>();
        MatchRepository repository = new MatchRepository(new MatchStore() {
            @Override
            public List<StoredMatch> load(String clientId) {
                loads.add(clientId);
                if (loads.size() == 1) {
                    loading.countDown();
                    await(fail);
                    throw new MatchStoreException("Disk unreadable", null);
                }
                return List.of();
            }

            @Override
            public void delete(String clientId, long matchId) {
                // No test of these deletes a match
            }

            @Override
            public void write(StoredMatch match) {
            }
        });
        Thread failing = new Thread(() -> assertThrows(MatchStoreException.class, () -> ids(repository, client)));
        failing.start();
        await(loading);
        long[] created = new long[1];
        Thread waiting = new Thread(() -> created[0] = nextId(repository));
        waiting.start();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (waiting.getState() != Thread.State.BLOCKED && System.nanoTime() < deadline) {
            Thread.onSpinWait();
        }
        assertEquals(Thread.State.BLOCKED, waiting.getState(), "it waits for the first load");

        fail.countDown();
        failing.join();
        waiting.join();

        assertEquals(Set.of(created[0]), ids(repository, client), "the match it made is the one kept");
        assertEquals(2, loads.size());
    }

    private static void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(10, TimeUnit.SECONDS));
        } catch (InterruptedException e) {
            throw new AssertionError(e);
        }
    }
}
