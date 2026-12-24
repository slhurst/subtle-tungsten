package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.ball.SetUp;
import org.merrihurst.subtletungsten.engine.mind.RecentBalls;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.engine.ball.FieldEffect;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.pitch.Variation;
import org.merrihurst.subtletungsten.model.pitch.Variation.Kind;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingDetail;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.List;
import java.util.Random;
import java.util.random.RandomGenerator;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Bowlers' variations: who bowls them and when, whether they're picked, and what they do off the pitch.
 */
class VariationsTest {

    private static final Player BATTER = Players.named("Batter").batting(75).build();
    private static final Player SEAMER = bowler(BowlingStyle.FAST_MEDIUM);
    private static final Player OFF_SPINNER = bowler(BowlingStyle.FINGER_SPIN);
    private static final Player LEG_SPINNER = bowler(BowlingStyle.WRIST_SPIN);

    private static Player bowler(BowlingStyle style) {
        return Players.named("Bowler").bowling(75, BowlingArm.RIGHT, style).accuracy(74).movement(76).build();
    }

    private static BowlingSituation situation(Player bowler, MatchType.Tempo tempo, InningsPhase phase, double whim) {
        return BowlingSituation.of(bowler, BATTER).withPhase(phase)
                .withVariety(new Variety(tempo, RecentBalls.NONE, whim));
    }

    private static RecentBalls lately(Kind kind, int times) {
        RecentBalls recent = RecentBalls.NONE;
        for (int i = 0; i < times; i++) {
            recent = recent.after(kind);
        }
        return recent;
    }

    @Test
    void whatABowlerCanBowlGoesByTheirStyle() {
        assertEquals(List.of(Kind.GOOGLY, Kind.TOP_SPINNER), Variation.repertoire(LEG_SPINNER.bowlingAttributes()));
        assertEquals(List.of(Kind.ARM_BALL), Variation.repertoire(OFF_SPINNER.bowlingAttributes()));
        assertEquals(List.of(Kind.SLOWER_BALL, Kind.CUTTER), Variation.repertoire(SEAMER.bowlingAttributes()));
    }

    @Test
    void aPartTimerHasOnlyAStockBallAndDrawsNothing() {
        Player partTimer = Players.named("Part-timer").bowling(40, BowlingArm.RIGHT, BowlingStyle.WRIST_SPIN).build();
        RandomGenerator undrawn = () -> {
            throw new AssertionError("Nothing should be drawn");
        };

        assertEquals(List.of(), Variation.repertoire(partTimer.bowlingAttributes()));
        assertEquals(1, Variations.seeded(undrawn).whim(partTimer));
        assertEquals(1, Variations.never().whim(LEG_SPINNER));
        assertEquals(Kind.STOCK, TargetChooser.choose(situation(partTimer, MatchType.Tempo.TWENTY20,
                InningsPhase.MIDDLE_OVERS, 0)).variation());
    }

    @Test
    void theWhimDecidesWhichBallIsBowledWhereTheStockBallWouldHaveBeen() {
        BowlingSituation keen = situation(LEG_SPINNER, MatchType.Tempo.TWENTY20, InningsPhase.MIDDLE_OVERS, 0);
        BowlingPlan stock = TargetChooser.choose(keen.withVariety(Variety.NONE));
        double googlies = VariationChooser.share(Kind.GOOGLY, keen);

        assertEquals(stock.withVariation(Kind.GOOGLY), TargetChooser.choose(keen));
        assertEquals(Kind.TOP_SPINNER, TargetChooser.choose(situation(LEG_SPINNER, MatchType.Tempo.TWENTY20,
                InningsPhase.MIDDLE_OVERS, googlies)).variation());
        assertEquals(Kind.STOCK, TargetChooser.choose(situation(LEG_SPINNER, MatchType.Tempo.TWENTY20,
                InningsPhase.MIDDLE_OVERS, 0.9)).variation());
        assertSame(stock, stock.withVariation(Kind.STOCK));
    }

    @Test
    void slowerBallsAreForTheDeathOfAShortMatch() {
        double test = VariationChooser.share(Kind.SLOWER_BALL,
                situation(SEAMER, MatchType.Tempo.LONG, InningsPhase.NONE, 0));
        double middle = VariationChooser.share(Kind.SLOWER_BALL,
                situation(SEAMER, MatchType.Tempo.TWENTY20, InningsPhase.MIDDLE_OVERS, 0));
        double death = VariationChooser.share(Kind.SLOWER_BALL,
                situation(SEAMER, MatchType.Tempo.TWENTY20, InningsPhase.DEATH_OVERS, 0));

        assertTrue(test < 0.02, test + " in a Test");
        assertTrue(middle > test && death > middle && death > 0.25, middle + ", then " + death);
    }

    @Test
    void anOldBallBringsOutTheCuttersInATest() {
        BowlingSituation hard = situation(SEAMER, MatchType.Tempo.LONG, InningsPhase.NONE, 0);

        assertTrue(VariationChooser.share(Kind.CUTTER, hard.withBallAge(50))
                > VariationChooser.share(Kind.CUTTER, hard.withBallAge(5)));
    }

    @Test
    void aBowlerHoldsBackWhatTheyveBowledLately() {
        BowlingSituation fresh = situation(OFF_SPINNER, MatchType.Tempo.TWENTY20, InningsPhase.MIDDLE_OVERS, 0);
        BowlingSituation used = fresh.withVariety(fresh.variety().withRecent(lately(Kind.ARM_BALL, 3)));
        BowlingSituation wornOut = fresh.withVariety(fresh.variety().withRecent(lately(Kind.ARM_BALL, 12)));
        double usual = VariationChooser.share(Kind.ARM_BALL, fresh);

        assertEquals(usual * (1 - 3 * VariationChooser.HELD_BACK), VariationChooser.share(Kind.ARM_BALL, used), 1e-9);
        assertEquals(usual * VariationChooser.LEAST_HELD_BACK, VariationChooser.share(Kind.ARM_BALL, wornOut), 1e-9);
    }

    @Test
    void theGooglyIsForTheBatterTheLegBreakTurnsInTo() {
        Player leftHander = Players.named("Left").batting(75, BattingHand.LEFT).build();
        BowlingSituation right = situation(LEG_SPINNER, MatchType.Tempo.LONG, InningsPhase.NONE, 0);
        BowlingSituation left = BowlingSituation.of(LEG_SPINNER, leftHander).withVariety(right.variety());

        assertTrue(VariationChooser.share(Kind.GOOGLY, left) > VariationChooser.share(Kind.GOOGLY, right));
    }

    @Test
    void theTailGetsFewerAndABetterExponentBowlsMore() {
        Player tailEnder = Players.named("Tail").batting(20).build();
        BowlingSituation usual = situation(SEAMER, MatchType.Tempo.TWENTY20, InningsPhase.DEATH_OVERS, 0);
        Player deathBowler = Players.named("Death").bowling(75, BowlingArm.RIGHT, BowlingStyle.FAST_MEDIUM)
                .accuracy(74).movement(76).death(95).build();

        assertTrue(VariationChooser.share(Kind.SLOWER_BALL, BowlingSituation.of(SEAMER, tailEnder)
                .withPhase(usual.phase()).withVariety(usual.variety()))
                < VariationChooser.share(Kind.SLOWER_BALL, usual));
        assertTrue(VariationChooser.share(Kind.SLOWER_BALL,
                situation(deathBowler, MatchType.Tempo.TWENTY20, InningsPhase.DEATH_OVERS, 0))
                > VariationChooser.share(Kind.SLOWER_BALL, usual));
    }

    @Test
    void aBouncerIsNeverASlowerBall() {
        Field trap = FieldPreset.SHORT_BALL_TRAP.field(InningsPhase.NONE, BowlingStyle.FAST);
        BowlingPlan plan = TargetChooser.choose(situation(bowler(BowlingStyle.FAST), MatchType.Tempo.LONG,
                InningsPhase.NONE, 0).withField(FieldEffect.of(trap)));

        assertEquals(Kind.STOCK, plan.variation());
    }

    @Test
    void theBallASetUpHasSetUpIsBowledAsItWasPlanned() {
        BowlingSituation situation = situation(OFF_SPINNER, MatchType.Tempo.LONG, InningsPhase.NONE, 0);
        BowlingPlan first = TargetChooser.choose(situation);
        BowlingPlan sprung = TargetChooser.choose(situation.withAimedAt(List.of(first.target(), first.target())));

        assertEquals(Kind.ARM_BALL, first.variation());
        assertEquals(SetUp.Kind.STRAIGHT_ON, sprung.setUp());
        assertEquals(Kind.STOCK, sprung.variation());
    }

    private static double chance(int ability, int faced, int variation, RecentBalls recent) {
        BowlingAttributes bowling = OFF_SPINNER.bowlingAttributes()
                .withDetail(new BowlingDetail(0, 0, 0, 0, variation, 0));
        return VariationReader.chance(Kind.ARM_BALL, new BattingAttributes(ability), faced, bowling, recent);
    }

    @Test
    void whoPicksItDependsOnTheBatterTheBowlerAndHowOftenItsBeenBowled() {
        double even = chance(75, 0, 0, RecentBalls.NONE);

        assertEquals(VariationReader.BASE_CHANCE, even, 1e-9);
        assertTrue(chance(90, 0, 0, RecentBalls.NONE) > even, "a better batter");
        assertTrue(chance(75, 0, 15, RecentBalls.NONE) < even, "a bowler who hides it");
        assertEquals(even + VariationReader.SET, chance(75, 100, 0, RecentBalls.NONE), 1e-9);
        assertEquals(even + 2 * VariationReader.PER_RECENT, chance(75, 0, 0, lately(Kind.ARM_BALL, 2)), 1e-9);
        assertEquals(even, chance(75, 0, 0, lately(Kind.GOOGLY, 2)), 1e-9, "another ball gives nothing away");
        assertEquals(1 - VariationReader.LEAST_CHANCE, chance(100, 100, -60, lately(Kind.ARM_BALL, 12)), 1e-9);
        assertEquals(VariationReader.LEAST_CHANCE, chance(5, 0, 25, RecentBalls.NONE), 1e-9);
    }

    @Test
    void itsPickedAsOftenAsTheChanceSays() {
        Variations variations = Variations.seeded(new Random(1));
        long picked = IntStream.range(0, 20_000).filter(_ -> variations.faced(Kind.GOOGLY, 0.3).picked()).count();

        assertEquals(0.3, picked / 20_000.0, 0.015);
        assertSame(Variation.STOCK, variations.faced(Kind.STOCK, 1));
        assertSame(Variation.STOCK, Variations.never().faced(Kind.GOOGLY, 1));
        assertThrows(IllegalArgumentException.class,
                () -> VariationChooser.skill(Kind.STOCK, SEAMER.bowlingAttributes()));
        assertThrows(IllegalArgumentException.class, () -> new Variation(Kind.STOCK, true));
    }

    @Test
    void theSameSeedGivesTheSameWhims() {
        assertEquals(Variations.forMatch(7).whim(SEAMER), Variations.forMatch(7).whim(SEAMER));
    }

    @Test
    void onlyTheLastTwoOversAreRemembered() {
        RecentBalls recent = lately(Kind.CUTTER, 1);
        for (int i = 0; i < RecentBalls.REMEMBERED - 1; i++) {
            recent = recent.after(Kind.STOCK);
        }
        assertEquals(1, recent.count(Kind.CUTTER));
        assertEquals(RecentBalls.NONE, recent.after(new BallResult(0, false, BATTER, null)));
    }

    private static double[] movement(Player bowler, Kind kind) {
        Delivering delivering = Delivering.seeded(new Random(1));
        BowlingSituation situation = BowlingSituation.of(bowler, BATTER).withBallAge(0);
        BowlingPlan plan = new BowlingPlan(Angle.OVER_THE_WICKET, TargetChooser.choose(situation).target())
                .withVariation(kind);
        List<Trajectory> balls = IntStream.range(0, 4000)
                .mapToObj(_ -> delivering.bowl(situation, plan, _ -> PitchAttributes.MIDWAY)).toList();
        return new double[]{balls.stream().mapToDouble(Trajectory::deviationCm).average().orElseThrow(),
                balls.stream().mapToDouble(t -> Math.abs(t.swingCm())).average().orElseThrow()};
    }

    @Test
    void eachMovesInItsOwnWay() {
        double legBreak = movement(LEG_SPINNER, Kind.STOCK)[0];
        assertEquals(legBreak * Delivering.GOOGLY_TURN, movement(LEG_SPINNER, Kind.GOOGLY)[0], 1e-6);
        assertEquals(legBreak * Delivering.STRAIGHT_ON_TURN, movement(LEG_SPINNER, Kind.TOP_SPINNER)[0], 1e-6);
        double offBreak = movement(OFF_SPINNER, Kind.STOCK)[0];
        assertEquals(offBreak * Delivering.STRAIGHT_ON_TURN, movement(OFF_SPINNER, Kind.ARM_BALL)[0], 1e-6);

        double[] stock = movement(SEAMER, Kind.STOCK);
        double[] cutter = movement(SEAMER, Kind.CUTTER);
        assertEquals(0, stock[0], 0.5, "either way");
        assertTrue(cutter[0] > 2, "an off-cutter goes to a right-armer's right, not " + cutter[0]);
        assertTrue(movement(SEAMER, Kind.SLOWER_BALL)[1] < stock[1], "a slower ball swings less");
    }
}
