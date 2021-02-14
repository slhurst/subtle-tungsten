package org.merrihurst.subtletungsten;

import com.google.common.collect.ImmutableList;
import org.easymock.EasyMock;
import org.easymock.IMocksControl;
import org.junit.Before;
import org.junit.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import static org.easymock.EasyMock.*;
import static org.junit.Assert.*;

public class OverCalculatorTest {

    private final IMocksControl mocksControl = EasyMock.createControl();
    private Team team;
    private BallCalculator ballCalculator;
    private OverCalculator objUnderTest;
    private BattingAttributes battingAttributes = new BattingAttributes(0);
    private BowlingAttributes bowlingAttributes = new BowlingAttributes(0);
    private final Player player3 = new Player("Player 3", battingAttributes, bowlingAttributes);
    private final Player player11 = new Player("Player 11", battingAttributes, bowlingAttributes);
    private final Player player2 = new Player("Player 2", battingAttributes, bowlingAttributes);
    private final Player player1 = new Player("Player 1", battingAttributes, bowlingAttributes);

    @Before
    public void setup() {
        ballCalculator = mocksControl.createMock(BallCalculator.class);
        objUnderTest = new OverCalculator(ballCalculator);

        ImmutableList.Builder<Player> builder = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            builder.add(new Player("Player " + i, battingAttributes, bowlingAttributes));
        }
        team = new Team(builder.build(), "name", 1);

    }

    @Test
    public void testCalculateOver_maiden() throws Exception {
        expect(ballCalculator.calculateBall(anyObject(Player.class), anyObject(Player.class))).andStubReturn(new BallResult(0, false, player1));

        mocksControl.replay();
        Over over = objUnderTest.calculateOver(team, new Player("Bowler 1", battingAttributes, bowlingAttributes), team.getPlayers().get(0), team.getPlayers().get(1));
        assertEquals("Wrong bowler", "Bowler 1", over.getBowler().getName());

        for (BallResult ballResult : over.getBallResults()) {
            assertEquals(ballResult.getRuns(), 0);
            assertFalse(ballResult.isWicket());
            assertEquals("Wrong player", "Player 1", ballResult.getBatter().getName());
        }
        assertEquals("There aren't 2 batters left at the end of the over", 2, over.getBattersAtEndOfOver().size());
        assertTrue("Player 1 should be in", over.getBattersAtEndOfOver().contains(player1));
        assertTrue("Player 2 should be in", over.getBattersAtEndOfOver().contains(player2));
    }

    @Test
    public void testCalculateOver_wicket() throws Exception {
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1))).andReturn(new BallResult(0, true, player1));
        expect(ballCalculator.calculateBall(anyObject(Player.class), not(eq(player1)))).andStubReturn(new BallResult(0, false, player3));

        mocksControl.replay();
        Over over = objUnderTest.calculateOver(team, new Player("Bowler 1", battingAttributes, bowlingAttributes), team.getPlayers().get(0), team.getPlayers().get(1));
        assertEquals("Wrong bowler", "Bowler 1", over.getBowler().getName());

        BallResult ballResult = over.getBallResults().get(0);
        assertEquals(ballResult.getRuns(), 0);
        assertTrue(ballResult.isWicket());
        assertEquals("Wrong player", "Player 1", ballResult.getBatter().getName());

        for (int i = 1; i < over.getBallResults().size(); i++) {
            ballResult = over.getBallResults().get(i);
            assertEquals(ballResult.getRuns(), 0);
            assertFalse(ballResult.isWicket());
            assertEquals("Wrong player", "Player 3", ballResult.getBatter().getName());
        }

        assertEquals("There aren't 2 batters left at the end of the over", 2, over.getBattersAtEndOfOver().size());
        assertTrue("Player 2 should be in", over.getBattersAtEndOfOver().contains(player2));
        assertTrue("Player 3 should be in", over.getBattersAtEndOfOver().contains(player3));
    }

    @Test
    public void testCalculateOver_wicketAtEndOfOver() throws Exception {
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1))).andReturn(new BallResult(0, false, player1)).times(5);
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1))).andReturn(new BallResult(0, true, player1));

        mocksControl.replay();
        Over over = objUnderTest.calculateOver(team, new Player("Bowler 1", battingAttributes, bowlingAttributes), team.getPlayers().get(0), team.getPlayers().get(1));
        assertEquals("Wrong bowler", "Bowler 1", over.getBowler().getName());

        for (int i = 0; i < over.getBallResults().size() - 1; i++) {
            BallResult ballResult = over.getBallResults().get(i);
            assertEquals(ballResult.getRuns(), 0);
            assertFalse(ballResult.isWicket());
            assertEquals("Wrong player", "Player 1", ballResult.getBatter().getName());
        }

        BallResult ballResult = over.getBallResults().get(5);
        assertEquals(ballResult.getRuns(), 0);
        assertTrue(ballResult.isWicket());

        assertEquals("There aren't 2 batters left at the end of the over", 2, over.getBattersAtEndOfOver().size());
        assertTrue("Player 2 should be in", over.getBattersAtEndOfOver().contains(player2));
        assertTrue("Player 3 should be in", over.getBattersAtEndOfOver().contains(player3));
    }

    @Test
    public void testCalculateOver_lastWicket() throws Exception {
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player11))).andReturn(new BallResult(0, true, player11));

        mocksControl.replay();
        Over over = objUnderTest.calculateOver(team, new Player("Bowler 1", battingAttributes, bowlingAttributes), team.getPlayers().get(10), team.getPlayers().get(0));
        assertEquals("Wrong bowler", "Bowler 1", over.getBowler().getName());

        assertEquals("Should only be one ball", 1, over.getBallResults().size());

        Player player = over.getBallResults().get(0).getBatter();
        assertEquals("Wrong player", "Player 11", player.getName());

        assertEquals("Should only be one player at the end of the over", 1, over.getBattersAtEndOfOver().size());
        assertTrue("Should be Player 1 left at the end of the over",  over.getBattersAtEndOfOver().contains(player1));
    }

    @Test
    public void testCalculateOver_runs() throws Exception {
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1))).andReturn(new BallResult(1, false, player1));
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player2))).andReturn(new BallResult(2, false, player2));
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player2))).andReturn(new BallResult(3, false, player2));
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1))).andReturn(new BallResult(4, false, player1));
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1))).andReturn(new BallResult(6, false, player1));
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1))).andReturn(new BallResult(0, false, player1));

        mocksControl.replay();
        Over over = objUnderTest.calculateOver(team, new Player("Bowler 1", battingAttributes, bowlingAttributes), team.getPlayers().get(0), team.getPlayers().get(1));
        assertEquals("Wrong bowler", "Bowler 1", over.getBowler().getName());

        BallResult ballResult = over.getBallResults().get(0);
        assertEquals("Wrong runs", 1, ballResult.getRuns());
        assertFalse("Wrong wicket", ballResult.isWicket());
        assertEquals("Wrong player", "Player 1", ballResult.getBatter().getName());
        ballResult = over.getBallResults().get(1);
        assertEquals("Wrong runs", 2, ballResult.getRuns());
        assertFalse("Wrong wicket", ballResult.isWicket());
        assertEquals("Wrong player", "Player 2", ballResult.getBatter().getName());
        ballResult = over.getBallResults().get(2);
        assertEquals("Wrong runs", 3, ballResult.getRuns());
        assertFalse("Wrong wicket", ballResult.isWicket());
        assertEquals("Wrong player", "Player 2", ballResult.getBatter().getName());
        ballResult = over.getBallResults().get(3);
        assertEquals("Wrong runs", 4, ballResult.getRuns());
        assertFalse("Wrong wicket", ballResult.isWicket());
        assertEquals("Wrong player", "Player 1", ballResult.getBatter().getName());
        ballResult = over.getBallResults().get(4);
        assertEquals("Wrong runs", 6, ballResult.getRuns());
        assertFalse("Wrong wicket", ballResult.isWicket());
        assertEquals("Wrong player", "Player 1", ballResult.getBatter().getName());
        ballResult = over.getBallResults().get(5);
        assertEquals("Wrong runs", 0, ballResult.getRuns());
        assertFalse("Wrong wicket", ballResult.isWicket());
        assertEquals("Wrong player", "Player 1", ballResult.getBatter().getName());

        assertEquals("There aren't 2 batters left at the end of the over", 2, over.getBattersAtEndOfOver().size());
        assertTrue("Player 1 should be in", over.getBattersAtEndOfOver().contains(player1));
        assertTrue("Player 2 should be in", over.getBattersAtEndOfOver().contains(player2));
    }
}