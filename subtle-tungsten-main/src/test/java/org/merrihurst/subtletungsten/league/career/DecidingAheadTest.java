package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.merrihurst.subtletungsten.persistence.CareerStore;
import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.merrihurst.subtletungsten.repository.CareerRepository.Change;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.*;

@Timeout(60)
class DecidingAheadTest {

    private final UUID client = UUID.randomUUID();
    private final CareerRepository careers = new CareerRepository(CareerStore.NONE);
    private final Queue<Runnable> queued = new ArrayDeque<>();

    @BeforeEach
    void startACareer() {
        careers.start(client, Worlds.founded().withId(UUID.randomUUID()));
    }

    private DecidingAhead ahead(Executor executor) {
        return new DecidingAhead(careers, Worlds.QUICK, executor, Duration.ofSeconds(30));
    }

    private CareerService service(DecidingAhead ahead) {
        return new CareerService(careers, Worlds.QUICK, null, null, ahead);
    }

    private Career career() {
        return careers.get(client).orElseThrow();
    }

    private void change(UnaryOperator<Career> change) {
        careers.update(client, current -> Change.of(change.apply(current.orElseThrow()), null));
    }

    private static long fixtureOf(Decision decision) {
        return assertInstanceOf(Decision.OwnFixture.class, decision).fixture().id();
    }

    /** Plays the first week with nothing decided ahead, to compare with. */
    private Career playedWithoutDecidingAhead() {
        CareerService service = service(ahead(_ -> { }));
        long fixture = fixtureOf(service.continueCareer(client));
        Career waiting = career();
        Career played = Worlds.QUICK.advance(Worlds.QUICK.simulateOwn(waiting, fixture), _ -> java.util.Optional.empty())
                .career();
        change(_ -> waiting);
        return played;
    }

    @Test
    void theResultsAreAppliedOnceAndASecondSubmissionDoesNothing() {
        DecidingAhead ahead = ahead(queued::add);
        service(ahead).continueCareer(client);
        ahead.submit(client);
        assertEquals(1, queued.size());
        assertTrue(ahead.running(client));

        queued.remove().run();
        Career decided = career();
        assertFalse(decided.decided().isEmpty());
        assertFalse(ahead.running(client));
        ahead.submit(client);
        assertTrue(queued.isEmpty(), "nothing is left to decide");
        assertEquals(decided, career());
    }

    @Test
    void aResultIsDroppedWhenTheCareerHasMovedOn() {
        service(ahead(_ -> { })).continueCareer(client);
        Career snapshot = career();
        var decided = Worlds.QUICK.decideAhead(snapshot, () -> false);
        assertFalse(decided.isEmpty());

        Career nextWeek = snapshot.at(snapshot.season(), snapshot.week() + 1);
        assertSame(nextWeek, Worlds.QUICK.withDecided(nextWeek, snapshot, decided));
        Career resigned = Worlds.QUICK.resign(snapshot);
        assertSame(resigned, Worlds.QUICK.withDecided(resigned, snapshot, decided));
        Career replaced = snapshot.withId(UUID.randomUUID());
        assertSame(replaced, Worlds.QUICK.withDecided(replaced, snapshot, decided));
    }

    @Test
    void aCancelledJobDecidesNothing() {
        DecidingAhead ahead = ahead(queued::add);
        service(ahead).continueCareer(client);
        ahead.cancel(client);
        queued.remove().run();
        assertTrue(career().decided().isEmpty());
        assertFalse(ahead.running(client));
    }

    @Test
    void jobsRunAtOnceGiveTheSameWeek() {
        Career expected = playedWithoutDecidingAhead();
        CareerService service = service(ahead(Runnable::run));
        long fixture = fixtureOf(service.continueCareer(client));
        assertFalse(career().decided().isEmpty());
        service.simulateOwn(client, fixture);
        assertEquals(expected.competition(), career().withoutDecided().competition());
        assertEquals(expected.squads(), career().squads());
    }

    @Test
    void simulatingWhileAJobIsInFlightWaitsForIt() throws InterruptedException {
        Career expected = playedWithoutDecidingAhead();
        CountDownLatch release = new CountDownLatch(1);
        CareerService service = service(ahead(job -> Thread.ofPlatform().start(() -> {
            try {
                release.await();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            job.run();
        })));
        long fixture = fixtureOf(service.pending(client).orElseGet(() -> service.continueCareer(client)));

        Thread simulating = Thread.ofPlatform().start(() -> service.simulateOwn(client, fixture));
        assertFalse(simulating.join(Duration.ofMillis(200)), "it waits for the job");
        release.countDown();
        assertTrue(simulating.join(Duration.ofSeconds(30)));
        assertEquals(expected.competition(), career().withoutDecided().competition());
        assertEquals(expected.squads(), career().squads());
    }
}
