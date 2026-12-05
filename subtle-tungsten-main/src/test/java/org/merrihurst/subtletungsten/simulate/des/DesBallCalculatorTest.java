package org.merrihurst.subtletungsten.simulate.des;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator;
import org.merrihurst.subtletungsten.engine.ball.BallCalculator;
import org.merrihurst.subtletungsten.engine.ball.Pressure;
import org.merrihurst.subtletungsten.engine.ball.BatterState;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

class DesBallCalculatorTest {

    private static final Player BOWLER = new Player("Bowler", new BattingAttributes(10), new BowlingAttributes(70));
    private static final Player BATTER = new Player("Batter", new BattingAttributes(70), new BowlingAttributes(5));

    @Test
    void usesTheAttributeBasedCalculatorByDefault() {
        assertInstanceOf(AttributeBasedBallCalculator.class,
                new DesBallCalculator(1).getOutcomeCalculator());
    }

    @Test
    void matchesTheAttributeBasedCalculatorWithTheSameSeed() {
        DesBallCalculator des = new DesBallCalculator(3);
        AttributeBasedBallCalculator direct = new AttributeBasedBallCalculator(3);
        for (int i = 0; i < 1_000; i++) {
            PitchAttributes pitch = PitchAttributes.MIDWAY;
            assertEquals(direct.calculateBall(BOWLER, BATTER, MatchType.TEST, BattingAggression.NEUTRAL, pitch, i % 40, i % 90, i % 3),
                    des.calculateBall(BOWLER, BATTER, MatchType.TEST, BattingAggression.NEUTRAL, pitch, i % 40, i % 90, i % 3));
        }
    }

    @Test
    void usesTheGivenOutcomeCalculator() {
        BallResult dot = new BallResult(0, false, BATTER, null);
        BallCalculator alwaysDot = (bowler, batter, matchType, aggression, pitch, ballsFaced) -> dot;
        DesBallCalculator des = new DesBallCalculator(alwaysDot);
        assertSame(alwaysDot, des.getOutcomeCalculator());
        assertSame(dot,
                des.calculateBall(BOWLER, BATTER, MatchType.TEST, BattingAggression.NEUTRAL, PitchAttributes.MIDWAY, 0));
    }

    @Test
    void passesTheBattersApproachToTheOutcomeCalculator() {
        BattingAggression[] seen = new BattingAggression[1];
        DesBallCalculator des = new DesBallCalculator((bowler, batter, matchType, aggression, pitch, ballsFaced) -> {
            seen[0] = aggression;
            return new BallResult(0, false, batter, null);
        });
        des.calculateBall(BOWLER, BATTER, MatchType.TEST, BattingAggression.ATTACK, PitchAttributes.MIDWAY, 0);
        assertEquals(BattingAggression.ATTACK, seen[0]);
        des.calculateBall(BOWLER, BATTER, MatchType.TEST, BattingAggression.DEFEND, PitchAttributes.MIDWAY, 0);
        assertEquals(BattingAggression.DEFEND, seen[0]);
    }

    @Test
    void passesThePitchToTheOutcomeCalculator() {
        PitchAttributes[] seen = new PitchAttributes[1];
        DesBallCalculator des = new DesBallCalculator((bowler, batter, matchType, aggression, pitch, ballsFaced) -> {
            seen[0] = pitch;
            return new BallResult(0, false, batter, null);
        });
        des.calculateBall(BOWLER, BATTER, MatchType.TEST, BattingAggression.NEUTRAL, PitchAttributes.WORN, 0);
        assertEquals(PitchAttributes.WORN, seen[0]);
    }

    @Test
    void usesTheMatchTypeOfEachBall() {
        MatchType[] seen = new MatchType[1];
        DesBallCalculator des = new DesBallCalculator((bowler, batter, matchType, aggression, pitch, ballsFaced) -> {
            seen[0] = matchType;
            return new BallResult(0, false, batter, null);
        });
        des.calculateBall(BOWLER, BATTER, MatchType.TWENTY_OVER, BattingAggression.NEUTRAL, PitchAttributes.MIDWAY, 0);
        assertEquals(MatchType.TWENTY_OVER, seen[0]);
        des.calculateBall(BOWLER, BATTER, MatchType.TEST, BattingAggression.NEUTRAL, PitchAttributes.MIDWAY, 0);
        assertEquals(MatchType.TEST, seen[0]);
    }

    @Test
    void passesTheBallsFacedToTheOutcomeCalculator() {
        int[] seen = new int[1];
        DesBallCalculator des = new DesBallCalculator((bowler, batter, matchType, aggression, pitch, ballsFaced) -> {
            seen[0] = ballsFaced;
            return new BallResult(0, false, batter, null);
        });
        des.calculateBall(BOWLER, BATTER, MatchType.TEST, BattingAggression.NEUTRAL, PitchAttributes.MIDWAY, 17);
        assertEquals(17, seen[0]);
    }

    @Test
    void passesTheBatterStateToTheOutcomeCalculator() {
        BatterState[] seen = new BatterState[1];
        DesBallCalculator des = new DesBallCalculator(new BallCalculator() {
            @Override
            public BallResult calculateBall(Player bowler, Player batter, MatchType matchType,
                                            BattingAggression aggression, PitchAttributes pitch, int ballsFaced) {
                throw new AssertionError("the batter's state should be passed on");
            }

            @Override
            public BallResult calculateBall(Player bowler, Player batter, MatchType matchType,
                                            BattingAggression aggression, PitchAttributes pitch,
                                            BatterState batterState, int ballAge, double fatigue, int keeping) {
                seen[0] = batterState;
                return new BallResult(0, false, batter, null);
            }
        });
        BatterState state = new BatterState(160, 4, 93);
        des.calculateBall(BOWLER, BATTER, MatchType.TEST, BattingAggression.NEUTRAL, PitchAttributes.MIDWAY, state, 0,
                0, FieldingAttributes.AVERAGE_RATING);
        assertEquals(state, seen[0]);
    }

    @Test
    void passesTheBallAgeAndFatigueToTheOutcomeCalculator() {
        double[] seen = new double[2];
        DesBallCalculator des = new DesBallCalculator(new BallCalculator() {
            @Override
            public BallResult calculateBall(Player bowler, Player batter, MatchType matchType,
                                            BattingAggression aggression, PitchAttributes pitch, int ballsFaced) {
                throw new AssertionError("the ball's age and the bowler's fatigue should be passed on");
            }

            @Override
            public BallResult calculateBall(Player bowler, Player batter, MatchType matchType,
                                            BattingAggression aggression, PitchAttributes pitch, int ballsFaced,
                                            int ballAge, double fatigue) {
                seen[0] = ballAge;
                seen[1] = fatigue;
                return new BallResult(0, false, batter, null);
            }
        });
        des.calculateBall(BOWLER, BATTER, MatchType.TEST, BattingAggression.NEUTRAL, PitchAttributes.MIDWAY, 0, 63, 2.5);
        assertEquals(63, seen[0]);
        assertEquals(2.5, seen[1]);
    }

    @Test
    void passesThePressureToTheOutcomeCalculator() {
        Pressure[] seen = new Pressure[1];
        DesBallCalculator des = new DesBallCalculator(new BallCalculator() {
            @Override
            public BallResult calculateBall(Player bowler, Player batter, MatchType matchType,
                                            BattingAggression aggression, PitchAttributes pitch, int ballsFaced) {
                throw new AssertionError("the pressure should be passed on");
            }

            @Override
            public BallResult calculateBall(Player bowler, Player batter, MatchType matchType,
                                            BattingAggression aggression, PitchAttributes pitch,
                                            BatterState batterState, int ballAge, double fatigue, int keeping,
                                            Pressure pressure) {
                seen[0] = pressure;
                return new BallResult(0, false, batter, null);
            }
        });
        des.calculateBall(BOWLER, BATTER, MatchType.TEST, BattingAggression.NEUTRAL, PitchAttributes.MIDWAY, BatterState.NEW, 0, 0,
                FieldingAttributes.AVERAGE_RATING, new Pressure(7, 12));
        assertEquals(new Pressure(7, 12), seen[0]);
        des.calculateBall(BOWLER, BATTER, MatchType.TEST, BattingAggression.NEUTRAL, PitchAttributes.MIDWAY, 0);
        assertEquals(Pressure.NONE, seen[0]);
    }

    @Test
    void passesTheWeatherToTheOutcomeCalculator() {
        Weather[] seen = new Weather[1];
        DesBallCalculator des = new DesBallCalculator(new BallCalculator() {
            @Override
            public BallResult calculateBall(Player bowler, Player batter, MatchType matchType,
                                            BattingAggression aggression, PitchAttributes pitch, int ballsFaced) {
                throw new AssertionError("the weather should be passed on");
            }

            @Override
            public BallResult calculateBall(Player bowler, Player batter, MatchType matchType,
                                            BattingAggression aggression, PitchAttributes pitch,
                                            BatterState batterState, int ballAge, double fatigue, int keeping,
                                            Pressure pressure, Weather weather) {
                seen[0] = weather;
                return new BallResult(0, false, batter, null);
            }
        });
        Weather overcast = new Weather(Weather.Sky.OVERCAST, true);
        des.calculateBall(BOWLER, BATTER, MatchType.TEST, BattingAggression.NEUTRAL, PitchAttributes.MIDWAY,
                BatterState.NEW, 0, 0, FieldingAttributes.AVERAGE_RATING, Pressure.NONE, overcast);
        assertEquals(overcast, seen[0]);
        des.calculateBall(BOWLER, BATTER, MatchType.TEST, BattingAggression.NEUTRAL, PitchAttributes.MIDWAY, 0);
        assertEquals(Weather.NEUTRAL, seen[0], "with no weather given, it's neutral");
    }
}
