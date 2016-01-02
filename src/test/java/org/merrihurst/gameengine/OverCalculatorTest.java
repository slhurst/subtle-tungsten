package org.merrihurst.gameengine;

import com.google.common.collect.ImmutableList;
import org.easymock.EasyMock;
import org.easymock.IMocksControl;
import org.junit.Before;
import org.junit.Test;
import org.merrihurst.gameengine.model.Result;
import org.merrihurst.gameengine.model.players.Player;
import org.merrihurst.gameengine.model.players.Team;
import org.merrihurst.gameengine.model.scorekeeping.Over;

import static org.easymock.EasyMock.*;
import static org.junit.Assert.*;

public class OverCalculatorTest {

    private final IMocksControl mocksControl = EasyMock.createControl();
    private Team team;
    private BallCalculator ballCalculator;
    private OverCalculator objUnderTest;

    @Before
    public void setup() {
        ballCalculator = mocksControl.createMock(BallCalculator.class);
        objUnderTest = new OverCalculator(ballCalculator);

        ImmutableList.Builder<Player> builder = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            builder.add(new Player("Player " + i));
        }
        team = new Team(builder.build());

    }

    @Test
    public void testCalculateOver_maiden() throws Exception {
        expect(ballCalculator.calculateBall(anyObject(Player.class), anyObject(Player.class))).andStubReturn(new Result(0, false));

        mocksControl.replay();
        Over over = objUnderTest.calculateOver(team, new Player("Bowler 1"), team.players.get(0), team.players.get(1));
        assertEquals("Wrong bowler", "Bowler 1", over.bowler.name);

        for (Player player : over.playerWhoFaced) {
            assertEquals("Wrong player", "Player 1", player.name);
        }

        for (Result result : over.results) {
            assertEquals(result.runs, 0);
            assertFalse(result.wicket);
        }
        assertEquals("There aren't 2 batters left at the end of the over", 2, over.battersAtEndOfOver.size());
        assertTrue("Player 1 should be in", over.battersAtEndOfOver.contains(new Player("Player 1")));
        assertTrue("Player 2 should be in", over.battersAtEndOfOver.contains(new Player("Player 2")));
    }

    @Test
    public void testCalculateOver_wicket() throws Exception {
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(new Player("Player 1")))).andReturn(new Result(0, true));
        expect(ballCalculator.calculateBall(anyObject(Player.class), not(eq(new Player("Player 1"))))).andStubReturn(new Result(0, false));

        mocksControl.replay();
        Over over = objUnderTest.calculateOver(team, new Player("Bowler 1"), team.players.get(0), team.players.get(1));
        assertEquals("Wrong bowler", "Bowler 1", over.bowler.name);

        Player player = over.playerWhoFaced.get(0);
        assertEquals("Wrong player", "Player 1", player.name);

        for (int i = 1; i < over.playerWhoFaced.size(); i++) {
            assertEquals("Wrong player", "Player 3", over.playerWhoFaced.get(i).name);
        }

        Result result = over.results.get(0);
        assertEquals(result.runs, 0);
        assertTrue(result.wicket);

        for (int i = 1; i < over.results.size(); i++) {
            result = over.results.get(i);
            assertEquals(result.runs, 0);
            assertFalse(result.wicket);
        }

        assertEquals("There aren't 2 batters left at the end of the over", 2, over.battersAtEndOfOver.size());
        assertTrue("Player 2 should be in", over.battersAtEndOfOver.contains(new Player("Player 2")));
        assertTrue("Player 3 should be in", over.battersAtEndOfOver.contains(new Player("Player 3")));
    }

    @Test
    public void testCalculateOver_wicketAtEndOfOver() throws Exception {
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(new Player("Player 1")))).andReturn(new Result(0, false)).times(5);
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(new Player("Player 1")))).andReturn(new Result(0, true));

        mocksControl.replay();
        Over over = objUnderTest.calculateOver(team, new Player("Bowler 1"), team.players.get(0), team.players.get(1));
        assertEquals("Wrong bowler", "Bowler 1", over.bowler.name);

        for (int i = 0; i < over.playerWhoFaced.size(); i++) {
            assertEquals("Wrong player", "Player 1", over.playerWhoFaced.get(i).name);
        }

        for (int i = 0; i < over.playerWhoFaced.size() - 1; i++) {
            Result result = over.results.get(i);
            assertEquals(result.runs, 0);
            assertFalse(result.wicket);
        }

        Result result = over.results.get(5);
        assertEquals(result.runs, 0);
        assertTrue(result.wicket);

        assertEquals("There aren't 2 batters left at the end of the over", 2, over.battersAtEndOfOver.size());
        assertTrue("Player 2 should be in", over.battersAtEndOfOver.contains(new Player("Player 2")));
        assertTrue("Player 3 should be in", over.battersAtEndOfOver.contains(new Player("Player 3")));
    }

    @Test
    public void testCalculateOver_lastWicket() throws Exception {
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(new Player("Player 11")))).andReturn(new Result(0, true));

        mocksControl.replay();
        Over over = objUnderTest.calculateOver(team, new Player("Bowler 1"), team.players.get(10), team.players.get(0));
        assertEquals("Wrong bowler", "Bowler 1", over.bowler.name);

        assertEquals("Should only be one ball", 1, over.playerWhoFaced.size());
        assertEquals("Should only be one ball", 1, over.results.size());

        Player player = over.playerWhoFaced.get(0);
        assertEquals("Wrong player", "Player 11", player.name);

        assertEquals("Should only be one player at the end of the over", 1, over.battersAtEndOfOver.size());
        assertTrue("Should be Player 1 left at the end of the over",  over.battersAtEndOfOver.contains(new Player("Player 1")));
    }

    @Test
    public void testCalculateOver_runs() throws Exception {
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(new Player("Player 1")))).andReturn(new Result(1, false));
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(new Player("Player 2")))).andReturn(new Result(2, false));
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(new Player("Player 2")))).andReturn(new Result(3, false));
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(new Player("Player 1")))).andReturn(new Result(4, false));
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(new Player("Player 1")))).andReturn(new Result(6, false));
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(new Player("Player 1")))).andReturn(new Result(0, false));

        mocksControl.replay();
        Over over = objUnderTest.calculateOver(team, new Player("Bowler 1"), team.players.get(0), team.players.get(1));
        assertEquals("Wrong bowler", "Bowler 1", over.bowler.name);

        Player player = over.playerWhoFaced.get(0);
        assertEquals("Wrong player", "Player 1", player.name);
        player = over.playerWhoFaced.get(1);
        assertEquals("Wrong player", "Player 2", player.name);
        player = over.playerWhoFaced.get(2);
        assertEquals("Wrong player", "Player 2", player.name);
        player = over.playerWhoFaced.get(3);
        assertEquals("Wrong player", "Player 1", player.name);
        player = over.playerWhoFaced.get(4);
        assertEquals("Wrong player", "Player 1", player.name);
        player = over.playerWhoFaced.get(5);
        assertEquals("Wrong player", "Player 1", player.name);

        Result result = over.results.get(0);
        assertEquals("Wrong runs", 1, result.runs);
        assertFalse("Wrong wicket", result.wicket);
        result = over.results.get(1);
        assertEquals("Wrong runs", 2, result.runs);
        assertFalse("Wrong wicket", result.wicket);
        result = over.results.get(2);
        assertEquals("Wrong runs", 3, result.runs);
        assertFalse("Wrong wicket", result.wicket);
        result = over.results.get(3);
        assertEquals("Wrong runs", 4, result.runs);
        assertFalse("Wrong wicket", result.wicket);
        result = over.results.get(4);
        assertEquals("Wrong runs", 6, result.runs);
        assertFalse("Wrong wicket", result.wicket);
        result = over.results.get(5);
        assertEquals("Wrong runs", 0, result.runs);
        assertFalse("Wrong wicket", result.wicket);

        assertEquals("There aren't 2 batters left at the end of the over", 2, over.battersAtEndOfOver.size());
        assertTrue("Player 1 should be in", over.battersAtEndOfOver.contains(new Player("Player 1")));
        assertTrue("Player 2 should be in", over.battersAtEndOfOver.contains(new Player("Player 2")));
    }
}