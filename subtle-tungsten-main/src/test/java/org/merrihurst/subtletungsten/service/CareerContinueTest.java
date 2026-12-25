package org.merrihurst.subtletungsten.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.merrihurst.career.Career;
import org.merrihurst.career.Decision;
import org.merrihurst.career.UserEvents;
import org.merrihurst.career.Worlds;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.store.CareerStore;
import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.merrihurst.subtletungsten.repository.CareerRepository.Change;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Continue and simulating go on to the user's next match with nothing left running, so every page shows all that has
 * been played as soon as the call returns.
 */
class CareerContinueTest {

    private final UUID client = UUID.randomUUID();
    private final CareerRepository careers = new CareerRepository(CareerStore.NONE);
    private final CareerService service = new CareerService(careers, Worlds.QUICK, null, null,
            Worlds.own(Worlds.QUICK));

    @BeforeEach
    void startACareer() {
        careers.start(client, Worlds.founded().withId(UUID.randomUUID()));
    }

    private Career career() {
        return careers.get(client).orElseThrow();
    }

    private static long fixtureOf(Decision decision) {
        return assertInstanceOf(Decision.OwnFixture.class, decision).fixture().id();
    }

    @Test
    void continueStopsAtTheUsersMatchWithTheRestOfItsWeekPlayed() {
        fixtureOf(service.continueCareer(client));
        assertFalse(career().decided().isEmpty(), "the other clubs' results are in already");
    }

    @Test
    void simulatingGoesOnToTheNextMatchWithTheResultsShown() {
        Decision next = service.continueCareer(client);
        int week = career().week();
        java.util.List<Long> simulated = new java.util.ArrayList<>();
        // A week may have two of the user's fixtures, and is played once both have been seen to
        while (career().week() == week) {
            long fixture = fixtureOf(next);
            simulated.add(fixture);
            next = service.simulateOwn(client, fixture);
        }
        assertInstanceOf(Decision.OwnFixture.class, next, "Continue went on to the next match");
        java.util.Set<Long> results = career().competition().results().stream().map(FixtureResult::fixtureId)
                .collect(java.util.stream.Collectors.toSet());
        assertTrue(results.containsAll(simulated), "the simulated matches' results are there to show");
    }

    @Test
    void theWeeksComeOutAsTheyWouldWithoutDecidingAhead() {
        long fixture = fixtureOf(service.continueCareer(client));
        Career waiting = career();
        Career expected = Worlds.QUICK.advance(Worlds.QUICK.simulateOwn(waiting.withoutDecided(), fixture),
                UserEvents.NONE).career();
        careers.update(client, _ -> Change.of(waiting, null));
        service.simulateOwn(client, fixture);
        assertEquals(expected.week(), career().week());
        assertEquals(expected.competition(), career().withoutDecided().competition());
        assertEquals(expected.squads(), career().squads());
    }
}
