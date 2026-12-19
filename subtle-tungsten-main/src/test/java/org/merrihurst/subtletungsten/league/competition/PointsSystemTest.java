package org.merrihurst.subtletungsten.league.competition;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.model.league.Classification;
import org.merrihurst.subtletungsten.model.league.Classification.Status;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Fixture;

class PointsSystemTest {

    private static final PointsSystem POINTS = PointsSystem.STANDARD;

    private static Fixture fixture(CompetitionFormat format) {
        return new Fixture(1, 2027, 1, format, CountyPyramid.ONE, 0, 1, 2, false);
    }

    @Test
    void aWinnerTakesTheWinAndTheLoserNothing() {
        Fixture fixture = fixture(CricketFormats.FOUR_DAY);
        assertEquals(12, POINTS.points(fixture, Classification.finished(1, 2), 1));
        assertEquals(0, POINTS.points(fixture, Classification.finished(1, 2), 2));
    }

    @Test
    void theMostAMatchPaysIsAWin() {
        assertEquals(12, POINTS.most(fixture(CricketFormats.FOUR_DAY)));
        assertEquals(5, POINTS.most(fixture(CricketFormats.T20)));
    }

    @Test
    void aTieIsWorthTheSameToBoth() {
        Classification tied = Classification.level(Status.FINISHED, 1, 2);
        assertEquals(3, POINTS.points(fixture(CricketFormats.T20), tied, 1));
        assertEquals(3, POINTS.points(fixture(CricketFormats.T20), tied, 2));
    }

    @Test
    void anUnfinishedMatchIsADrawOrNoResultByItsFormat() {
        Classification unfinished = Classification.level(Status.UNFINISHED, 1, 2);
        assertEquals(4, POINTS.points(fixture(CricketFormats.FOUR_DAY), unfinished, 1));
        assertEquals(3, POINTS.points(fixture(CricketFormats.ONE_DAY), unfinished, 1));
    }

    @Test
    void anAbandonedMatchIsWashedOut() {
        Classification abandoned = Classification.level(Status.NOT_STARTED, 1, 2);
        assertEquals(2, POINTS.points(fixture(CricketFormats.FOUR_DAY), abandoned, 2));
    }

    @Test
    void aClubNotInTheMatchTakesNothingFromIt() {
        assertEquals(0, POINTS.points(fixture(CricketFormats.T20), Classification.finished(1, 2), 3));
    }
}
