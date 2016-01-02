package org.merrihurst.gameengine;

import org.junit.Test;
import org.merrihurst.gameengine.model.players.Batter;
import org.merrihurst.gameengine.model.players.Bowler;
import org.merrihurst.gameengine.model.Pitch;
import org.merrihurst.gameengine.model.Result;

import static org.junit.Assert.*;

public class BallCalculatorTest {

    private final BallCalculator objUnderTest = new BallCalculator();

    @Test
    public void testCalculateBallBasic(){
        Result result = objUnderTest.calculateBall(new Bowler(), new Batter(), new Pitch());
        assertEquals(result.wickets, 1);
        assertEquals(result.runs, 0);
    }

}