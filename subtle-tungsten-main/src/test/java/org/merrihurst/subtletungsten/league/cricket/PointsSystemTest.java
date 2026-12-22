package org.merrihurst.subtletungsten.league.cricket;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.Career;
import org.merrihurst.career.Worlds;
import org.merrihurst.subtletungsten.league.cricket.rules.Rule;
import org.merrihurst.subtletungsten.league.cricket.rules.RuleChange;
import org.merrihurst.subtletungsten.league.cricket.rules.Rulebook;
import org.merrihurst.career.model.Classification.Status;
import org.merrihurst.career.model.Classification;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;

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
    void aDrawIsWorthWhatTheLeaguesRulesForTheSeasonSay() {
        Career career = Worlds.founded();
        assertEquals(POINTS, POINTS.forSeason(career));
        Career changed = career.withExtension(Rulebook.EXTENSION, Rulebook.EMPTY
                .with(new RuleChange(career.season(), Rule.DRAW_POINTS, 4, 5)));
        Classification drawn = Classification.level(Status.UNFINISHED, 1, 2);
        assertEquals(5, POINTS.forSeason(changed).points(fixture(CricketFormats.FOUR_DAY), drawn, 1));
        // A change the winter makes for next season leaves the season just played, whose tables are worked out
        // again at its end, paying its own points
        Career announced = career.withExtension(Rulebook.EXTENSION, Rulebook.EMPTY
                .with(new RuleChange(career.season() + 1, Rule.DRAW_POINTS, 4, 5)));
        assertEquals(4, POINTS.forSeason(announced).points(fixture(CricketFormats.FOUR_DAY), drawn, 1));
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
