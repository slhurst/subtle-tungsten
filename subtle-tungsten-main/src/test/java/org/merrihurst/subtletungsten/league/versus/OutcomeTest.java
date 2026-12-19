package org.merrihurst.subtletungsten.league.versus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.OptionalInt;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.model.league.Classification;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Fixture;

class OutcomeTest {

    private static Fixture fixture(CompetitionFormat format) {
        return new Fixture(1, 2027, 1, format, CountyPyramid.ONE, 0, 7, 8, false);
    }

    @Test
    void eachOutcomeIsWhatItsClassificationDerivesInAFormatItCanHappenIn() {
        for (Outcome outcome : Outcome.values()) {
            Fixture fixture = fixture(outcome == Outcome.DRAW ? CricketFormats.FOUR_DAY : CricketFormats.T20);
            assertEquals(outcome, Outcome.of(fixture, outcome.classify(fixture)), outcome.name());
        }
    }

    @Test
    void theWinnerIsPlacedFirst() {
        Classification away = Outcome.AWAY_WIN.classify(fixture(CricketFormats.ONE_DAY));
        assertEquals(OptionalInt.of(8), away.winner());
        assertTrue(away.lost(7));
        assertTrue(Outcome.AWAY_WIN.decided());
        assertFalse(Outcome.TIE.decided());
    }

    @Test
    void anUnfinishedMatchIsADrawOnlyInAFormatThatHasThem() {
        Classification unfinished = Outcome.NO_RESULT.between(7, 8);
        assertEquals(Outcome.DRAW, Outcome.of(fixture(CricketFormats.FOUR_DAY), unfinished));
        assertEquals(Outcome.NO_RESULT, Outcome.of(fixture(CricketFormats.ONE_DAY), unfinished));
    }

    @Test
    void aFinishedResultThatIsntTheFixturesIsRefused() {
        Fixture fixture = new Fixture(1, 2027, 1, CricketFormats.T20, CountyPyramid.ONE, 0, 1, 2, false);
        assertThrows(IllegalArgumentException.class, () -> Outcome.of(fixture, Classification.finished(3, 4)));
    }
}
