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

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * How a played fixture's scores read, in a list of results and on its summary scorecard.
 */
class CareerScorecardTest {

    private final Career career = Worlds.founded();
    private final Clubs names = new Clubs(Worlds.CLUBS, career);

    private Fixture fixture(CompetitionFormat format) {
        return career.competition().fixtures().stream().filter(f -> f.format() == format && !f.isCup())
                .findFirst().orElseThrow();
    }

    private static InningsScore innings(int club, int runs, int wickets, int balls, boolean declared) {
        return new InningsScore(club, runs, wickets, balls, declared, List.of(), List.of());
    }

    private static FixtureResult result(Fixture fixture, Outcome outcome, String summary, InningsScore... innings) {
        return new FixtureResult(fixture.id(), outcome.classify(fixture), List.of(), summary, 1,
                new ScoreSummary(new SideScore(1, 1, 0), new SideScore(2, 2, 0), List.of(innings)));
    }

    @Test
    void aFourDaySidesInningsAreJoined() {
        Fixture fixture = fixture(CricketFormats.FOUR_DAY);
        int home = Sides.home(fixture);
        int away = Sides.away(fixture);
        FixtureResult result = result(fixture, Outcome.AWAY_WIN, "Won by 4 wickets",
                innings(home, 245, 10, 500, false), innings(away, 300, 8, 600, true),
                innings(home, 180, 10, 400, false), innings(away, 126, 6, 200, false));
        assertEquals("245 & 180 v 300/8 dec & 126/6", FixtureScores.of(fixture, result));
    }

    @Test
    void aLimitedOversInningsSaysItsOvers() {
        Fixture fixture = fixture(CricketFormats.ONE_DAY);
        FixtureResult result = result(fixture, Outcome.HOME_WIN, "Won by 5 wickets",
                innings(Sides.away(fixture), 230, 10, 290, false), innings(Sides.home(fixture), 231, 5, 278, false));
        assertEquals("231/5 (46.2 ov) v 230 (48.2 ov)", FixtureScores.of(fixture, result));
    }

    @Test
    void aSideThatNeverBattedSaysSo() {
        Fixture fixture = fixture(CricketFormats.T20);
        FixtureResult result = result(fixture, Outcome.NO_RESULT, "No result",
                innings(Sides.home(fixture), 80, 2, 40, false));
        assertEquals("80/2 (6.4 ov) v did not bat", FixtureScores.of(fixture, result));
    }

    @Test
    void aResultKeptWithoutItsInningsShowsTheTotals() {
        Fixture fixture = fixture(CricketFormats.FOUR_DAY);
        FixtureResult result = new FixtureResult(fixture.id(), Outcome.DRAW.classify(fixture), List.of(), "Match drawn",
                4, new ScoreSummary(new SideScore(400, 12, 0), new SideScore(350, 10, 0)));
        assertEquals("400/12 v 350/10", FixtureScores.of(fixture, result));
        CareerScorecardController.ScorecardPage page = page(fixture, result);
        assertTrue(page.noInnings());
        assertFalse(page.noFigures());
    }

    @Test
    void theScorecardShowsEachInningsWithItsBestBattingAndBowling() {
        Fixture fixture = fixture(CricketFormats.FOUR_DAY);
        int home = Sides.home(fixture);
        int away = Sides.away(fixture);
        InningsScore first = new InningsScore(home, 245, 10, 500, false,
                List.of(new InningsScore.Batting(1, "A Opener", 102, 180, false),
                        new InningsScore.Batting(2, "B Middle", 40, 60, true)),
                List.of(new InningsScore.Bowling(3, "C Seamer", 120, 55, 5)));
        FixtureResult result = result(fixture, Outcome.HOME_WIN, "Won by an innings and 20 runs", first,
                innings(away, 100, 10, 300, false), innings(away, 125, 10, 310, false));

        CareerScorecardController.ScorecardPage page = page(fixture, result);

        assertEquals(names.club(home).name(), page.home());
        assertEquals("245 v 100 & 125", page.score());
        assertEquals("Won by an innings and 20 runs", page.summary());
        assertEquals(List.of(names.club(home).name() + ", first innings", names.club(away).name() + ", first innings",
                names.club(away).name() + ", second innings"),
                page.innings().stream().map(CareerScorecardController.InningsCard::heading).toList());
        CareerScorecardController.InningsCard card = page.innings().getFirst();
        assertEquals("245 (83.2 ov)", card.total());
        assertEquals(List.of(new CareerScorecardController.Figure("A Opener", null, "102 (180)"),
                new CareerScorecardController.Figure("B Middle", null, "40* (60)")), card.batters());
        assertEquals(List.of(new CareerScorecardController.Figure("C Seamer", null, "5/55 (20 ov)")), card.bowlers());
        assertTrue(card.anyBatters() && card.anyBowlers());
        assertFalse(page.innings().get(1).anyBatters(), "a snapshot's copy has only the total");
        assertFalse(page.noFigures() || page.noInnings());
    }

    @Test
    void onlyAFourthInningsHasATarget() {
        Fixture fixture = fixture(CricketFormats.FOUR_DAY);
        int home = Sides.home(fixture);
        int away = Sides.away(fixture);
        CareerScorecardController.ScorecardPage page = page(fixture, result(fixture, Outcome.AWAY_WIN,
                "Won by 4 wickets", innings(home, 245, 10, 500, false), innings(away, 300, 8, 600, true),
                innings(home, 180, 10, 400, false), innings(away, 126, 6, 200, false)));
        assertEquals(Arrays.asList(null, null, null, 126),
                page.innings().stream().map(CareerScorecardController.InningsCard::target).toList());
    }

    @Test
    void aLimitedOversScorecardNamesTheSidesAlone() {
        Fixture fixture = fixture(CricketFormats.T20);
        FixtureResult result = result(fixture, Outcome.HOME_WIN, "Won by 9 runs",
                innings(Sides.home(fixture), 160, 7, 120, false), innings(Sides.away(fixture), 151, 9, 120, false));
        CareerScorecardController.ScorecardPage page = page(fixture, result);
        assertEquals(names.club(Sides.home(fixture)).name(), page.innings().getFirst().heading());
        assertTrue(page.noFigures(), "none of its batting or bowling was kept");
        assertTrue(page.competition().endsWith("t20"), page.competition());
    }

    @Test
    void anAbandonedMatchHadNoInningsToKeep() {
        Fixture fixture = fixture(CricketFormats.T20);
        FixtureResult result = result(fixture, Outcome.ABANDONED, "Match abandoned without a ball bowled");
        assertFalse(page(fixture, result).noInnings());
    }

    private CareerScorecardController.ScorecardPage page(Fixture fixture, FixtureResult result) {
        return CareerScorecardController.page(CareerPages.menu(CareerPages.Page.FIXTURES, career), fixture, result,
                names, new NameLinks(java.util.Map.of()), java.util.Map.of());
    }
}
