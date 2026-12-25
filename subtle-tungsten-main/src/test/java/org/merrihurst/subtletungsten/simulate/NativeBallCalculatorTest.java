package org.merrihurst.subtletungsten.simulate;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator;
import org.merrihurst.subtletungsten.engine.ball.BallCalculator;
import org.merrihurst.subtletungsten.engine.ball.BallWear;
import org.merrihurst.subtletungsten.engine.ball.BatterState;
import org.merrihurst.subtletungsten.engine.ball.Confidence;
import org.merrihurst.subtletungsten.engine.ball.Delivery;
import org.merrihurst.subtletungsten.engine.ball.Farming;
import org.merrihurst.subtletungsten.engine.ball.KeeperStance;
import org.merrihurst.subtletungsten.engine.ball.Landing;
import org.merrihurst.subtletungsten.engine.ball.Leadership;
import org.merrihurst.subtletungsten.engine.ball.NativeBallCalculator;
import org.merrihurst.subtletungsten.engine.ball.Pressure;
import org.merrihurst.subtletungsten.engine.ball.SetUp;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.PlayingLight;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.Wind;
import org.merrihurst.subtletungsten.model.field.FieldReading;
import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.pitch.Variation;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * The Rust port's ball calculator decides every ball as {@link AttributeBasedBallCalculator} does from the same seed.
 * Its library has to have been built ({@code cargo build --release} in {@code subtle-tungsten-native}), and the tests
 * that load it are skipped where it hasn't.
 */
class NativeBallCalculatorTest {

    private static final Path LIBRARY = Path.of("..", "subtle-tungsten-native", "target", "release",
            System.mapLibraryName("subtle_tungsten_native"));

    private static NativeBallCalculator built(long seed) {
        assumeTrue(Files.isRegularFile(LIBRARY), "The native library hasn't been built");
        return new NativeBallCalculator(LIBRARY, seed);
    }

    /**
     * Innings in detail have balls that land on a drawn pitch, to fields the captain sets, at grounds of every
     * shape, with set-ups, free hits, bouncers and the keeper up to the stumps.
     */
    @Test
    void inningsInDetailAreBallForBallTheJavaCalculators() {
        NativeEngineHarness.Sides sides = NativeEngineHarness.sides().get("rated");
        for (MatchType type : MatchType.values()) {
            assertPlaysAlike(sides, type, Category.MEN, 6);
        }
    }

    @Test
    void womensInningsInDetailAreTheJavaCalculatorsToo() {
        NativeEngineHarness.Sides sides = NativeEngineHarness.sides().get("mixed").in(Category.WOMEN);
        assertPlaysAlike(sides, MatchType.TEST, Category.WOMEN, 4);
        assertPlaysAlike(sides, MatchType.TWENTY_OVER, Category.WOMEN, 8);
    }

    private static void assertPlaysAlike(NativeEngineHarness.Sides sides, MatchType type, Category category,
                                         int seeds) {
        for (int seed = 1; seed <= seeds; seed++) {
            Innings java = InningsSimulator.detailedInnings(sides.bowling(), sides.batting(), seed, type, category,
                    new AttributeBasedBallCalculator(seed));
            Innings rust = InningsSimulator.detailedInnings(sides.bowling(), sides.batting(), seed, type, category,
                    built(seed));
            assertEquals(java.getOvers(), rust.getOvers(), type.name() + " seed " + seed);
        }
    }

    /**
     * What an innings of the simulator's never has: weather, wind, floodlights, captains, confidence, nerves, and every
     * reading of the field, state of a batter, stance of a keeper, kind of ball and kind of shot, in whatever
     * combination comes up.
     */
    @Test
    void deliveriesOfEveryKindAreDecidedAsTheJavaCalculatorDecidesThem() {
        List<Player> players = new ArrayList<>();
        for (NativeEngineHarness.Sides sides : NativeEngineHarness.sides().values()) {
            players.addAll(sides.bowling().players());
            players.addAll(sides.batting().players());
        }
        BallCalculator java = new AttributeBasedBallCalculator(99);
        BallCalculator rust = built(99);
        SplittableRandom random = new SplittableRandom(7);
        for (int i = 0; i < 200_000; i++) {
            Delivery delivery = delivery(players, random);
            assertEquals(java.calculateBall(delivery), rust.calculateBall(delivery), () -> delivery.toString());
        }
    }

    private static <T> T any(T[] values, SplittableRandom random) {
        return values[random.nextInt(values.length)];
    }

    private static Delivery delivery(List<Player> players, SplittableRandom random) {
        Player bowler = players.get(random.nextInt(players.size()));
        Player batter = players.get(random.nextInt(players.size()));
        int faced = random.nextInt(300);
        Delivery delivery = Delivery.of(bowler, batter, any(MatchType.values(), random))
                .withAggression(any(BattingAggression.values(), random))
                .withPitch(new PitchAttributes(random.nextInt(101), random.nextInt(101), random.nextInt(101)))
                .withBatterState(new BatterState(faced, random.nextInt(faced + 1), random.nextInt(230)))
                .withBallAge(random.nextInt(120))
                .withFatigue(random.nextInt(3) == 0 ? random.nextDouble() * 20 : 0)
                .withKeeping(random.nextInt(101))
                .withPressure(new Pressure(random.nextInt(12), random.nextInt(80),
                        random.nextBoolean() ? 0 : random.nextDouble() * 0.2, random.nextInt(4)))
                .withWeather(new Weather(any(Weather.Sky.values(), random), random.nextInt(4) == 0,
                        any(PlayingLight.values(), random),
                        random.nextBoolean() ? Wind.CALM : new Wind(random.nextDouble() * 40, random.nextInt(360))))
                .withPhase(any(InningsPhase.values(), random))
                .withReading(any(FieldReading.values(), random))
                .withCategory(any(Category.values(), random))
                .withArm(random.nextInt(3) == 0 ? random.nextDouble() * 30 - 15 : 0)
                .withFarming(any(Farming.values(), random))
                .withFreeHit(random.nextInt(10) == 0)
                .withKeeperStance(any(KeeperStance.values(), random));
        if (random.nextBoolean()) {
            delivery = delivery.withNonStriker(players.get(random.nextInt(players.size())));
        }
        if (random.nextInt(3) == 0) {
            delivery = delivery.withSetUp(new SetUp(any(SetUp.Kind.values(), random), random.nextDouble()));
        }
        if (random.nextInt(3) == 0) {
            delivery = delivery.withConfidence(new Confidence(random.nextDouble() * 2 - 1,
                    random.nextDouble() * 2 - 1));
        }
        if (random.nextInt(3) == 0) {
            delivery = delivery.withLeadership(new Leadership(random.nextDouble() * 6 - 3,
                    random.nextDouble() * 6 - 3));
        }
        if (random.nextBoolean()) {
            delivery = delivery.withWear(BallWear.of(delivery.matchType(), delivery.ballAge()));
        }
        if (random.nextInt(3) == 0) {
            delivery = delivery.withRoleFit(random.nextDouble() * 6 - 5);
        }
        if (random.nextBoolean()) {
            Variation.Kind kind = any(Variation.Kind.values(), random);
            Trajectory trajectory = new Trajectory(Angle.OVER_THE_WICKET, new PitchSpot(0, 6),
                    new PitchSpot(random.nextDouble() * 120 - 60, random.nextDouble() * 12),
                    random.nextDouble() * 40 - 20, random.nextDouble() * 40 - 20, any(Bounce.values(), random),
                    new Variation(kind, kind != Variation.Kind.STOCK && random.nextBoolean()));
            delivery = delivery.withLanding(new Landing.Pitched(trajectory, delivery.pitch()),
                    any(Zone.values(), random));
            // Only a ball that lands somewhere is ever played an unorthodox shot
            delivery = delivery.withShot(any(ShotKind.values(), random));
        }
        return delivery;
    }

    @Test
    void aLibraryThatIsNotThereIsRefusedAtOnce() {
        assertThrows(IllegalArgumentException.class, () -> new NativeBallCalculator(Path.of("no", "such.so"), 1));
    }
}
