package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.random.RandomGenerator;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Pins the boundaries of the dismissal distribution in {@link BallCalculator#getWicketType}, for a medium pacer bowling
 * to a neutral batter on a midway pitch, whose mix is all whole numbers.
 */
class BallCalculatorTest {

    private static final Player MEDIUM_PACER = new Player("Bowler", new BattingAttributes(10),
            new BowlingAttributes(70, BowlingArm.RIGHT, BowlingStyle.MEDIUM));

    private final BallCalculator calculator = (bowler, batter, type, aggression, pitch, ballsFaced, ballAge) -> null;

    private WicketType wicketType(RandomGenerator random) {
        return calculator.getWicketType(random, MEDIUM_PACER, BattingAggression.NEUTRAL, PitchAttributes.MIDWAY);
    }

    /** Returns the given values from {@code nextInt}, in order. */
    private static RandomGenerator ints(int... values) {
        return new RandomGenerator() {
            private int next;

            @Override
            public int nextInt(int bound) {
                assertEquals(100, bound, "dismissals are picked out of 100");
                return values[next++];
            }

            @Override
            public long nextLong() {
                throw new UnsupportedOperationException();
            }
        };
    }

    @ParameterizedTest
    @CsvSource({
            "0, BOWLED", "16, BOWLED",
            "17, LBW", "32, LBW",
            "33, CAUGHT", "94, CAUGHT",
            "95, STUMPED",
            "96, RUN_OUT", "98, RUN_OUT",
    })
    void commonDismissals(int roll, WicketType expected) {
        assertEquals(expected, wicketType(ints(roll)));
    }

    @ParameterizedTest
    @CsvSource({
            "0, HIT_WICKET", "86, HIT_WICKET",
            "87, OBSTRUCTING_THE_FIELD", "96, OBSTRUCTING_THE_FIELD",
            "97, RETIRED_OUT",
            "98, HIT_THE_BALL_TWICE",
            "99, TIMED_OUT",
    })
    void rareDismissals(int roll, WicketType expected) {
        assertEquals(expected, wicketType(ints(99, roll)));
    }
}
