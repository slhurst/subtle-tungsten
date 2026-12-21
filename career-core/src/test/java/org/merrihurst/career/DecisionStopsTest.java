package org.merrihurst.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.motorsport.Careers;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Every place Continue can stop leaves a way on: a blocking stop is cleared by an action the hub offers, and any other
 * is passed by Continue itself, never stopping again at the same moment.
 */
class DecisionStopsTest {


    @Test
    void eachNonBlockingStopIsPassedByContinuing() {
        List<Careers.Stop> stops = Careers.stopsInFirstSeason();
        assertFalse(stops.isEmpty());
        for (int i = 1; i < stops.size(); i++) {
            Careers.Stop before = stops.get(i - 1);
            if (!before.decision().blocking() && !(before.decision() instanceof Decision.Paused)) {
                assertNotEquals(before, stops.get(i), "Continue stopped at the same place twice");
            }
        }
    }

    /**
     * Has the user's fixtures this week simulated, as the hub's button does, one at a time.
     */
    private static Career clearOwn(Career career) {
        Career current = career;
        for (int i = 0; i < 4; i++) {
            Optional<Decision> pending = Careers.ENGINE.pending(current, UserEvents.NONE);
            if (pending.isEmpty()) {
                return current;
            }
            Fixture fixture = switch (pending.get()) {
                case Decision.OwnFixture own -> own.fixture();
                case Decision.AwaitingMatch awaiting -> awaiting.fixture();
                default -> throw new AssertionError(pending.get());
            };
            current = Careers.ENGINE.simulateOwn(current, fixture.id());
        }
        throw new AssertionError("still blocked after four fixtures");
    }

    private static Career atFirstFixture() {
        Advance advance = Careers.ENGINE.advance(Careers.founded(), UserEvents.NONE);
        assertInstanceOf(Decision.OwnFixture.class, advance.decision());
        return advance.career();
    }

    @Test
    void ownFixturesAreClearedBySimulatingThem() {
        Career cleared = clearOwn(atFirstFixture());
        assertTrue(Careers.ENGINE.pending(cleared, UserEvents.NONE).isEmpty());
    }

    @Test
    void continueGoesStraightOnFromTheUsersWeekToTheirNextMatch() {
        Career cleared = clearOwn(atFirstFixture());
        int week = cleared.week();
        Advance advance = Careers.ENGINE.advance(cleared, UserEvents.NONE);
        Decision.OwnFixture next = assertInstanceOf(Decision.OwnFixture.class, advance.decision());
        assertTrue(next.fixture().week() > week, "the user's week was played");
        assertEquals(next.fixture().week(), advance.career().week());
        int club = cleared.userClub().orElseThrow();
        assertTrue(advance.played().stream().anyMatch(r -> r.week() == week && cleared.competition().fixtures()
                .stream().anyMatch(f -> f.id() == r.result().fixtureId() && f.involves(club))),
                "the user's matches were played");
    }

    @Test
    void continueStopsOnlyForMatchesDeadlinesAndTheSeason() {
        for (Careers.Stop stop : Careers.stopsInFirstSeason()) {
            assertTrue(stop.decision().stops(), stop.toString());
            assertFalse(stop.decision() instanceof Decision.Paused, "a season is played without pausing");
        }
    }

    @Test
    void newsAloneDoesNotStopContinue() {
        assertFalse(new Decision.SponsorOffers(1, 1).stops());
        assertFalse(new Decision.BuildingFinished(1, "a stand").stops());
        assertFalse(new Decision.LoanDue(1, 0, 0).stops());
        assertTrue(new Decision.WindowClosing(13).stops());
        assertTrue(new Decision.BidReceived(1, 2, 3).stops());
        assertTrue(new Decision.ContractsExpiring(1).stops());
    }

    @Test
    void anUnfinishedMatchBlocksUntilTheFixtureIsGivenUp() {
        Career start = atFirstFixture();
        Fixture fixture = ((Decision.OwnFixture) Careers.ENGINE.pending(start, UserEvents.NONE).orElseThrow())
                .fixture();
        Career playing = start.withOwn(List.of(new OwnFixture(fixture.id(), 99, List.of(), null)));
        assertInstanceOf(Decision.AwaitingMatch.class,
                Careers.ENGINE.pending(playing, UserEvents.NONE).orElseThrow());
        assertTrue(Careers.ENGINE.pending(clearOwn(playing), UserEvents.NONE).isEmpty());
    }

    @Test
    void theSeasonEndsAtAReviewThatExists() {
        Optional<Careers.Stop> next = Careers.stopsInFirstSeason().stream()
                .filter(s -> s.decision() instanceof Decision.NewSeason).findFirst();
        assertTrue(next.isPresent(), "the first season ended");
        int reviewed = ((Decision.NewSeason) next.get().decision()).season() - 1;
        assertTrue(Careers.afterFirstSeason().competition().honours().stream().anyMatch(h -> h.season() == reviewed),
                "the review page the arrival sends the user to has the season");
    }

    @Test
    void theUsersLastWeekIsShownBeforeTheSeasonEnds() {
        List<Careers.Stop> stops = Careers.stopsInFirstSeason();
        int season = Careers.founded().season();
        int review = stops.indexOf(stops.stream().filter(s -> s.decision() instanceof Decision.NewSeason)
                .findFirst().orElseThrow());
        assertEquals(new Careers.Stop(new Decision.SeasonPlayed(season), season, 25), stops.get(review - 1),
                "the hub had the last week's results to show before the review");
    }

    @Test
    void aSeasonHeldForTheHubEndsAtTheNextContinue() {
        Career held = Careers.endOfFirstSeason();
        int club = held.userClub().orElseThrow();
        assertTrue(held.competition().results().stream().anyMatch(r -> held.competition().fixtures().stream()
                .anyMatch(f -> f.id() == r.fixtureId() && f.week() == 24 && f.involves(club))),
                "the season's results are still there for the hub");
        assertEquals(Optional.empty(), Careers.ENGINE.pending(held, UserEvents.NONE));

        Advance ended = Careers.ENGINE.advance(held, UserEvents.NONE);
        assertEquals(new Decision.NewSeason(held.season() + 1), ended.decision());
        assertEquals(0, ended.career().week());
        assertTrue(ended.played().isEmpty(), "nothing more was played");
    }

    @Test
    void aNewKindOfStopNeedsAnArrivalAndATestHere() {
        assertEquals(13, Decision.class.getPermittedSubclasses().length,
                "add the new decision to CareerArrivalsTest too");
    }
}
