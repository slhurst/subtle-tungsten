package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.ball.BallCalculator;
import org.merrihurst.subtletungsten.engine.ball.Pressure;
import org.merrihurst.subtletungsten.engine.ball.BatterState;
import org.merrihurst.subtletungsten.engine.ball.InningsPhase;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class InningsCalculatorTest {

    private final Team batting = team("Bat", 1, false);
    private final Team bowling = team("Bowl", 2, true);
    private final Player bowler1 = bowling.players().get(9);
    private final Player bowler2 = bowling.players().get(10);
    private final Player keeper = bowling.wicketkeeper();

    /** Every ball is a single unless the test says otherwise. */
    private BallCalculator ballCalculator = (bowler, batter, type, aggression, pitch, ballsFaced) ->
            new BallResult(1, false, batter, null);
    private final List<Player> battersFaced = new ArrayList<>();

    private static Team team(String name, long id, boolean withKeeper) {
        ImmutableList.Builder<Player> players = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            players.add(new Player(name + i, new BattingAttributes(50), new BowlingAttributes(50), withKeeper && i == 1));
        }
        return new Team(players.build(), name, id);
    }

    private InningsCalculator calculator() {
        BallCalculator recording = (bowler, batter, type, aggression, pitch, ballsFaced) -> {
            battersFaced.add(batter);
            return ballCalculator.calculateBall(bowler, batter, type, aggression, pitch, ballsFaced);
        };
        return new InningsCalculator(new OverCalculator(recording));
    }

    private Innings innings(MatchType type) {
        return new Innings(bowling, batting, overs -> false, type);
    }

    @Test
    void openersBatFirst() {
        Innings innings = innings(MatchType.TEST);
        OverOutcome.Bowled bowled = assertInstanceOf(OverOutcome.Bowled.class, calculator().calculateNextOver(innings, bowler1));
        assertEquals(batting.players().get(0), battersFaced.getFirst());
        assertEquals(batting.players().get(1), battersFaced.get(1));
        assertEquals(1, innings.getOvers().size());
        assertEquals(6, innings.getRuns());
        assertEquals(bowler1, bowled.over().bowler());
    }

    @Test
    void batterOnStrikeAtTheEndOfAnOverFacesTheNext() {
        ballCalculator = (bowler, batter, type, aggression, pitch, ballsFaced) -> new BallResult(0, false, batter, null);
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        calculator.calculateNextOver(innings, bowler1);
        battersFaced.clear();
        Over over = ((OverOutcome.Bowled) calculator.calculateNextOver(innings, bowler2)).over();
        // Six dots, so the ends swap and the other opener is on strike
        assertEquals(batting.players().get(1), battersFaced.getFirst());
        // ...and after another six dots they swap back
        assertEquals(batting.players().get(0), over.nextOverStriker());
        assertEquals(batting.players().get(1), over.nextOverNonStriker());
    }

    @Test
    void eachBatterCountsTheBallsTheyHaveFacedAcrossOversAndStoppages() {
        Player opener = batting.players().get(0);
        Player newBatter = batting.players().get(5);
        List<Integer> openerFaced = new ArrayList<>();
        List<Integer> newBatterFaced = new ArrayList<>();
        // Dots throughout, so the openers take an over each, until the first opener is out to the eighth ball they face
        ballCalculator = (bowler, batter, type, aggression, pitch, ballsFaced) -> {
            if (batter.equals(opener)) openerFaced.add(ballsFaced);
            if (batter.equals(newBatter)) newBatterFaced.add(ballsFaced);
            boolean out = batter.equals(opener) && ballsFaced == 7;
            return new BallResult(0, out, batter, out ? WicketType.BOWLED : null);
        };
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        calculator.calculateNextOver(innings, bowler1);
        calculator.calculateNextOver(innings, bowler2);
        assertInstanceOf(OverOutcome.NeedsBatter.class, calculator.calculateNextOver(innings, bowler1, true));
        calculator.sendInBatter(innings, newBatter);
        assertEquals(List.of(0, 1, 2, 3, 4, 5, 6, 7), openerFaced);
        assertEquals(List.of(0, 1, 2, 3), newBatterFaced);
    }

    @Test
    void theBowlerTiresThroughASpellAndStaysAsTiredForTheRestOfAStoppedOver() {
        List<Double> fatigue = new ArrayList<>();
        BallCalculator recordingFatigue = new BallCalculator() {
            @Override
            public BallResult calculateBall(Player bowler, Player batter, MatchType type, BattingAggression aggression,
                                            PitchAttributes pitch, int ballsFaced) {
                throw new AssertionError("the bowler's fatigue should be passed on");
            }

            @Override
            public BallResult calculateBall(Player bowler, Player batter, MatchType type, BattingAggression aggression,
                                            PitchAttributes pitch, int ballsFaced, int ballAge, double bowlerFatigue) {
                if (bowler.equals(bowler1)) fatigue.add(bowlerFatigue);
                // The first ball of bowler 1's seventh over is a wicket
                boolean out = bowler.equals(bowler1) && fatigue.size() == 37;
                return new BallResult(0, out, batter, out ? WicketType.BOWLED : null);
            }
        };
        InningsCalculator calculator = new InningsCalculator(new OverCalculator(recordingFatigue));
        Innings innings = innings(MatchType.TEST);
        for (int i = 0; i < 6; i++) {
            calculator.calculateNextOver(innings, bowler1, true, PitchAttributes.MIDWAY, Workload.NONE);
            calculator.calculateNextOver(innings, bowler2, true, PitchAttributes.MIDWAY, Workload.NONE);
        }
        assertInstanceOf(OverOutcome.NeedsBatter.class,
                calculator.calculateNextOver(innings, bowler1, true, PitchAttributes.MIDWAY, Workload.NONE));
        calculator.sendInBatter(innings, batting.players().get(5), null, PitchAttributes.MIDWAY, Workload.NONE);

        assertEquals(0, fatigue.getFirst(), "fresh for the first over");
        double seventhOver = Workload.NONE.ratingCost(bowler1, innings.getOvers().subList(0, 12));
        assertTrue(seventhOver > 0);
        assertEquals(List.of(seventhOver, seventhOver, seventhOver, seventhOver, seventhOver, seventhOver),
                fatigue.subList(36, 42), "the same for the whole over, before and after the wicket");
    }

    @Test
    void eachBatterKnowsTheirRunsAndTheBallsTheyHaveFacedSinceTheLatestBreak() {
        Player opener = batting.players().get(0);
        List<BatterState> openerStates = new ArrayList<>();
        // The opener hits the first ball of each over they face for four and blocks the rest, so keeps the strike for
        // the whole over; the other opener blocks every ball of theirs
        BallCalculator recordingStates = new BallCalculator() {
            @Override
            public BallResult calculateBall(Player bowler, Player batter, MatchType type, BattingAggression aggression,
                                            PitchAttributes pitch, int ballsFaced) {
                throw new AssertionError("the batter's state should be passed on");
            }

            @Override
            public BallResult calculateBall(Player bowler, Player batter, MatchType type, BattingAggression aggression,
                                            PitchAttributes pitch, BatterState batterState, int ballAge,
                                            double fatigue, int keeping) {
                if (!batter.equals(opener)) {
                    return new BallResult(0, false, batter, null);
                }
                openerStates.add(batterState);
                return new BallResult(batterState.ballsFaced() % 6 == 0 ? 4 : 0, false, batter, null);
            }
        };
        InningsCalculator calculator = new InningsCalculator(new OverCalculator(recordingStates));
        Innings innings = innings(MatchType.TEST);
        Workload workload = Workload.freshAtStartOf(MatchType.TEST);
        // A Test breaks for lunch after 30 overs, of which the opener faced 15
        for (int i = 0; i < 16; i++) {
            calculator.calculateNextOver(innings, bowler1, false, PitchAttributes.MIDWAY, workload);
            calculator.calculateNextOver(innings, bowler2, false, PitchAttributes.MIDWAY, workload);
        }

        assertEquals(new BatterState(89, 89, 60), openerStates.get(89), "the last ball before lunch");
        assertEquals(new BatterState(90, 0, 60), openerStates.get(90), "the first ball after lunch");
        assertEquals(new BatterState(91, 1, 64), openerStates.get(91));
    }

    @Test
    void theWeatherIsPassedOnForTheWholeOverAndAfterAWicket() {
        List<Weather> seen = new ArrayList<>();
        BallCalculator recordingWeather = new BallCalculator() {
            @Override
            public BallResult calculateBall(Player bowler, Player batter, MatchType type, BattingAggression aggression,
                                            PitchAttributes pitch, int ballsFaced) {
                throw new AssertionError("the weather should be passed on");
            }

            @Override
            public BallResult calculateBall(Player bowler, Player batter, MatchType type, BattingAggression aggression,
                                            PitchAttributes pitch, BatterState batterState, int ballAge,
                                            double fatigue, int keeping, Pressure pressure,
                                            Weather weather) {
                seen.add(weather);
                // The third ball of the first over is a wicket
                boolean out = seen.size() == 3;
                return new BallResult(0, out, batter, out ? WicketType.BOWLED : null);
            }
        };
        InningsCalculator calculator = new InningsCalculator(new OverCalculator(recordingWeather));
        Innings innings = innings(MatchType.TWENTY_OVER);
        Weather dew = new Weather(Weather.Sky.OVERCAST, true);
        assertInstanceOf(OverOutcome.NeedsBatter.class,
                calculator.calculateNextOver(innings, bowler1, true, PitchAttributes.MIDWAY, Workload.NONE, dew));
        calculator.sendInBatter(innings, batting.players().get(5), null, PitchAttributes.MIDWAY, Workload.NONE, dew);
        assertEquals(List.of(dew, dew, dew, dew, dew, dew), seen);

        calculator.calculateNextOver(innings, bowler2, true, PitchAttributes.MIDWAY, Workload.NONE);
        assertEquals(Weather.NEUTRAL, seen.getLast(), "with no weather given, it's neutral");
    }

    @Test
    void sameBowlerCannotBowlConsecutiveOvers() {
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        calculator.calculateNextOver(innings, bowler1);
        assertInstanceOf(OverOutcome.Rejected.class, calculator.calculateNextOver(innings, bowler1));
        assertEquals(1, innings.getOvers().size(), "the rejected over shouldn't be bowled");
    }

    @Test
    void wicketkeeperCannotBowl() {
        Innings innings = innings(MatchType.TEST);
        OverOutcome.Rejected rejected = assertInstanceOf(OverOutcome.Rejected.class, calculator().calculateNextOver(innings, keeper));
        assertTrue(rejected.reason().contains("wicketkeeper"));
        assertTrue(innings.getOvers().isEmpty());
    }

    @Test
    void onlyTheFieldingXiCanBowl() {
        Innings innings = innings(MatchType.TEST);
        Player outsider = new Player("Outsider", new BattingAttributes(50), new BowlingAttributes(50));
        assertEquals(new OverOutcome.Rejected("Outsider isn't in the Bowl XI! Please choose someone else"),
                calculator().calculateNextOver(innings, outsider));
        assertInstanceOf(OverOutcome.Rejected.class, calculator().calculateNextOver(innings, batting.players().get(5)),
                "batters can't bowl at themselves");
        assertTrue(innings.getOvers().isEmpty());
    }

    /** Bowls {@code overs} overs, alternating between the two bowlers, starting with {@code bowler1}. */
    private void alternate(InningsCalculator calculator, Innings innings, int overs) {
        for (int i = 0; i < overs; i++) {
            assertInstanceOf(OverOutcome.Bowled.class, calculator.calculateNextOver(innings, i % 2 == 0 ? bowler1 : bowler2));
        }
    }

    @Test
    void pressureCarriesOnAcrossOversAndStoppages() {
        List<Pressure> pressures = new ArrayList<>();
        BallCalculator recordingPressure = new BallCalculator() {
            @Override
            public BallResult calculateBall(Player bowler, Player batter, MatchType type, BattingAggression aggression,
                                            PitchAttributes pitch, int ballsFaced) {
                throw new AssertionError("the pressure should be passed on");
            }

            @Override
            public BallResult calculateBall(Player bowler, Player batter, MatchType type, BattingAggression aggression,
                                            PitchAttributes pitch, BatterState batterState, int ballAge,
                                            double fatigue, int keeping, Pressure pressure) {
                pressures.add(pressure);
                // A single off the first ball, then dots, with a wicket off the tenth ball
                int ball = pressures.size();
                boolean out = ball == 10;
                return new BallResult(ball == 1 ? 1 : 0, out, batter, out ? WicketType.BOWLED : null);
            }
        };
        InningsCalculator calculator = new InningsCalculator(new OverCalculator(recordingPressure));
        Innings innings = innings(MatchType.TEST);
        calculator.calculateNextOver(innings, bowler1);
        assertInstanceOf(OverOutcome.NeedsBatter.class, calculator.calculateNextOver(innings, bowler2, true));
        calculator.sendInBatter(innings, batting.players().get(5));
        assertEquals(List.of(new Pressure(0, 0), new Pressure(0, 1), new Pressure(1, 2), new Pressure(2, 3),
                new Pressure(3, 4), new Pressure(4, 5), new Pressure(5, 6), new Pressure(6, 7), new Pressure(7, 8),
                new Pressure(8, 9), new Pressure(9, 0), new Pressure(10, 1)), pressures);
    }

    @Test
    void aT20HasAPowerplayThenTheMiddleOversThenTheDeath() {
        List<InningsPhase> phases = new ArrayList<>();
        BallCalculator recordingPhase = new BallCalculator() {
            @Override
            public BallResult calculateBall(Player bowler, Player batter, MatchType type, BattingAggression aggression,
                                            PitchAttributes pitch, int ballsFaced) {
                throw new AssertionError("the phase should be passed on");
            }

            @Override
            public BallResult calculateBall(Player bowler, Player batter, MatchType type, BattingAggression aggression,
                                            PitchAttributes pitch, BatterState batterState, int ballAge, double fatigue,
                                            int keeping, Pressure pressure, Weather weather, InningsPhase phase) {
                phases.add(phase);
                return new BallResult(1, false, batter, null);
            }
        };
        InningsCalculator calculator = new InningsCalculator(new OverCalculator(recordingPhase));
        Innings innings = innings(MatchType.TWENTY_OVER);
        // Five bowlers share the 20 overs, four each
        for (int i = 0; i < 20; i++) {
            calculator.calculateNextOver(innings, bowling.players().get(1 + i % 5));
        }
        List<InningsPhase> byOver = new ArrayList<>();
        for (int over = 0; over < 20; over++) {
            byOver.add(phases.get(over * 6));
        }
        assertEquals(Collections.nCopies(6, InningsPhase.POWERPLAY), byOver.subList(0, 6));
        assertEquals(Collections.nCopies(10, InningsPhase.MIDDLE_OVERS), byOver.subList(6, 16));
        assertEquals(Collections.nCopies(4, InningsPhase.DEATH_OVERS), byOver.subList(16, 20));
    }

    @Test
    void aTestTakesTheSecondNewBallAfterEightyOvers() {
        List<Integer> ballAges = new ArrayList<>();
        BallCalculator recordingBallAge = new BallCalculator() {
            @Override
            public BallResult calculateBall(Player bowler, Player batter, MatchType type, BattingAggression aggression,
                                            PitchAttributes pitch, int ballsFaced) {
                throw new AssertionError("the ball's age should be passed on");
            }

            @Override
            public BallResult calculateBall(Player bowler, Player batter, MatchType type, BattingAggression aggression,
                                            PitchAttributes pitch, int ballsFaced, int ballAge, double fatigue) {
                ballAges.add(ballAge);
                return new BallResult(1, false, batter, null);
            }
        };
        alternate(new InningsCalculator(new OverCalculator(recordingBallAge)), innings(MatchType.TEST), 82);
        assertEquals(List.of(0, 0, 0, 0, 0, 0, 1), ballAges.subList(0, 7));
        assertEquals(List.of(79, 0, 1), List.of(ballAges.get(79 * 6), ballAges.get(80 * 6), ballAges.get(81 * 6)));
    }

    @Test
    void bowlerCannotExceedTenOversInFiftyOverMatch() {
        Innings innings = innings(MatchType.FIFTY_OVER);
        InningsCalculator calculator = calculator();
        alternate(calculator, innings, 20);
        calculator.calculateNextOver(innings, bowling.players().get(5));
        assertEquals(new OverOutcome.Rejected("Bowl10 has bowled their 10 overs! Please choose someone else"),
                calculator.calculateNextOver(innings, bowler1));
        assertEquals(21, innings.getOvers().size(), "the rejected over shouldn't be bowled");
    }

    @Test
    void bowlerCannotExceedFourOversInT20() {
        Innings innings = innings(MatchType.TWENTY_OVER);
        InningsCalculator calculator = calculator();
        alternate(calculator, innings, 8);
        calculator.calculateNextOver(innings, bowling.players().get(5));
        assertInstanceOf(OverOutcome.Rejected.class, calculator.calculateNextOver(innings, bowler1));
    }

    @Test
    void aShortenedInningsHasAFifthOfItsOversPerBowlerRoundedUp() {
        Innings innings = innings(MatchType.FIFTY_OVER);
        innings.setMaxOvers(6);
        InningsCalculator calculator = calculator();
        alternate(calculator, innings, 4);
        assertEquals(new OverOutcome.Rejected("Bowl10 has bowled their 2 overs! Please choose someone else"),
                calculator.calculateNextOver(innings, bowler1));
    }

    @Test
    void aFiveOverInningsAllowsEachBowlerOneOver() {
        Innings innings = innings(MatchType.TWENTY_OVER);
        innings.setMaxOvers(5);
        InningsCalculator calculator = calculator();
        alternate(calculator, innings, 2);
        assertEquals(new OverOutcome.Rejected("Bowl10 has bowled their 1 over! Please choose someone else"),
                calculator.calculateNextOver(innings, bowler1));
    }

    @Test
    void testBowlersHaveNoLimit() {
        Innings innings = innings(MatchType.TEST);
        alternate(calculator(), innings, 60);
        assertEquals(60, innings.getOvers().size(), "each bowled thirty overs");
    }

    /** The client moves on to the end of the innings when told it's complete, so say so rather than send an error. */
    @Test
    void completeInningsReportsCompletionWithoutBowling() {
        Innings innings = innings(MatchType.TEST);
        innings.declare();
        assertEquals(OverOutcome.COMPLETE, calculator().calculateNextOver(innings, bowler1));
        assertTrue(innings.getOvers().isEmpty());
        assertTrue(battersFaced.isEmpty());
    }

    @Test
    void bowlerCanComeBackAfterAnotherBowlersOver() {
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        calculator.calculateNextOver(innings, bowler1);
        calculator.calculateNextOver(innings, bowler2);
        assertInstanceOf(OverOutcome.Bowled.class, calculator.calculateNextOver(innings, bowler1));
        assertEquals(3, innings.getOvers().size());
        assertEquals(bowler1, innings.getOvers().getLast().bowler());
    }

    @Test
    void chaseEndsWhenTheLastWicketFallsShortOfTheTarget() {
        ballCalculator = (bowler, batter, type, aggression, pitch, ballsFaced) ->
                new BallResult(0, true, batter, WicketType.BOWLED);
        Innings innings = innings(MatchType.TWENTY_OVER);
        innings.setRunsToWin(50);
        InningsCalculator calculator = calculator();
        calculator.calculateNextOver(innings, bowler1);
        assertEquals(OverOutcome.COMPLETE, calculator.calculateNextOver(innings, bowler2));
        assertEquals(0, innings.getRuns());
    }

    @Test
    void reportsCompletionWhenTheSideIsAllOut() {
        ballCalculator = (bowler, batter, type, aggression, pitch, ballsFaced) ->
                new BallResult(0, true, batter, WicketType.BOWLED);
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        assertInstanceOf(OverOutcome.Bowled.class, calculator.calculateNextOver(innings, bowler1), "six wickets in the first over");
        assertEquals(OverOutcome.COMPLETE, calculator.calculateNextOver(innings, bowler2));
        assertEquals(4, innings.getOvers().getLast().ballResults().size(), "the over stops at the last wicket");
        assertEquals(10, innings.getWickets());
        assertEquals(InningsStatus.COMPLETE, innings.getStatus());
    }

    @Test
    void chaseStopsOnTheBallThatPassesTheTarget() {
        Innings innings = innings(MatchType.TWENTY_OVER);
        innings.setRunsToWin(8);
        InningsCalculator calculator = calculator();
        calculator.calculateNextOver(innings, bowler1);
        assertEquals(OverOutcome.COMPLETE, calculator.calculateNextOver(innings, bowler2));
        assertEquals(8, innings.getRuns(), "6 then 2 more singles, not a full second over");
        assertEquals(2, innings.getOvers().getLast().ballResults().size());
    }

    /** Wickets on the given balls of the innings (counting from 1), singles otherwise. */
    private void wicketsOnBalls(Integer... balls) {
        List<Integer> wicketBalls = List.of(balls);
        int[] bowled = {0};
        ballCalculator = (bowler, batter, type, aggression, pitch, ballsFaced) -> wicketBalls.contains(++bowled[0])
                ? new BallResult(0, true, batter, WicketType.BOWLED) : new BallResult(1, false, batter, null);
    }

    @Test
    void choosingBattersStopsTheOverAtAWicket() {
        wicketsOnBalls(3);
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        OverOutcome.NeedsBatter stopped = assertInstanceOf(OverOutcome.NeedsBatter.class, calculator.calculateNextOver(innings, bowler1, true));
        assertTrue(stopped.partOver().needsBatter());
        assertEquals(bowler1, stopped.partOver().bowler());
        assertEquals(stopped.partOver(), innings.getPartOver());
        assertEquals(3, innings.getPartOver().balls().size());
        assertTrue(innings.getOvers().isEmpty());
        assertEquals(1, innings.getWickets());
        // Bat1, Bat2, then Bat1 again is out
        assertEquals(batting.players().get(1), innings.getPartOver().nonStriker());
        assertEquals(2, innings.getRuns(), "runs earlier in the over count while it's stopped");

        assertInstanceOf(OverOutcome.Rejected.class, calculator.calculateNextOver(innings, bowler2, true), "the next batter must come in first");
        assertInstanceOf(OverOutcome.Rejected.class, calculator.declare(innings), "a side can't declare mid-over");

        Player chosen = batting.players().get(6);
        battersFaced.clear();
        assertInstanceOf(OverOutcome.Bowled.class, calculator.sendInBatter(innings, chosen));
        assertNull(innings.getPartOver());
        assertEquals(1, innings.getOvers().size());
        assertEquals(6, innings.getOvers().getFirst().ballResults().size(), "the over is finished, not restarted");
        assertEquals(List.of(chosen, batting.players().get(1), chosen), battersFaced);
        assertEquals(5, innings.getRuns(), "five singles around the wicket");
        assertEquals(batting.players().get(2), innings.yetToBat().getFirst(), "Bat3 is still to come");
        assertFalse(innings.yetToBat().contains(chosen));
    }

    @Test
    void aNewBatterKeepsHowTheyWereToldToPlayUnlessToldAgain() {
        wicketsOnBalls(3);
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        calculator.calculateNextOver(innings, bowler1, true);
        Player chosen = batting.players().get(6);
        innings.setAggression(chosen, BattingAggression.ATTACK);
        assertFalse(calculator.sendInBatter(innings, chosen, null) instanceof OverOutcome.Rejected);
        assertEquals(BattingAggression.ATTACK, innings.getAggression(chosen), "no choice leaves it as it was");

        wicketsOnBalls(1);
        calculator.calculateNextOver(innings, bowler2, true);
        Player next = innings.yetToBat().getFirst();
        assertFalse(calculator.sendInBatter(innings, next, BattingAggression.DEFEND) instanceof OverOutcome.Rejected);
        assertEquals(BattingAggression.DEFEND, innings.getAggression(next));
    }

    @Test
    void theNextBatterMustBeYetToBat() {
        wicketsOnBalls(1);
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        assertInstanceOf(OverOutcome.Rejected.class, calculator.sendInBatter(innings, batting.players().get(2)), "nobody is out");
        calculator.calculateNextOver(innings, bowler1, true);
        assertInstanceOf(OverOutcome.Rejected.class, calculator.sendInBatter(innings, batting.players().get(0)), "Bat1 is out");
        assertInstanceOf(OverOutcome.Rejected.class, calculator.sendInBatter(innings, batting.players().get(1)), "Bat2 is in");
        assertInstanceOf(OverOutcome.Rejected.class, calculator.sendInBatter(innings, bowler1), "only the batting side can bat");
        assertTrue(innings.getPartOver().needsBatter(), "still waiting");
    }

    @Test
    void aWicketOnTheLastBallStillLetsTheNextBatterBeChosen() {
        wicketsOnBalls(6);
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        calculator.calculateNextOver(innings, bowler1, true);
        assertEquals(6, innings.getPartOver().balls().size());
        Player chosen = batting.players().get(10);
        Over over = ((OverOutcome.Bowled) calculator.sendInBatter(innings, chosen)).over();
        // The ends change at the end of the over, so the new batter starts at the non-striker's end
        assertEquals(chosen, over.nextOverNonStriker());
        assertEquals(batting.players().get(0), over.nextOverStriker());
        assertEquals(6, innings.getOvers().getFirst().ballResults().size());
    }

    @Test
    void theLastBatterLeftComesInWithoutBeingChosen() {
        ballCalculator = (bowler, batter, type, aggression, pitch, ballsFaced) ->
                new BallResult(0, true, batter, WicketType.BOWLED);
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        int choices = 0;
        OverOutcome state = calculator.calculateNextOver(innings, bowler1, true);
        while (state != OverOutcome.COMPLETE) {
            if (innings.getPartOver() != null) {
                choices++;
                state = calculator.sendInBatter(innings, innings.yetToBat().getFirst());
            } else {
                state = calculator.calculateNextOver(innings, innings.getOvers().size() % 2 == 0 ? bowler1 : bowler2, true);
            }
        }
        assertEquals(10, innings.getWickets());
        assertEquals(8, choices, "the 9th wicket leaves only one batter to come in, and the 10th ends the innings");
    }

    @Test
    void nobodyIsChosenAfterAWicketOnTheLastBallOfTheInnings() {
        wicketsOnBalls(6);
        Innings innings = innings(MatchType.TWENTY_OVER);
        innings.setMaxOvers(1);
        assertEquals(OverOutcome.COMPLETE, calculator().calculateNextOver(innings, bowler1, true));
        assertNull(innings.getPartOver());
    }

    @Test
    void aChaseCountsTheRunsScoredBeforeAWicketInTheSameOver() {
        wicketsOnBalls(2);
        Innings innings = innings(MatchType.TWENTY_OVER);
        innings.setRunsToWin(4);
        InningsCalculator calculator = calculator();
        calculator.calculateNextOver(innings, bowler1, true);
        assertEquals(OverOutcome.COMPLETE, calculator.sendInBatter(innings, batting.players().get(3)));
        assertEquals(4, innings.getRuns());
        assertEquals(5, innings.getOvers().getFirst().ballResults().size(), "1, W, then three singles");
    }

    @Test
    void declaringEndsATestInnings() {
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        calculator.calculateNextOver(innings, bowler1, true);
        assertEquals(OverOutcome.COMPLETE, calculator.declare(innings));
        assertTrue(innings.isDeclared());
        assertEquals(OverOutcome.COMPLETE, calculator.declare(innings), "a repeat just reports the innings is over");
        assertEquals(OverOutcome.COMPLETE, calculator.sendInBatter(innings, batting.players().get(2)));
    }

    @Test
    void aLimitedOversInningsCantBeDeclared() {
        Innings innings = innings(MatchType.FIFTY_OVER);
        assertInstanceOf(OverOutcome.Rejected.class, calculator().declare(innings));
        assertFalse(innings.isDeclared());
    }

    @Test
    void aFailureFinishingTheOverKeepsTheBallsBowledSoFar() {
        wicketsOnBalls(2);
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        calculator.calculateNextOver(innings, bowler1, true);
        PartOver stopped = innings.getPartOver();
        ballCalculator = (bowler, batter, type, aggression, pitch, ballsFaced) -> {
            throw new IllegalStateException("broken");
        };
        assertThrows(IllegalStateException.class, () -> calculator.sendInBatter(innings, batting.players().get(4)));
        assertEquals(stopped, innings.getPartOver(), "the wicket and the ball before it are still there");
        assertEquals(1, innings.getRuns());
        assertEquals(1, innings.getWickets());
    }
}
