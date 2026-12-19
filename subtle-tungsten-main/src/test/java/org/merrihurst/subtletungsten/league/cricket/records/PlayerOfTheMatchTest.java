package org.merrihurst.subtletungsten.league.cricket.records;

import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketFigures;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.versus.Outcome;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.PlayerPerformance;
import org.merrihurst.subtletungsten.league.cricket.SideScore;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class PlayerOfTheMatchTest {

    private static PlayerPerformance performance(int player, int club, int runs, int balls, int wickets,
                                                 int bowled, int conceded) {
        return new PlayerPerformance(player, club, new CricketFigures(1, 0, runs, balls, runs, bowled, conceded,
                wickets, wickets, 0, 0));
    }

    private static Optional<PlayerPerformance> chosen(CompetitionFormat format, Outcome outcome,
                                                      PlayerPerformance... performances) {
        Fixture fixture = new Fixture(1, 2000, 1, format, CountyPyramid.ONE, 0, 1, 2, false);
        return PlayerOfTheMatch.of(fixture, new FixtureResult(1, outcome.classify(fixture), List.of(performances), "",
                1, new ScoreSummary(new SideScore(100, 5, 120), new SideScore(90, 10, 120))));
    }

    @Test
    void fiveWicketsBeatAHalfCentury() {
        assertEquals(2, chosen(CricketFormats.FOUR_DAY, Outcome.DRAW, performance(1, 1, 60, 100, 0, 0, 0),
                performance(2, 2, 0, 0, 5, 60, 30)).orElseThrow().playerId());
    }

    @Test
    void theWinningSideHasTheEdge() {
        assertEquals(2, chosen(CricketFormats.FOUR_DAY, Outcome.AWAY_WIN, performance(1, 1, 55, 90, 0, 0, 0),
                performance(2, 2, 50, 90, 0, 0, 0)).orElseThrow().playerId());
    }

    @Test
    void quickRunsCountForMoreInATwentyOverMatch() {
        assertEquals(2, chosen(CricketFormats.T20, Outcome.TIE, performance(1, 1, 60, 60, 0, 0, 0),
                performance(2, 2, 50, 20, 0, 0, 0)).orElseThrow().playerId());
    }

    @Test
    void aMatchInWhichNobodyDidAnythingHasNone() {
        assertEquals(Optional.empty(), chosen(CricketFormats.ONE_DAY, Outcome.ABANDONED,
                performance(1, 1, 0, 0, 0, 0, 0)));
    }
}
