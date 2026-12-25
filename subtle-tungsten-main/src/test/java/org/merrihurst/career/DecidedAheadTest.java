package org.merrihurst.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.competition.Standing;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.subtletungsten.league.cricket.SeasonDays;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The other clubs' fixtures of the user's week, which are played as soon as the week stops for the user's, so that
 * their results are known while the user plays.
 */
class DecidedAheadTest {

    private static Career atFirstFixture() {
        Advance advance = Worlds.QUICK.advance(Worlds.founded(), UserEvents.NONE);
        assertInstanceOf(Decision.OwnFixture.class, advance.decision());
        return decidedAhead(advance.career());
    }

    private static Career decidedAhead(Career career) {
        return Worlds.QUICK.decidedAhead(career);
    }

    private static Map<Long, Fixture> fixtures(Career career) {
        return career.competition().fixtures().stream().collect(Collectors.toMap(Fixture::id, Function.identity()));
    }

    @Test
    void theOtherClubsResultsAreInTheTablesWhileTheUsersFixtureWaits() {
        Career waiting = atFirstFixture();
        int club = waiting.userClub().orElseThrow();
        Map<Long, Fixture> fixtures = fixtures(waiting);
        assertFalse(waiting.decided().isEmpty());
        Set<Long> results = waiting.competition().results().stream().map(FixtureResult::fixtureId)
                .collect(Collectors.toSet());
        for (DecidedFixture decided : mens(waiting)) {
            Fixture fixture = fixtures.get(decided.result().fixtureId());
            assertEquals(waiting.week(), fixture.week());
            assertFalse(fixture.involves(club), "the user's own fixture waits for them");
            assertTrue(results.contains(fixture.id()), "its result is shown");
        }
        Fixture decided = fixtures.get(mens(waiting).getFirst().result().fixtureId());
        Standing standing = Tables.of(waiting, decided.division()).standingOf(Sides.home(decided));
        assertTrue(standing.played() >= 1, "the tables count it");
    }

    private static List<DecidedFixture> mens(Career career) {
        return career.decided().stream().filter(d -> !WomensSeason.isWomens(d.result().fixtureId())).toList();
    }

    @Test
    void theWomensResultsAreInTheirTablesWhileTheUsersFixtureWaits() {
        Career waiting = atFirstFixture();
        Set<Long> week = waiting.women().competition().fixtures().stream().filter(f -> f.week() == waiting.week())
                .map(Fixture::id).collect(Collectors.toSet());
        assertFalse(week.isEmpty());
        Set<Long> decided = waiting.decided().stream().map(d -> d.result().fixtureId())
                .filter(WomensSeason::isWomens).collect(Collectors.toSet());
        // None of them waits on the user's, who has no women's side
        assertEquals(week, decided);
        Set<Long> results = waiting.women().competition().results().stream().map(FixtureResult::fixtureId)
                .collect(Collectors.toSet());
        assertTrue(results.containsAll(decided));
        assertTrue(waiting.competition().results().stream().noneMatch(r -> WomensSeason.isWomens(r.fixtureId())));
    }

    @Test
    void continuingWhileTheUserWaitsDecidesNothingAgain() {
        Career waiting = atFirstFixture();
        Advance again = Worlds.QUICK.advance(waiting, UserEvents.NONE);
        assertEquals(waiting, again.career());
    }

    @Test
    void theWeekPlaysAsItWouldHaveWithoutDecidingAhead() {
        Career career = Worlds.founded();
        boolean someWaitedOnAnother = false;
        for (int stop = 0; stop < 40 && career.week() <= 10; stop++) {
            Advance advance = Worlds.QUICK.advance(career, UserEvents.NONE);
            career = decidedAhead(advance.career());
            if (!(advance.decision() instanceof Decision.OwnFixture own)) {
                continue;
            }
            Career ahead = career;
            int club = ahead.userClub().orElseThrow();
            long others = ahead.competition().fixtures().stream()
                    .filter(f -> f.week() == ahead.week() && !f.involves(club)).count();
            someWaitedOnAnother |= mens(ahead).size() < others;

            Advance decided = Worlds.QUICK.advance(Worlds.QUICK.simulateOwn(ahead, own.fixture().id()),
                    UserEvents.NONE);
            Advance afresh = Worlds.QUICK.advance(Worlds.QUICK.simulateOwn(ahead.withoutDecided(), own.fixture().id()),
                    UserEvents.NONE);
            assertEquals(afresh.played(), decided.played(), "week " + ahead.week());
            // Another fixture of the user's may hold the week up, and then the others still want deciding ahead of it
            Career compared = decided.career().week() == ahead.week() ? decidedAhead(afresh.career()) : afresh.career();
            assertEquals(compared.competition(), decided.career().competition(), "week " + ahead.week());
            assertEquals(afresh.career().squads(), decided.career().squads(), "week " + ahead.week());
            assertEquals(compared.women(), decided.career().women(), "week " + ahead.week());
            assertEquals(decided.career().week() == ahead.week(), !decided.career().decided().isEmpty(),
                    "the week takes them in once it's played");
            career = Worlds.QUICK.simulateOwn(ahead, own.fixture().id());
        }
        assertTrue(someWaitedOnAnother, "a club that plays the user's opponents' later fixtures waits too");
    }

    @Test
    void aFixtureAfterTheUsersOnTheSameDayIsDecidedAhead() {
        Career career = Worlds.founded();
        for (int stop = 0; stop < 40 && career.week() <= 10; stop++) {
            Advance advance = Worlds.QUICK.advance(career, UserEvents.NONE);
            career = decidedAhead(advance.career());
            if (!(advance.decision() instanceof Decision.OwnFixture own)) {
                continue;
            }
            int club = career.userClub().orElseThrow();
            Fixture users = own.fixture();
            Set<Long> decided = career.decided().stream().map(d -> d.result().fixtureId()).collect(Collectors.toSet());
            if (career.competition().fixtures().stream().anyMatch(f -> f.week() == users.week()
                    && f.id() > users.id() && SeasonDays.start(f) == SeasonDays.start(users) && !f.involves(club)
                    && decided.contains(f.id()))) {
                return;
            }
            career = Worlds.QUICK.simulateOwn(career, users.id());
        }
        fail("nothing after the user's fixture was ever decided ahead on its day");
    }

    @Test
    void takingAnotherJobTakesBackWhatWasDecided() {
        Career waiting = atFirstFixture();
        Career resigned = Worlds.QUICK.resign(waiting);
        assertTrue(resigned.decided().isEmpty());
        Set<Long> ahead = waiting.decided().stream().map(d -> d.result().fixtureId()).collect(Collectors.toSet());
        assertTrue(resigned.competition().results().stream().noneMatch(r -> ahead.contains(r.fixtureId())));
        assertTrue(resigned.women().competition().results().stream().noneMatch(r -> ahead.contains(r.fixtureId())));
    }

    @Test
    void whatWasDecidedIsDroppedWhenTheCareerHasMovedOn() {
        Career snapshot = Worlds.QUICK.advance(Worlds.founded(), UserEvents.NONE).career();
        List<DecidedFixture> decided = Worlds.QUICK.decideAhead(snapshot);
        assertFalse(decided.isEmpty());

        Career nextWeek = snapshot.at(snapshot.season(), snapshot.week() + 1);
        assertSame(nextWeek, Worlds.QUICK.withDecided(nextWeek, snapshot, decided));
        Career nextSeason = snapshot.at(snapshot.season() + 1, snapshot.week());
        assertSame(nextSeason, Worlds.QUICK.withDecided(nextSeason, snapshot, decided));
        Career resigned = Worlds.QUICK.resign(snapshot);
        assertSame(resigned, Worlds.QUICK.withDecided(resigned, snapshot, decided));
        Career replaced = snapshot.withId(java.util.UUID.randomUUID());
        assertSame(replaced, Worlds.QUICK.withDecided(replaced, snapshot, decided));
        Career already = Worlds.QUICK.decidedAhead(snapshot);
        assertSame(already, Worlds.QUICK.withDecided(already, snapshot, decided));
        assertSame(already, Worlds.QUICK.decidedAhead(already), "nothing is decided twice");
    }
}
