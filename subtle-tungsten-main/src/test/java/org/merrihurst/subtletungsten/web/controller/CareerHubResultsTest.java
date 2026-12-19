package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.Worlds;
import org.merrihurst.subtletungsten.league.versus.Outcome;
import org.merrihurst.subtletungsten.league.versus.Sides;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.league.cricket.InningsScore;
import org.merrihurst.subtletungsten.league.versus.Outcome;
import org.merrihurst.subtletungsten.league.cricket.SideScore;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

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
        return new FixtureResult(fixture.id(), outcome.classify(fixture), List.of(), "Summed up", 1,
                new ScoreSummary(new SideScore(250, 7, 0), new SideScore(180, 10, 0)));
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
    void aResultWithItsInningsShowsEachSidesScores() {
        Fixture fixture = own.getFirst();
        FixtureResult result = new FixtureResult(fixture.id(), Outcome.DRAW.classify(fixture), List.of(), "Match drawn",
                1, new ScoreSummary(new SideScore(250, 7, 0), new SideScore(180, 10, 0), List.of(
                new InningsScore(Sides.home(fixture), 250, 7, 300, true, List.of(), List.of()),
                new InningsScore(Sides.away(fixture), 180, 10, 300, false, List.of(), List.of()))));
        CareerHubController.ResultView shown = latest(withResults(result)).latestResults().getFirst();
        assertEquals(fixture.id(), shown.id(), "which leads to its scorecard");
        assertTrue(shown.score().startsWith("250/7 dec") && shown.score().contains(" v 180"), shown.score());
    }

    @Test
    void eachOutcomeIsSaidAsItWentForTheUsersClub() {
        // A result keeps only that a match wasn't finished, which is a draw in a four-day match and no result in any
        // other, so each is shown in a match of a format it can happen in
        Fixture fixture = own.stream().filter(f -> CricketFormats.FOUR_DAY.equals(f.format())).findFirst().orElseThrow();
        Fixture limited = own.stream().filter(f -> !CricketFormats.FOUR_DAY.equals(f.format())).findFirst()
                .orElseThrow();
        assertEquals("No result text-bg-secondary", said(limited, Outcome.NO_RESULT));
        boolean home = Sides.home(fixture) == club;
        String win = "Won text-bg-success";
        String loss = "Lost text-bg-danger";
        Map<Outcome, String> expected = Map.of(Outcome.HOME_WIN, home ? win : loss, Outcome.AWAY_WIN, home ? loss : win,
                Outcome.TIE, "Tied text-bg-secondary", Outcome.DRAW, "Drawn text-bg-secondary",
                Outcome.NO_RESULT, "No result text-bg-secondary", Outcome.ABANDONED, "Abandoned text-bg-secondary");
        assertEquals(Outcome.values().length, expected.size());
        expected.forEach((outcome, said) -> {
            if (outcome != Outcome.NO_RESULT) {
                assertEquals(said, said(fixture, outcome), outcome.name());
            }
        });
    }

    private String said(Fixture fixture, Outcome outcome) {
        CareerHubController.ResultView view = latest(withResults(result(fixture, outcome))).latestResults().getFirst();
        return view.verdict() + " " + view.style();
    }

    @Test
    void aWeekOfTwoMatchesShowsBoth() {
        Fixture first = own.getFirst();
        Fixture second = own.stream().filter(f -> f.week() == first.week() && f.id() != first.id()).findFirst()
                .orElse(null);
        assumeTrue(second != null, "the club has a week of two matches");
        CareerHubController.LatestResults latest = latest(withResults(result(second, Outcome.DRAW),
                result(first, Outcome.DRAW)));
        assertEquals(2, latest.latestResults().size());
        assertEquals("Your latest results", latest.latestHeading());
    }

    @Test
    void theSeasonsLastResultsAreShownBeforeItEnds() {
        Career held = Worlds.endOfFirstSeason();
        CareerHubController.LatestResults results = CareerHubController.latest(held, new Clubs(Worlds.CLUBS, held),
                held.userClub().orElseThrow());
        assertEquals(24, results.latestWeek());
        assertEquals("End of season " + held.season(), CareerPages.when(held));
    }
}
