package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * What {@link NativeBallCalculator} makes of the port's answers, which needs no library.
 */
class NativeBallFallbackTest {

    private final Team side = Teams.numbered("A", 1, "A");
    private final Delivery delivery = Delivery.of(side.players().getLast(), side.players().getFirst(),
            MatchType.TEST);

    @Test
    void aBallThePortFailsAtIsTheJavaCalculatorsToDecide() {
        BallResult four = new BallResult(4, false, delivery.batter(), null);

        assertSame(four, NativeBallCalculator.decided(-1, delivery, _ -> four));
    }

    @Test
    void aBallThePortDecidesIsNotAskedForAgain() {
        BallCalculator never = _ -> {
            throw new AssertionError("The port had decided it");
        };

        assertEquals(new BallResult(3, false, delivery.batter(), null),
                NativeBallCalculator.decided(3, delivery, never));
        // The dismissals are counted from 1, so the first of them is bowled
        assertEquals(WicketType.BOWLED, NativeBallCalculator.decided(1 << 8, delivery, never).wicketType());
    }
}
