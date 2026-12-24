package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.Fumble;
import org.merrihurst.subtletungsten.model.MissedChance;
import org.merrihurst.subtletungsten.model.RareCall;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.random.RandomGenerator;

import static org.junit.jupiter.api.Assertions.*;

class RareLawsTest {

    private static final int BALLS = 400_000;

    private final Player batter = Players.named("Batter").build();
    private final Player seamer = bowler(BowlingStyle.FAST_MEDIUM);
    private final Player spinner = bowler(BowlingStyle.FINGER_SPIN);
    private final BallResult beaten = runs(0).withShot(Shot.NOWHERE);

    private static Player bowler(BowlingStyle style) {
        return Players.named("Bowler").bowling(40, BowlingArm.RIGHT, style).build();
    }

    private BallResult runs(int runs) {
        return new BallResult(runs, false, batter, null);
    }

    private Map<RareCall, Integer> called(BallResult ball, Player bowler, boolean yetToBat, double often) {
        RareLaws laws = RareLaws.seeded(new SplittableRandom(5), often);
        Map<RareCall, Integer> called = new EnumMap<>(RareCall.class);
        for (int i = 0; i < BALLS; i++) {
            RareCall call = laws.call(ball, bowler, yetToBat).rareCall();
            if (call != null) {
                called.merge(call, 1, Integer::sum);
            }
        }
        return called;
    }

    private static void assertRate(double rate, Map<RareCall, Integer> called, RareCall call) {
        double expected = rate * BALLS;
        assertEquals(expected, called.getOrDefault(call, 0), 5 * Math.sqrt(expected), call::name);
    }

    @Test
    void eachIsCalledAsOftenAsItsRateSays() {
        Map<RareCall, Integer> twos = called(runs(2), seamer, true, 100);
        assertRate(100 * RareLaws.SHORT_RUN, twos, RareCall.SHORT_RUN);
        assertRate(100 * RareLaws.DELIBERATE_SHORT_RUN, twos, RareCall.DELIBERATE_SHORT_RUN);
        Map<RareCall, Integer> dots = called(beaten, spinner, true, 1000);
        assertRate(1000 * RareLaws.HELMET, dots, RareCall.HELMET_STRUCK);
        assertRate(1000 * RareLaws.FIELDER_ON_PITCH, dots, RareCall.FIELDER_ON_PITCH);
        assertRate(1000 * RareLaws.BATTER_ON_PITCH, dots, RareCall.BATTER_ON_PITCH);
    }

    @Test
    void theFieldingSideIsOnlyGivenRunsBeforeItHasBatted() {
        assertEquals(List.of(RareCall.SHORT_RUN), List.copyOf(called(runs(3), seamer, false, 100).keySet()));
        assertFalse(called(beaten, spinner, false, 1000).containsKey(RareCall.BATTER_ON_PITCH));
    }

    @Test
    void aHelmetIsOnlyHitByASpinnersBallThatBeatsTheBat() {
        assertFalse(called(beaten, seamer, true, 1000).containsKey(RareCall.HELMET_STRUCK));
        assertFalse(called(runs(0), spinner, true, 1000).containsKey(RareCall.HELMET_STRUCK));
    }

    @Test
    void nothingIsDrawnForABallNothingCouldBeCalledOn() {
        RareLaws laws = RareLaws.seeded(new RandomGenerator() {
            @Override
            public long nextLong() {
                throw new AssertionError("Nothing should be drawn");
            }
        }, 1);
        Player fielder = Players.named("Fielder").build();
        for (BallResult ball : Arrays.asList(runs(1), runs(4), runs(6),
                BallResult.extra(Extra.BYE, 2, batter),
                new BallResult(0, true, batter, WicketType.BOWLED),
                BallResult.missedChance(batter, new MissedChance(WicketType.CAUGHT, fielder)),
                runs(1).withFumble(new Fumble(Fumble.Kind.MISFIELD, fielder, 1)))) {
            assertSame(ball, laws.call(ball, spinner, true));
        }
    }

    @Test
    void withoutThemABallIsLeftAlone() {
        BallResult two = runs(2);
        assertSame(two, RareLaws.never().call(two, seamer, true));
    }

    @Test
    void aMatchsCallsComeFromItsSeed() {
        RareLaws one = RareLaws.forMatch(9);
        RareLaws other = RareLaws.forMatch(9);
        for (int i = 0; i < 20_000; i++) {
            assertEquals(one.call(runs(2), seamer, true), other.call(runs(2), seamer, true));
        }
    }
}
