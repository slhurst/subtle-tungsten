package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BatterStateTest {

    private static final Player BATTER = new Player("Batter", new BattingAttributes(50), new BowlingAttributes(50));

    @Test
    void aBallFacedCountsTowardsBothTalliesAndTheRuns() {
        assertEquals(new BatterState(11, 4, 24), new BatterState(10, 3, 20).after(new BallResult(4, false, BATTER, null)));
    }

    @Test
    void aWideIsntFacedAndScoresTheBatterNothing() {
        assertEquals(new BatterState(10, 3, 20),
                new BatterState(10, 3, 20).after(BallResult.extra(Extra.WIDE, 5, BATTER)));
    }

    @Test
    void aNoBallIsFacedAndTheBatterKeepsTheRunsOffTheBat() {
        assertEquals(new BatterState(11, 4, 24),
                new BatterState(10, 3, 20).after(BallResult.extra(Extra.NO_BALL, 5, BATTER)));
    }

    @Test
    void aBreakStartsTheCountSinceItAgain() {
        assertEquals(new BatterState(10, 0, 20), new BatterState(10, 3, 20).afterBreak());
    }

    @Test
    void ballsFacedAloneMeansNoBreakAndNoRuns() {
        assertEquals(new BatterState(7, 7, 0), BatterState.faced(7));
    }

    @Test
    void ballsAndRunsCantBeNegativeOrInconsistent() {
        assertThrows(IllegalArgumentException.class, () -> new BatterState(-1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new BatterState(0, -1, 0));
        assertThrows(IllegalArgumentException.class, () -> new BatterState(0, 0, -1));
        assertThrows(IllegalArgumentException.class, () -> new BatterState(3, 4, 0));
    }
}
