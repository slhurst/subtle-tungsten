package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.engine.ball.FieldEffect;
import com.google.common.collect.ImmutableList;
import org.easymock.EasyMock;
import org.easymock.IArgumentMatcher;
import org.easymock.IMocksControl;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.ball.BallCalculator;
import org.merrihurst.subtletungsten.engine.ball.BatterState;
import org.merrihurst.subtletungsten.engine.ball.Delivery;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.engine.ball.Pressure;
import org.merrihurst.subtletungsten.engine.ball.ProbabilityBasedBallCalculator;
import org.merrihurst.subtletungsten.engine.mind.Captain;
import org.merrihurst.subtletungsten.engine.mind.Captaincy;
import org.merrihurst.subtletungsten.engine.mind.Decision;
import org.merrihurst.subtletungsten.engine.mind.MatchMinds;
import org.merrihurst.subtletungsten.engine.mind.PlayerMind;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.engine.mind.SideMinds;
import org.merrihurst.subtletungsten.engine.mind.UserCaptain;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.Footmarks;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.function.Function;
import java.util.function.Predicate;

import static org.easymock.EasyMock.*;

class OverCalculatorTest {

    private static final MatchType MATCH_TYPE = MatchType.TEST;
    /** Fielders who never drop a catch or miss a stumping, so tests that need a dismissal always get one */
    private static final FieldingAttributes FLAWLESS = new FieldingAttributes(100, 100);
    private final IMocksControl mocksControl = EasyMock.createControl();
    private Team team;
    private BallCalculator ballCalculator;
    private OverCalculator objUnderTest;
    private final Captain captain = new RulebookCaptain();
    private final Player player3 = nobody("Player 3").build();
    private final Player player11 = nobody("Player 11").build();
    private final Player player2 = nobody("Player 2").build();
    private final Player player1 = nobody("Player 1").build();

    /**
     * Matches a ball bowled in the conditions these tests bowl in: a Test, a fresh bowler and neutral weather. Any
     * other ball is an unexpected call, which fails the test.
     */
    private static Delivery anyBall() {
        return ball(d -> true);
    }

    /** Matches a ball bowled in the conditions these tests bowl in that also passes {@code test}. */
    private static Delivery ball(Predicate<Delivery> test) {
        reportMatcher(new IArgumentMatcher() {
            @Override
            public boolean matches(Object argument) {
                return argument instanceof Delivery d && d.matchType() == MATCH_TYPE && d.fatigue() == 0
                        && d.weather().equals(Weather.NEUTRAL) && test.test(d);
            }

            @Override
            public void appendTo(StringBuffer buffer) {
                buffer.append("a matching delivery");
            }
        });
        return null;
    }

    /** Matches a ball to {@code batter}. */
    private static Delivery to(Player batter) {
        return ball(d -> d.batter().equals(batter));
    }

    /** Matches a ball to {@code batter} that also passes {@code test}. */
    private static Delivery to(Player batter, Predicate<Delivery> test) {
        return ball(d -> d.batter().equals(batter) && test.test(d));
    }

    /**
     * A player rated 0 at everything, as nothing these tests check depends on anyone's ratings.
     */
    private static Players.Builder nobody(String name) {
        return Players.named(name).batting(0).bowling(0);
    }

    @BeforeEach
    void setup() {
        ballCalculator = mocksControl.createMock(ProbabilityBasedBallCalculator.class);
        objUnderTest = new OverCalculator(ballCalculator);

        team = Teams.numbered("name", 1, "Player ", (_, b) -> b.batting(0).bowling(0));

    }

    /**
     * Fresh minds for {@link #team} batting against {@code bowlingTeam}, or, if that's {@code null}, against a side
     * of bowlers named like the "Bowler 1" these tests bowl. Every batter plays as told by {@code aggression}, and
     * nobody is tired.
     */
    private MatchMinds minds(Team bowlingTeam, Function<Player, BattingAggression> aggression) {
        Team bowling = bowlingTeam;
        if (bowling == null) {
            bowling = Teams.numbered("bowlers", 2, "Bowler ", (_, b) -> b.batting(0).bowling(0));
        }
        return new MatchMinds(new SideMinds(team, captain, p -> new PlayerMind(p, aggression.apply(p), 0)),
                new SideMinds(bowling, captain, p -> new PlayerMind(p, BattingAggression.NEUTRAL, 0)));
    }

    private MatchMinds minds(Team bowlingTeam) {
        return minds(bowlingTeam, _ -> BattingAggression.NEUTRAL);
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
                OverCalculator.Conditions.of(MATCH_TYPE, yetToBat, bowlingTeam, needed, OverCalculator.OnWicket.SEND_IN_NEXT,
                        PitchAttributes.MIDWAY, minds(bowlingTeam)));
        return ((OverCalculator.Result.Finished) result).over();
    }

    @Test
    void theSidesArmIsItsFieldersThrowingLessTheirSpeed() {
        List<Player> players = new ArrayList<>(Teams.numbered("Fielders", 1, "F").players());
        Assertions.assertEquals(0, OverCalculator.arm(new Team(players, "Fielders", 1), players.getFirst()));
        Player keeper = Players.named("Keeper").keeper()
                .fielding(new FieldingAttributes(70, 80, 70, 70, 20)).build();
        Player bowler = players.getFirst().withFielding(new FieldingAttributes(70, 0, 70, 70, 10));
        players.set(0, bowler);
        players.set(1, keeper);
        // The keeper and the bowler don't count, and nine fielders' gaps of +9 and nothing average out at +1
        players.set(2, players.get(2).withFielding(new FieldingAttributes(70, 0, 60, 70, 69)));
        Team team = new Team(players, "Fielders", 1, keeper);
        Assertions.assertEquals(1, OverCalculator.arm(team, bowler), 1e-9);
        Assertions.assertEquals(0, OverCalculator.arm(null, bowler));
    }

    @Test
    void testCalculateOver_maiden() {
        expect(ballCalculator.calculateBall(anyBall()))
                .andStubReturn(new BallResult(0, false, player1, null));

        mocksControl.replay();
        Over over = bowlOver(null, nobody("Bowler 1").build(), team.players().get(0), team.players().get(1), null);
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
        Player bowler = nobody("Bowler 1").fielding(FLAWLESS).build();
        ImmutableList.Builder<Player> fielders = ImmutableList.builder();
        fielders.add(bowler);
        for (int i = 2; i <= 11; i++) {
            fielders.add(nobody("Fielder " + i).fielding(FLAWLESS).build());
        }
        Team bowlingTeam = new Team(fielders.build(), "bowlers", 2);
        expect(ballCalculator.calculateBall(to(player1)))
                .andReturn(new BallResult(0, true, player1, WicketType.CAUGHT));
        expect(ballCalculator.calculateBall(ball(d -> !d.batter().equals(player1))))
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
        Player bowler = nobody("Bowler 1").build();
        Player keeper = nobody("Keeper").keeper().fielding(FLAWLESS).build();
        ImmutableList.Builder<Player> fielders = ImmutableList.builder();
        fielders.add(bowler, keeper);
        for (int i = 3; i <= 11; i++) {
            fielders.add(nobody("Fielder " + i).build());
        }
        Team bowlingTeam = new Team(fielders.build(), "bowlers", 2);
        Assertions.assertEquals(keeper, bowlingTeam.wicketkeeper());
        for (int run = 0; run < 20; run++) {
            mocksControl.reset();
            expect(ballCalculator.calculateBall(to(player1)))
                    .andReturn(new BallResult(0, true, player1, WicketType.STUMPED));
            expect(ballCalculator.calculateBall(ball(d -> !d.batter().equals(player1))))
                    .andStubReturn(new BallResult(0, false, player3, null));
            mocksControl.replay();
            Over over = bowlOver(bowlingTeam, bowler, team.players().get(0), team.players().get(1), null);
            Assertions.assertEquals(keeper, over.ballResults().get(0).fielder());
        }
    }

    @Test
    void testCalculateOver_keeperTakesAboutAQuarterOfCatches() {
        Player bowler = nobody("Bowler 1").fielding(FLAWLESS).build();
        Player keeper = nobody("Keeper").keeper().fielding(FLAWLESS).build();
        ImmutableList.Builder<Player> fielders = ImmutableList.builder();
        fielders.add(bowler, keeper);
        for (int i = 3; i <= 11; i++) {
            fielders.add(nobody("Fielder " + i).fielding(FLAWLESS).build());
        }
        Team bowlingTeam = new Team(fielders.build(), "bowlers", 2);
        int keeperCatches = 0;
        int bowlerCatches = 0;
        int runs = 2000;
        for (int run = 0; run < runs; run++) {
            mocksControl.reset();
            expect(ballCalculator.calculateBall(to(player1)))
                    .andReturn(new BallResult(0, true, player1, WicketType.CAUGHT));
            expect(ballCalculator.calculateBall(ball(d -> !d.batter().equals(player1))))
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
        expect(ballCalculator.calculateBall(anyBall()))
                .andStubReturn(new BallResult(4, false, player1, null));

        mocksControl.replay();
        // 10 needed: 4 + 4 isn't enough, the third four wins it
        Over over = bowlOver(null, nobody("Bowler 1").build(), team.players().get(0), team.players().get(1), 10);
        Assertions.assertEquals(3, over.ballResults().size());
    }

    @Test
    void testCalculateOver_playsAFullOverIfTheTargetIsOutOfReach() {
        expect(ballCalculator.calculateBall(anyBall()))
                .andStubReturn(new BallResult(1, false, player1, null));

        mocksControl.replay();
        Over over = bowlOver(null, nobody("Bowler 1").build(), team.players().get(0), team.players().get(1), 10);
        Assertions.assertEquals(6, over.ballResults().size());
    }

    @Test
    void testCalculateOver_wicket() {
        expect(ballCalculator.calculateBall(to(player1)))
                .andReturn(new BallResult(0, true, player1, WicketType.BOWLED));
        expect(ballCalculator.calculateBall(ball(d -> !d.batter().equals(player1))))
                .andStubReturn(new BallResult(0, false, player3, null));

        mocksControl.replay();
        Over over = bowlOver(null, nobody("Bowler 1").build(), team.players().get(0), team.players().get(1), null);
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
        expect(ballCalculator.calculateBall(to(player1)))
                .andReturn(new BallResult(0, false, player1, null)).times(5);
        expect(ballCalculator.calculateBall(to(player1)))
                .andReturn(new BallResult(0, true, player1, WicketType.BOWLED));

        mocksControl.replay();
        Over over = bowlOver(null, nobody("Bowler 1").build(), team.players().get(0), team.players().get(1), null);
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
        expect(ballCalculator.calculateBall(to(player11)))
                .andReturn(new BallResult(0, true, player11, WicketType.BOWLED));

        mocksControl.replay();
        Over over = bowlOver(null, nobody("Bowler 1").build(), team.players().get(10), team.players().get(0), null);
        Assertions.assertEquals("Bowler 1", over.bowler().name(), "Wrong bowler");

        Assertions.assertEquals(1, over.ballResults().size(), "Should only be one ball");

        Player player = over.ballResults().get(0).batter();
        Assertions.assertEquals("Player 11", player.name(), "Wrong player");

        Assertions.assertEquals(player1, over.nextOverNonStriker(), "Player 1 should be non-striker next over");
        Assertions.assertNull(over.nextOverStriker(), "There should be no striker next over");
    }

    @Test
    void testCalculateOver_runs() {
        expect(ballCalculator.calculateBall(to(player1)))
                .andReturn(new BallResult(1, false, player1, null));
        expect(ballCalculator.calculateBall(to(player2)))
                .andReturn(new BallResult(2, false, player2, null));
        expect(ballCalculator.calculateBall(to(player2)))
                .andReturn(new BallResult(3, false, player2, null));
        expect(ballCalculator.calculateBall(to(player1)))
                .andReturn(new BallResult(4, false, player1, null));
        expect(ballCalculator.calculateBall(to(player1)))
                .andReturn(new BallResult(6, false, player1, null));
        expect(ballCalculator.calculateBall(to(player1)))
                .andReturn(new BallResult(0, false, player1, null));

        mocksControl.replay();
        Over over = bowlOver(null, nobody("Bowler 1").build(), team.players().get(0), team.players().get(1), null);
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
        expect(ballCalculator.calculateBall(to(player1)))
                .andReturn(first);
        expect(ballCalculator.calculateBall(anyBall()))
                .andStubReturn(new BallResult(0, false, player3, null));
        mocksControl.replay();
        return bowlOver(null, nobody("Bowler 1").build(), player1, player2, null);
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
        PartOver start = PartOver.start(nobody("Bowler 1").build(), player1, player2);
        // Player 1 attacks and takes a single; Player 2 defends and blocks out the over
        expect(ballCalculator.calculateBall(to(player1, d -> d.aggression() == BattingAggression.ATTACK)))
                .andReturn(new BallResult(1, false, player1, null));
        expect(ballCalculator.calculateBall(to(player2, d -> d.aggression() == BattingAggression.DEFEND)))
                .andReturn(new BallResult(0, false, player2, null)).times(5);

        mocksControl.replay();
        OverCalculator.Result result = objUnderTest.bowl(start, OverCalculator.Conditions.of(MATCH_TYPE, List.of(), null,
                OptionalInt.empty(), OverCalculator.OnWicket.SEND_IN_NEXT, PitchAttributes.MIDWAY,
                minds(null, p -> p.equals(player1) ? BattingAggression.ATTACK : BattingAggression.DEFEND)));
        Assertions.assertEquals(6, ((OverCalculator.Result.Finished) result).over().ballResults().size());
        mocksControl.verify();
    }

    @Test
    void eachBallKnowsHowManyTheStrikerHasFaced() {
        Player bowler = nobody("Bowler 1").build();
        // Player 1 has faced 10 balls before this over and 1 in it so far; Player 2 has faced 3 before it
        PartOver start = new PartOver(bowler, ImmutableList.of(new BallResult(0, false, player1, null)), player1, player2);
        expect(ballCalculator.calculateBall(to(player1, d -> d.batterState().equals(BatterState.faced(11)))))
                .andReturn(new BallResult(0, false, player1, null));
        expect(ballCalculator.calculateBall(to(player1, d -> d.batterState().equals(BatterState.faced(12)))))
                .andReturn(new BallResult(1, false, player1, null));
        expect(ballCalculator.calculateBall(to(player2, d -> d.batterState().equals(BatterState.faced(3)))))
                .andReturn(new BallResult(0, false, player2, null));
        expect(ballCalculator.calculateBall(to(player2, d -> d.batterState().equals(BatterState.faced(4)))))
                .andReturn(new BallResult(0, false, player2, null));
        expect(ballCalculator.calculateBall(to(player2, d -> d.batterState().equals(BatterState.faced(5)))))
                .andReturn(new BallResult(0, false, player2, null));

        MatchMinds minds = minds(null);
        for (int ball = 0; ball < 10; ball++) {
            minds.observe(new BallResult(0, false, player1, null));
        }
        for (int ball = 0; ball < 3; ball++) {
            minds.observe(new BallResult(0, false, player2, null));
        }
        start.balls().forEach(minds::observe);

        mocksControl.replay();
        objUnderTest.bowl(start, OverCalculator.Conditions.of(MATCH_TYPE, List.of(), null, OptionalInt.empty(),
                OverCalculator.OnWicket.SEND_IN_NEXT, PitchAttributes.MIDWAY, minds));
        mocksControl.verify();
    }

    @Test
    void everyBallOfTheOverIsBowledWithTheSameBall() {
        PartOver start = PartOver.start(nobody("Bowler 1").build(), player1, player2);
        expect(ballCalculator.calculateBall(ball(d -> d.ballAge() == 37)))
                .andReturn(new BallResult(0, false, player1, null)).times(6);

        mocksControl.replay();
        objUnderTest.bowl(start, OverCalculator.Conditions.of(MATCH_TYPE, List.of(), null, OptionalInt.empty(),
                OverCalculator.OnWicket.SEND_IN_NEXT, PitchAttributes.MIDWAY, minds(null)).withBallAge(37));
        mocksControl.verify();
    }

    private OverCalculator.Result bowlStoppingAtWickets(Player striker, Player nonStriker, List<Player> yetToBat, Integer runsNeeded) {
        OptionalInt needed = runsNeeded == null ? OptionalInt.empty() : OptionalInt.of(runsNeeded);
        return objUnderTest.bowl(PartOver.start(nobody("Bowler 1").build(), striker, nonStriker),
                OverCalculator.Conditions.of(MATCH_TYPE, yetToBat, null, needed, OverCalculator.OnWicket.STOP,
                        PitchAttributes.MIDWAY, minds(null)));
    }

    @Test
    void stoppingAtWicketsLeavesTheOverWaitingForTheNextBatter() {
        expect(ballCalculator.calculateBall(to(player1)))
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
        expect(ballCalculator.calculateBall(to(player1)))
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
        expect(ballCalculator.calculateBall(to(player1)))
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
        expect(ballCalculator.calculateBall(to(player1)))
                .andReturn(BallResult.runOut(0, player1, true));
        mocksControl.replay();
        Over over = Assertions.assertInstanceOf(OverCalculator.Result.Finished.class,
                bowlStoppingAtWickets(player1, player2, List.of(), null)).over();
        Assertions.assertEquals(player1, over.nextOverStriker());
        Assertions.assertNull(over.nextOverNonStriker());
    }

    @Test
    void stoppingAtWicketsDoesntStopWhenNobodyIsLeftToComeIn() {
        expect(ballCalculator.calculateBall(to(player1)))
                .andReturn(new BallResult(0, true, player1, WicketType.BOWLED));
        mocksControl.replay();
        Over over = Assertions.assertInstanceOf(OverCalculator.Result.Finished.class,
                bowlStoppingAtWickets(player1, player2, List.of(), null)).over();
        Assertions.assertEquals(1, over.ballResults().size(), "all out on the first ball");
        Assertions.assertNull(over.nextOverStriker());
    }

    /** The match is won as soon as the run is completed, so the ball is dead before the wicket is broken. */
    @Test
    void nobodyIsRunOutAfterTheWinningRunIsCompleted() {
        expect(ballCalculator.calculateBall(to(player1)))
                .andReturn(BallResult.runOut(2, player1, false));
        mocksControl.replay();
        Over over = Assertions.assertInstanceOf(OverCalculator.Result.Finished.class,
                bowlStoppingAtWickets(player1, player2, List.of(player3), 1)).over();
        Assertions.assertEquals(1, over.ballResults().size(), "the over stops on the winning ball");
        BallResult winner = over.ballResults().getFirst();
        Assertions.assertFalse(winner.wicket());
        Assertions.assertEquals(1, winner.runs(), "only the run that won it counts");
    }

    @Test
    void extrasThatWinTheMatchBeforeARunOutStayExtras() {
        expect(ballCalculator.calculateBall(to(player1)))
                .andReturn(new BallResult(3, true, player1, WicketType.RUN_OUT, null, Extra.NO_BALL));
        mocksControl.replay();
        BallResult winner = bowlOver(null, nobody("Bowler 1").build(), player1, player2, 2).ballResults().getFirst();
        Assertions.assertFalse(winner.wicket());
        Assertions.assertEquals(Extra.NO_BALL, winner.extra());
        Assertions.assertEquals(2, winner.runs());
        Assertions.assertEquals(1, winner.batterRuns(), "the penalty is still not the batter's");
    }

    @Test
    void aBatterRunOutGoingForTheWinningRunIsOut() {
        expect(ballCalculator.calculateBall(to(player1)))
                .andReturn(BallResult.runOut(1, player1, false));
        expect(ballCalculator.calculateBall(anyBall()))
                .andStubReturn(new BallResult(1, false, player3, null));
        mocksControl.replay();
        Over over = bowlOver(null, nobody("Bowler 1").build(), player1, player2, 2);
        Assertions.assertTrue(over.ballResults().getFirst().wicket());
    }

    @Test
    void eachBallSaysWhoIsAtTheOtherEnd() {
        expect(ballCalculator.calculateBall(to(player1, d -> d.nonStriker().equals(player2))))
                .andReturn(new BallResult(1, false, player1, null));
        expect(ballCalculator.calculateBall(to(player2, d -> d.nonStriker().equals(player1))))
                .andStubReturn(new BallResult(0, false, player2, null));
        mocksControl.replay();
        bowlOver(null, nobody("Bowler 1").build(), player1, player2, null);
        mocksControl.verify();
    }

    @Test
    void widesAndNoBallsAreBowledAgain() {
        expect(ballCalculator.calculateBall(to(player1)))
                .andReturn(BallResult.extra(Extra.WIDE, 1, player1))
                .andReturn(BallResult.extra(Extra.NO_BALL, 1, player1))
                .andReturn(BallResult.extra(Extra.LEG_BYE, 4, player1))
                .andStubReturn(new BallResult(0, false, player1, null));
        mocksControl.replay();
        Over over = bowlOver(null, nobody("Bowler 1").build(), player1, player2, null);
        Assertions.assertEquals(8, over.ballResults().size(), "six legal balls, a wide and a no-ball");
        Assertions.assertEquals(6, over.legalBalls());
    }

    /** The batters cross on the runs they run, not the penalty for a wide or no-ball. */
    @Test
    void battersCrossOnTheRunsTheyRun() {
        expect(ballCalculator.calculateBall(to(player1)))
                .andReturn(BallResult.extra(Extra.WIDE, 1, player1))
                .andReturn(BallResult.extra(Extra.NO_BALL, 2, player1));
        expect(ballCalculator.calculateBall(to(player2)))
                .andReturn(BallResult.extra(Extra.BYE, 1, player2));
        expect(ballCalculator.calculateBall(to(player1)))
                .andStubReturn(new BallResult(0, false, player1, null));
        mocksControl.replay();
        Over over = bowlOver(null, nobody("Bowler 1").build(), player1, player2, null);
        Assertions.assertEquals(List.of(player1, player1, player2, player1, player1, player1, player1, player1),
                over.ballResults().stream().map(BallResult::batter).toList());
        Assertions.assertEquals(player2, over.nextOverStriker());
    }

    @Test
    void widesDontCountAsBallsFaced() {
        expect(ballCalculator.calculateBall(to(player1, d -> d.batterState().equals(BatterState.faced(0)))))
                .andReturn(BallResult.extra(Extra.WIDE, 1, player1))
                .andReturn(BallResult.extra(Extra.NO_BALL, 1, player1));
        expect(ballCalculator.calculateBall(to(player1, d -> d.batterState().equals(BatterState.faced(1)))))
                .andReturn(new BallResult(0, false, player1, null));
        expect(ballCalculator.calculateBall(to(player1, d -> d.batterState().ballsFaced() > 1)))
                .andStubReturn(new BallResult(0, false, player1, null));
        mocksControl.replay();
        bowlOver(null, nobody("Bowler 1").build(), player1, player2, null);
        mocksControl.verify();
    }

    @Test
    void aWideCanWinTheMatch() {
        expect(ballCalculator.calculateBall(to(player1)))
                .andReturn(BallResult.extra(Extra.WIDE, 1, player1));
        mocksControl.replay();
        Over over = bowlOver(null, nobody("Bowler 1").build(), player1, player2, 1);
        Assertions.assertEquals(1, over.ballResults().size());
        Assertions.assertEquals(0, over.legalBalls());
    }

    @Test
    void theKeepersKeepingDecidesTheByes() {
        Player keeper = nobody("Keeper").keeper().fielding(60, 85).build();
        List<Player> fielders = new ArrayList<>(team.players().subList(0, 10));
        fielders.add(keeper);
        expect(ballCalculator.calculateBall(ball(d -> d.keeping() == 85)))
                .andStubReturn(new BallResult(0, false, player1, null));
        mocksControl.replay();
        bowlOver(new Team(fielders, "keeping", 3), team.players().get(0), player1, player2, null);
        mocksControl.verify();
    }

    @Test
    void withoutAKeeperTheKeepingIsAverage() {
        expect(ballCalculator.calculateBall(ball(d -> d.keeping() == FieldingAttributes.AVERAGE_RATING)))
                .andStubReturn(new BallResult(0, false, player1, null));
        mocksControl.replay();
        bowlOver(team, team.players().get(0), player1, player2, null);
        mocksControl.verify();
    }

    @Test
    void everyBallOfTheOverIsBowledInTheSamePhase() {
        PartOver start = PartOver.start(nobody("Bowler 1").build(), player1, player2);
        expect(ballCalculator.calculateBall(ball(d -> d.phase() == InningsPhase.POWERPLAY)))
                .andReturn(new BallResult(0, false, player1, null)).times(6);

        mocksControl.replay();
        objUnderTest.bowl(start, OverCalculator.Conditions.of(MATCH_TYPE, List.of(), null, OptionalInt.empty(),
                OverCalculator.OnWicket.SEND_IN_NEXT, PitchAttributes.MIDWAY, minds(null))
                .withPhase(InningsPhase.POWERPLAY));
        mocksControl.verify();
    }

    @Test
    void everyBallOfTheOverIsBowledToTheConditionsField() {
        PartOver start = PartOver.start(nobody("Bowler 1").build(), player1, player2);
        FieldEffect field = FieldEffect.of(FieldPreset.SAVE_THE_SINGLE.field(InningsPhase.NONE, BowlingStyle.MEDIUM));
        expect(ballCalculator.calculateBall(ball(d -> d.field().equals(field))))
                .andReturn(new BallResult(0, false, player1, null)).times(6);

        mocksControl.replay();
        objUnderTest.bowl(start, OverCalculator.Conditions.of(MATCH_TYPE, List.of(), null, OptionalInt.empty(),
                OverCalculator.OnWicket.SEND_IN_NEXT, PitchAttributes.MIDWAY, minds(null))
                .withField(field));
        mocksControl.verify();
    }

    @Test
    void theMindsFollowTheOverBallByBall() {
        PartOver start = PartOver.start(nobody("Bowler 1").build(), player1, player2);
        // A four, then a single, then four dots to Player 2
        expect(ballCalculator.calculateBall(to(player1, d -> d.pressure().equals(Pressure.NONE))))
                .andReturn(new BallResult(4, false, player1, null));
        expect(ballCalculator.calculateBall(to(player1, d -> d.pressure().equals(new Pressure(0, 1))
                && d.batterState().equals(new BatterState(1, 1, 4)))))
                .andReturn(new BallResult(1, false, player1, null));
        expect(ballCalculator.calculateBall(to(player2)))
                .andReturn(new BallResult(0, false, player2, null)).times(4);
        MatchMinds minds = minds(null);

        mocksControl.replay();
        objUnderTest.bowl(start, OverCalculator.Conditions.of(MATCH_TYPE, List.of(), null, OptionalInt.empty(),
                OverCalculator.OnWicket.SEND_IN_NEXT, PitchAttributes.MIDWAY, minds));
        mocksControl.verify();

        Assertions.assertEquals(new BatterState(2, 2, 5), minds.mind(player1).batterState());
        Assertions.assertEquals(new BatterState(4, 4, 0), minds.mind(player2).batterState());
        Assertions.assertEquals(new Pressure(4, 6), minds.mind(nobody("Bowler 7").build()).pressure(),
                "the fielding side sees every ball too");
    }

    @Test
    void aBallWaitingForAReviewIsntTakenInUntilItsDecided() {
        // The user's side is batting and has a review, so an LBW given out waits for them
        Player bowler = nobody("Bowler 1").build();
        OverCalculator umpired = new OverCalculator(d -> new BallResult(0, true, d.batter(), WicketType.LBW),
                Fielding.unseeded(), (ball, _, _) -> ball.withAppeal(Appeal.pending(WicketType.LBW, null, true, false,
                50)));
        MatchMinds minds = new MatchMinds(new SideMinds(team, new UserCaptain(),
                p -> new PlayerMind(p, BattingAggression.NEUTRAL, 0)), minds(null).bowling());

        OverCalculator.Result result = umpired.bowl(PartOver.start(bowler, player1, player2),
                OverCalculator.Conditions.of(MATCH_TYPE, List.of(player3), null, OptionalInt.empty(),
                        OverCalculator.OnWicket.STOP, PitchAttributes.MIDWAY, minds)
                        .withReviews(new OverCalculator.Reviews(1, 1)));

        Assertions.assertInstanceOf(OverCalculator.Result.UnderReview.class, result);
        Assertions.assertEquals(BatterState.NEW, minds.mind(player1).batterState());
        Assertions.assertEquals(Pressure.NONE, minds.mind(player1).pressure());
    }

    @Test
    void theSideTheDecisionWentAgainstIsAskedWhetherToReview() {
        Player bowler = nobody("Bowler 1").build();
        Team bowlers = minds(null).bowling().team();
        for (boolean givenOut : new boolean[]{true, false}) {
            List<Team> asked = new ArrayList<>();
            List<Captaincy.Juncture> when = new ArrayList<>();
            Captain recording = new RulebookCaptain() {
                @Override
                public Decision<Boolean> review(Team side, Appeal appeal, int left, boolean lastWicket,
                                                Captaincy.Juncture juncture) {
                    asked.add(side);
                    when.add(juncture);
                    return Decision.made(false);
                }
            };
            OverCalculator umpired = new OverCalculator(d -> new BallResult(1, false, d.batter(), null),
                    Fielding.unseeded(), (ball, _, _) -> ball.withAppeal(Appeal.pending(WicketType.LBW, null,
                    givenOut, false, 50)));
            MatchMinds minds = new MatchMinds(
                    new SideMinds(team, recording, p -> new PlayerMind(p, BattingAggression.NEUTRAL, 0)),
                    new SideMinds(bowlers, recording, p -> new PlayerMind(p, BattingAggression.NEUTRAL, 0)));
            Captaincy.Juncture start = new Captaincy.Juncture(true, 17);

            umpired.bowl(PartOver.start(bowler, player1, player2),
                    OverCalculator.Conditions.of(MATCH_TYPE, List.of(player3), null, OptionalInt.empty(),
                            OverCalculator.OnWicket.STOP, PitchAttributes.MIDWAY, minds)
                            .withReviews(new OverCalculator.Reviews(1, 1, start)));

            Assertions.assertEquals(givenOut ? team : bowlers, asked.getFirst(), "given out " + givenOut);
            // Each appeal is judged where the innings stands with its ball bowled, so no two alike
            Assertions.assertEquals(start.after(List.of(new BallResult(0, givenOut, player1,
                    givenOut ? WicketType.LBW : null))).situation(), when.getFirst().situation());
            Assertions.assertTrue(when.getFirst().critical());
            if (!givenOut) {
                // Every ball is appealed and the batter stays in, so the over brings one appeal after another
                Assertions.assertEquals(MATCH_TYPE.ballsPerOver(), when.size());
                Assertions.assertEquals(when.size(), when.stream().mapToLong(Captaincy.Juncture::situation)
                        .distinct().count(), "two appeals in an over are judged apart");
            }
        }
    }

    @Test
    void theBowlersMindSaysHowTiredTheyAre() {
        Player bowler = nobody("Bowler 1").build();
        List<Double> fatigue = new ArrayList<>();
        OverCalculator calculator = new OverCalculator(d -> {
            fatigue.add(d.fatigue());
            return new BallResult(0, false, d.batter(), null);
        });
        Team bowlers = minds(null).bowling().team();
        MatchMinds minds = new MatchMinds(minds(null).batting(), new SideMinds(bowlers, captain,
                p -> new PlayerMind(p, BattingAggression.NEUTRAL, p.equals(bowler) ? 3.5 : 0)));

        calculator.bowl(PartOver.start(bowler, player1, player2), OverCalculator.Conditions.of(MATCH_TYPE, List.of(),
                null, OptionalInt.empty(), OverCalculator.OnWicket.SEND_IN_NEXT, PitchAttributes.MIDWAY, minds));

        Assertions.assertEquals(List.of(3.5, 3.5, 3.5, 3.5, 3.5, 3.5), fatigue);
    }
    @Test
    void eachBallKnowsTheBouncersAlreadyBowledInTheOver() {
        Player quick = Players.named("Bowler 1").batting(0)
                .bowling(70, BowlingArm.RIGHT, BowlingStyle.FAST, 90).build();
        List<Integer> bouncers = new ArrayList<>();
        List<Integer> bouncersLeft = new ArrayList<>();
        // Every ball lands short, whatever the bowler meant, and the first was bowled before the over stopped
        PitchSpot short_ = PitchSpot.forBatter(12, 0, BattingHand.RIGHT);
        TrajectoryModel alwaysShort = (situation, plan, _) -> {
            bouncersLeft.add(situation.bouncersLeft());
            return new Trajectory(plan.angle(), plan.target(), short_, 0, 0, Bounce.TRUE);
        };
        OverCalculator calculator = new OverCalculator(d -> {
            bouncers.add(d.bouncersBowled());
            return new BallResult(0, false, d.batter(), null);
        }, Fielding.unseeded(), Umpiring.perfect(), alwaysShort);
        BallResult first = new BallResult(0, false, player1, null)
                .withTrajectory(new Trajectory(Angle.OVER_THE_WICKET, short_, short_, 0, 0, Bounce.TRUE));

        calculator.bowl(new PartOver(quick, ImmutableList.of(first), player1, player2),
                OverCalculator.Conditions.of(MatchType.TEST, List.of(), null, OptionalInt.empty(),
                        OverCalculator.OnWicket.SEND_IN_NEXT, PitchAttributes.MIDWAY, minds(null))
                        .withLandingOn(new PitchInPlay(PitchSurface.NEUTRAL, Footmarks.NONE, 0, 1, List.of()), End.B));

        Assertions.assertEquals(List.of(1, 2, 3, 4, 5), bouncers);
        Assertions.assertEquals(List.of(1, 0, 0, 0, 0), bouncersLeft);
    }
}
