package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.junit.jupiter.api.Test;
import org.merrihurst.career.Career;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.Worlds;
import org.merrihurst.career.versus.Outcome;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.subtletungsten.league.cricket.records.Bests;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.subtletungsten.league.cricket.InningsScore;
import org.merrihurst.career.versus.Outcome;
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

    @Test
    void afterContinueEveryResultOfTheWeeksItPlayedIsShown() {
        Fixture first = own.getFirst();
        Fixture later = own.stream().filter(f -> f.week() > first.week()).findFirst().orElseThrow();
        Career career = withResults(result(first, Outcome.DRAW), result(later, Outcome.TIE));
        CareerHubController.LatestResults since = CareerHubController.latest(career, new Clubs(Worlds.CLUBS, career),
                club, new CareerHubController.Since(career.season(), first.week()));
        assertEquals(List.of(first.id(), later.id()),
                since.latestResults().stream().map(CareerHubController.ResultView::id).toList());
        assertEquals("weeks " + first.week() + " to " + later.week(), since.latestWeeks());
        CareerHubController.LatestResults lastSeason = CareerHubController.latest(career,
                new Clubs(Worlds.CLUBS, career), club, new CareerHubController.Since(career.season() - 1, 20));
        assertEquals(1, lastSeason.latestResults().size(), "only this season's weeks are counted");
        assertEquals("week " + later.week(), lastSeason.latestWeeks());
    }

    @Test
    void whereContinueWasPressedIsReadFromTheAddress() {
        assertEquals(new CareerHubController.Since(2027, 5), CareerHubController.Since.parse("2027-5"));
        assertNull(CareerHubController.Since.parse(null));
        assertNull(CareerHubController.Since.parse("week five"));
    }

    @Test
    void allTheNewsContinueBroughtIsShown() {
        List<org.merrihurst.career.NewsItem> news = java.util.stream.IntStream.range(0, 40)
                .mapToObj(i -> new org.merrihurst.career.NewsItem(founded.season(), 1 + i / 4, "Item " + i)).toList();
        Career career = founded.withNews(news);
        assertEquals(CareerHubController.NEWS_SHOWN, CareerHubController.newsShown(career, null));
        assertEquals(CareerHubController.NEWS_SHOWN, CareerHubController.newsShown(career,
                new CareerHubController.Since(founded.season(), 10)));
        assertEquals(24, CareerHubController.newsShown(career, new CareerHubController.Since(founded.season(), 5)));
    }

    @Test
    void theHubOffersTheClubsBrokenRecordsToBeShownOnce() {
        int other = own.getFirst().entrants().stream().filter(id -> id != club).findFirst().orElseThrow();
        Bests.Key key = Bests.Key.club(club, Category.MEN, CricketFormats.T20, Bests.Kind.TOTAL);
        Career broken = founded.withExtension(Bests.EXTENSION, new Bests(List.of(new Bests.Board(key, List.of(
                new Bests.Performance(260, 4, 0, List.of(), club, other, founded.season(), 2),
                new Bests.Performance(230, 6, 0, List.of(), club, other, founded.season(), 1))))));

        CareerHubController.RecordsBroken records = CareerHubController.broken(broken,
                new Clubs(Worlds.CLUBS, broken));

        assertEquals("recordsSeen:" + founded.id(), records.recordsKey());
        assertEquals(1, records.brokenRecords().size());
        assertEquals(founded.season() * 100 + 2, records.brokenRecords().getFirst().stamp());
        assertTrue(records.brokenRecords().getFirst().text().contains("260 for 4"));
        assertNull(CareerHubController.broken(founded.withExtension(Bests.EXTENSION, Bests.EMPTY),
                new Clubs(Worlds.CLUBS, founded)), "nothing to show");
    }
}
