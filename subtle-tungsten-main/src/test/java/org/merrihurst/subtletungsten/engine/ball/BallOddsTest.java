package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.InningsPhase;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.StrikeFarming;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.field.FieldReading;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BallOddsTest {

    @Test
    void everyNumberOfRunsHappensInEveryFormat() {
        for (MatchType matchType : MatchType.values()) {
            RandomGenerator random = RandomGeneratorFactory.getDefault().create(5);
            int[] counts = new int[7];
            for (int i = 0; i < 100_000; i++) {
                counts[BallOdds.of(matchType).runOdds().runs(random, 0)]++;
            }
            for (int runs : new int[]{0, 1, 2, 3, 4, 6}) {
                assertTrue(counts[runs] > 0, matchType + " never gave " + runs);
            }
        }
    }

    /** Share of scoring balls going for 1, 2, 3, 4 and 6 in each format, matching the tables in {@link BallOdds} */
    @Test
    void runDistributionPerFormat() {
        assertDistribution(MatchType.TEST, 118, 64, 20, 2, 30, 2);
        assertDistribution(MatchType.FIFTY_OVER, 150, 95, 22, 3, 25, 5);
        assertDistribution(MatchType.TWENTY_OVER, 80, 42, 11, 2, 17, 8);
    }

    private static void assertDistribution(MatchType matchType, int outOf, int ones, int twos, int threes, int fours,
                                           int sixes) {
        RandomGenerator random = RandomGeneratorFactory.getDefault().create(11);
        int[] counts = new int[7];
        int scoring = 0;
        for (int i = 0; i < 400_000; i++) {
            int runs = BallOdds.of(matchType).runOdds().runs(random, 0);
            if (runs > 0) {
                counts[runs]++;
                scoring++;
            }
        }
        int[] expected = {0, ones, twos, threes, fours, 0, sixes};
        for (int runs : new int[]{1, 2, 3, 4, 6}) {
            // Over 100,000 scoring balls, 0.01 is several standard deviations even for the commonest outcome
            assertEquals((double) expected[runs] / outOf, (double) counts[runs] / scoring, 0.01, matchType + " " + runs + "s");
        }
    }

    /** Wickets clamp at edge 60 and -100, runs at 60 and -60; beyond those, the same seed gives the same balls */
    @Test
    void extremeEdgesAreClamped() {
        for (MatchType matchType : MatchType.values()) {
            assertEquals(outcomes(matchType, 60), outcomes(matchType, 1_000), matchType + " high");
            assertEquals(outcomes(matchType, -100), outcomes(matchType, -1_000), matchType + " low");
        }
    }

    private static String outcomes(MatchType matchType, double edge) {
        RandomGenerator random = RandomGeneratorFactory.getDefault().create(13);
        BallOdds odds = BallOdds.of(matchType);
        StringBuilder balls = new StringBuilder();
        for (int i = 0; i < 10_000; i++) {
            balls.append(odds.wicket(random, edge) ? 'W' : (char) ('0' + odds.runOdds().runs(random, edge)));
        }
        return balls.toString();
    }

    @Test
    void aTestHasNoPhaseSoNeitherDoesAnInningsOutsideOne() {
        assertEquals(Approach.NEUTRAL, Approach.inPhase(InningsPhase.NONE));
    }

    @Test
    void thePowerplayGivesMoreBoundariesAndFewerWicketsAndTheMiddleOversFewerRuns() {
        Approach powerplay = Approach.inPhase(InningsPhase.POWERPLAY);
        assertTrue(powerplay.boundaryFactor() > 1 && powerplay.wicketFactor() < 1 && powerplay.scoringFactor() >= 1);
        Approach middle = Approach.inPhase(InningsPhase.MIDDLE_OVERS);
        assertTrue(middle.boundaryFactor() < 1 && middle.scoringFactor() < 1);
        assertEquals(1, middle.wicketFactor());
    }

    @Test
    void theDeathOversKeepTheMiddleOversFieldButItCatchesMore() {
        Approach death = Approach.inPhase(InningsPhase.DEATH_OVERS);
        assertTrue(death.wicketFactor() > 1, "more of what's hit in the air goes to hand");
        assertEquals(1, death.scoringFactor(), "it's the batters who change how they score");
        assertEquals(1, death.boundaryFactor());
    }

    /**
     * A wicket factor below 1 takes catches out of the dismissal mix, as a defensive field does. Only the powerplay
     * has one, where a ball hit over the ring lands safe, so its standard field has fewer catches than any other.
     */
    @Test
    void onlyThePowerplayMakesWicketsLessLikely() {
        for (InningsPhase phase : InningsPhase.values()) {
            assertEquals(phase == InningsPhase.POWERPLAY, Approach.inPhase(phase).wicketFactor() < 1,
                    phase.toString());
        }
    }

    /** The powerplay takes wickets away from the same one draw a ball, and adds none */
    @Test
    void thePowerplayOnlyTakesWicketsAway() {
        BallOdds odds = BallOdds.of(MatchType.TWENTY_OVER);
        RandomGenerator before = RandomGeneratorFactory.getDefault().create(29);
        RandomGenerator withPhase = RandomGeneratorFactory.getDefault().create(29);
        double factor = Approach.inPhase(InningsPhase.POWERPLAY).wicketFactor();
        int usual = 0;
        int out = 0;
        for (int i = 0; i < 100_000; i++) {
            boolean wasOut = odds.wicket(before, 0, Approach.NEUTRAL);
            BallOdds.Wicket wicket = odds.wicket(withPhase, 0, Approach.NEUTRAL, factor);
            assertTrue(wicket != BallOdds.Wicket.CAUGHT_BY_THE_FIELD);
            assertTrue(wasOut || wicket == BallOdds.Wicket.NOT_OUT, "a wicket that wouldn't have fallen");
            usual += wasOut ? 1 : 0;
            out += wicket == BallOdds.Wicket.OUT ? 1 : 0;
        }
        assertEquals(factor, (double) out / usual, 0.03);
    }

    @Test
    void awayFromThePowerplayAndTheDeathAWicketIsDrawnAsBefore() {
        BallOdds odds = BallOdds.of(MatchType.FIFTY_OVER);
        for (InningsPhase phase : EnumSet.of(InningsPhase.NONE, InningsPhase.MIDDLE_OVERS)) {
            RandomGenerator before = RandomGeneratorFactory.getDefault().create(19);
            RandomGenerator withPhase = RandomGeneratorFactory.getDefault().create(19);
            for (int i = 0; i < 10_000; i++) {
                boolean out = odds.wicket(before, 0, Approach.NEUTRAL);
                assertEquals(out ? BallOdds.Wicket.OUT : BallOdds.Wicket.NOT_OUT,
                        odds.wicket(withPhase, 0, Approach.NEUTRAL,
                                Approach.inPhase(phase).wicketFactor()), phase.toString());
            }
        }
    }

    /** The death overs keep every wicket there would have been and add catches, from the same one draw a ball */
    @Test
    void theDeathOversExtraWicketsAreCatches() {
        BallOdds odds = BallOdds.of(MatchType.TWENTY_OVER);
        RandomGenerator before = RandomGeneratorFactory.getDefault().create(23);
        RandomGenerator withPhase = RandomGeneratorFactory.getDefault().create(23);
        int caught = 0;
        int out = 0;
        for (int i = 0; i < 100_000; i++) {
            boolean usual = odds.wicket(before, 0, Approach.NEUTRAL);
            BallOdds.Wicket wicket = odds.wicket(withPhase, 0, Approach.NEUTRAL,
                    Approach.inPhase(InningsPhase.DEATH_OVERS).wicketFactor());
            assertEquals(usual, wicket == BallOdds.Wicket.OUT);
            if (wicket == BallOdds.Wicket.CAUGHT_BY_THE_FIELD) {
                caught++;
            } else if (wicket == BallOdds.Wicket.OUT) {
                out++;
            }
        }
        double extra = Approach.inPhase(InningsPhase.DEATH_OVERS).wicketFactor() - 1;
        assertEquals(extra, (double) caught / out, 0.05);
    }

    /** A defensive field only takes wickets away, from the same one draw a ball */
    @Test
    void aFieldCanTakeWicketsAway() {
        BallOdds odds = BallOdds.of(MatchType.TWENTY_OVER);
        RandomGenerator before = RandomGeneratorFactory.getDefault().create(29);
        RandomGenerator withField = RandomGeneratorFactory.getDefault().create(29);
        int usual = 0;
        int out = 0;
        for (int i = 0; i < 100_000; i++) {
            boolean would = odds.wicket(before, 0, Approach.NEUTRAL);
            BallOdds.Wicket wicket = odds.wicket(withField, 0, Approach.NEUTRAL, 0.8);
            assertTrue(wicket == BallOdds.Wicket.NOT_OUT || would && wicket == BallOdds.Wicket.OUT);
            usual += would ? 1 : 0;
            out += wicket == BallOdds.Wicket.OUT ? 1 : 0;
        }
        assertEquals(0.8, (double) out / usual, 0.02);
        assertEquals(before.nextLong(), withField.nextLong());
    }

    @Test
    void aFieldScalesTheScoringAndBoundariesButNotTheWickets() {
        Approach attack = new Approach(1.5, 1.2, 1.6);
        assertEquals(new Approach(1.5, 0.6, 3.2), attack.withField(new Approach(3, 0.5, 2)));
        assertEquals(attack, attack.withField(Approach.NEUTRAL));
    }

    @Test
    void neutralApproachChangesNothing() {
        assertEquals(Approach.NEUTRAL, Approach.of(BattingAggression.NEUTRAL, 0));
        assertEquals(Approach.NEUTRAL, Approach.of(BattingAggression.NEUTRAL, 100));
    }

    @Test
    void abilityDecidesHowMuchAnApproachHelpsOrCosts() {
        Approach poorAttack = Approach.of(BattingAggression.ATTACK, 0);
        Approach goodAttack = Approach.of(BattingAggression.ATTACK, 100);
        assertTrue(goodAttack.wicketFactor() < poorAttack.wicketFactor() && poorAttack.wicketFactor() > 1);
        assertTrue(goodAttack.wicketFactor() > 1, "even the best attackers get out more");
        assertTrue(goodAttack.scoringFactor() > poorAttack.scoringFactor() && poorAttack.scoringFactor() > 1);
        assertTrue(goodAttack.boundaryFactor() > poorAttack.boundaryFactor() && poorAttack.boundaryFactor() > 1);

        Approach poorDefence = Approach.of(BattingAggression.DEFEND, 0);
        Approach goodDefence = Approach.of(BattingAggression.DEFEND, 100);
        assertTrue(goodDefence.wicketFactor() < poorDefence.wicketFactor() && poorDefence.wicketFactor() < 1);
        assertTrue(goodDefence.scoringFactor() > poorDefence.scoringFactor() && goodDefence.scoringFactor() < 1);
        assertTrue(goodDefence.boundaryFactor() > poorDefence.boundaryFactor() && goodDefence.boundaryFactor() < 1);

        assertEquals(Approach.of(BattingAggression.ATTACK, 100), Approach.of(BattingAggression.ATTACK, 150),
                "abilities outside 0-100 are clamped");
    }

    @Test
    void eachApproachUsesTheAbilityThatSuitsIt() {
        BattingAttributes batting = new BattingAttributes(50, 50, 50, 90, 10, BattingHand.RIGHT);
        assertEquals(Approach.of(BattingAggression.ATTACK, 90), Approach.of(BattingAggression.ATTACK, batting));
        assertEquals(Approach.of(BattingAggression.DEFEND, 10), Approach.of(BattingAggression.DEFEND, batting));
        assertEquals(Approach.NEUTRAL, Approach.of(BattingAggression.NEUTRAL, batting));
    }

    @Test
    void readingNothingInTheFieldChangesNothing() {
        assertEquals(Approach.NEUTRAL, Approach.of(FieldReading.NONE, 0));
        assertEquals(Approach.NEUTRAL, Approach.of(FieldReading.NONE, 100));
        Approach attack = Approach.of(BattingAggression.ATTACK, 70);
        assertEquals(attack, attack.times(Approach.of(FieldReading.NONE, 70)));
    }

    @Test
    void eachReadingOfTheFieldGivesSomethingUpForWhatItGains() {
        for (int ability : new int[]{0, 100}) {
            Approach singles = Approach.of(FieldReading.WORK_SINGLES, ability);
            assertTrue(singles.scoringFactor() > 1 && singles.boundaryFactor() < 1 && singles.wicketFactor() <= 1);
            Approach overTheTop = Approach.of(FieldReading.TAKE_ON, ability);
            assertTrue(overTheTop.boundaryFactor() > 1 && overTheTop.wicketFactor() > 1);
            Approach softHands = Approach.of(FieldReading.SOFT_HANDS, ability);
            assertTrue(softHands.wicketFactor() < 1 && softHands.scoringFactor() < 1 && softHands.boundaryFactor() < 1);
            Approach hook = Approach.of(FieldReading.HOOK, ability);
            assertTrue(hook.boundaryFactor() > 1 && hook.wicketFactor() > 1);
            Approach duck = Approach.of(FieldReading.DUCK, ability);
            assertTrue(duck.wicketFactor() < 1 && duck.scoringFactor() < 1 && duck.boundaryFactor() < 1);
            for (FieldReading openSide : new FieldReading[]{FieldReading.INTO_THE_OFF_SIDE,
                    FieldReading.INTO_THE_LEG_SIDE}) {
                Approach against = Approach.of(openSide, ability);
                assertTrue(against.scoringFactor() > 1 && against.wicketFactor() > 1);
            }
        }
    }

    @Test
    void betterBattersReadTheFieldToMoreEffect() {
        assertTrue(Approach.of(FieldReading.WORK_SINGLES, 100).scoringFactor()
                > Approach.of(FieldReading.WORK_SINGLES, 0).scoringFactor());
        assertTrue(Approach.of(FieldReading.TAKE_ON, 100).wicketFactor()
                < Approach.of(FieldReading.TAKE_ON, 0).wicketFactor());
        assertTrue(Approach.of(FieldReading.TAKE_ON, 100).boundaryFactor()
                > Approach.of(FieldReading.TAKE_ON, 0).boundaryFactor());
        assertTrue(Approach.of(FieldReading.SOFT_HANDS, 100).wicketFactor()
                < Approach.of(FieldReading.SOFT_HANDS, 0).wicketFactor());
        assertEquals(Approach.of(FieldReading.TAKE_ON, 100), Approach.of(FieldReading.TAKE_ON, 150),
                "abilities outside 0-100 are clamped");
    }

    @Test
    void eachReadingUsesTheAbilityItAsksFor() {
        BattingAttributes batting = new BattingAttributes(50, 50, 50, 90, 10, BattingHand.RIGHT, 70, 50, 50);
        assertEquals(Approach.of(FieldReading.WORK_SINGLES, 70),
                Approach.of(FieldReading.WORK_SINGLES, batting));
        assertEquals(Approach.of(FieldReading.TAKE_ON, 90), Approach.of(FieldReading.TAKE_ON, batting));
        assertEquals(Approach.of(FieldReading.SOFT_HANDS, 10),
                Approach.of(FieldReading.SOFT_HANDS, batting));
        assertEquals(Approach.NEUTRAL, Approach.of(FieldReading.NONE, batting));
        BattingAttributes shortBall = new BattingAttributes(50, 50, 50, 90, 10, BattingHand.RIGHT, 70, 50, 30);
        assertEquals(Approach.of(FieldReading.HOOK, 30), Approach.of(FieldReading.HOOK, shortBall));
        assertEquals(Approach.of(FieldReading.DUCK, 30), Approach.of(FieldReading.DUCK, shortBall));
        assertEquals(Approach.of(FieldReading.INTO_THE_OFF_SIDE, 90),
                Approach.of(FieldReading.INTO_THE_OFF_SIDE, batting));
    }

    /** Scaling the boundaries' share leaves the other outcomes in the same proportions to each other */
    @Test
    void boundaryFactorScalesOnlyFoursAndSixes() {
        Approach doubleBoundaries = new Approach(1, 1, 2);
        RandomGenerator random = RandomGeneratorFactory.getDefault().create(17);
        int[] counts = new int[7];
        int scoring = 0;
        for (int i = 0; i < 400_000; i++) {
            int runs = BallOdds.of(MatchType.TEST).runOdds().runs(random, 0, doubleBoundaries);
            if (runs > 0) {
                counts[runs]++;
                scoring++;
            }
        }
        // TEST: 6s 2, 4s 30, 3s 2, 2s 20, 1s 64 out of 118; doubled boundaries make it 4, 60, 2, 20, 64 out of 150
        int[] expected = {0, 64, 20, 2, 60, 0, 4};
        for (int runs : new int[]{1, 2, 3, 4, 6}) {
            assertEquals(expected[runs] / 150.0, (double) counts[runs] / scoring, 0.01, runs + "s");
        }
    }

    /** A six factor only moves the line between the sixes and the fours, so the boundaries keep their share */
    @Test
    void sixFactorMovesOnlyTheSplitBetweenFoursAndSixes() {
        Approach doubleSixes = new Approach(1, 1, 1, 2);
        RandomGenerator random = RandomGeneratorFactory.getDefault().create(17);
        int[] counts = new int[7];
        int scoring = 0;
        for (int i = 0; i < 400_000; i++) {
            int runs = BallOdds.of(MatchType.TEST).runOdds().runs(random, 0, doubleSixes);
            if (runs > 0) {
                counts[runs]++;
                scoring++;
            }
        }
        // TEST: 6s 2, 4s 30, 3s 2, 2s 20, 1s 64 out of 118; doubled sixes make it 4, 28 and the rest the same
        int[] expected = {0, 64, 20, 2, 28, 0, 4};
        for (int runs : new int[]{1, 2, 3, 4, 6}) {
            assertEquals(expected[runs] / 118.0, (double) counts[runs] / scoring, 0.01, runs + "s");
        }
    }

    @Test
    void someBoundariesAreAlwaysFours() {
        Approach allSixes = new Approach(1, 1, 1, 100);
        RandomGenerator random = RandomGeneratorFactory.getDefault().create(17);
        int fours = 0;
        int sixes = 0;
        for (int i = 0; i < 100_000; i++) {
            int runs = BallOdds.of(MatchType.TWENTY_OVER).runOdds().runs(random, 0, allSixes);
            fours += runs == 4 ? 1 : 0;
            sixes += runs == 6 ? 1 : 0;
        }
        assertEquals(RunOdds.MOST_SIX_SHARE, (double) sixes / (sixes + fours), 0.01);
    }

    @Test
    void aFieldScalesTheSixesWithTheRest() {
        Approach ground = new Approach(1, 1, 1.1, 1.2);
        Approach scaled = new Approach(2, 1, 1.5, 1.5).withField(ground);
        assertEquals(new Approach(2, 1, 1.5 * 1.1, 1.5 * 1.2), scaled);
        assertEquals(scaled.sixFactor(), scaled.withWickets(2).sixFactor());
    }

    @Test
    void gettingSetFadesOverTheFirstThirtyBalls() {
        for (MatchType matchType : MatchType.values()) {
            BallOdds odds = BallOdds.of(matchType);
            Approach firstBall = odds.temperament().whenFaced(Approach.NEUTRAL, 0);
            Approach fifteenthBall = odds.temperament().whenFaced(Approach.NEUTRAL, 14);
            Approach set = odds.temperament().whenFaced(Approach.NEUTRAL, Temperament.BALLS_TO_GET_SET);
            assertEquals(Temperament.NEW_BATTER_WICKET_RISK, firstBall.wicketFactor() / set.wicketFactor(), 1e-9);
            assertEquals(Temperament.NEW_BATTER_SCORING, firstBall.scoringFactor() / set.scoringFactor(), 1e-9);
            assertTrue(firstBall.wicketFactor() > fifteenthBall.wicketFactor()
                    && fifteenthBall.wicketFactor() > set.wicketFactor(), matchType.toString());
            assertTrue(firstBall.scoringFactor() < fifteenthBall.scoringFactor()
                    && fifteenthBall.scoringFactor() < set.scoringFactor(), matchType.toString());
            assertEquals(set, odds.temperament().whenFaced(Approach.NEUTRAL, Temperament.CONCENTRATION_LASTS));
            assertEquals(1, firstBall.boundaryFactor());
        }
    }

    @Test
    void setBattersAreBetterThanAverageAndNewOnesWorse() {
        for (MatchType matchType : MatchType.values()) {
            BallOdds odds = BallOdds.of(matchType);
            Approach firstBall = odds.temperament().whenFaced(Approach.NEUTRAL, 0);
            Approach set = odds.temperament().whenFaced(Approach.NEUTRAL, Temperament.BALLS_TO_GET_SET);
            assertTrue(set.wicketFactor() < 1 && firstBall.wicketFactor() > 1, matchType + ": " + firstBall + ", " + set);
            assertTrue(set.scoringFactor() > 1 && firstBall.scoringFactor() < 1, matchType + ": " + firstBall + ", " + set);
        }
    }

    @Test
    void aBreakUnsettlesASetBatterForAFewBalls() {
        BallOdds odds = BallOdds.of(MatchType.TEST);
        Approach set = odds.temperament().whenFaced(Approach.NEUTRAL, new BatterState(100, 100, 0));
        Approach afterBreak = odds.temperament().whenFaced(Approach.NEUTRAL, new BatterState(100, 0, 0));
        assertEquals(odds.temperament().whenFaced(Approach.NEUTRAL, Temperament.BALLS_SET_AFTER_A_BREAK), afterBreak);
        assertTrue(afterBreak.wicketFactor() > set.wicketFactor() && afterBreak.scoringFactor() < set.scoringFactor());
        Approach newBatter = odds.temperament().whenFaced(Approach.NEUTRAL, 0);
        assertTrue(afterBreak.wicketFactor() < newBatter.wicketFactor(), "a set batter needn't start again");
        int reset = Temperament.BALLS_TO_GET_SET - Temperament.BALLS_SET_AFTER_A_BREAK;
        assertEquals(set, odds.temperament().whenFaced(Approach.NEUTRAL, new BatterState(100, reset, 0)));
    }

    @Test
    void aBreakDoesntHelpABatterStillGettingSet() {
        BallOdds odds = BallOdds.of(MatchType.TEST);
        assertEquals(odds.temperament().whenFaced(Approach.NEUTRAL, 5),
                odds.temperament().whenFaced(Approach.NEUTRAL, new BatterState(5, 0, 0)));
    }

    @Test
    void concentrationSlowlySlipsInALongInnings() {
        assertEquals(1, Temperament.concentration(Temperament.CONCENTRATION_LASTS));
        assertEquals(1.1, Temperament.concentration(Temperament.CONCENTRATION_LASTS + 100), 1e-9);
        assertEquals(1 + Temperament.MOST_CONCENTRATION_LAPSE, Temperament.concentration(1000), 1e-9);

        BallOdds odds = BallOdds.of(MatchType.TEST);
        Approach fresh = odds.temperament().whenFaced(Approach.NEUTRAL, Temperament.CONCENTRATION_LASTS);
        Approach tired = odds.temperament().whenFaced(Approach.NEUTRAL, Temperament.CONCENTRATION_LASTS + 100);
        assertEquals(1.1, tired.wicketFactor() / fresh.wicketFactor(), 1e-9);
        assertEquals(fresh.scoringFactor(), tired.scoringFactor(), "only getting out changes");
    }

    @Test
    void battersAreNervousInTheNinetiesAndLessSoInTheForties() {
        assertEquals(0, Temperament.nerves(0));
        assertEquals(0, Temperament.nerves(44));
        assertEquals(0.5, Temperament.nerves(45));
        assertEquals(0.5, Temperament.nerves(49));
        assertEquals(0, Temperament.nerves(50));
        assertEquals(0, Temperament.nerves(89));
        assertEquals(1, Temperament.nerves(90));
        assertEquals(1, Temperament.nerves(99));
        assertEquals(0, Temperament.nerves(100));
        assertEquals(0.5, Temperament.nerves(147));
        assertEquals(0, Temperament.nerves(189));
        assertEquals(1, Temperament.nerves(190), "the nervous one-nineties");
    }

    @Test
    void nervesRaiseTheRiskAndSlowTheScoring() {
        BallOdds odds = BallOdds.of(MatchType.FIFTY_OVER);
        Approach attack = Approach.of(BattingAggression.ATTACK, 50);
        Approach calm = odds.temperament().whenFaced(attack, new BatterState(80, 80, 80));
        Approach nervous = odds.temperament().whenFaced(attack, new BatterState(80, 80, 95));
        assertEquals(Temperament.NERVES_WICKET_RISK, nervous.wicketFactor() / calm.wicketFactor(), 1e-9);
        assertEquals(Temperament.NERVES_SCORING, nervous.scoringFactor() / calm.scoringFactor(), 1e-9);
        assertEquals(calm.boundaryFactor(), nervous.boundaryFactor());
    }

    @Test
    void aBatterAsComposedAsTheirRatingFeelsPressureAsBefore() {
        assertEquals(1, Temperament.calm(new BattingAttributes(60)));
        BallOdds odds = BallOdds.of(MatchType.TWENTY_OVER);
        Approach attack = Approach.of(BattingAggression.ATTACK, 50);
        BatterState nineties = new BatterState(80, 80, 95);
        assertEquals(odds.temperament().whenFaced(attack, nineties), odds.temperament().whenFaced(attack, nineties, 1));
        Pressure pressure = new Pressure(9, 4, 0.1);
        assertEquals(odds.pressureOdds().underPressure(attack, pressure), odds.pressureOdds().underPressure(attack, pressure, 1));
    }

    @Test
    void composureScalesWhatPressureAndTheNinetiesAdd() {
        assertEquals(0.5, Temperament.calm(new BattingAttributes(60).withComposure(70)), 1e-9);
        assertEquals(1.5, Temperament.calm(new BattingAttributes(60).withComposure(50)), 1e-9);
        assertEquals(0, Temperament.calm(new BattingAttributes(60).withComposure(95)), "no less than none");
        assertEquals(2, Temperament.calm(new BattingAttributes(60).withComposure(10)), "no more than twice");

        BallOdds odds = BallOdds.of(MatchType.FIFTY_OVER);
        Approach set = odds.temperament().whenFaced(Approach.NEUTRAL, new BatterState(80, 80, 80));
        Approach steady = odds.temperament().whenFaced(Approach.NEUTRAL, new BatterState(80, 80, 95), 0);
        Approach jittery = odds.temperament().whenFaced(Approach.NEUTRAL, new BatterState(80, 80, 95), 2);
        assertEquals(set, steady, "the nineties mean nothing to the steadiest");
        assertEquals(1 + 2 * (Temperament.NERVES_WICKET_RISK - 1), jittery.wicketFactor() / set.wicketFactor(), 1e-9);

        // Dot balls and nerves tell on them, and the settled partnership's relief doesn't change
        Pressure dots = new Pressure(20, 0, 0.1);
        Approach unpressed = odds.pressureOdds().underPressure(Approach.NEUTRAL, dots, 0);
        assertEquals(odds.pressureOdds().underPressure(Approach.NEUTRAL, Pressure.NONE), unpressed);
        assertTrue(odds.pressureOdds().underPressure(Approach.NEUTRAL, dots, 2).wicketFactor()
                > odds.pressureOdds().underPressure(Approach.NEUTRAL, dots).wicketFactor());
        Pressure settled = new Pressure(0, 200);
        assertEquals(odds.pressureOdds().underPressure(Approach.NEUTRAL, settled),
                odds.pressureOdds().underPressure(Approach.NEUTRAL, settled, 0));
    }

    @Test
    void gettingSetScalesTheChosenApproach() {
        BallOdds odds = BallOdds.of(MatchType.TEST);
        Approach attack = Approach.of(BattingAggression.ATTACK, 50);
        Approach newNeutral = odds.temperament().whenFaced(Approach.NEUTRAL, 0);
        Approach newAttacker = odds.temperament().whenFaced(attack, 0);
        assertEquals(attack.wicketFactor() * newNeutral.wicketFactor(), newAttacker.wicketFactor(), 1e-9);
        assertEquals(attack.scoringFactor() * newNeutral.scoringFactor(), newAttacker.scoringFactor(), 1e-9);
        assertEquals(attack.boundaryFactor(), newAttacker.boundaryFactor());
    }

    @Test
    void aRunOfDotBallsRaisesTheWicketRiskUpToACap() {
        for (MatchType matchType : MatchType.values()) {
            BallOdds odds = BallOdds.of(matchType);
            double none = wicketFactor(odds, new Pressure(0, 0));
            double last = none;
            int risingDots = 0;
            for (int dots = 1; dots <= 30; dots++) {
                double factor = wicketFactor(odds, new Pressure(dots, 0));
                assertTrue(factor >= last, matchType + " after " + dots);
                if (factor > last) {
                    risingDots++;
                }
                last = factor;
            }
            assertEquals(PressureOdds.MOST_PRESSING_DOT_BALLS, risingDots, matchType.toString());
            assertEquals(1 + PressureOdds.PRESSURE_PER_DOT_BALL * PressureOdds.MOST_PRESSING_DOT_BALLS, last / none, 1e-9);
        }
    }

    @Test
    void aShortRunOfDotBallsIsOrdinaryInATest() {
        BallOdds test = BallOdds.of(MatchType.TEST);
        BallOdds twenty = BallOdds.of(MatchType.TWENTY_OVER);
        Pressure fiveDots = new Pressure(5, 0);
        assertEquals(wicketFactor(test, Pressure.NONE), wicketFactor(test, fiveDots), 1e-9);
        assertTrue(wicketFactor(twenty, fiveDots) > wicketFactor(twenty, Pressure.NONE));
    }

    @Test
    void aSettledPartnershipLowersTheWicketRisk() {
        for (MatchType matchType : MatchType.values()) {
            BallOdds odds = BallOdds.of(matchType);
            double fresh = wicketFactor(odds, Pressure.NONE);
            double settling = wicketFactor(odds, new Pressure(0, 10));
            double settled = wicketFactor(odds, new Pressure(0, 60));
            assertTrue(fresh > settling && settling > settled, matchType.toString());
            assertEquals(1 - PressureOdds.SETTLED_PARTNERSHIP_RELIEF, settled / fresh, 1e-9);
            assertEquals(settled, wicketFactor(odds, new Pressure(0, 500)), 1e-9);
        }
    }

    @Test
    void pressureOnlyChangesTheWicketRisk() {
        BallOdds odds = BallOdds.of(MatchType.FIFTY_OVER);
        Approach attack = Approach.of(BattingAggression.ATTACK, 50);
        Approach pressed = odds.pressureOdds().underPressure(attack, new Pressure(9, 4));
        assertEquals(attack.scoringFactor(), pressed.scoringFactor());
        assertEquals(attack.boundaryFactor(), pressed.boundaryFactor());
        assertEquals(attack.wicketFactor() * wicketFactor(odds, new Pressure(9, 4)), pressed.wicketFactor(), 1e-9);
    }

    @Test
    void pressureDrawsNoExtraNumbers() {
        BallOdds odds = BallOdds.of(MatchType.TWENTY_OVER);
        RandomGenerator calm = RandomGeneratorFactory.getDefault().create(23);
        RandomGenerator pressed = RandomGeneratorFactory.getDefault().create(23);
        for (int i = 0; i < 1000; i++) {
            odds.wicket(calm, 0, odds.pressureOdds().underPressure(Approach.NEUTRAL, Pressure.NONE));
            odds.wicket(pressed, 0, odds.pressureOdds().underPressure(Approach.NEUTRAL, new Pressure(12, 0)));
        }
        assertEquals(calm.nextLong(), pressed.nextLong());
    }

    private static double wicketFactor(BallOdds odds, Pressure pressure) {
        return odds.pressureOdds().underPressure(Approach.NEUTRAL, pressure).wicketFactor();
    }

    private static Map<Extra, Integer> extras(MatchType matchType, BowlingStyle style, int deliveries) {
        return extras(matchType, style, FieldingAttributes.AVERAGE_RATING, deliveries);
    }

    private static Map<Extra, Integer> extras(MatchType matchType, BowlingStyle style, int keeping, int deliveries) {
        RandomGenerator random = RandomGeneratorFactory.getDefault().create(19);
        Map<Extra, Integer> counts = new EnumMap<>(Extra.class);
        for (int i = 0; i < deliveries; i++) {
            Extra extra = BallOdds.of(matchType).extraOdds().extra(random, style, keeping);
            if (extra != null) {
                counts.merge(extra, 1, Integer::sum);
            }
        }
        return counts;
    }

    @Test
    void everyKindOfExtraHappensInEveryFormat() {
        for (MatchType matchType : MatchType.values()) {
            assertEquals(EnumSet.allOf(Extra.class), extras(matchType, BowlingStyle.MEDIUM, 100_000).keySet(),
                    matchType.toString());
        }
    }

    @Test
    void limitedOversUmpiresCallMoreWides() {
        int test = extras(MatchType.TEST, BowlingStyle.MEDIUM, 100_000).get(Extra.WIDE);
        int fiftyOver = extras(MatchType.FIFTY_OVER, BowlingStyle.MEDIUM, 100_000).get(Extra.WIDE);
        int twentyOver = extras(MatchType.TWENTY_OVER, BowlingStyle.MEDIUM, 100_000).get(Extra.WIDE);
        assertTrue(test * 3 < fiftyOver && fiftyOver < twentyOver, test + ", " + fiftyOver + ", " + twentyOver);
    }

    @Test
    void fastBowlersBowlMoreWidesAndNoBalls() {
        assertTrue(ExtraOdds.wayward(BowlingStyle.FAST) > ExtraOdds.wayward(BowlingStyle.FAST_MEDIUM));
        assertTrue(ExtraOdds.wayward(BowlingStyle.FAST_MEDIUM) > ExtraOdds.wayward(BowlingStyle.MEDIUM));
        assertEquals(ExtraOdds.wayward(BowlingStyle.MEDIUM), ExtraOdds.wayward(BowlingStyle.FINGER_SPIN));

        Map<Extra, Integer> fast = extras(MatchType.FIFTY_OVER, BowlingStyle.FAST, 100_000);
        Map<Extra, Integer> spin = extras(MatchType.FIFTY_OVER, BowlingStyle.FINGER_SPIN, 100_000);
        assertTrue(fast.get(Extra.WIDE) > spin.get(Extra.WIDE));
        assertTrue(fast.get(Extra.NO_BALL) > spin.get(Extra.NO_BALL));
    }

    private static BowlingAttributes accuracy(int accuracy) {
        return new BowlingAttributes(70, BowlingArm.RIGHT, BowlingStyle.FAST, 90, accuracy, 70);
    }

    @Test
    void accuracyAboveTheOverallRatingMeansFewerWidesAndNoBalls() {
        assertEquals(1, ExtraOdds.inaccuracy(accuracy(70)));
        assertEquals(0.8, ExtraOdds.inaccuracy(accuracy(80)), 1e-9);
        assertEquals(1.2, ExtraOdds.inaccuracy(accuracy(60)), 1e-9);
        assertEquals(0.4, ExtraOdds.inaccuracy(accuracy(100)), 1e-9);
        assertEquals(0.25, ExtraOdds.inaccuracy(new BowlingAttributes(20, BowlingArm.LEFT, BowlingStyle.MEDIUM, 75, 100,
                20)), 1e-9, "never fewer than a quarter");
        assertEquals(2, ExtraOdds.inaccuracy(accuracy(0)), 1e-9, "never more than twice as many");

        Map<Extra, Integer> accurate = new EnumMap<>(Extra.class);
        Map<Extra, Integer> wayward = new EnumMap<>(Extra.class);
        RandomGenerator first = RandomGeneratorFactory.getDefault().create(19);
        RandomGenerator second = RandomGeneratorFactory.getDefault().create(19);
        for (int i = 0; i < 100_000; i++) {
            Extra one = BallOdds.of(MatchType.FIFTY_OVER).extraOdds().extra(first, accuracy(90), FieldingAttributes.AVERAGE_RATING);
            Extra other = BallOdds.of(MatchType.FIFTY_OVER).extraOdds().extra(second, accuracy(50),
                    FieldingAttributes.AVERAGE_RATING);
            if (one != null) accurate.merge(one, 1, Integer::sum);
            if (other != null) wayward.merge(other, 1, Integer::sum);
        }
        assertTrue(accurate.get(Extra.WIDE) * 2 < wayward.get(Extra.WIDE), accurate + " vs " + wayward);
        assertTrue(accurate.get(Extra.NO_BALL) * 2 < wayward.get(Extra.NO_BALL), accurate + " vs " + wayward);
    }

    @Test
    void aBowlerAsAccurateAsTheirOverallRatingBowlsExtrasAsTheirStyleDoes() {
        RandomGenerator byStyle = RandomGeneratorFactory.getDefault().create(29);
        RandomGenerator byBowler = RandomGeneratorFactory.getDefault().create(29);
        for (int i = 0; i < 10_000; i++) {
            assertEquals(BallOdds.of(MatchType.TWENTY_OVER).extraOdds().extra(byStyle, BowlingStyle.FAST, i % 101),
                    BallOdds.of(MatchType.TWENTY_OVER).extraOdds().extra(byBowler, accuracy(70), i % 101));
        }
    }

    /** Every delivery draws one number to decide on an extra, so the draws after it don't depend on what it was */
    @Test
    void decidingOnAnExtraDrawsOnce() {
        RandomGenerator random = RandomGeneratorFactory.getDefault().create(23);
        RandomGenerator copy = RandomGeneratorFactory.getDefault().create(23);
        for (int i = 0; i < 1_000; i++) {
            BallOdds.of(MatchType.TWENTY_OVER).extraOdds().extra(random, BowlingStyle.FAST, i % 101);
            copy.nextDouble();
            assertEquals(copy.nextLong(), random.nextLong());
        }
    }

    @Test
    void aWideAlreadyDecidedStillDrawsOnce() {
        BallOdds odds = BallOdds.of(MatchType.TWENTY_OVER);
        RandomGenerator random = RandomGeneratorFactory.getDefault().create(31);
        RandomGenerator copy = RandomGeneratorFactory.getDefault().create(31);
        Map<Extra, Integer> notCalled = new EnumMap<>(Extra.class);
        for (int i = 0; i < 20_000; i++) {
            assertEquals(Extra.WIDE, odds.extraOdds().extra(random, accuracy(70), FieldingAttributes.AVERAGE_RATING,
                    ExtraOdds.Wide.CALLED));
            Extra extra = odds.extraOdds().extra(random, accuracy(70), FieldingAttributes.AVERAGE_RATING,
                    ExtraOdds.Wide.NOT_CALLED);
            if (extra != null) notCalled.merge(extra, 1, Integer::sum);
            copy.nextDouble();
            copy.nextDouble();
            assertEquals(copy.nextLong(), random.nextLong());
        }
        // A ball that isn't wide can still be any other extra
        assertEquals(Set.of(Extra.NO_BALL, Extra.BYE, Extra.LEG_BYE), notCalled.keySet());
    }

    @Test
    void aCalledNoBallStillDrawsOnceAndGivesWayToAWide() {
        BallOdds odds = BallOdds.of(MatchType.TEST);
        RandomGenerator random = RandomGeneratorFactory.getDefault().create(41);
        RandomGenerator copy = RandomGeneratorFactory.getDefault().create(41);
        for (int i = 0; i < 1_000; i++) {
            assertEquals(Extra.NO_BALL, odds.extraOdds().extra(random, accuracy(70), FieldingAttributes.AVERAGE_RATING,
                    ExtraOdds.Wide.NOT_CALLED, true));
            assertEquals(Extra.WIDE, odds.extraOdds().extra(random, accuracy(70), FieldingAttributes.AVERAGE_RATING,
                    ExtraOdds.Wide.CALLED, true));
            copy.nextDouble();
            copy.nextDouble();
            assertEquals(copy.nextLong(), random.nextLong());
        }
    }

    @Test
    void aDrawnWideIsTheUsualOne() {
        RandomGenerator usual = RandomGeneratorFactory.getDefault().create(37);
        RandomGenerator drawn = RandomGeneratorFactory.getDefault().create(37);
        for (int i = 0; i < 10_000; i++) {
            assertEquals(BallOdds.of(MatchType.TWENTY_OVER).extraOdds().extra(usual, accuracy(60), i % 101),
                    BallOdds.of(MatchType.TWENTY_OVER).extraOdds().extra(drawn, accuracy(60), i % 101, ExtraOdds.Wide.DRAWN));
        }
    }

    @Test
    void betterKeepersLetThroughFewerByes() {
        int poor = extras(MatchType.TEST, BowlingStyle.MEDIUM, 40, 200_000).get(Extra.BYE);
        int average = extras(MatchType.TEST, BowlingStyle.MEDIUM, 200_000).get(Extra.BYE);
        int good = extras(MatchType.TEST, BowlingStyle.MEDIUM, 90, 200_000).get(Extra.BYE);
        assertTrue(poor > average && average > good, poor + ", " + average + ", " + good);
        assertNull(extras(MatchType.TEST, BowlingStyle.MEDIUM, 100, 200_000).get(Extra.BYE),
                "a flawless keeper lets no byes through");
    }

    @Test
    void anAverageKeeperLetsThroughTheFormatsByes() {
        assertEquals(1, ExtraOdds.byeFactor(FieldingAttributes.AVERAGE_RATING));
        assertEquals(2, ExtraOdds.byeFactor(40), 1e-9);
        assertEquals(0, ExtraOdds.byeFactor(100));
    }

    @Test
    void keepingDoesntChangeTheOtherExtras() {
        Map<Extra, Integer> poor = extras(MatchType.FIFTY_OVER, BowlingStyle.MEDIUM, 10, 100_000);
        Map<Extra, Integer> good = extras(MatchType.FIFTY_OVER, BowlingStyle.MEDIUM, 95, 100_000);
        assertEquals(poor.get(Extra.WIDE), good.get(Extra.WIDE));
        assertEquals(poor.get(Extra.NO_BALL), good.get(Extra.NO_BALL));
    }

    @Test
    void extraBallsScoreTheirKindOfRuns() {
        RandomGenerator random = RandomGeneratorFactory.getDefault().create(29);
        BallOdds odds = BallOdds.of(MatchType.FIFTY_OVER);
        Player batter = Players.player("A");
        Map<Extra, Set<Integer>> runs = new EnumMap<>(Extra.class);
        for (int i = 0; i < 10_000; i++) {
            for (Extra extra : Extra.values()) {
                BallResult ball = odds.extraBall(random, extra, batter, 0, Approach.NEUTRAL);
                assertEquals(extra, ball.extra());
                assertFalse(ball.wicket());
                assertEquals(batter, ball.batter());
                runs.computeIfAbsent(extra, _ -> new TreeSet<>()).add(ball.runs());
            }
        }
        assertEquals(Set.of(1, 2, 5), runs.get(Extra.WIDE), "a penalty, plus any runs run or a boundary");
        assertEquals(Set.of(1, 2, 4), runs.get(Extra.BYE));
        assertEquals(Set.of(1, 2, 4), runs.get(Extra.LEG_BYE));
        assertEquals(Set.of(1, 2, 3, 4, 5, 7), runs.get(Extra.NO_BALL), "a penalty, plus whatever the batter scores");
    }

    private static BattingAttributes traits(int running, int power) {
        return new BattingAttributes(70, 70, 70, 70, 70, BattingHand.RIGHT, running, power, 70);
    }

    @Test
    void battersWithTraitsEqualToTheirOverallRatingGetTheUsualOdds() {
        assertEquals(1, Running.running(traits(70, 70), traits(70, 70)));
        assertEquals(1, Running.runOutRisk(traits(70, 70), traits(70, 70)));
        assertEquals(Approach.NEUTRAL, Approach.power(traits(70, 70)));
    }

    @Test
    void runningScalesRunOutsAndTwosWithinLimits() {
        assertEquals(0.8, Running.runOutRisk(traits(80, 70), traits(80, 70)), 1e-9);
        assertEquals(1.2, Running.running(traits(80, 70), traits(80, 70)), 1e-9);
        assertEquals(0.25, Running.runOutRisk(traits(200, 70), traits(200, 70)));
        assertEquals(2, Running.running(traits(200, 70), traits(200, 70)));
        assertEquals(2, Running.runOutRisk(traits(0, 70), traits(0, 70)));
        assertEquals(0.25, Running.running(traits(0, 70), traits(0, 70)));
    }

    @Test
    void aStrongArmCountsAgainstThePairsRunning() {
        assertEquals(Running.running(traits(80, 70), traits(80, 70)),
                Running.running(traits(80, 70), traits(80, 70), 0));
        assertEquals(Running.runOutRisk(traits(80, 70), traits(80, 70)),
                Running.runOutRisk(traits(80, 70), traits(80, 70), 0));
        // Ten points of arm undo ten points of running
        assertEquals(1, Running.running(traits(80, 70), traits(80, 70), 10), 1e-9);
        assertEquals(1, Running.runOutRisk(traits(80, 70), traits(80, 70), 10), 1e-9);
        assertEquals(0.8, Running.running(traits(70, 70), traits(70, 70), 10), 1e-9);
        assertEquals(1.2, Running.runOutRisk(traits(70, 70), traits(70, 70), 10), 1e-9);
        // Within the same limits as the running itself
        assertEquals(0.25, Running.running(traits(40, 70), traits(40, 70), 60));
        assertEquals(2, Running.runOutRisk(traits(40, 70), traits(40, 70), 60));
    }

    @Test
    void thePairsRunningIsTheAverageOfTheTwoBatters() {
        BattingAttributes usual = traits(70, 70);
        BattingAttributes quick = traits(90, 70);
        assertEquals(1.2, Running.running(usual, quick), 1e-9, "a quick partner counts for half");
        assertEquals(1.2, Running.running(quick, usual), 1e-9, "whichever end they're at");
        assertEquals(0.8, Running.runOutRisk(usual, quick), 1e-9);
        assertEquals(1, Running.running(quick, traits(50, 70)), "a slow partner cancels out a quick one");
        assertEquals(1, Running.runOutRisk(quick, traits(50, 70)));
    }

    @Test
    void powerTradesScoringBallsForBoundariesUpToALimit() {
        Approach hitter = Approach.power(traits(70, 90));
        assertEquals(1.2, hitter.boundaryFactor(), 1e-9);
        assertEquals(0.94, hitter.scoringFactor(), 1e-9);
        assertEquals(1, hitter.wicketFactor());
        assertEquals(Approach.power(traits(70, 30)), Approach.power(traits(70, 0)));
    }

    @Test
    void goodRunnersTurnSinglesIntoTwosAndThrees() {
        for (MatchType matchType : MatchType.values()) {
            int[] quick = runCounts(matchType, 1.8);
            int[] slow = runCounts(matchType, 0.4);
            assertTrue(quick[2] > slow[2] && quick[3] > slow[3] && quick[1] < slow[1], matchType.toString());
            assertEquals(quick[0], slow[0], "as many balls are scored off");
            assertEquals(quick[4] + quick[6], slow[4] + slow[6], "as many boundaries are hit");
        }
    }

    private static int[] runCounts(MatchType matchType, double running) {
        RandomGenerator random = RandomGeneratorFactory.getDefault().create(3);
        int[] counts = new int[7];
        for (int i = 0; i < 100_000; i++) {
            counts[BallOdds.of(matchType).runOdds().runs(random, 0, Approach.NEUTRAL, running)]++;
        }
        return counts;
    }

    @Test
    void nervesMakeAWicketLikelierAndNoneChangeNothing() {
        BallOdds odds = BallOdds.of(MatchType.TWENTY_OVER);
        Pressure calm = new Pressure(2, 10);
        assertEquals(odds.pressureOdds().underPressure(Approach.NEUTRAL, calm),
                odds.pressureOdds().underPressure(Approach.NEUTRAL, calm.feeling(0)));
        double usual = odds.pressureOdds().underPressure(Approach.NEUTRAL, calm).wicketFactor();
        double nervous = odds.pressureOdds().underPressure(Approach.NEUTRAL, calm.feeling(0.1)).wicketFactor();
        assertEquals(usual * 1.1, nervous, 1e-12);
    }

    private static final BattingAttributes RATED = new BattingAttributes(70, 75, 65, 70, 70, BattingHand.RIGHT);

    @Test
    void aCollapseMakesAWicketLikelierForEachQuickWicketBeyondTheFirst() {
        BallOdds odds = BallOdds.of(MatchType.FIFTY_OVER);
        Approach attack = Approach.of(BattingAggression.ATTACK, 50);
        assertSame(attack, PressureOdds.inACollapse(attack, new Pressure(0, 3, 0, 1), RATED), "one wicket is no collapse");
        Approach two = PressureOdds.inACollapse(attack, new Pressure(0, 3, 0, 2), RATED);
        assertEquals(1 + PressureOdds.COLLAPSE_WICKET_RISK, two.wicketFactor() / attack.wicketFactor(), 1e-9);
        assertEquals(attack.scoringFactor(), two.scoringFactor());
        Approach many = PressureOdds.inACollapse(attack, new Pressure(0, 3, 0, 6), RATED);
        assertEquals(1 + PressureOdds.COLLAPSE_WICKET_RISK * PressureOdds.MOST_COLLAPSE_WICKETS,
                many.wicketFactor() / attack.wicketFactor(), 1e-9, "capped");
        Approach steady = PressureOdds.inACollapse(attack, new Pressure(0, 3, 0, 2), RATED.withComposure(95));
        assertEquals(attack, steady, "the steadiest don't feel it");
    }

    @Test
    void aBatterNobodyHasRatedPlaysThroughACollapseAsBefore() {
        Approach attack = Approach.of(BattingAggression.ATTACK, 50);
        assertSame(attack, PressureOdds.inACollapse(attack, new Pressure(0, 3, 0, 3),
                new BattingAttributes(70)));
    }

    @Test
    void aBatterFarmsTheStrikeOnceSetAsTheOddsCountIt() {
        assertEquals(Temperament.BALLS_TO_GET_SET, StrikeFarming.SET_BALLS);
    }

    @Test
    void noConfidenceEitherWayLeavesTheApproachAsItWas() {
        Approach attack = Approach.of(BattingAggression.ATTACK, 50);
        assertSame(attack, Confidence.NONE.apply(attack, BatterState.NEW));
    }

    @Test
    void aBatterInFormStartsMoreSurelyAndOneOutOfItLessSo() {
        BallOdds odds = BallOdds.of(MatchType.FIFTY_OVER);
        Approach usual = Approach.NEUTRAL;
        Approach inForm = new Confidence(1, 0).apply(usual, BatterState.NEW);
        assertEquals(1 - Confidence.CONFIDENT_START, inForm.wicketFactor(), 1e-12);
        assertEquals(1 + Confidence.CONFIDENT_SCORING, inForm.scoringFactor(), 1e-12);
        Approach outOfForm = new Confidence(-0.5, 0).apply(usual, BatterState.NEW);
        assertEquals(1 + Confidence.CONFIDENT_START / 2, outOfForm.wicketFactor(), 1e-12);
        assertEquals(1 - Confidence.CONFIDENT_SCORING / 2, outOfForm.scoringFactor(), 1e-12);
    }

    @Test
    void aBattersConfidenceCountsOnlyUntilTheyAreSet() {
        BallOdds odds = BallOdds.of(MatchType.FIFTY_OVER);
        Approach set = new Confidence(-1, 0).apply(Approach.NEUTRAL, BatterState.faced(Temperament.BALLS_TO_GET_SET));
        assertEquals(1, set.wicketFactor(), 1e-12);
        assertEquals(1, set.scoringFactor(), 1e-12);
        Approach halfway = new Confidence(-1, 0).apply(Approach.NEUTRAL, BatterState.faced(Temperament.BALLS_TO_GET_SET / 2));
        assertEquals(1 + Confidence.CONFIDENT_START / 4, halfway.wicketFactor(), 1e-12);
    }

    @Test
    void aBowlerAmongTheWicketsTakesMoreOnEveryBall() {
        BallOdds odds = BallOdds.of(MatchType.TEST);
        BatterState set = BatterState.faced(Temperament.BALLS_TO_GET_SET);
        assertEquals(1 + Confidence.CONFIDENT_BOWLING,
                new Confidence(0, 1).apply(Approach.NEUTRAL, set).wicketFactor(), 1e-12);
        assertEquals(1 - Confidence.CONFIDENT_BOWLING,
                new Confidence(0.5, -1).apply(Approach.NEUTRAL, set).wicketFactor(), 1e-12);
    }

    @Test
    void confidenceIsFromMinusOneToOne() {
        assertThrows(IllegalArgumentException.class, () -> new Confidence(1.5, 0));
        assertThrows(IllegalArgumentException.class, () -> new Confidence(0, -1.1));
        assertThrows(IllegalArgumentException.class, () -> new Confidence(Double.NaN, 0));
        assertTrue(new Confidence(0, 0).none());
        assertFalse(new Confidence(0, 0.1).none());
        assertFalse(new Confidence(-0.1, 0).none());
    }
}
