package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.MatchType;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.merrihurst.subtletungsten.engine.ball.InningsPhase.*;

class InningsPhaseTest {

    @Test
    void aFiftyOverPowerplayIsTheFirstTenOvers() {
        assertEquals(POWERPLAY, InningsPhase.of(MatchType.FIFTY_OVER, 50, 0));
        assertEquals(POWERPLAY, InningsPhase.of(MatchType.FIFTY_OVER, 50, 9));
        assertEquals(MIDDLE_OVERS, InningsPhase.of(MatchType.FIFTY_OVER, 50, 10));
        assertEquals(MIDDLE_OVERS, InningsPhase.of(MatchType.FIFTY_OVER, 50, 39));
        assertEquals(DEATH_OVERS, InningsPhase.of(MatchType.FIFTY_OVER, 50, 40));
        assertEquals(DEATH_OVERS, InningsPhase.of(MatchType.FIFTY_OVER, 50, 49));
    }

    @Test
    void aT20PowerplayIsTheFirstSixOvers() {
        assertEquals(POWERPLAY, InningsPhase.of(MatchType.TWENTY_OVER, 20, 5));
        assertEquals(MIDDLE_OVERS, InningsPhase.of(MatchType.TWENTY_OVER, 20, 6));
        assertEquals(MIDDLE_OVERS, InningsPhase.of(MatchType.TWENTY_OVER, 20, 15));
        assertEquals(DEATH_OVERS, InningsPhase.of(MatchType.TWENTY_OVER, 20, 16));
    }

    @Test
    void aShortenedInningsHasPhasesInProportion() {
        assertEquals(POWERPLAY, InningsPhase.of(MatchType.TWENTY_OVER, 10, 2));
        assertEquals(MIDDLE_OVERS, InningsPhase.of(MatchType.TWENTY_OVER, 10, 3), "3 of 10 overs, rounded down");
        assertEquals(DEATH_OVERS, InningsPhase.of(MatchType.TWENTY_OVER, 10, 8));
        assertEquals(DEATH_OVERS, InningsPhase.of(MatchType.TWENTY_OVER, 2, 1), "the last over is always the death");
        assertEquals(MIDDLE_OVERS, InningsPhase.of(MatchType.TWENTY_OVER, 2, 0), "too short for a powerplay");
        assertEquals(List.of(POWERPLAY, MIDDLE_OVERS, MIDDLE_OVERS, DEATH_OVERS),
                List.of(0, 1, 2, 3).stream().map(over -> InningsPhase.of(MatchType.TWENTY_OVER, 4, over)).toList(),
                "the shortest innings with both still keeps them apart");
    }

    @Test
    void aTestHasNoPhases() {
        assertEquals(NONE, InningsPhase.of(MatchType.TEST, Integer.MAX_VALUE, 0));
        assertEquals(NONE, InningsPhase.of(MatchType.TEST, 90, 89));
        assertNull(NONE.label());
        assertNull(NONE.detail());
    }

    @Test
    void everyLimitedOversPhaseIsDescribed() {
        for (InningsPhase phase : new InningsPhase[]{POWERPLAY, MIDDLE_OVERS, DEATH_OVERS}) {
            assertFalse(phase.label().isEmpty(), phase.toString());
            assertTrue(phase.detail().endsWith("."), phase.toString());
        }
    }
}
