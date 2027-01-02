package org.merrihurst.subtletungsten.match;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.merrihurst.subtletungsten.api.dto.Position;
import org.merrihurst.subtletungsten.engine.InningsCalculator;
import org.merrihurst.subtletungsten.engine.OverCalculator;
import org.merrihurst.subtletungsten.engine.ball.BallCalculator;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.Toss;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.persistence.MatchMapper;
import org.merrihurst.subtletungsten.persistence.MatchStore;
import org.merrihurst.subtletungsten.persistence.MatchStore.StoredInnings;
import org.merrihurst.subtletungsten.persistence.MatchStore.StoredMatch;
import org.merrihurst.subtletungsten.persistence.MatchStore.StoredOver;
import org.merrihurst.subtletungsten.persistence.SqliteMatchStore;
import org.merrihurst.subtletungsten.repository.MatchRepository;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class MatchSavingTest {

    private final Team you = team("You", 1);
    private final Team them = team("Them", 2);
    private final UUID client = UUID.randomUUID();

    /** Every ball is a dot unless the test says otherwise. */
    private BallCalculator ballCalculator = d -> new BallResult(0, false, d.batter(), null);

    private final TestClock clock = new TestClock();
    private MatchRepository repository;

    /**
     * A clock that only moves when the test moves it, to tell how long a client has been idle.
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
    private MatchService service;
    private MatchSetup setup;

    /**
     * A store that can be told to fail, which remembers what it was given, and puts it together as the real one does.
     */
    private static class FlakyStore implements MatchStore {
        private final List<StoredMatch> written = new CopyOnWriteArrayList<>();
        private final Map<Long, StoredMatch> stored = new ConcurrentHashMap<>();
        private volatile boolean failing;
        private volatile Runnable beforeWriting = () -> {
        };

        @Override
        public List<StoredMatch> load(String clientId) {
            return stored.values().stream().filter(match -> match.clientId().equals(clientId)).toList();
        }

        @Override
        public void delete(String clientId, long matchId) {
            stored.remove(matchId);
        }

        @Override
        public void write(StoredMatch match) {
            beforeWriting.run();
            if (failing) {
                throw new MatchStoreException("Disk full", null);
            }
            written.add(match);
            stored.merge(match.matchId(), match, FlakyStore::merged);
        }

        /**
         * @return the rows stored once {@code change} has been written over {@code before}
         */
        private static StoredMatch merged(StoredMatch before, StoredMatch change) {
            SortedMap<Integer, StoredInnings> inningses = new TreeMap<>();
            before.inningses().forEach(innings -> inningses.put(innings.index(), innings));
            for (StoredInnings innings : change.inningses()) {
                SortedMap<Integer, StoredOver> overs = new TreeMap<>();
                StoredInnings old = inningses.get(innings.index());
                if (old != null) {
                    old.overs().forEach(over -> overs.put(over.index(), over));
                }
                innings.overs().forEach(over -> overs.put(over.index(), over));
                inningses.put(innings.index(), new StoredInnings(innings.index(), innings.json(),
                        List.copyOf(overs.values())));
            }
            return new StoredMatch(change.clientId(), change.matchId(), change.formToken(), change.formatVersion(),
                    change.json(), List.copyOf(inningses.values()));
        }
    }

    /**
     * Checks that what the store holds would bring the match back as it is.
     */
    private void assertStored(FlakyStore store, long id, String message) {
        Match decoded = MatchMapper.decode(store.stored.get(id));
        assertEquals(MatchMapper.toSaved(repository.getMatch(client, id)), MatchMapper.toSaved(decoded), message);
        assertEquals(repository.getMatch(client, id).weather(), decoded.weather(), message);
    }

    private void assertStored(FlakyStore store, long id) {
        assertStored(store, id, null);
    }

    private static Team team(String name, long id) {
        return Teams.numbered(name, id, name, (i, b) -> b.keeper(i == 1));
    }

    private MatchService service(MatchStore store, int alertThreshold) {
        return service(store, new MatchSaver(store, alertThreshold, Runnable::run));
    }

    private MatchService service(MatchStore store, MatchSaver saver) {
        repository = new MatchRepository(store, clock);
        CoinToss heads = new CoinToss() {
            @Override
            public Toss.Coin flip() {
                return Toss.Coin.HEADS;
            }
        };
        service = new MatchService(repository,
                new InningsCalculator(new OverCalculator(d -> ballCalculator.calculateBall(d))),
                new RulebookCaptain(), saver);
        setup = new MatchSetup(service, repository, heads);
        return service;
    }

    private Position at(long id) {
        return InningsView.position(repository.getMatch(client, id));
    }

    private long youBatting() {
        long id = setup.createMatch(client, you, them, MatchType.TEST).id();
        setup.toss(client, id, Toss.Coin.HEADS);
        setup.startInnings(client, id, you.id(), them.id());
        return id;
    }

    private static InningsView view(MatchService.Reply reply) {
        return assertInstanceOf(MatchService.Reply.InPlay.class, reply).view();
    }

    /**
     * Checks that a restart now would bring the match back as it is.
     */
    private void assertSaved(Path file, long id) {
        MatchRepository restarted = new MatchRepository(new SqliteMatchStore(file.toString()));
        Match loaded = restarted.getMatch(client, id);
        assertNotNull(loaded, "the match was saved");
        assertEquals(MatchMapper.toSaved(repository.getMatch(client, id)), MatchMapper.toSaved(loaded));
        assertEquals(repository.getMatch(client, id).weather(), loaded.weather());
        assertEquals(repository.formToken(client, id), restarted.formToken(client, id));
    }

    @Test
    void everyChangeIsSaved(@TempDir Path directory) {
        Path file = directory.resolve("matches.db");
        service(new SqliteMatchStore(file.toString()), 1);
        assertSaved(file, setup.createMatch(client, you, them, MatchType.TEST).id());

        UUID form = UUID.randomUUID();
        long id = setup.createMatch(client, form, you, them, MatchType.TEST).id();
        assertSaved(file, id);
        setup.createMatch(client, form, new Team(you.players().reversed(), you.name(), you.id()), them,
                MatchType.TEST);
        assertSaved(file, id);
        setup.toss(client, id, Toss.Coin.HEADS);
        assertSaved(file, id);
        setup.startInnings(client, id, you.id(), them.id());
        assertSaved(file, id);

        // A wicket off the first ball stops the over for the next batter
        List<BallResult> bowled = new ArrayList<>();
        ballCalculator = d -> {
            BallResult ball = bowled.isEmpty() ? new BallResult(0, true, d.batter(), WicketType.BOWLED)
                    : new BallResult(1, false, d.batter(), null);
            bowled.add(ball);
            return ball;
        };
        InningsView stopped = view(service.handle(client, id, at(id), new MatchCommand.NextOver()));
        assertFalse(stopped.batterChoices().isEmpty());
        assertSaved(file, id);
        service.handle(client, id, at(id), new MatchCommand.NextBatter(stopped.batterChoices().getLast().name(), BattingAggression.DEFEND));
        assertSaved(file, id);
        String striker = repository.getMatch(client, id).getLatestInnings().nextStriker().name();
        view(service.handle(client, id, at(id), new MatchCommand.SetAggression(striker, BattingAggression.ATTACK)));
        assertSaved(file, id);
        service.handle(client, id, at(id), new MatchCommand.NextOver());
        service.handle(client, id, at(id), new MatchCommand.NextOver());
        assertSaved(file, id);
        // A Test side can't declare before it has batted a while
        ballCalculator = d -> new BallResult(0, false, d.batter(), null);
        while (!repository.getMatch(client, id).getLatestInnings().canDeclare()) {
            view(service.handle(client, id, at(id), new MatchCommand.NextOver()));
        }
        assertInstanceOf(MatchService.Reply.InningsComplete.class, service.handle(client, id, at(id), new MatchCommand.Declare()));
        assertSaved(file, id);

        setup.startInnings(client, id, them.id(), you.id());
        service.handle(client, id, at(id), new MatchCommand.Bowl("You2"));
        assertSaved(file, id);
    }

    @Test
    void aSaveOnlyWritesWhatsNew() {
        FlakyStore store = new FlakyStore();
        service(store, 1);
        long id = youBatting();
        service.handle(client, id, at(id), new MatchCommand.NextOver());
        service.handle(client, id, at(id), new MatchCommand.NextOver());

        StoredMatch last = store.written.getLast();
        assertEquals(1, last.inningses().size());
        assertEquals(List.of(1), last.inningses().getFirst().overs().stream().map(StoredOver::index).toList());
        assertStored(store, id);

        while (!repository.getMatch(client, id).getLatestInnings().canDeclare()) {
            service.handle(client, id, at(id), new MatchCommand.NextOver());
        }
        service.handle(client, id, at(id), new MatchCommand.Declare());
        assertEquals(List.of(0), store.written.getLast().inningses().stream().map(StoredInnings::index).toList());
        setup.startInnings(client, id, them.id(), you.id());
        StoredMatch started = store.written.getLast();
        assertEquals(List.of(0, 1), started.inningses().stream().map(StoredInnings::index).toList());
        assertEquals(List.of(), started.inningses().getFirst().overs(), "the first innings' overs are stored already");
        assertStored(store, id);
    }

    @Test
    void requestsThatChangeNothingArentSaved() {
        FlakyStore store = new FlakyStore();
        service(store, 1);
        long id = youBatting();
        Position before = at(id);
        service.handle(client, id, before, new MatchCommand.NextOver());
        int saves = store.written.size();

        service.handle(client, id, null, new MatchCommand.State());
        service.inningsInPlay(client, id);
        assertInstanceOf(MatchService.Reply.Refused.class, service.handle(client, id, before, new MatchCommand.NextOver()));
        assertInstanceOf(MatchService.Reply.Refused.class, service.handle(client, id, at(id), new MatchCommand.Bowl("You2")));
        assertInstanceOf(MatchService.Reply.MovedOn.class, service.handle(client, id, new Position(9, 0), new MatchCommand.NextOver()));

        assertEquals(saves, store.written.size());
    }

    @Test
    void theUserIsWarnedOnceEnoughSavesInARowHaveFailed() {
        FlakyStore store = new FlakyStore();
        service(store, 3);
        long id = youBatting();
        store.failing = true;

        assertNull(view(service.handle(client, id, at(id), new MatchCommand.NextOver())).saveWarning());
        assertNull(view(service.handle(client, id, at(id), new MatchCommand.NextOver())).saveWarning());
        assertNull(service.saveWarning(client, id));
        InningsView third = view(service.handle(client, id, at(id), new MatchCommand.NextOver()));

        assertEquals(MatchSaver.NOT_SAVED, third.saveWarning());
        assertEquals(MatchSaver.NOT_SAVED, third.toMatchState().saveWarning());
        assertEquals(MatchSaver.NOT_SAVED, view(service.handle(client, id, null, new MatchCommand.State())).saveWarning());
        assertEquals(MatchSaver.NOT_SAVED, service.inningsInPlay(client, id).saveWarning());
        assertEquals(MatchSaver.NOT_SAVED, setup.startInnings(client, id, you.id(), them.id()).saveWarning());
        assertEquals(4, view(service.handle(client, id, at(id), new MatchCommand.NextOver())).oversBowled(), "play goes on");

        store.failing = false;
        InningsView saved = view(service.handle(client, id, at(id), new MatchCommand.NextOver()));
        assertNull(saved.saveWarning());
        assertNull(service.saveWarning(client, id));
        assertStored(store, id);
        assertEquals(5, store.written.getLast().inningses().getLast().overs().size(),
                "the overs the failed saves missed are written too");

        // A success starts the count again
        store.failing = true;
        service.handle(client, id, at(id), new MatchCommand.NextOver());
        service.handle(client, id, at(id), new MatchCommand.NextOver());
        assertNull(service.saveWarning(client, id));
    }

    @Test
    void eachMatchCountsItsOwnFailures() {
        FlakyStore store = new FlakyStore();
        service(store, 2);
        long first = setup.createMatch(client, you, them, MatchType.TEST).id();
        store.failing = true;
        long second = setup.createMatch(client, you, them, MatchType.TEST).id();
        setup.toss(client, first, Toss.Coin.HEADS);

        assertNull(service.saveWarning(client, first));
        assertNull(service.saveWarning(client, second));
        setup.toss(client, second, Toss.Coin.HEADS);
        assertNull(service.saveWarning(client, first));
        assertEquals(MatchSaver.NOT_SAVED, service.saveWarning(client, second));
        assertNull(service.saveWarning(UUID.randomUUID(), second), "another client's match");
    }

    @Test
    void theThresholdMustBeAtLeastOne() {
        assertThrows(IllegalArgumentException.class, () -> new MatchSaver(MatchStore.NONE, 0, Runnable::run));
    }

    @Test
    void anOlderSaveCantOverwriteANewerOne() throws InterruptedException {
        FlakyStore store = new FlakyStore();
        service(store, 1);
        long id = youBatting();
        Position position = at(id);
        CountDownLatch writing = new CountDownLatch(1);
        CountDownLatch finish = new CountDownLatch(1);
        store.beforeWriting = () -> {
            if (writing.getCount() > 0) {
                writing.countDown();
                await(finish);
            }
        };

        Thread slow = new Thread(() -> service.handle(client, id, position, new MatchCommand.SetAggression("You1", BattingAggression.ATTACK)));
        slow.start();
        await(writing);
        // The slow write holds up neither reading the match nor its lock
        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> view(service.handle(client, id, null, new MatchCommand.State())));
        Thread next = new Thread(() -> service.handle(client, id, position, new MatchCommand.SetAggression("You2", BattingAggression.DEFEND)));
        next.start();
        awaitBlocked(next);
        finish.countDown();
        slow.join();
        next.join();

        assertStored(store, id);
        assertTrue(store.written.getLast().inningses().getLast().json().contains("DEFEND"));
    }

    @Test
    void nothingIsWrittenWhileTheInningsIsLocked() {
        FlakyStore store = new FlakyStore();
        service(store, 1);
        long id = youBatting();
        List<Boolean> locked = new ArrayList<>();
        store.beforeWriting = () -> locked.add(Thread.holdsLock(repository.getMatch(client, id).getLatestInnings()));

        service.handle(client, id, at(id), new MatchCommand.NextOver());
        setup.startInnings(client, id, you.id(), them.id());
        store.failing = true;
        service.handle(client, id, at(id), new MatchCommand.NextOver());
        service.retryFailedSave(client, id);

        assertEquals(List.of(false, false, false, false), locked);
    }

    @Test
    void aFailedLastSaveIsRetriedWhenTheMatchIsViewed() {
        FlakyStore store = new FlakyStore();
        service(store, 10);
        long id = youBatting();
        while (!repository.getMatch(client, id).getLatestInnings().canDeclare()) {
            service.handle(client, id, at(id), new MatchCommand.NextOver());
        }
        store.failing = true;
        assertInstanceOf(MatchService.Reply.InningsComplete.class, service.handle(client, id, at(id), new MatchCommand.Declare()));
        store.failing = false;
        int saves = store.written.size();

        setup.afterInnings(client, id);

        assertEquals(saves + 1, store.written.size());
        assertStored(store, id);
        setup.afterInnings(client, id);
        service.retryFailedSave(client, id);
        assertEquals(saves + 1, store.written.size(), "there's nothing left to save");
    }

    @Test
    void viewingTheInningsRetriesAFailedSave() {
        FlakyStore store = new FlakyStore();
        service(store, 1);
        long id = youBatting();
        store.failing = true;
        service.handle(client, id, at(id), new MatchCommand.NextOver());
        store.failing = false;
        int saves = store.written.size();

        assertNull(service.inningsInPlay(client, id).saveWarning(), "the page shows how the retry went");

        assertEquals(saves + 1, store.written.size());
        service.inningsInPlay(client, id);
        assertEquals(saves + 1, store.written.size());
    }

    @Test
    void aMatchDeletedWhileASaveWaitsIsntPutBack() {
        FlakyStore store = new FlakyStore();
        List<Runnable> waiting = new ArrayList<>();
        MatchSaver saver = new MatchSaver(store, 1, waiting::add);
        service = service(store, saver);
        long id = youBatting();
        long kept = youBatting();
        waiting.forEach(Runnable::run);
        waiting.clear();
        assertEquals(Set.of(id, kept), store.stored.keySet());
        service.save(client, id);

        service.delete(client, Set.of(id), Set.of());
        waiting.forEach(Runnable::run);

        assertEquals(Set.of(kept), store.stored.keySet());
        assertTrue(saver.settled(client), "nothing is left to hold up dropping the client's matches");
        assertThrows(MatchService.RequestRefused.class, () -> service.match(client, id));
    }

    @Test
    void viewingASavedMatchWritesNothing() {
        FlakyStore store = new FlakyStore();
        service(store, 1);
        long id = youBatting();
        int saves = store.written.size();

        service.inningsInPlay(client, id);
        service.retryFailedSave(client, id);
        service.retryFailedSave(client, 99);

        assertEquals(saves, store.written.size());
    }

    @Test
    void failedRetriesCountTowardsTheWarning() {
        FlakyStore store = new FlakyStore();
        service(store, 3);
        long id = youBatting();
        store.failing = true;
        service.handle(client, id, at(id), new MatchCommand.NextOver());

        assertNull(service.inningsInPlay(client, id).saveWarning());
        assertEquals(MatchSaver.NOT_SAVED, service.inningsInPlay(client, id).saveWarning());

        store.failing = false;
        service.retryFailedSave(client, id);
        assertNull(service.saveWarning(client, id));
    }

    @Test
    void aRetryWaitingBehindASuccessfulSaveWritesNothing() throws InterruptedException {
        FlakyStore store = new FlakyStore();
        service(store, 1);
        long id = youBatting();
        Position position = at(id);
        store.failing = true;
        service.handle(client, id, position, new MatchCommand.SetAggression("You1", BattingAggression.ATTACK));
        store.failing = false;
        int saves = store.written.size();
        CountDownLatch writing = new CountDownLatch(1);
        CountDownLatch finish = new CountDownLatch(1);
        store.beforeWriting = () -> {
            writing.countDown();
            await(finish);
        };

        Thread save = new Thread(() -> service.handle(client, id, position, new MatchCommand.SetAggression("You2", BattingAggression.DEFEND)));
        save.start();
        await(writing);
        Thread retry = new Thread(() -> service.retryFailedSave(client, id));
        retry.start();
        awaitBlocked(retry);
        finish.countDown();
        save.join();
        retry.join();

        assertEquals(saves + 1, store.written.size());
    }

    /**
     * Holds the writes it's given until the test runs them, as a worker would once it got to them.
     */
    private static class HeldWrites implements Executor {
        private final List<Runnable> waiting = new ArrayList<>();

        @Override
        public void execute(Runnable write) {
            waiting.add(write);
        }

        void runAll() {
            List<Runnable> writes = List.copyOf(waiting);
            waiting.clear();
            writes.forEach(Runnable::run);
        }
    }

    @Test
    void savesWaitingForAWriteAreMergedIntoIt() {
        FlakyStore store = new FlakyStore();
        HeldWrites writes = new HeldWrites();
        service(store, new MatchSaver(store, 1, writes));
        long id = youBatting();
        writes.runAll();
        int saves = store.written.size();

        service.handle(client, id, at(id), new MatchCommand.NextOver());
        service.handle(client, id, at(id), new MatchCommand.NextOver());
        service.handle(client, id, at(id), new MatchCommand.NextOver());
        assertEquals(saves, store.written.size(), "the requests don't write");
        assertEquals(1, writes.waiting.size());
        writes.runAll();

        assertEquals(saves + 1, store.written.size());
        assertStored(store, id);
    }

    @Test
    void aChangeMadeOnceAWriteHasStartedIsWrittenAfterIt() {
        FlakyStore store = new FlakyStore();
        HeldWrites writes = new HeldWrites();
        service(store, new MatchSaver(store, 1, writes));
        long id = youBatting();
        writes.runAll();
        // Another request bowls once the snapshot has been taken, but before it's written
        store.beforeWriting = () -> {
            store.beforeWriting = () -> {
            };
            service.handle(client, id, at(id), new MatchCommand.NextOver());
        };
        service.handle(client, id, at(id), new MatchCommand.NextOver());
        writes.runAll();
        assertEquals(1, writes.waiting.size(), "the later change waits for a write of its own");
        writes.runAll();

        assertEquals(2, repository.getMatch(client, id).getLatestInnings().getOvers().size());
        assertStored(store, id);
    }

    @Test
    void aRetryJoinsASaveThatsWaiting() {
        FlakyStore store = new FlakyStore();
        HeldWrites writes = new HeldWrites();
        service(store, new MatchSaver(store, 1, writes));
        long id = youBatting();
        store.failing = true;
        writes.runAll();
        store.failing = false;
        int saves = store.written.size();

        assertNotNull(service.inningsInPlay(client, id).saveWarning(), "the page doesn't wait for the retry");
        service.handle(client, id, at(id), new MatchCommand.NextOver());
        assertEquals(1, writes.waiting.size());
        writes.runAll();

        assertEquals(saves + 1, store.written.size());
        assertNull(service.saveWarning(client, id));
    }

    @Test
    void closingWritesTheSavesStillWaiting() throws InterruptedException {
        FlakyStore store = new FlakyStore();
        MatchSaver saver = new MatchSaver(store, 1, 1);
        service(store, saver);
        long first = youBatting();
        long second = youBatting();
        service.handle(client, first, at(first), new MatchCommand.NextOver());
        service.handle(client, second, at(second), new MatchCommand.NextOver());

        saver.close();
        assertStored(store, first);
        assertStored(store, second);

        service.handle(client, first, at(first), new MatchCommand.NextOver());
        assertStored(store, first, "once the workers have stopped, the request writes its change itself");
    }

    @Test
    void closingASaverThatWritesAtOnceChangesNothing() throws InterruptedException {
        FlakyStore store = new FlakyStore();
        MatchSaver saver = new MatchSaver(store, 1, Runnable::run);
        saver.close();
        service(store, saver);
        youBatting();
        assertFalse(store.written.isEmpty());
    }

    private IdleClientEvictor evictor(MatchSaver saver) {
        return new IdleClientEvictor(repository, saver, Duration.ofMinutes(30), null);
    }

    @Test
    void anIdleClientsSavedMatchesAreDroppedAndComeBackTheSame() {
        FlakyStore store = new FlakyStore();
        MatchSaver saver = new MatchSaver(store, 1, Runnable::run);
        service(store, saver);
        long id = youBatting();
        service.handle(client, id, at(id), new MatchCommand.NextOver());
        Match before = repository.getMatch(client, id);
        clock.advance(Duration.ofMinutes(31));

        evictor(saver).evictIdleClients();

        Match after = repository.getMatch(client, id);
        assertNotSame(before, after);
        assertEquals(MatchMapper.toSaved(before), MatchMapper.toSaved(after));
        service.handle(client, id, at(id), new MatchCommand.NextOver());
        assertStored(store, id);
        assertEquals(2, store.written.getLast().inningses().getFirst().overs().size(),
                "the saver forgot the match, so its first save since writes it in full");
    }

    @Test
    void anIdleClientWithPlayStillToSaveIsKept() {
        FlakyStore store = new FlakyStore();
        MatchSaver saver = new MatchSaver(store, 10, Runnable::run);
        service(store, saver);
        long id = youBatting();
        store.failing = true;
        service.handle(client, id, at(id), new MatchCommand.NextOver());
        Match unsaved = repository.getMatch(client, id);
        clock.advance(Duration.ofHours(1));

        evictor(saver).evictIdleClients();

        assertSame(unsaved, repository.getMatch(client, id));
        store.failing = false;
        service.retryFailedSave(client, id);
        assertStored(store, id);
    }

    @Test
    void aSaveWaitingToBeWrittenKeepsTheClient() {
        FlakyStore store = new FlakyStore();
        HeldWrites writes = new HeldWrites();
        MatchSaver saver = new MatchSaver(store, 1, writes);
        service(store, saver);
        long id = youBatting();
        Match waiting = repository.getMatch(client, id);
        clock.advance(Duration.ofHours(1));

        evictor(saver).evictIdleClients();

        assertSame(waiting, repository.getMatch(client, id));
        writes.runAll();
        assertStored(store, id);
    }

    @Test
    void theIdleTimeMustBePositive() {
        service(MatchStore.NONE, 1);
        MatchSaver saver = new MatchSaver(MatchStore.NONE, 1, Runnable::run);
        assertThrows(IllegalArgumentException.class, () -> new IdleClientEvictor(repository, saver, 0));
    }

    @Test
    void closingStopsTheTimer() {
        service(MatchStore.NONE, 1);
        IdleClientEvictor evictor = new IdleClientEvictor(repository, new MatchSaver(MatchStore.NONE, 1, Runnable::run),
                30);
        evictor.start();
        assertDoesNotThrow(evictor::close);
        IdleClientEvictor unstarted = evictor(new MatchSaver(MatchStore.NONE, 1, Runnable::run));
        unstarted.start();
        assertDoesNotThrow(unstarted::close);
    }

    @Test
    void thereMustBeAWorker() {
        assertThrows(IllegalArgumentException.class, () -> new MatchSaver(MatchStore.NONE, 1, 0));
    }

    private static void awaitBlocked(Thread thread) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (thread.getState() != Thread.State.BLOCKED && System.nanoTime() < deadline) {
            Thread.onSpinWait();
        }
        assertEquals(Thread.State.BLOCKED, thread.getState(), "it waits for the save lock");
    }

    private static void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(10, TimeUnit.SECONDS));
        } catch (InterruptedException e) {
            throw new AssertionError(e);
        }
    }
}
