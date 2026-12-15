package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.EnumMap;
import java.util.Map;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator.NEW_BALL_OVERS;
import static org.merrihurst.subtletungsten.model.WicketType.*;
import static org.merrihurst.subtletungsten.model.players.BattingAggression.*;
import static org.merrihurst.subtletungsten.model.players.BowlingStyle.*;

class DismissalMixTest {

    private static final int WICKETS = 100_000;

    private static final BallCalculator CALCULATOR = d -> null;

    private static Player bowler(BowlingStyle style) {
        return Players.named(style.name()).batting(10).bowling(70, BowlingArm.RIGHT, style).build();
    }

    /** The share of each dismissal, in percent, over many wickets. */
    private static Map<WicketType, Double> shares(BowlingStyle style, BattingAggression aggression,
                                                  PitchAttributes pitch, MatchType matchType, int ballAge) {
        RandomGenerator random = RandomGeneratorFactory.getDefault().create(42);
        Player bowler = bowler(style);
        Map<WicketType, Integer> counts = new EnumMap<>(WicketType.class);
        for (int i = 0; i < WICKETS; i++) {
            counts.merge(CALCULATOR.getWicketType(random, bowler, aggression, pitch, matchType, ballAge), 1,
                    Integer::sum);
        }
        Map<WicketType, Double> shares = new EnumMap<>(WicketType.class);
        for (WicketType type : WicketType.values()) {
            shares.put(type, 100.0 * counts.getOrDefault(type, 0) / WICKETS);
        }
        return shares;
    }

    private static Map<WicketType, Double> shares(BowlingStyle style, BattingAggression aggression,
                                                  PitchAttributes pitch) {
        return shares(style, aggression, pitch, MatchType.TEST, NEW_BALL_OVERS);
    }

    private static Map<WicketType, Double> shares(BowlingStyle style, BattingAggression aggression) {
        return shares(style, aggression, PitchAttributes.MIDWAY);
    }

    private static Map<WicketType, Double> shares(BowlingStyle style) {
        return shares(style, NEUTRAL);
    }

    /**
     * An attacking batter facing a finger spinner on a midway pitch has fractional bounds: bowled below 10.2, LBW
     * below 23.7, caught below 85.5, stumped below 94.5 and run out up to 99. Rolls right on a whole-number bound are
     * left out, since floating-point sums could land either side of it.
     */
    @ParameterizedTest
    @CsvSource({
            "0, BOWLED", "10, BOWLED",
            "11, LBW", "23, LBW",
            "24, CAUGHT", "85, CAUGHT",
            "86, STUMPED", "94, STUMPED",
            "95, RUN_OUT", "98, RUN_OUT",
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
    void aKeeperUpToAPacerCanStumpAndOneBackCant() {
        for (BowlingStyle style : new BowlingStyle[]{MEDIUM, MEDIUM_FAST}) {
            DismissalMix usual = DismissalMix.of(style, NEUTRAL, PitchAttributes.MIDWAY, MatchType.TEST,
                    NEW_BALL_OVERS);
            DismissalMix up = DismissalMix.of(style, NEUTRAL, PitchAttributes.MIDWAY, MatchType.TEST, NEW_BALL_OVERS,
                    KeeperStance.UP);
            DismissalMix back = DismissalMix.of(style, NEUTRAL, PitchAttributes.MIDWAY, MatchType.TEST,
                    NEW_BALL_OVERS, KeeperStance.BACK);
            assertEquals(DismissalMix.STUMPED_STANDING_UP, up.stumped());
            assertEquals(0, back.stumped());
            // The stumpings are the catches', so the other ways of getting out are as they were
            assertEquals(usual.bowled(), up.bowled());
            assertEquals(usual.lbw(), back.lbw());
            assertEquals(usual.caught() + usual.stumped(), up.caught() + up.stumped(), 1e-9);
        }
        DismissalMix spin = DismissalMix.of(FINGER_SPIN, NEUTRAL, PitchAttributes.MIDWAY, MatchType.TEST,
                NEW_BALL_OVERS, KeeperStance.BACK);
        assertEquals(DismissalMix.of(FINGER_SPIN, NEUTRAL, PitchAttributes.MIDWAY).stumped(), spin.stumped());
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

    /**
     * Against wrist spin the extra stumpings and run outs take most of what the stumps and pads give up, so it's the
     * catches and stumpings together that rise there.
     */
    @Test
    void attackingBattersAreCaughtMoreOften() {
        for (BowlingStyle style : BowlingStyle.values()) {
            Map<WicketType, Double> neutral = shares(style, NEUTRAL);
            Map<WicketType, Double> attack = shares(style, ATTACK);
            DismissalMix neutralMix = DismissalMix.of(style, NEUTRAL, PitchAttributes.MIDWAY);
            DismissalMix attackMix = DismissalMix.of(style, ATTACK, PitchAttributes.MIDWAY);
            assertTrue(attackMix.caught() > neutralMix.caught(), style + ": " + neutralMix + " vs " + attackMix);
            assertTrue(attack.get(CAUGHT) + attack.get(STUMPED) > neutral.get(CAUGHT) + neutral.get(STUMPED) + 1,
                    style + ": " + neutral + " vs " + attack);
            assertTrue(attack.get(BOWLED) + attack.get(LBW) < neutral.get(BOWLED) + neutral.get(LBW),
                    style + ": " + neutral + " vs " + attack);
        }
    }

    @Test
    void attackingBattersAreStumpedMoreOftenByEitherKindOfSpin() {
        for (BowlingStyle style : new BowlingStyle[]{FINGER_SPIN, WRIST_SPIN}) {
            assertTrue(shares(style, ATTACK).get(STUMPED) > shares(style, NEUTRAL).get(STUMPED) + 2, style.name());
        }
    }

    @Test
    void attackingBattersAreRunOutMoreOftenAndDefendingOnesLess() {
        for (BowlingStyle style : BowlingStyle.values()) {
            double neutral = DismissalMix.of(style, NEUTRAL, PitchAttributes.MIDWAY).runOut();
            assertTrue(DismissalMix.of(style, ATTACK, PitchAttributes.MIDWAY).runOut() > neutral, style.name());
            assertTrue(DismissalMix.of(style, DEFEND, PitchAttributes.MIDWAY).runOut() < neutral, style.name());
        }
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
    void noDismissalHasANegativeChanceEvenOnTheMostExtremePitchAndBall() {
        for (BowlingStyle style : BowlingStyle.values()) {
            for (BattingAggression aggression : BattingAggression.values()) {
                for (MatchType matchType : MatchType.values()) {
                    for (int extreme : new int[]{0, 100}) {
                        for (int ballAge : new int[]{0, NEW_BALL_OVERS, 79}) {
                            // Seam movement against bounce and turn, as they move apart as a pitch wears
                            PitchAttributes pitch = new PitchAttributes(100 - extreme, extreme, extreme);
                            DismissalMix mix = DismissalMix.of(style, aggression, pitch, matchType, ballAge);
                            assertTrue(Math.min(Math.min(mix.bowled(), mix.lbw()),
                                            Math.min(Math.min(mix.caught(), mix.stumped()), mix.runOut())) >= 0,
                                    style + " " + aggression + " " + matchType + " " + pitch + " " + ballAge + " "
                                            + mix);
                        }
                    }
                }
            }
        }
    }

    /** The mix a neutral batter in a Test on a midway pitch with a 15-over-old ball got before context counted. */
    @Test
    void aNeutralSituationKeepsTheMixFromBeforeTheFormatAndBallCounted() {
        assertEquals(new DismissalMix(21, 16, 0, 3),
                DismissalMix.of(FAST, NEUTRAL, PitchAttributes.MIDWAY, MatchType.TEST, NEW_BALL_OVERS));
        assertEquals(new DismissalMix(17, 16, 1, 3), DismissalMix.of(MEDIUM, NEUTRAL, PitchAttributes.MIDWAY));
        assertEquals(new DismissalMix(11, 17, 8, 3), DismissalMix.of(WRIST_SPIN, NEUTRAL, PitchAttributes.MIDWAY));
    }

    @Test
    void theNewBallFindsTheEdgeMoreThanTheStumps() {
        for (BowlingStyle style : new BowlingStyle[]{FAST, MEDIUM}) {
            Map<WicketType, Double> brandNew = shares(style, NEUTRAL, PitchAttributes.MIDWAY, MatchType.TEST, 0);
            Map<WicketType, Double> older = shares(style, NEUTRAL, PitchAttributes.MIDWAY, MatchType.TEST,
                    NEW_BALL_OVERS);
            assertTrue(brandNew.get(CAUGHT) > older.get(CAUGHT) + 5, style + ": " + brandNew + " vs " + older);
            assertTrue(brandNew.get(BOWLED) < older.get(BOWLED), style + ": " + brandNew + " vs " + older);
            assertTrue(brandNew.get(LBW) < older.get(LBW), style + ": " + brandNew + " vs " + older);
        }
    }

    @Test
    void spinnersDoNotCareHowOldTheBallIs() {
        for (int ballAge : new int[]{0, 70}) {
            assertEquals(DismissalMix.of(FINGER_SPIN, NEUTRAL, PitchAttributes.MIDWAY),
                    DismissalMix.of(FINGER_SPIN, NEUTRAL, PitchAttributes.MIDWAY, MatchType.TEST, ballAge));
        }
    }

    @Test
    void reverseSwingHitsTheStumpsForTheQuickerBowlersOnly() {
        DismissalMix soft = DismissalMix.of(FAST_MEDIUM, NEUTRAL, PitchAttributes.MIDWAY, MatchType.TEST, 35);
        DismissalMix reversing = DismissalMix.of(FAST_MEDIUM, NEUTRAL, PitchAttributes.MIDWAY, MatchType.TEST, 70);
        assertEquals(soft.bowled() * (1 + DismissalMix.REVERSE_SWING_BEATEN), reversing.bowled(), 1e-9);
        assertEquals(soft.lbw() * (1 + DismissalMix.REVERSE_SWING_BEATEN), reversing.lbw(), 1e-9);
        assertEquals(DismissalMix.of(MEDIUM, NEUTRAL, PitchAttributes.MIDWAY, MatchType.TEST, 35),
                DismissalMix.of(MEDIUM, NEUTRAL, PitchAttributes.MIDWAY, MatchType.TEST, 70));
    }

    @Test
    void seamMovementBringsMoreEdgesForSeamers() {
        PitchAttributes midway = PitchAttributes.MIDWAY;
        PitchAttributes seaming = new PitchAttributes(70, midway.unevenBounce(), midway.spin());
        PitchAttributes flat = new PitchAttributes(20, midway.unevenBounce(), midway.spin());
        DismissalMix seam = DismissalMix.of(FAST_MEDIUM, NEUTRAL, seaming);
        DismissalMix noSeam = DismissalMix.of(FAST_MEDIUM, NEUTRAL, flat);
        assertTrue(seam.caught() > noSeam.caught() + 5, seam + " vs " + noSeam);
        assertTrue(seam.bowled() < noSeam.bowled() && seam.lbw() < noSeam.lbw(), seam + " vs " + noSeam);
        assertEquals(DismissalMix.of(FINGER_SPIN, NEUTRAL, seaming), DismissalMix.of(FINGER_SPIN, NEUTRAL, flat));
    }

    @Test
    void spinnersBowlAndTrapMoreBattersOnATurningPitch() {
        PitchAttributes midway = PitchAttributes.MIDWAY;
        PitchAttributes turning = new PitchAttributes(midway.seamMovement(), midway.unevenBounce(), 70);
        PitchAttributes noTurn = new PitchAttributes(midway.seamMovement(), midway.unevenBounce(), 10);
        Map<WicketType, Double> turn = shares(FINGER_SPIN, NEUTRAL, turning);
        Map<WicketType, Double> none = shares(FINGER_SPIN, NEUTRAL, noTurn);
        assertTrue(turn.get(LBW) > none.get(LBW) + 3, none + " vs " + turn);
        assertTrue(turn.get(BOWLED) > none.get(BOWLED) + 2, none + " vs " + turn);
        assertEquals(DismissalMix.of(FAST, NEUTRAL, turning), DismissalMix.of(FAST, NEUTRAL, noTurn));
    }

    /** On a worn pitch uneven bounce and turn add up for a spinner, but a seamer gets the bounce and loses the seam. */
    @Test
    void aWornPitchHelpsSpinnersHitTheStumpsAndPadsMostOfAll() {
        DismissalMix spinMidway = DismissalMix.of(FINGER_SPIN, NEUTRAL, PitchAttributes.MIDWAY);
        // Worn further than a balanced pitch gets, so that the turn tells
        PitchAttributes worn = new PitchAttributes(20, 60, 70);
        DismissalMix spinWorn = DismissalMix.of(FINGER_SPIN, NEUTRAL, worn);
        DismissalMix seamMidway = DismissalMix.of(FAST_MEDIUM, NEUTRAL, PitchAttributes.MIDWAY);
        DismissalMix seamWorn = DismissalMix.of(FAST_MEDIUM, NEUTRAL, worn);
        assertTrue(spinWorn.lbw() / spinMidway.lbw() > seamWorn.lbw() / seamMidway.lbw(),
                spinWorn + " vs " + seamWorn);
        assertTrue(spinWorn.lbw() > spinMidway.lbw() * 1.2, spinWorn + " vs " + spinMidway);
    }

    @Test
    void shorterFormatsHaveFewerLbwsAndMoreCatches() {
        for (BowlingStyle style : BowlingStyle.values()) {
            DismissalMix test = DismissalMix.of(style, NEUTRAL, PitchAttributes.MIDWAY, MatchType.TEST, NEW_BALL_OVERS);
            DismissalMix fifty = DismissalMix.of(style, NEUTRAL, PitchAttributes.MIDWAY, MatchType.FIFTY_OVER,
                    NEW_BALL_OVERS);
            DismissalMix twenty = DismissalMix.of(style, NEUTRAL, PitchAttributes.MIDWAY, MatchType.TWENTY_OVER,
                    NEW_BALL_OVERS);
            assertTrue(test.lbw() > fifty.lbw() && fifty.lbw() > twenty.lbw(), style.name());
            assertTrue(twenty.lbw() < test.lbw() * 0.6, style + ": " + twenty);
            assertTrue(test.caught() < fifty.caught() && fifty.caught() < twenty.caught(), style.name());
            assertEquals(test.bowled(), twenty.bowled(), style.name());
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

    @Test
    void runningChangesOnlyTheChanceOfARunOut() {
        DismissalMix usual = DismissalMix.of(FAST, NEUTRAL, PitchAttributes.MIDWAY);
        for (double risk : new double[]{0.25, 2}) {
            DismissalMix mix = usual.withRunOuts(risk);
            double wickets = usual.wicketsWithRunOuts(risk);
            assertEquals(usual.runOut() * risk, mix.runOut() * wickets, 1e-9);
            assertEquals(usual.bowled(), mix.bowled() * wickets, 1e-9);
            assertEquals(usual.lbw(), mix.lbw() * wickets, 1e-9);
            assertEquals(usual.caught(), mix.caught() * wickets, 1e-9);
        }
        assertEquals(usual, usual.withRunOuts(1));
        assertEquals(1, usual.wicketsWithRunOuts(1));
    }

    @Test
    void theWicketsAFieldTakesAwayAreAllCatches() {
        DismissalMix mix = DismissalMix.of(FAST, NEUTRAL, PitchAttributes.MIDWAY);
        DismissalMix fewer = mix.withFewerCatches(0.8);
        // Out of 0.8 times as many wickets, so each of the others is as likely per ball as it was
        assertEquals(mix.bowled(), fewer.bowled() * 0.8, 1e-9);
        assertEquals(mix.lbw(), fewer.lbw() * 0.8, 1e-9);
        assertEquals(mix.runOut(), fewer.runOut() * 0.8, 1e-9);
        assertEquals(mix.caught() - 0.2 * DismissalMix.COMMON_ROLLS, fewer.caught() * 0.8, 1e-9);
        assertEquals(mix, mix.withFewerCatches(1));
        assertEquals(mix, mix.withFewerCatches(1.1));
    }

    @Test
    void someWicketsAreAlwaysCatchesHoweverFewAFieldLeaves() {
        DismissalMix fewer = DismissalMix.of(FAST, NEUTRAL, PitchAttributes.MIDWAY).withFewerCatches(0.2);
        assertEquals(DismissalMix.LEAST_CAUGHT_ROLLS, fewer.caught(), 1e-9);
    }
}
