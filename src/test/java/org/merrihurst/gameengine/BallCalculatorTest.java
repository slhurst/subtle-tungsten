package org.merrihurst.gameengine;

import org.junit.Test;
import org.merrihurst.gameengine.model.Result;
import org.merrihurst.gameengine.model.players.Player;

import static org.junit.Assert.*;

public class BallCalculatorTest {

    private final BallCalculator objUnderTest = new BallCalculator();

    @Test
    public void testCalculateBallBasic(){
        Result result = objUnderTest.calculateBall(new Player("Player 1"), new Player("Player 1"));
        assertTrue(result.wicket);
        assertEquals(result.runs, 0);
    }

}