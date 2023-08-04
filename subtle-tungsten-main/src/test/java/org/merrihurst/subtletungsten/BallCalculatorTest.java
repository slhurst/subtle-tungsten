package org.merrihurst.subtletungsten;

import org.junit.Ignore;
import org.junit.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class BallCalculatorTest {

    private final BallCalculator objUnderTest = new ProbabilityBasedBallCalculator();
    private final BattingAttributes battingAttributes = new BattingAttributes(0);
    private final BowlingAttributes bowlingAttributes = new BowlingAttributes(0);

    @Test
    @Ignore
    public void testCalculateBallBasic(){
        Player player = new Player("Player 1", battingAttributes, bowlingAttributes);
        BallResult ballResult = objUnderTest.calculateBall(player, player, MatchType.TEST);
        assertTrue(ballResult.isWicket());
        assertEquals(ballResult.getRuns(), 0);
        assertEquals(ballResult.getBatter(), player);
    }

}