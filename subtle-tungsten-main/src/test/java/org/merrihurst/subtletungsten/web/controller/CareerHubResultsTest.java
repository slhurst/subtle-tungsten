package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.Worlds;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.Outcome;
import org.merrihurst.subtletungsten.model.league.SideScore;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The hub's latest results, which tell the user how a match they had simulated, or played, went.
 */
class CareerHubResultsTest {

    private final Career founded = Worlds.founded();
    private final int club = founded.userClub().orElseThrow();
    private final List<Fixture> own = founded.competition().fixtures().stream().filter(f -> f.involves(club))
            .sorted(Comparator.comparingInt(Fixture::week).thenComparingLong(Fixture::id)).toList();

    private Career withResults(FixtureResult... results) {
        return founded.withCompetition(founded.competition().withResults(List.of(results)));
    }

    private static FixtureResult result(Fixture fixture, Outcome outcome) {
        return new FixtureResult(fixture.id(), outcome, new SideScore(250, 7, 0), new SideScore(180, 10, 0),
                List.of(), "Summed up", 1);
    }

    private CareerHubController.LatestResults latest(Career career) {
        return CareerHubController.latest(career, new Clubs(Worlds.CLUBS, career), club);
    }

    @Test
    void aClubThatHasNotPlayedHasNoResultsToShow() {
        assertNull(latest(founded));
    }

    @Test
    void onlyTheLatestWeeksResultsAreShown() {
        Fixture first = own.getFirst();
        Fixture later = own.stream().filter(f -> f.week() > first.week()).findFirst().orElseThrow();
        CareerHubController.LatestResults latest = latest(withResults(result(first, Outcome.DRAW),
                result(later, Outcome.TIE)));
        assertEquals(later.week(), latest.latestWeek());
        assertEquals(1, latest.latestResults().size());
        assertEquals("Your latest result", latest.latestHeading());
        CareerHubController.ResultView shown = latest.latestResults().getFirst();
        assertEquals("Tied", shown.verdict());
        assertEquals("250/7 v 180/10", shown.score());
        assertEquals("Summed up", shown.summary());
    }

    @Test
    void eachOutcomeIsSaidAsItWentForTheUsersClub() {
        Fixture fixture = own.getFirst();
        boolean home = fixture.homeClubId() == club;
        List<String> verdicts = Arrays.stream(Outcome.values())
                .map(outcome -> latest(withResults(result(fixture, outcome))).latestResults().getFirst())
                .map(view -> view.verdict() + " " + view.style()).toList();
        String win = "Won text-bg-success";
        String loss = "Lost text-bg-danger";
        assertEquals(List.of(home ? win : loss, home ? loss : win, "Tied text-bg-secondary",
                "Drawn text-bg-secondary", "No result text-bg-secondary", "Abandoned text-bg-secondary"), verdicts);
    }

    @Test
    void aWeekOfTwoMatchesShowsBoth() {
        Fixture first = own.getFirst();
        Fixture second = own.stream().filter(f -> f.week() == first.week() && f.id() != first.id()).findFirst()
                .orElse(null);
        if (second == null) {
            return;
        }
        CareerHubController.LatestResults latest = latest(withResults(result(second, Outcome.DRAW),
                result(first, Outcome.DRAW)));
        assertEquals(2, latest.latestResults().size());
        assertEquals("Your latest results", latest.latestHeading());
    }
}
