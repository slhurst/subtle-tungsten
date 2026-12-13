package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.PitchArea;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.random.RandomGenerator;

/**
 * Draws the pitch for a match when it's made. As with {@link WeatherForecast}, the draws must never come from the
 * generator that decides each ball.
 */
public final class PitchPreparation {

    /**
     * The chance of each type other than a balanced pitch, which most are.
     */
    static final double UNUSUAL = 0.15;

    /**
     * The chance that a ground produces the sort of pitch it leans towards. Otherwise its pitch is drawn like any
     * other.
     */
    static final double TRUE_TO_LEANING = 0.6;

    private PitchPreparation() {
    }

    public static PitchSurface draw(RandomGenerator random) {
        return prepare(type(random.nextDouble()), random);
    }

    /**
     * Draws the pitch for a match at a ground that tends to produce one sort.
     */
    public static PitchSurface draw(PitchType leaning, RandomGenerator random) {
        return draw(leaning, Groundkeeping.STANDARD, random);
    }

    /**
     * Draws the pitch for a match at a ground that tends to produce one sort, kept as well as its club pays for. The
     * type is drawn as {@link #draw(PitchType, RandomGenerator)} draws it, then how many features it gets (see
     * {@link Groundkeeping#features}), then the features.
     */
    public static PitchSurface draw(PitchType leaning, Groundkeeping keeping, RandomGenerator random) {
        PitchType type = random.nextDouble() < TRUE_TO_LEANING ? leaning : type(random.nextDouble());
        return prepare(type, keeping.features(type, random), random);
    }

    private static PitchSurface prepare(PitchType type, RandomGenerator random) {
        return prepare(type, Groundkeeping.STANDARD.features(type, random), random);
    }

    private static PitchSurface prepare(PitchType type, Groundkeeping.Features counts, RandomGenerator random) {
        List<PitchFeature> features = new ArrayList<>();
        // Cracks are long and narrow; patches are shorter and wider
        add(features, counts.cracks(), PitchFeature.Crack::new, 0.5, 2, 3, 8, random);
        add(features, counts.lowPatches(), PitchFeature.LowPatch::new, 0.5, 1.5, 20, 40, random);
        add(features, counts.highSpots(), PitchFeature.HighSpot::new, 0.5, 1.5, 20, 40, random);
        return new PitchSurface(type, features);
    }

    private static PitchType type(double draw) {
        if (draw < UNUSUAL) {
            return PitchType.GREEN_SEAMER;
        }
        if (draw < 2 * UNUSUAL) {
            return PitchType.DUSTBOWL;
        }
        return draw < 3 * UNUSUAL ? PitchType.ROAD : PitchType.BALANCED;
    }

    private static void add(List<PitchFeature> features, int count, BiFunction<End, PitchArea, PitchFeature> kind,
                            double minLength, double maxLength, double minWidth, double maxWidth,
                            RandomGenerator random) {
        for (int i = 0; i < count; i++) {
            End end = random.nextBoolean() ? End.A : End.B;
            // Where balls usually pitch: from a yorker's length to just short, and not far outside the stumps
            PitchSpot centre = new PitchSpot(random.nextDouble(2, 9), random.nextDouble(-35, 35));
            features.add(kind.apply(end, new PitchArea(centre, random.nextDouble(minLength, maxLength),
                    random.nextDouble(minWidth, maxWidth))));
        }
    }
}
