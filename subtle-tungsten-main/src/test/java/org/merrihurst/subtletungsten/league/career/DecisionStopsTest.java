package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.league.Fixture;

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
        List<Worlds.Stop> stops = Worlds.stopsInFirstSeason();
        assertFalse(stops.isEmpty());
        for (int i = 1; i < stops.size(); i++) {
            Worlds.Stop before = stops.get(i - 1);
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
            Optional<Decision> pending = Worlds.QUICK.pending(current, _ -> Optional.empty());
            if (pending.isEmpty()) {
                return current;
            }
            Fixture fixture = switch (pending.get()) {
                case Decision.OwnFixture own -> own.fixture();
                case Decision.AwaitingMatch awaiting -> awaiting.fixture();
                default -> throw new AssertionError(pending.get());
            };
            current = Worlds.QUICK.simulateOwn(current, fixture.id());
        }
        throw new AssertionError("still blocked after four fixtures");
    }

    private static Career atFirstFixture() {
        Advance advance = Worlds.QUICK.advance(Worlds.founded(), _ -> Optional.empty());
        assertInstanceOf(Decision.OwnFixture.class, advance.decision());
        return advance.career();
    }

    @Test
    void ownFixturesAreClearedBySimulatingThem() {
        Career cleared = clearOwn(atFirstFixture());
        assertTrue(Worlds.QUICK.pending(cleared, _ -> Optional.empty()).isEmpty());
    }

    @Test
    void continueStopsOnceTheUsersWeekIsPlayedBeforeGoingOnToTheNextMatch() {
        Career cleared = clearOwn(atFirstFixture());
        int week = cleared.week();
        Advance advance = Worlds.QUICK.advance(cleared, _ -> Optional.empty());
        assertEquals(new Decision.OwnWeekPlayed(cleared.season(), week), advance.decision());
        assertEquals(week + 1, advance.career().week(), "only the user's week is played");
        int club = cleared.userClub().orElseThrow();
        assertTrue(advance.played().stream().anyMatch(r -> cleared.competition().fixtures().stream()
                .anyMatch(f -> f.id() == r.result().fixtureId() && f.involves(club))), "the user's matches were played");
    }

    @Test
    void anUnfinishedMatchBlocksUntilTheFixtureIsGivenUp() {
        Career start = atFirstFixture();
        Fixture fixture = ((Decision.OwnFixture) Worlds.QUICK.pending(start, _ -> Optional.empty()).orElseThrow())
                .fixture();
        Career playing = start.withOwn(List.of(new OwnFixture(fixture.id(), 99, List.of(), 0, List.of(), 0, null)));
        assertInstanceOf(Decision.AwaitingMatch.class,
                Worlds.QUICK.pending(playing, _ -> Optional.empty()).orElseThrow());
        assertTrue(Worlds.QUICK.pending(clearOwn(playing), _ -> Optional.empty()).isEmpty());
    }

    @Test
    void theSeasonEndsAtAReviewThatExists() {
        Optional<Worlds.Stop> next = Worlds.stopsInFirstSeason().stream()
                .filter(s -> s.decision() instanceof Decision.NewSeason).findFirst();
        assertTrue(next.isPresent(), "the first season ended");
        int reviewed = ((Decision.NewSeason) next.get().decision()).season() - 1;
        assertTrue(Worlds.afterFirstSeason().competition().honours().stream().anyMatch(h -> h.season() == reviewed),
                "the review page the arrival sends the user to has the season");
    }

    @Test
    void theUsersLastWeekIsShownBeforeTheSeasonEnds() {
        List<Worlds.Stop> stops = Worlds.stopsInFirstSeason();
        int season = Worlds.founded().season();
        int review = stops.indexOf(stops.stream().filter(s -> s.decision() instanceof Decision.NewSeason)
                .findFirst().orElseThrow());
        assertEquals(new Worlds.Stop(new Decision.OwnWeekPlayed(season, 24), season, 25), stops.get(review - 1),
                "the hub had the last week's results to show before the review");
    }

    @Test
    void aSeasonHeldForTheHubEndsAtTheNextContinue() {
        Career held = Worlds.endOfFirstSeason();
        int club = held.userClub().orElseThrow();
        assertTrue(held.competition().results().stream().anyMatch(r -> held.competition().fixtures().stream()
                .anyMatch(f -> f.id() == r.fixtureId() && f.week() == 24 && f.involves(club))),
                "the season's results are still there for the hub");
        assertEquals(Optional.empty(), Worlds.QUICK.pending(held, _ -> Optional.empty()));

        Advance ended = Worlds.QUICK.advance(held, _ -> Optional.empty());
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
