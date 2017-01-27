package org.merrihurst.gameengine;

import org.junit.Ignore;
import org.junit.Test;
import org.merrihurst.gameengine.model.BallResult;
import org.merrihurst.gameengine.model.players.BattingAttributes;
import org.merrihurst.gameengine.model.players.BowlingAttributes;
import org.merrihurst.gameengine.model.players.Player;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class BallCalculatorTest {

    private final BallCalculator objUnderTest = new BallCalculator();
    private BattingAttributes battingAttributes = new BattingAttributes(0);
    private BowlingAttributes bowlingAttributes = new BowlingAttributes(0);

    @Test
    @Ignore
    public void testCalculateBallBasic(){
        Player player = new Player(1, "Player 1", battingAttributes, bowlingAttributes);
        BallResult ballResult = objUnderTest.calculateBall(player, player);
        assertTrue(ballResult.isWicket());
        assertEquals(ballResult.getRuns(), 0);
        assertEquals(ballResult.getBatter(), player);
    }

}