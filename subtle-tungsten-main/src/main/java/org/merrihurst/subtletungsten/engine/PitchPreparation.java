package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.Groundsperson;
import org.merrihurst.subtletungsten.model.pitch.PitchArea;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchRequest;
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
     * The chance of each type other than a balanced pitch, which most are, unless the {@link TimeOfYear} moves it.
     */
    static final double UNUSUAL = 0.15;

    /**
     * The chance that a ground produces the sort of pitch it leans towards. Otherwise its pitch is drawn like any
     * other.
     */
    static final double TRUE_TO_LEANING = 0.6;

    /**
     * The chance a request comes off: the base for a groundsperson of no skill, and what the most skilled add to it.
     */
    static final double BASE_CHANCE = 0.2;
    static final double SKILL_CHANCE = 0.6;
    /** What a groundsperson's specialism, and a ground that leans the same way, add to the chance. */
    static final double SPECIALISM_CHANCE = 0.15;
    static final double LEANING_CHANCE = 0.1;
    static final double MOST_CHANCE = 0.95;

    private PitchPreparation() {
    }

    public static PitchSurface draw(RandomGenerator random) {
        return prepare(type(random.nextDouble(), TimeOfYear.UNKNOWN), random);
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
        return draw(leaning, keeping, TimeOfYear.UNKNOWN, random);
    }

    /**
     * As {@link #draw(PitchType, Groundkeeping, RandomGenerator)}, at this time of year: a ground is truer to a leaning
     * the season helps, and the other pitches it produces are the season's. The same numbers are drawn.
     */
    public static PitchSurface draw(PitchType leaning, Groundkeeping keeping, TimeOfYear time,
                                    RandomGenerator random) {
        PitchType type = random.nextDouble() < TRUE_TO_LEANING + time.shift(leaning) ? leaning
                : type(random.nextDouble(), time);
        return prepare(type, keeping.features(type, random), random);
    }

    /**
     * Draws the pitch for a match whose home club asked for one. Whether the groundsperson gives it is drawn first:
     * the better they are, the likelier, and likelier again for their specialism and for a pitch the ground leans to
     * anyway. If not, the pitch is drawn as it would have been had nothing been asked. Asking for nothing, or having no
     * groundsperson to ask, draws exactly as {@link #draw(PitchType, RandomGenerator)}.
     *
     * @param groundsperson the home club's head groundsperson, or {@code null} if it has none
     */
    public static PitchSurface draw(PitchType leaning, PitchRequest request, Groundsperson groundsperson,
                                    RandomGenerator random) {
        return draw(leaning, request, groundsperson, Groundkeeping.STANDARD, random);
    }

    /**
     * Draws the pitch asked for, as {@link #draw(PitchType, PitchRequest, Groundsperson, RandomGenerator)} does, at a
     * ground kept as well as its club pays for. Asking for nothing draws exactly as
     * {@link #draw(PitchType, Groundkeeping, RandomGenerator)}.
     */
    public static PitchSurface draw(PitchType leaning, PitchRequest request, Groundsperson groundsperson,
                                    Groundkeeping keeping, RandomGenerator random) {
        return draw(leaning, request, groundsperson, keeping, TimeOfYear.UNKNOWN, random);
    }

    /**
     * As {@link #draw(PitchType, PitchRequest, Groundsperson, Groundkeeping, RandomGenerator)}, at this time of year.
     */
    public static PitchSurface draw(PitchType leaning, PitchRequest request, Groundsperson groundsperson,
                                    Groundkeeping keeping, TimeOfYear time, RandomGenerator random) {
        if (request.asked().isEmpty() || groundsperson == null) {
            return draw(leaning, keeping, time, random);
        }
        PitchType asked = request.asked().get();
        if (random.nextDouble() < chance(asked, leaning, groundsperson, time)) {
            return prepare(asked, keeping.features(asked, random), random);
        }
        return draw(leaning, keeping, time, random);
    }

    /**
     * @return the chance that a groundsperson prepares the type asked for at a ground of this leaning, at no time of
     * year in particular
     */
    public static double chance(PitchType asked, PitchType leaning, Groundsperson groundsperson) {
        return chance(asked, leaning, groundsperson, TimeOfYear.UNKNOWN);
    }

    /**
     * @return the chance that a groundsperson prepares the type asked for at a ground of this leaning, which is higher
     * when the time of year helps that type and lower when it's against it
     */
    public static double chance(PitchType asked, PitchType leaning, Groundsperson groundsperson, TimeOfYear time) {
        double chance = time.shift(asked) + BASE_CHANCE + SKILL_CHANCE * groundsperson.skill() / Groundsperson.MAX_SKILL;
        if (groundsperson.specialism().filter(asked::equals).isPresent()) {
            chance += SPECIALISM_CHANCE;
        }
        if (asked == leaning) {
            chance += LEANING_CHANCE;
        }
        return Math.min(MOST_CHANCE, chance);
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

    private static PitchType type(double draw, TimeOfYear time) {
        double greenSeamer = time.chance(PitchType.GREEN_SEAMER);
        double dustbowl = greenSeamer + time.chance(PitchType.DUSTBOWL);
        if (draw < greenSeamer) {
            return PitchType.GREEN_SEAMER;
        }
        if (draw < dustbowl) {
            return PitchType.DUSTBOWL;
        }
        return draw < dustbowl + time.chance(PitchType.ROAD) ? PitchType.ROAD : PitchType.BALANCED;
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
