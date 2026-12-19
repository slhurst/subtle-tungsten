package org.merrihurst.subtletungsten.service;

import org.merrihurst.subtletungsten.league.career.UserEvents;
import org.merrihurst.subtletungsten.league.career.Decision;
import org.merrihurst.subtletungsten.league.career.OwnFixture;
import org.merrihurst.subtletungsten.league.career.CareerEngine;
import org.merrihurst.subtletungsten.league.career.Worlds;
import org.merrihurst.subtletungsten.league.career.Career;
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
import java.util.concurrent.TimeUnit;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.spy;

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
        return ahead(Worlds.QUICK, executor);
    }

    private DecidingAhead ahead(CareerEngine engine, Executor executor) {
        return new DecidingAhead(careers, engine, executor, Duration.ofSeconds(30));
    }

    private CareerService service(DecidingAhead ahead) {
        return new CareerService(careers, Worlds.QUICK, null, null, ahead, Worlds.own(Worlds.QUICK));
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
        Career played = Worlds.QUICK.advance(Worlds.QUICK.simulateOwn(waiting, fixture), UserEvents.NONE)
                .career();
        change(_ -> waiting);
        return played;
    }

    @Test
    void theResultsAreAppliedOnceAndASecondSubmissionDoesNothing() {
        DecidingAhead ahead = ahead(queued::add);
        CareerService service = service(ahead);
        service.continueCareer(client);
        assertTrue(service.othersPending(client));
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
        Career nextSeason = snapshot.at(snapshot.season() + 1, snapshot.week());
        assertSame(nextSeason, Worlds.QUICK.withDecided(nextSeason, snapshot, decided));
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
        ahead.submit(client);
        assertEquals(1, queued.size(), "no second job until the first has stopped");
        queued.remove().run();
        assertTrue(career().decided().isEmpty());
        assertFalse(ahead.running(client));
        ahead.submit(client);
        assertEquals(1, queued.size());
    }

    @Test
    void givingUpPartWayLeavesNothingDecided() {
        service(ahead(_ -> { })).continueCareer(client);
        int[] days = {0};
        assertTrue(Worlds.QUICK.decideAhead(career(), () -> days[0]++ > 0).isEmpty());
    }

    @Test
    void aJobThatHasNotStartedIsNotWaitedFor() {
        DecidingAhead ahead = ahead(queued::add);
        CareerService service = service(ahead);
        long fixture = fixtureOf(service.continueCareer(client));
        // Its executor never runs it, so waiting for it would time the test out
        Thread simulating = Thread.ofPlatform().start(() -> service.simulateOwn(client, fixture));
        assertDoesNotThrow(() -> assertTrue(simulating.join(Duration.ofSeconds(10))));
        queued.remove().run();
        assertTrue(career().decided().isEmpty(), "it was given up on");
    }

    @Test
    void aJobWaitedForTooLongIsGivenUpOn() throws InterruptedException {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CareerEngine slow = spy(Worlds.QUICK);
        doAnswer(call -> {
            started.countDown();
            release.await();
            return call.callRealMethod();
        }).when(slow).decideAhead(any(), any());
        Thread[] worker = new Thread[1];
        DecidingAhead ahead = new DecidingAhead(careers, slow,
                job -> worker[0] = Thread.ofPlatform().start(job), Duration.ofMillis(100));
        service(ahead).continueCareer(client);
        assertTrue(started.await(30, TimeUnit.SECONDS));

        ahead.await(client);
        assertFalse(ahead.running(client));
        release.countDown();
        assertTrue(worker[0].join(Duration.ofSeconds(30)));
        assertTrue(career().decided().isEmpty());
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
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CareerEngine slow = spy(Worlds.QUICK);
        doAnswer(call -> {
            started.countDown();
            release.await();
            return call.callRealMethod();
        }).when(slow).decideAhead(any(), any());
        CareerService service = service(ahead(slow, job -> Thread.ofPlatform().start(job)));
        long fixture = fixtureOf(service.continueCareer(client));
        assertTrue(started.await(30, TimeUnit.SECONDS));

        Thread simulating = Thread.ofPlatform().start(() -> service.simulateOwn(client, fixture));
        assertFalse(simulating.join(Duration.ofMillis(200)), "it waits for the job");
        release.countDown();
        assertTrue(simulating.join(Duration.ofSeconds(30)));
        assertEquals(expected.competition(), career().withoutDecided().competition());
        assertEquals(expected.squads(), career().squads());
    }
}
