package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;


import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SetUpTest {

    private static final Player BOWLER = Players.named("Bowler").batting(10).bowling(70).build();
    private static final Player BATTER = Players.named("Batter").batting(70).bowling(5).build();

    @Test
    void anOrdinaryBallChangesNothing() {
        assertEquals(0, SetUp.NONE.survivalEdge());
        assertEquals(0, SetUp.NONE.scoringEdge());
    }

    @Test
    void theEdgesWeighWhatReadingItIsWorthByTheChanceOfDoingSo() {
        SetUp fooled = new SetUp(SetUp.Kind.THE_OTHER_WAY, 0);
        SetUp read = new SetUp(SetUp.Kind.THE_OTHER_WAY, 1);
        SetUp either = new SetUp(SetUp.Kind.THE_OTHER_WAY, 0.25);
        assertEquals(SetUp.FOOLED_SURVIVAL, fooled.survivalEdge());
        assertEquals(0, fooled.scoringEdge());
        assertEquals(SetUp.READ_SURVIVAL, read.survivalEdge());
        assertEquals(SetUp.READ_SCORING, read.scoringEdge());
        assertEquals(0.25 * SetUp.READ_SURVIVAL + 0.75 * SetUp.FOOLED_SURVIVAL, either.survivalEdge(), 1e-9);
    }

    @Test
    void theChanceMustBeAChance() {
        assertThrows(IllegalArgumentException.class, () -> new SetUp(SetUp.Kind.STRAIGHT_ON, -0.1));
        assertThrows(IllegalArgumentException.class, () -> new SetUp(SetUp.Kind.STRAIGHT_ON, 1.1));
        assertThrows(IllegalArgumentException.class, () -> new SetUp(SetUp.Kind.STRAIGHT_ON, Double.NaN));
        assertThrows(NullPointerException.class, () -> new SetUp(null, 0.5));
    }

    private static int wickets(SetUp setUp) {
        AttributeBasedBallCalculator calculator = new AttributeBasedBallCalculator(42);
        Delivery delivery = Delivery.of(BOWLER, BATTER, MatchType.TEST).withSetUp(setUp);
        int wickets = 0;
        for (int i = 0; i < 50_000; i++) {
            BallResult ball = calculator.calculateBall(delivery);
            wickets += ball.wicket() ? 1 : 0;
        }
        return wickets;
    }

    @Test
    void aBatterFooledByItIsOutMoreOftenAndOneWhoReadsItLessOften() {
        int ordinary = wickets(SetUp.NONE);
        int fooled = wickets(new SetUp(SetUp.Kind.THE_OTHER_WAY, 0));
        int read = wickets(new SetUp(SetUp.Kind.THE_OTHER_WAY, 1));
        assertTrue(fooled > ordinary * 1.05, fooled + " fooled, " + ordinary + " ordinary");
        assertTrue(read < ordinary * 0.97, read + " read, " + ordinary + " ordinary");
    }
}
