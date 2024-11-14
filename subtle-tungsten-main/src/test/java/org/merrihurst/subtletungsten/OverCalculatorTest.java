package org.merrihurst.subtletungsten;

import com.google.common.collect.ImmutableList;
import org.easymock.EasyMock;
import org.easymock.IMocksControl;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import static org.easymock.EasyMock.*;

class OverCalculatorTest {

    private static final MatchType MATCH_TYPE = MatchType.TEST;
    private final IMocksControl mocksControl = EasyMock.createControl();
    private Team team;
    private BallCalculator ballCalculator;
    private OverCalculator objUnderTest;
    private final BattingAttributes battingAttributes = new BattingAttributes(0);
    private final BowlingAttributes bowlingAttributes = new BowlingAttributes(0);
    private final Player player3 = new Player("Player 3", battingAttributes, bowlingAttributes);
    private final Player player11 = new Player("Player 11", battingAttributes, bowlingAttributes);
    private final Player player2 = new Player("Player 2", battingAttributes, bowlingAttributes);
    private final Player player1 = new Player("Player 1", battingAttributes, bowlingAttributes);

    @BeforeEach
    public void setup() {
        ballCalculator = mocksControl.createMock(ProbabilityBasedBallCalculator.class);
        objUnderTest = new OverCalculator(ballCalculator);

        ImmutableList.Builder<Player> builder = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            builder.add(new Player("Player " + i, battingAttributes, bowlingAttributes));
        }
        team = new Team(builder.build(), "name", 1);

    }

    @Test
    void testCalculateOver_maiden() {
        expect(ballCalculator.calculateBall(anyObject(Player.class), anyObject(Player.class), eq(MATCH_TYPE))).andStubReturn(new BallResult(0, false, player1, null));

        mocksControl.replay();
        Over over = objUnderTest.calculateOver(team, new Player("Bowler 1", battingAttributes, bowlingAttributes), team.players().get(0), team.players().get(1), MATCH_TYPE);
        Assertions.assertEquals("Bowler 1", over.getBowler().getName(), "Wrong bowler");

        for (BallResult ballResult : over.getBallResults()) {
            Assertions.assertEquals(ballResult.getRuns(), 0);
            Assertions.assertFalse(ballResult.isWicket());
            Assertions.assertEquals("Player 1", ballResult.getBatter().getName(), "Wrong player");
        }
        Assertions.assertEquals(player1, over.getNextOverNonStriker(), "Player 1 should be non-striker next over");
        Assertions.assertEquals(player2, over.getNextOverStriker(), "Player 2 should be striker next over");
    }

    @Test
    void testCalculateOver_wicket() {
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE))).andReturn(new BallResult(0, true, player1, WicketType.BOWLED));
        expect(ballCalculator.calculateBall(anyObject(Player.class), not(eq(player1)), eq(MATCH_TYPE))).andStubReturn(new BallResult(0, false, player3, null));

        mocksControl.replay();
        Over over = objUnderTest.calculateOver(team, new Player("Bowler 1", battingAttributes, bowlingAttributes), team.players().get(0), team.players().get(1), MATCH_TYPE);
        Assertions.assertEquals("Bowler 1", over.getBowler().getName(), "Wrong bowler");

        BallResult ballResult = over.getBallResults().get(0);
        Assertions.assertEquals(ballResult.getRuns(), 0);
        Assertions.assertTrue(ballResult.isWicket());
        Assertions.assertEquals("Player 1", ballResult.getBatter().getName(), "Wrong player");

        for (int i = 1; i < over.getBallResults().size(); i++) {
            ballResult = over.getBallResults().get(i);
            Assertions.assertEquals(ballResult.getRuns(), 0);
            Assertions.assertFalse(ballResult.isWicket());
            Assertions.assertEquals("Player 3", ballResult.getBatter().getName(), "Wrong player");
        }

        Assertions.assertEquals(player3, over.getNextOverNonStriker(), "Player 3 should be non-striker next over");
        Assertions.assertEquals(player2, over.getNextOverStriker(), "Player 2 should be striker next over");
    }

    @Test
    void testCalculateOver_wicketAtEndOfOver() {
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE))).andReturn(new BallResult(0, false, player1, null)).times(5);
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE))).andReturn(new BallResult(0, true, player1, WicketType.BOWLED));

        mocksControl.replay();
        Over over = objUnderTest.calculateOver(team, new Player("Bowler 1", battingAttributes, bowlingAttributes), team.players().get(0), team.players().get(1), MATCH_TYPE);
        Assertions.assertEquals("Bowler 1", over.getBowler().getName(), "Wrong bowler");

        for (int i = 0; i < over.getBallResults().size() - 1; i++) {
            BallResult ballResult = over.getBallResults().get(i);
            Assertions.assertEquals(ballResult.getRuns(), 0);
            Assertions.assertFalse(ballResult.isWicket());
            Assertions.assertEquals("Player 1", ballResult.getBatter().getName(), "Wrong player");
        }

        BallResult ballResult = over.getBallResults().get(5);
        Assertions.assertEquals(ballResult.getRuns(), 0);
        Assertions.assertTrue(ballResult.isWicket());

        Assertions.assertEquals(player3, over.getNextOverNonStriker(), "Player 3 should be non-striker next over");
        Assertions.assertEquals(player2, over.getNextOverStriker(), "Player 2 should be striker next over");
    }

    @Test
    void testCalculateOver_lastWicket() {
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player11), eq(MATCH_TYPE))).andReturn(new BallResult(0, true, player11, WicketType.BOWLED));

        mocksControl.replay();
        Over over = objUnderTest.calculateOver(team, new Player("Bowler 1", battingAttributes, bowlingAttributes), team.players().get(10), team.players().get(0), MATCH_TYPE);
        Assertions.assertEquals("Bowler 1", over.getBowler().getName(), "Wrong bowler");

        Assertions.assertEquals(1, over.getBallResults().size(), "Should only be one ball");

        Player player = over.getBallResults().get(0).getBatter();
        Assertions.assertEquals("Player 11", player.getName(), "Wrong player");

        Assertions.assertEquals(player1, over.getNextOverNonStriker(), "Player 1 should be non-striker next over");
        Assertions.assertNull(over.getNextOverStriker(), "There should be no striker next over");
    }

    @Test
    void testCalculateOver_runs() {
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE))).andReturn(new BallResult(1, false, player1, null));
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player2), eq(MATCH_TYPE))).andReturn(new BallResult(2, false, player2, null));
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player2), eq(MATCH_TYPE))).andReturn(new BallResult(3, false, player2, null));
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE))).andReturn(new BallResult(4, false, player1, null));
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE))).andReturn(new BallResult(6, false, player1, null));
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE))).andReturn(new BallResult(0, false, player1, null));

        mocksControl.replay();
        Over over = objUnderTest.calculateOver(team, new Player("Bowler 1", battingAttributes, bowlingAttributes), team.players().get(0), team.players().get(1), MATCH_TYPE);
        Assertions.assertEquals("Bowler 1", over.getBowler().getName(), "Wrong bowler");

        BallResult ballResult = over.getBallResults().get(0);
        Assertions.assertEquals(1, ballResult.getRuns(), "Wrong runs");
        Assertions.assertFalse(ballResult.isWicket(), "Wrong wicket");
        Assertions.assertEquals("Player 1", ballResult.getBatter().getName(), "Wrong player");
        ballResult = over.getBallResults().get(1);
        Assertions.assertEquals(2, ballResult.getRuns(), "Wrong runs");
        Assertions.assertFalse(ballResult.isWicket(), "Wrong wicket");
        Assertions.assertEquals("Player 2", ballResult.getBatter().getName(), "Wrong player");
        ballResult = over.getBallResults().get(2);
        Assertions.assertEquals(3, ballResult.getRuns(), "Wrong runs");
        Assertions.assertFalse(ballResult.isWicket(), "Wrong wicket");
        Assertions.assertEquals("Player 2", ballResult.getBatter().getName(), "Wrong player");
        ballResult = over.getBallResults().get(3);
        Assertions.assertEquals(4, ballResult.getRuns(), "Wrong runs");
        Assertions.assertFalse(ballResult.isWicket(), "Wrong wicket");
        Assertions.assertEquals("Player 1", ballResult.getBatter().getName(), "Wrong player");
        ballResult = over.getBallResults().get(4);
        Assertions.assertEquals(6, ballResult.getRuns(), "Wrong runs");
        Assertions.assertFalse(ballResult.isWicket(), "Wrong wicket");
        Assertions.assertEquals("Player 1", ballResult.getBatter().getName(), "Wrong player");
        ballResult = over.getBallResults().get(5);
        Assertions.assertEquals(0, ballResult.getRuns(), "Wrong runs");
        Assertions.assertFalse(ballResult.isWicket(), "Wrong wicket");
        Assertions.assertEquals("Player 1", ballResult.getBatter().getName(), "Wrong player");

        Assertions.assertEquals(player1, over.getNextOverNonStriker(), "Player 1 should be non-striker next over");
        Assertions.assertEquals(player2, over.getNextOverStriker(), "Player 2 should be striker next over");
    }
}