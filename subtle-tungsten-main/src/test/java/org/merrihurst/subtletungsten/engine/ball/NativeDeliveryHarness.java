package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.engine.NativeFuzz;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.PlayingLight;
import org.merrihurst.subtletungsten.model.Wind;
import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Writes what this engine makes of made-up deliveries, for the Rust port's {@code full::delivery} to check itself
 * against ({@code subtle-tungsten-native/tests/full_delivery.rs}). Run it with the directory to write to, which is
 * {@code subtle-tungsten-native/tests/golden/full}.
 */
public final class NativeDeliveryHarness {

    static final int BATCHES = 2000;
    static final int DELIVERIES = 100;

    private NativeDeliveryHarness() {
    }

    public static void main(String[] args) throws IOException {
        StringBuilder out = new StringBuilder("# For each hundred deliveries: hashes of the landing's effects, the"
                + " field's, the ground's, the rest of the factors, and the balls\n");
        for (int batch = 0; batch < BATCHES; batch++) {
            SplittableRandom random = new SplittableRandom(batch);
            List<Player> players = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                players.add(NativeFuzz.player(i, false, random));
            }
            BallCalculator calculator = new AttributeBasedBallCalculator(batch);
            NativeFuzz.Hash landings = new NativeFuzz.Hash();
            NativeFuzz.Hash fields = new NativeFuzz.Hash();
            NativeFuzz.Hash grounds = new NativeFuzz.Hash();
            NativeFuzz.Hash rest = new NativeFuzz.Hash();
            NativeFuzz.Hash balls = new NativeFuzz.Hash();
            for (int i = 0; i < DELIVERIES; i++) {
                Delivery delivery = NativeFuzz.delivery(players, random);
                landing(LandingEffect.of(delivery), landings);
                approach(FieldOdds.of(delivery), fields);
                GroundOdds ground = GroundOdds.of(delivery);
                grounds.add(ground.boundaryFactor()).add(ground.sixFactor()).add(ground.deepCatchFactor())
                        .add(ground.deepCatchFactor() == 1 ? 0 : FieldOdds.caughtInTheDeep(delivery));
                rest(delivery, rest);
                ball(calculator.calculateBall(delivery), balls);
            }
            out.append(landings).append(' ').append(fields).append(' ').append(grounds).append(' ').append(rest)
                    .append(' ').append(balls).append('\n');
        }
        Path directory = Files.createDirectories(Path.of(args[0]));
        Files.writeString(directory.resolve("delivery_batches.txt"), out);
        Files.writeString(directory.resolve("delivery_cosines.txt"), cosines());
    }

    private static void landing(LandingEffect landing, NativeFuzz.Hash hash) {
        hash.add(landing.surface().seamMovement()).add(landing.surface().unevenBounce()).add(landing.surface().spin())
                .add(landing.survivalEdge()).add(landing.scoringEdge()).add(landing.boundaryFactor())
                .add(landing.wide().ordinal()).add(landing.bowledFactor()).add(landing.lbwFactor())
                .add(landing.stumpedFactor()).add(landing.noBall() ? 1 : 0);
    }

    private static void approach(Approach approach, NativeFuzz.Hash hash) {
        hash.add(approach.wicketFactor()).add(approach.scoringFactor()).add(approach.boundaryFactor())
                .add(approach.sixFactor());
    }

    private static void rest(Delivery delivery, NativeFuzz.Hash hash) {
        BowlingAttributes bowling = delivery.bowler().bowlingAttributes();
        PlayingLight light = delivery.weather().light();
        hash.add(delivery.keepingForByes()).add(delivery.setUp().survivalEdge()).add(delivery.setUp().scoringEdge());
        approach(Approach.of(delivery.reading(), delivery.batter().battingAttributes()), hash);
        hash.add(Breeze.of(delivery.weather().wind(), delivery.ground().towards()).rating(bowling, delivery.ballAge(),
                        light))
                .add(PinkBall.rating(bowling, delivery.ballAge(), light))
                .add(delivery.wear().spinRating()).add(delivery.wear().boundaryFactor());
        VariationOdds variation = VariationOdds.of(delivery);
        hash.add(variation.survival()).add(variation.scoring());
        if (delivery.shot() != ShotKind.ORTHODOX) {
            UnorthodoxOdds unorthodox = UnorthodoxOdds.of(delivery);
            approach(unorthodox.scoring(), hash);
            hash.add(unorthodox.wickets()).add(unorthodox.bowled()).add(unorthodox.lbw()).add(unorthodox.stumped());
        }
        for (int weight : WindOdds.aimed(ShotZones.shots(null, null, 0), delivery)) {
            hash.add(weight);
        }
    }

    static void ball(BallResult ball, NativeFuzz.Hash hash) {
        hash.add(ball.runs()).add(ball.wicketType() == null ? -1 : ball.wicketType().ordinal())
                .add(ball.extra() == null ? -1 : ball.extra().ordinal()).add(ball.nonStrikerOut() ? 1 : 0);
    }

    /**
     * A wind's part along every half degree, as each bearing the engine asks about is a whole one or half way between
     * two, so whether the port's cosines are Java's can be settled for all of them.
     */
    private static String cosines() {
        StringBuilder out = new StringBuilder("# Wind.along of 1 mph towards 0 at each bearing of half a degree more,"
                + " from -900\n");
        Wind wind = new Wind(1, 0);
        for (int half = -1800; half <= 1800; half++) {
            out.append(Long.toHexString(Double.doubleToRawLongBits(wind.along(half / 2.0)))).append('\n');
        }
        return out.toString();
    }
}
