package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import org.easymock.EasyMock;
import org.easymock.IMocksControl;
import org.easymock.LogicalOperator;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.ball.BallCalculator;
import org.merrihurst.subtletungsten.engine.ball.Pressure;
import org.merrihurst.subtletungsten.engine.ball.BatterState;
import org.merrihurst.subtletungsten.engine.ball.InningsPhase;
import org.merrihurst.subtletungsten.engine.ball.ProbabilityBasedBallCalculator;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.OptionalInt;

import static org.easymock.EasyMock.*;

class OverCalculatorTest {

    private static final MatchType MATCH_TYPE = MatchType.TEST;
    /** Fielders who never drop a catch or miss a stumping, so tests that need a dismissal always get one */
    private static final FieldingAttributes FLAWLESS = new FieldingAttributes(100, 100);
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
    void setup() {
        ballCalculator = mocksControl.createMock(ProbabilityBasedBallCalculator.class);
        objUnderTest = new OverCalculator(ballCalculator);

        ImmutableList.Builder<Player> builder = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            builder.add(new Player("Player " + i, battingAttributes, bowlingAttributes));
        }
        team = new Team(builder.build(), "name", 1);

    }

    /**
     * Bowls a whole over to {@link #team}. When a wicket falls the next batter in the order comes in: everyone below
     * whichever of the two batters in is lower in the order.
     */
    private Over bowlOver(Team bowlingTeam, Player bowler, Player striker, Player nonStriker, Integer runsNeeded) {
        int lowest = Math.max(team.players().indexOf(striker), team.players().indexOf(nonStriker));
        List<Player> yetToBat = team.players().subList(lowest + 1, team.players().size());
        OptionalInt needed = runsNeeded == null ? OptionalInt.empty() : OptionalInt.of(runsNeeded);
        OverCalculator.Result result = objUnderTest.bowl(PartOver.start(bowler, striker, nonStriker),
                new OverCalculator.Conditions(MATCH_TYPE, yetToBat, bowlingTeam, needed, OverCalculator.OnWicket.SEND_IN_NEXT,
                        p -> BattingAggression.NEUTRAL, PitchAttributes.MIDWAY, p -> BatterState.NEW));
        return ((OverCalculator.Result.Finished) result).over();
    }

    @Test
    void testCalculateOver_maiden() {
        expect(ballCalculator.calculateBall(anyObject(Player.class), anyObject(Player.class), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andStubReturn(new BallResult(0, false, player1, null));

        mocksControl.replay();
        Over over = bowlOver(null, new Player("Bowler 1", battingAttributes, bowlingAttributes), team.players().get(0), team.players().get(1), null);
        Assertions.assertEquals("Bowler 1", over.bowler().name(), "Wrong bowler");

        for (BallResult ballResult : over.ballResults()) {
            Assertions.assertEquals(ballResult.runs(), 0);
            Assertions.assertFalse(ballResult.wicket());
            Assertions.assertEquals("Player 1", ballResult.batter().name(), "Wrong player");
        }
        Assertions.assertEquals(player1, over.nextOverNonStriker(), "Player 1 should be non-striker next over");
        Assertions.assertEquals(player2, over.nextOverStriker(), "Player 2 should be striker next over");
    }

    @Test
    void testCalculateOver_fielderAssignedForCatchButNotBowled() {
        Player bowler = new Player("Bowler 1", battingAttributes, bowlingAttributes).withFielding(FLAWLESS);
        ImmutableList.Builder<Player> fielders = ImmutableList.builder();
        fielders.add(bowler);
        for (int i = 2; i <= 11; i++) {
            fielders.add(new Player("Fielder " + i, battingAttributes, bowlingAttributes).withFielding(FLAWLESS));
        }
        Team bowlingTeam = new Team(fielders.build(), "bowlers", 2);
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(new BallResult(0, true, player1, WicketType.CAUGHT));
        expect(ballCalculator.calculateBall(anyObject(Player.class), not(eq(player1)), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(new BallResult(0, true, player3, WicketType.BOWLED))
                .andStubReturn(new BallResult(0, false, player3, null));

        mocksControl.replay();
        Over over = bowlOver(bowlingTeam, bowler, team.players().get(0), team.players().get(1), null);

        BallResult caught = over.ballResults().get(0);
        Assertions.assertNotNull(caught.fielder(), "a catch needs a fielder");
        Assertions.assertTrue(bowlingTeam.players().contains(caught.fielder()));
        Assertions.assertNull(over.ballResults().get(1).fielder(), "no fielder for a bowled");
    }

    @Test
    void testCalculateOver_keeperTakesEveryStumping() {
        Player bowler = new Player("Bowler 1", battingAttributes, bowlingAttributes);
        Player keeper = new Player("Keeper", battingAttributes, bowlingAttributes, true).withFielding(FLAWLESS);
        ImmutableList.Builder<Player> fielders = ImmutableList.builder();
        fielders.add(bowler, keeper);
        for (int i = 3; i <= 11; i++) {
            fielders.add(new Player("Fielder " + i, battingAttributes, bowlingAttributes));
        }
        Team bowlingTeam = new Team(fielders.build(), "bowlers", 2);
        Assertions.assertEquals(keeper, bowlingTeam.wicketkeeper());
        for (int run = 0; run < 20; run++) {
            mocksControl.reset();
            expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE),
                    anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                    .andReturn(new BallResult(0, true, player1, WicketType.STUMPED));
            expect(ballCalculator.calculateBall(anyObject(Player.class), not(eq(player1)), eq(MATCH_TYPE),
                    anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                    .andStubReturn(new BallResult(0, false, player3, null));
            mocksControl.replay();
            Over over = bowlOver(bowlingTeam, bowler, team.players().get(0), team.players().get(1), null);
            Assertions.assertEquals(keeper, over.ballResults().get(0).fielder());
        }
    }

    @Test
    void testCalculateOver_keeperTakesAboutAQuarterOfCatches() {
        Player bowler = new Player("Bowler 1", battingAttributes, bowlingAttributes).withFielding(FLAWLESS);
        Player keeper = new Player("Keeper", battingAttributes, bowlingAttributes, true).withFielding(FLAWLESS);
        ImmutableList.Builder<Player> fielders = ImmutableList.builder();
        fielders.add(bowler, keeper);
        for (int i = 3; i <= 11; i++) {
            fielders.add(new Player("Fielder " + i, battingAttributes, bowlingAttributes).withFielding(FLAWLESS));
        }
        Team bowlingTeam = new Team(fielders.build(), "bowlers", 2);
        int keeperCatches = 0;
        int bowlerCatches = 0;
        int runs = 2000;
        for (int run = 0; run < runs; run++) {
            mocksControl.reset();
            expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE),
                    anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                    .andReturn(new BallResult(0, true, player1, WicketType.CAUGHT));
            expect(ballCalculator.calculateBall(anyObject(Player.class), not(eq(player1)), eq(MATCH_TYPE),
                    anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                    .andStubReturn(new BallResult(0, false, player3, null));
            mocksControl.replay();
            Over over = bowlOver(bowlingTeam, bowler, team.players().get(0), team.players().get(1), null);
            Player fielder = over.ballResults().get(0).fielder();
            if (fielder.equals(keeper)) keeperCatches++;
            if (fielder.equals(bowler)) bowlerCatches++;
        }
        double share = keeperCatches / (double) runs;
        Assertions.assertTrue(share > 0.21 && share < 0.29, "keeper share of catches was " + share);
        Assertions.assertTrue(bowlerCatches > 0, "bowlers should take some catches");
    }

    @Test
    void testCalculateOver_stopsOnTheBallThatWinsTheMatch() {
        expect(ballCalculator.calculateBall(anyObject(Player.class), anyObject(Player.class), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andStubReturn(new BallResult(4, false, player1, null));

        mocksControl.replay();
        // 10 needed: 4 + 4 isn't enough, the third four wins it
        Over over = bowlOver(null, new Player("Bowler 1", battingAttributes, bowlingAttributes), team.players().get(0), team.players().get(1), 10);
        Assertions.assertEquals(3, over.ballResults().size());
    }

    @Test
    void testCalculateOver_playsAFullOverIfTheTargetIsOutOfReach() {
        expect(ballCalculator.calculateBall(anyObject(Player.class), anyObject(Player.class), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andStubReturn(new BallResult(1, false, player1, null));

        mocksControl.replay();
        Over over = bowlOver(null, new Player("Bowler 1", battingAttributes, bowlingAttributes), team.players().get(0), team.players().get(1), 10);
        Assertions.assertEquals(6, over.ballResults().size());
    }

    @Test
    void testCalculateOver_wicket() {
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(new BallResult(0, true, player1, WicketType.BOWLED));
        expect(ballCalculator.calculateBall(anyObject(Player.class), not(eq(player1)), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andStubReturn(new BallResult(0, false, player3, null));

        mocksControl.replay();
        Over over = bowlOver(null, new Player("Bowler 1", battingAttributes, bowlingAttributes), team.players().get(0), team.players().get(1), null);
        Assertions.assertEquals("Bowler 1", over.bowler().name(), "Wrong bowler");

        BallResult ballResult = over.ballResults().get(0);
        Assertions.assertEquals(ballResult.runs(), 0);
        Assertions.assertTrue(ballResult.wicket());
        Assertions.assertEquals("Player 1", ballResult.batter().name(), "Wrong player");

        for (int i = 1; i < over.ballResults().size(); i++) {
            ballResult = over.ballResults().get(i);
            Assertions.assertEquals(ballResult.runs(), 0);
            Assertions.assertFalse(ballResult.wicket());
            Assertions.assertEquals("Player 3", ballResult.batter().name(), "Wrong player");
        }

        Assertions.assertEquals(player3, over.nextOverNonStriker(), "Player 3 should be non-striker next over");
        Assertions.assertEquals(player2, over.nextOverStriker(), "Player 2 should be striker next over");
    }

    @Test
    void testCalculateOver_wicketAtEndOfOver() {
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(new BallResult(0, false, player1, null)).times(5);
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(new BallResult(0, true, player1, WicketType.BOWLED));

        mocksControl.replay();
        Over over = bowlOver(null, new Player("Bowler 1", battingAttributes, bowlingAttributes), team.players().get(0), team.players().get(1), null);
        Assertions.assertEquals("Bowler 1", over.bowler().name(), "Wrong bowler");

        for (int i = 0; i < over.ballResults().size() - 1; i++) {
            BallResult ballResult = over.ballResults().get(i);
            Assertions.assertEquals(ballResult.runs(), 0);
            Assertions.assertFalse(ballResult.wicket());
            Assertions.assertEquals("Player 1", ballResult.batter().name(), "Wrong player");
        }

        BallResult ballResult = over.ballResults().get(5);
        Assertions.assertEquals(ballResult.runs(), 0);
        Assertions.assertTrue(ballResult.wicket());

        Assertions.assertEquals(player3, over.nextOverNonStriker(), "Player 3 should be non-striker next over");
        Assertions.assertEquals(player2, over.nextOverStriker(), "Player 2 should be striker next over");
    }

    @Test
    void testCalculateOver_lastWicket() {
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player11), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(new BallResult(0, true, player11, WicketType.BOWLED));

        mocksControl.replay();
        Over over = bowlOver(null, new Player("Bowler 1", battingAttributes, bowlingAttributes), team.players().get(10), team.players().get(0), null);
        Assertions.assertEquals("Bowler 1", over.bowler().name(), "Wrong bowler");

        Assertions.assertEquals(1, over.ballResults().size(), "Should only be one ball");

        Player player = over.ballResults().get(0).batter();
        Assertions.assertEquals("Player 11", player.name(), "Wrong player");

        Assertions.assertEquals(player1, over.nextOverNonStriker(), "Player 1 should be non-striker next over");
        Assertions.assertNull(over.nextOverStriker(), "There should be no striker next over");
    }

    @Test
    void testCalculateOver_runs() {
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(new BallResult(1, false, player1, null));
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player2), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(new BallResult(2, false, player2, null));
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player2), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(new BallResult(3, false, player2, null));
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(new BallResult(4, false, player1, null));
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(new BallResult(6, false, player1, null));
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(new BallResult(0, false, player1, null));

        mocksControl.replay();
        Over over = bowlOver(null, new Player("Bowler 1", battingAttributes, bowlingAttributes), team.players().get(0), team.players().get(1), null);
        Assertions.assertEquals("Bowler 1", over.bowler().name(), "Wrong bowler");

        BallResult ballResult = over.ballResults().get(0);
        Assertions.assertEquals(1, ballResult.runs(), "Wrong runs");
        Assertions.assertFalse(ballResult.wicket(), "Wrong wicket");
        Assertions.assertEquals("Player 1", ballResult.batter().name(), "Wrong player");
        ballResult = over.ballResults().get(1);
        Assertions.assertEquals(2, ballResult.runs(), "Wrong runs");
        Assertions.assertFalse(ballResult.wicket(), "Wrong wicket");
        Assertions.assertEquals("Player 2", ballResult.batter().name(), "Wrong player");
        ballResult = over.ballResults().get(2);
        Assertions.assertEquals(3, ballResult.runs(), "Wrong runs");
        Assertions.assertFalse(ballResult.wicket(), "Wrong wicket");
        Assertions.assertEquals("Player 2", ballResult.batter().name(), "Wrong player");
        ballResult = over.ballResults().get(3);
        Assertions.assertEquals(4, ballResult.runs(), "Wrong runs");
        Assertions.assertFalse(ballResult.wicket(), "Wrong wicket");
        Assertions.assertEquals("Player 1", ballResult.batter().name(), "Wrong player");
        ballResult = over.ballResults().get(4);
        Assertions.assertEquals(6, ballResult.runs(), "Wrong runs");
        Assertions.assertFalse(ballResult.wicket(), "Wrong wicket");
        Assertions.assertEquals("Player 1", ballResult.batter().name(), "Wrong player");
        ballResult = over.ballResults().get(5);
        Assertions.assertEquals(0, ballResult.runs(), "Wrong runs");
        Assertions.assertFalse(ballResult.wicket(), "Wrong wicket");
        Assertions.assertEquals("Player 1", ballResult.batter().name(), "Wrong player");

        Assertions.assertEquals(player1, over.nextOverNonStriker(), "Player 1 should be non-striker next over");
        Assertions.assertEquals(player2, over.nextOverStriker(), "Player 2 should be striker next over");
    }

    /**
     * Bowls an over to Player 1, with Player 2 at the other end, in which the first ball is {@code first} and every
     * other ball is a dot.
     */
    private Over overStartingWith(BallResult first) {
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(first);
        expect(ballCalculator.calculateBall(anyObject(Player.class), anyObject(Player.class), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andStubReturn(new BallResult(0, false, player3, null));
        mocksControl.replay();
        return bowlOver(null, new Player("Bowler 1", battingAttributes, bowlingAttributes), player1, player2, null);
    }

    /** The batters had crossed, so the new batter goes to the non-striker's end and the other batter faces. */
    @Test
    void aStrikerRunOutAfterASingleLeavesTheNewBatterAtTheNonStrikersEnd() {
        Over over = overStartingWith(BallResult.runOut(1, player1, false));
        Assertions.assertEquals(1, over.ballResults().getFirst().runs(), "the completed run counts");
        Assertions.assertEquals(player1, over.ballResults().getFirst().dismissed());
        Assertions.assertEquals(player3, over.ballResults().get(1).nonStriker());
        Assertions.assertEquals(player3, over.nextOverStriker(), "six balls, so the ends change at the end of the over");
        Assertions.assertEquals(player2, over.nextOverNonStriker());
    }

    @Test
    void aStrikerRunOutWithoutARunBringsTheNewBatterOnStrike() {
        Over over = overStartingWith(BallResult.runOut(0, player1, false));
        Assertions.assertEquals(player2, over.ballResults().get(1).nonStriker());
        Assertions.assertEquals(player2, over.nextOverStriker());
        Assertions.assertEquals(player3, over.nextOverNonStriker());
    }

    /** E.g. backing up too far, or a straight drive deflected onto the stumps. */
    @Test
    void theNonStrikerCanBeRunOut() {
        Over over = overStartingWith(BallResult.runOut(0, player1, true));
        BallResult runOut = over.ballResults().getFirst();
        Assertions.assertEquals(player2, runOut.nonStriker());
        Assertions.assertEquals(player2, runOut.dismissed());
        Assertions.assertEquals(player3, over.ballResults().get(1).nonStriker(),
                "the new batter goes to the non-striker's end");
        Assertions.assertEquals(player3, over.nextOverStriker());
        Assertions.assertEquals(player1, over.nextOverNonStriker());
    }

    @Test
    void aNonStrikerRunOutAfterASingleBringsTheNewBatterOnStrike() {
        Over over = overStartingWith(BallResult.runOut(1, player1, true));
        Assertions.assertEquals(player1, over.ballResults().get(1).nonStriker(), "the batters crossed");
        Assertions.assertEquals(player1, over.nextOverStriker());
        Assertions.assertEquals(player3, over.nextOverNonStriker());
    }

    /** The Laws have said so since 2022, whether or not the batters crossed while the ball was in the air. */
    @Test
    void theNewBatterTakesStrikeAfterACatch() {
        Over over = overStartingWith(new BallResult(0, true, player1, WicketType.CAUGHT));
        Assertions.assertEquals(player2, over.ballResults().get(1).nonStriker());
        Assertions.assertEquals(player2, over.nextOverStriker());
        Assertions.assertEquals(player3, over.nextOverNonStriker());
    }

    @Test
    void eachBatterPlaysAsTold() {
        PartOver start = PartOver.start(new Player("Bowler 1", battingAttributes, bowlingAttributes), player1, player2);
        // Player 1 attacks and takes a single; Player 2 defends and blocks out the over
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE),
                eq(BattingAggression.ATTACK), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(new BallResult(1, false, player1, null));
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player2), eq(MATCH_TYPE),
                eq(BattingAggression.DEFEND), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(new BallResult(0, false, player2, null)).times(5);

        mocksControl.replay();
        OverCalculator.Result result = objUnderTest.bowl(start, new OverCalculator.Conditions(MATCH_TYPE, List.of(), null,
                OptionalInt.empty(), OverCalculator.OnWicket.SEND_IN_NEXT,
                p -> p.equals(player1) ? BattingAggression.ATTACK : BattingAggression.DEFEND,
                PitchAttributes.MIDWAY, p -> BatterState.NEW));
        Assertions.assertEquals(6, ((OverCalculator.Result.Finished) result).over().ballResults().size());
        mocksControl.verify();
    }

    @Test
    void eachBallKnowsHowManyTheStrikerHasFaced() {
        Player bowler = new Player("Bowler 1", battingAttributes, bowlingAttributes);
        // Player 1 has faced 10 balls before this over and 1 in it so far; Player 2 has faced 3 before it
        PartOver start = new PartOver(bowler, ImmutableList.of(new BallResult(0, false, player1, null)), player1, player2);
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), eq(BatterState.faced(11)), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(new BallResult(0, false, player1, null));
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), eq(BatterState.faced(12)), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(new BallResult(1, false, player1, null));
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player2), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), eq(BatterState.faced(3)), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(new BallResult(0, false, player2, null));
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player2), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), eq(BatterState.faced(4)), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(new BallResult(0, false, player2, null));
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player2), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), eq(BatterState.faced(5)), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(new BallResult(0, false, player2, null));

        mocksControl.replay();
        objUnderTest.bowl(start, new OverCalculator.Conditions(MATCH_TYPE, List.of(), null, OptionalInt.empty(),
                OverCalculator.OnWicket.SEND_IN_NEXT, p -> BattingAggression.NEUTRAL, PitchAttributes.MIDWAY,
                p -> BatterState.faced(p.equals(player1) ? 11 : 3)));
        mocksControl.verify();
    }

    @Test
    void everyBallOfTheOverIsBowledWithTheSameBall() {
        PartOver start = PartOver.start(new Player("Bowler 1", battingAttributes, bowlingAttributes), player1, player2);
        expect(ballCalculator.calculateBall(anyObject(Player.class), anyObject(Player.class), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), eq(37), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(new BallResult(0, false, player1, null)).times(6);

        mocksControl.replay();
        objUnderTest.bowl(start, new OverCalculator.Conditions(MATCH_TYPE, List.of(), null, OptionalInt.empty(),
                OverCalculator.OnWicket.SEND_IN_NEXT, p -> BattingAggression.NEUTRAL, PitchAttributes.MIDWAY,
                p -> BatterState.NEW, 37, 0));
        mocksControl.verify();
    }

    private OverCalculator.Result bowlStoppingAtWickets(Player striker, Player nonStriker, List<Player> yetToBat, Integer runsNeeded) {
        OptionalInt needed = runsNeeded == null ? OptionalInt.empty() : OptionalInt.of(runsNeeded);
        return objUnderTest.bowl(PartOver.start(new Player("Bowler 1", battingAttributes, bowlingAttributes), striker, nonStriker),
                new OverCalculator.Conditions(MATCH_TYPE, yetToBat, null, needed, OverCalculator.OnWicket.STOP,
                        p -> BattingAggression.NEUTRAL, PitchAttributes.MIDWAY, p -> BatterState.NEW));
    }

    @Test
    void stoppingAtWicketsLeavesTheOverWaitingForTheNextBatter() {
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(new BallResult(0, false, player1, null))
                .andReturn(new BallResult(0, true, player1, WicketType.BOWLED));
        mocksControl.replay();
        OverCalculator.Result result = bowlStoppingAtWickets(player1, player2, List.of(player3), null);
        PartOver stopped = Assertions.assertInstanceOf(OverCalculator.Result.Stopped.class, result).partOver();
        Assertions.assertEquals(2, stopped.balls().size());
        Assertions.assertTrue(stopped.needsBatter());
        Assertions.assertEquals(player2, stopped.nonStriker());
        mocksControl.verify();
    }

    @Test
    void aRunOutCanLeaveTheNonStrikersEndWaitingForTheNextBatter() {
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(BallResult.runOut(0, player1, true));
        mocksControl.replay();
        OverCalculator.Result result = bowlStoppingAtWickets(player1, player2, List.of(player3), null);
        PartOver stopped = Assertions.assertInstanceOf(OverCalculator.Result.Stopped.class, result).partOver();
        Assertions.assertTrue(stopped.needsBatter());
        Assertions.assertEquals(player1, stopped.striker());
        Assertions.assertNull(stopped.nonStriker());
        PartOver resumed = stopped.withNewBatter(player3);
        Assertions.assertFalse(resumed.needsBatter());
        Assertions.assertEquals(player1, resumed.striker());
        Assertions.assertEquals(player3, resumed.nonStriker());
        Assertions.assertThrows(IllegalStateException.class, () -> resumed.withNewBatter(player11));
        mocksControl.verify();
    }

    @Test
    void aStrikerRunOutAfterASingleWaitsForTheNextBatterAtTheNonStrikersEnd() {
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(BallResult.runOut(1, player1, false));
        mocksControl.replay();
        PartOver stopped = Assertions.assertInstanceOf(OverCalculator.Result.Stopped.class,
                bowlStoppingAtWickets(player1, player2, List.of(player3), null)).partOver();
        Assertions.assertTrue(stopped.needsBatter());
        Assertions.assertEquals(player2, stopped.striker(), "the batters crossed");
        Assertions.assertNull(stopped.nonStriker());
        mocksControl.verify();
    }

    @Test
    void theSideIsAllOutWhenTheLastNonStrikerIsRunOut() {
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(BallResult.runOut(0, player1, true));
        mocksControl.replay();
        Over over = Assertions.assertInstanceOf(OverCalculator.Result.Finished.class,
                bowlStoppingAtWickets(player1, player2, List.of(), null)).over();
        Assertions.assertEquals(player1, over.nextOverStriker());
        Assertions.assertNull(over.nextOverNonStriker());
    }

    @Test
    void stoppingAtWicketsDoesntStopWhenNobodyIsLeftToComeIn() {
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(new BallResult(0, true, player1, WicketType.BOWLED));
        mocksControl.replay();
        Over over = Assertions.assertInstanceOf(OverCalculator.Result.Finished.class,
                bowlStoppingAtWickets(player1, player2, List.of(), null)).over();
        Assertions.assertEquals(1, over.ballResults().size(), "all out on the first ball");
        Assertions.assertNull(over.nextOverStriker());
    }

    @Test
    void stoppingAtWicketsDoesntStopWhenTheWicketBallWinsTheMatch() {
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(new BallResult(1, true, player1, WicketType.RUN_OUT));
        mocksControl.replay();
        Over over = Assertions.assertInstanceOf(OverCalculator.Result.Finished.class,
                bowlStoppingAtWickets(player1, player2, List.of(player3), 1)).over();
        Assertions.assertEquals(1, over.ballResults().size(), "the over stops on the winning ball");
    }

    @Test
    void widesAndNoBallsAreBowledAgain() {
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(BallResult.extra(Extra.WIDE, 1, player1))
                .andReturn(BallResult.extra(Extra.NO_BALL, 1, player1))
                .andReturn(BallResult.extra(Extra.LEG_BYE, 4, player1))
                .andStubReturn(new BallResult(0, false, player1, null));
        mocksControl.replay();
        Over over = bowlOver(null, new Player("Bowler 1", battingAttributes, bowlingAttributes), player1, player2, null);
        Assertions.assertEquals(8, over.ballResults().size(), "six legal balls, a wide and a no-ball");
        Assertions.assertEquals(6, over.legalBalls());
    }

    /** The batters cross on the runs they run, not the penalty for a wide or no-ball. */
    @Test
    void battersCrossOnTheRunsTheyRun() {
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(BallResult.extra(Extra.WIDE, 1, player1))
                .andReturn(BallResult.extra(Extra.NO_BALL, 2, player1));
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player2), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(BallResult.extra(Extra.BYE, 1, player2));
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andStubReturn(new BallResult(0, false, player1, null));
        mocksControl.replay();
        Over over = bowlOver(null, new Player("Bowler 1", battingAttributes, bowlingAttributes), player1, player2, null);
        Assertions.assertEquals(List.of(player1, player1, player2, player1, player1, player1, player1, player1),
                over.ballResults().stream().map(BallResult::batter).toList());
        Assertions.assertEquals(player2, over.nextOverStriker());
    }

    @Test
    void widesDontCountAsBallsFaced() {
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), eq(BatterState.faced(0)), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(BallResult.extra(Extra.WIDE, 1, player1))
                .andReturn(BallResult.extra(Extra.NO_BALL, 1, player1));
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), eq(BatterState.faced(1)), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(new BallResult(0, false, player1, null));
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class),
                cmp(BatterState.faced(1), Comparator.comparingInt(BatterState::ballsFaced), LogicalOperator.GREATER),
                anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andStubReturn(new BallResult(0, false, player1, null));
        mocksControl.replay();
        bowlOver(null, new Player("Bowler 1", battingAttributes, bowlingAttributes), player1, player2, null);
        mocksControl.verify();
    }

    @Test
    void aWideCanWinTheMatch() {
        expect(ballCalculator.calculateBall(anyObject(Player.class), eq(player1), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andReturn(BallResult.extra(Extra.WIDE, 1, player1));
        mocksControl.replay();
        Over over = bowlOver(null, new Player("Bowler 1", battingAttributes, bowlingAttributes), player1, player2, 1);
        Assertions.assertEquals(1, over.ballResults().size());
        Assertions.assertEquals(0, over.legalBalls());
    }

    @Test
    void theKeepersKeepingDecidesTheByes() {
        Player keeper = new Player("Keeper", battingAttributes, bowlingAttributes, true)
                .withFielding(new FieldingAttributes(60, 85));
        List<Player> fielders = new ArrayList<>(team.players().subList(0, 10));
        fielders.add(keeper);
        expect(ballCalculator.calculateBall(anyObject(Player.class), anyObject(Player.class), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0), eq(85), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andStubReturn(new BallResult(0, false, player1, null));
        mocksControl.replay();
        bowlOver(new Team(fielders, "keeping", 3), team.players().get(0), player1, player2, null);
        mocksControl.verify();
    }

    @Test
    void withoutAKeeperTheKeepingIsAverage() {
        expect(ballCalculator.calculateBall(anyObject(Player.class), anyObject(Player.class), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class), anyInt(), eq(0.0),
                eq(FieldingAttributes.AVERAGE_RATING), anyObject(Pressure.class), eq(Weather.NEUTRAL), anyObject(InningsPhase.class)))
                .andStubReturn(new BallResult(0, false, player1, null));
        mocksControl.replay();
        bowlOver(team, team.players().get(0), player1, player2, null);
        mocksControl.verify();
    }

    @Test
    void everyBallOfTheOverIsBowledInTheSamePhase() {
        PartOver start = PartOver.start(new Player("Bowler 1", battingAttributes, bowlingAttributes), player1, player2);
        expect(ballCalculator.calculateBall(anyObject(Player.class), anyObject(Player.class), eq(MATCH_TYPE),
                anyObject(BattingAggression.class), anyObject(PitchAttributes.class), anyObject(BatterState.class),
                anyInt(), eq(0.0), anyInt(), anyObject(Pressure.class), eq(Weather.NEUTRAL), eq(InningsPhase.POWERPLAY)))
                .andReturn(new BallResult(0, false, player1, null)).times(6);

        mocksControl.replay();
        objUnderTest.bowl(start, new OverCalculator.Conditions(MATCH_TYPE, List.of(), null, OptionalInt.empty(),
                OverCalculator.OnWicket.SEND_IN_NEXT, p -> BattingAggression.NEUTRAL, PitchAttributes.MIDWAY,
                p -> BatterState.NEW, 0, 0, Pressure.NONE, Weather.NEUTRAL, InningsPhase.POWERPLAY));
        mocksControl.verify();
    }
}
