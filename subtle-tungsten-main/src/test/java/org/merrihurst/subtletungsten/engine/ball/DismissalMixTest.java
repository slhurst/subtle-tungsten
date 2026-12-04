package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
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

import java.util.EnumMap;
import java.util.Map;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.merrihurst.subtletungsten.model.WicketType.*;
import static org.merrihurst.subtletungsten.model.players.BattingAggression.*;
import static org.merrihurst.subtletungsten.model.players.BowlingStyle.*;

class DismissalMixTest {

    private static final int WICKETS = 100_000;

    private static final BallCalculator CALCULATOR = (bowler, batter, type, aggression, pitch, ballsFaced, ballAge) -> null;

    private static Player bowler(BowlingStyle style) {
        return new Player(style.name(), new BattingAttributes(10), new BowlingAttributes(70, BowlingArm.RIGHT, style));
    }

    /** The share of each dismissal, in percent, over many wickets. */
    private static Map<WicketType, Double> shares(BowlingStyle style, BattingAggression aggression,
                                                  PitchAttributes pitch) {
        RandomGenerator random = RandomGeneratorFactory.getDefault().create(42);
        Player bowler = bowler(style);
        Map<WicketType, Integer> counts = new EnumMap<>(WicketType.class);
        for (int i = 0; i < WICKETS; i++) {
            counts.merge(CALCULATOR.getWicketType(random, bowler, aggression, pitch), 1, Integer::sum);
        }
        Map<WicketType, Double> shares = new EnumMap<>(WicketType.class);
        for (WicketType type : WicketType.values()) {
            shares.put(type, 100.0 * counts.getOrDefault(type, 0) / WICKETS);
        }
        return shares;
    }

    private static Map<WicketType, Double> shares(BowlingStyle style, BattingAggression aggression) {
        return shares(style, aggression, PitchAttributes.MIDWAY);
    }

    private static Map<WicketType, Double> shares(BowlingStyle style) {
        return shares(style, NEUTRAL);
    }

    /**
     * An attacking batter facing a finger spinner on a midway pitch has fractional bounds: bowled below 10.2, LBW
     * below 23.7, caught below 87, stumped below 96 and run out up to 99. Rolls right on a whole-number bound are
     * left out, since floating-point sums could land either side of it.
     */
    @ParameterizedTest
    @CsvSource({
            "0, BOWLED", "10, BOWLED",
            "11, LBW", "23, LBW",
            "24, CAUGHT", "86, CAUGHT",
            "88, STUMPED", "95, STUMPED",
            "97, RUN_OUT", "98, RUN_OUT",
    })
    void fractionalBoundsRoundEachShareToWholeRolls(int roll, WicketType expected) {
        assertEquals(expected, DismissalMix.of(FINGER_SPIN, ATTACK, PitchAttributes.MIDWAY).pick(roll));
    }

    @Test
    void fastBowlersNeverGetStumpings() {
        for (BowlingStyle style : new BowlingStyle[]{FAST, FAST_MEDIUM, MEDIUM_FAST}) {
            for (BattingAggression aggression : BattingAggression.values()) {
                assertEquals(0.0, shares(style, aggression).get(STUMPED), style + " " + aggression);
            }
        }
    }

    @Test
    void spinnersTakeMoreStumpings() {
        double fingerSpin = shares(FINGER_SPIN).get(STUMPED);
        double wristSpin = shares(WRIST_SPIN).get(STUMPED);
        assertEquals(6, fingerSpin, 0.5);
        assertEquals(8, wristSpin, 0.5);
        assertTrue(shares(MEDIUM).get(STUMPED) < fingerSpin);
    }

    @Test
    void fastBowlersHitTheStumpsMoreOften() {
        Map<WicketType, Double> fast = shares(FAST);
        Map<WicketType, Double> spin = shares(FINGER_SPIN);
        assertTrue(fast.get(BOWLED) > spin.get(BOWLED) + 5, fast + " vs " + spin);
    }

    @Test
    void spinnersGetMoreCatchesAndLbws() {
        Map<WicketType, Double> fast = shares(FAST);
        Map<WicketType, Double> spin = shares(FINGER_SPIN);
        assertTrue(spin.get(CAUGHT) > fast.get(CAUGHT), fast + " vs " + spin);
        assertTrue(spin.get(LBW) > fast.get(LBW), fast + " vs " + spin);
    }

    @Test
    void attackingBattersAreCaughtMoreOften() {
        for (BowlingStyle style : BowlingStyle.values()) {
            Map<WicketType, Double> neutral = shares(style, NEUTRAL);
            Map<WicketType, Double> attack = shares(style, ATTACK);
            assertTrue(attack.get(CAUGHT) > neutral.get(CAUGHT) + 1, style + ": " + neutral + " vs " + attack);
            assertTrue(attack.get(BOWLED) + attack.get(LBW) < neutral.get(BOWLED) + neutral.get(LBW),
                    style + ": " + neutral + " vs " + attack);
        }
    }

    @Test
    void attackingBattersAreStumpedMoreOften() {
        assertTrue(shares(WRIST_SPIN, ATTACK).get(STUMPED) > shares(WRIST_SPIN, NEUTRAL).get(STUMPED) + 2);
    }

    @Test
    void defendingBattersAreBowledAndLbwMoreOften() {
        for (BowlingStyle style : BowlingStyle.values()) {
            Map<WicketType, Double> neutral = shares(style, NEUTRAL);
            Map<WicketType, Double> defend = shares(style, DEFEND);
            assertTrue(defend.get(BOWLED) > neutral.get(BOWLED) + 1, style + ": " + neutral + " vs " + defend);
            assertTrue(defend.get(LBW) > neutral.get(LBW) + 1, style + ": " + neutral + " vs " + defend);
            assertTrue(defend.get(CAUGHT) < neutral.get(CAUGHT), style + ": " + neutral + " vs " + defend);
        }
    }

    @Test
    void unevenBounceBringsMoreBowledsAndLbws() {
        Map<WicketType, Double> fresh = shares(FAST_MEDIUM, NEUTRAL, PitchAttributes.FRESH);
        Map<WicketType, Double> worn = shares(FAST_MEDIUM, NEUTRAL, PitchAttributes.WORN);
        assertTrue(worn.get(BOWLED) > fresh.get(BOWLED) + 3, fresh + " vs " + worn);
        assertTrue(worn.get(LBW) > fresh.get(LBW) + 3, fresh + " vs " + worn);
    }

    @Test
    void rareDismissalsKeepTheirShare() {
        Map<WicketType, Double> shares = shares(FAST, DEFEND, new PitchAttributes(0, 100, 0));
        double rare = 100 - shares.get(BOWLED) - shares.get(LBW) - shares.get(CAUGHT) - shares.get(STUMPED)
                - shares.get(RUN_OUT);
        assertEquals(1, rare, 0.2);
    }

    @Test
    void caughtStaysTheCommonestDismissalOnAnyPitchAMatchPlaysOn() {
        for (BowlingStyle style : BowlingStyle.values()) {
            for (BattingAggression aggression : BattingAggression.values()) {
                for (PitchAttributes pitch : new PitchAttributes[]{PitchAttributes.FRESH, PitchAttributes.WORN}) {
                    DismissalMix mix = DismissalMix.of(style, aggression, pitch);
                    assertTrue(mix.caught() > Math.max(mix.bowled(), mix.lbw()), style + " " + aggression + " " + mix);
                }
            }
        }
    }

    @Test
    void noDismissalHasANegativeChanceEvenOnTheMostExtremePitch() {
        for (BowlingStyle style : BowlingStyle.values()) {
            for (BattingAggression aggression : BattingAggression.values()) {
                for (int bounce : new int[]{0, 100}) {
                    DismissalMix mix = DismissalMix.of(style, aggression, new PitchAttributes(50, bounce, 50));
                    assertTrue(Math.min(Math.min(mix.bowled(), mix.lbw()), Math.min(mix.caught(), mix.stumped())) >= 0,
                            style + " " + aggression + " " + mix);
                }
            }
        }
    }

    /**
     * A typical Test attack bowls about seven overs of seam to every three of spin, and the batter plays neutral on
     * a pitch averaging out to midway. The mix over that should be close to real Test cricket's.
     */
    @Test
    void typicalTestMixMatchesRealCricket() {
        Map<WicketType, Double> seam = shares(FAST_MEDIUM);
        Map<WicketType, Double> spin = shares(FINGER_SPIN);
        Map<WicketType, Double> mix = new EnumMap<>(WicketType.class);
        seam.forEach((type, share) -> mix.put(type, 0.7 * share + 0.3 * spin.get(type)));
        assertEquals(59, mix.get(CAUGHT), 2, mix::toString);
        assertEquals(18, mix.get(BOWLED), 2, mix::toString);
        assertEquals(17, mix.get(LBW), 2, mix::toString);
        assertEquals(3, mix.get(RUN_OUT), 1, mix::toString);
        assertEquals(2, mix.get(STUMPED), 1, mix::toString);
    }
}
