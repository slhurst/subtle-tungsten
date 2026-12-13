package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.league.Groundsperson;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchRequest;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.EnumSet;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PitchPreparationTest {

    @Test
    void everyTypeIsDrawnWithItsFeatures() {
        Random random = new Random(1);
        Set<PitchType> drawn = EnumSet.noneOf(PitchType.class);
        for (int i = 0; i < 200; i++) {
            PitchSurface surface = PitchPreparation.draw(random);
            PitchType type = surface.type();
            drawn.add(type);
            assertEquals(type.cracks(), count(surface, PitchFeature.Crack.class));
            assertEquals(type.lowPatches(), count(surface, PitchFeature.LowPatch.class));
            assertEquals(type.highSpots(), count(surface, PitchFeature.HighSpot.class));
        }
        assertEquals(EnumSet.allOf(PitchType.class), drawn);
    }

    @Test
    void aStandardGroundDrawsAsBefore() {
        for (PitchType leaning : PitchType.values()) {
            for (int seed = 0; seed < 20; seed++) {
                assertEquals(PitchPreparation.draw(leaning, new Random(seed)),
                        PitchPreparation.draw(leaning, Groundkeeping.STANDARD, new Random(seed)));
            }
        }
    }

    @Test
    void aNeglectedGroundHasOneFeatureMore() {
        Random random = new Random(2);
        for (int i = 0; i < 50; i++) {
            PitchSurface surface = PitchPreparation.draw(PitchType.ROAD, Groundkeeping.of(0), random);
            PitchType type = surface.type();
            assertEquals(type.cracks() + type.lowPatches() + type.highSpots() + 1, surface.features().size());
        }
    }

    private static Groundsperson groundsperson(int skill, PitchType specialism) {
        return new Groundsperson(1, "Groundsperson", 40, skill, java.util.Optional.ofNullable(specialism), null);
    }

    @Test
    void askingForNothingOrHavingNoOneToAskDrawsAsBefore() {
        for (long seed = 0; seed < 50; seed++) {
            PitchSurface before = PitchPreparation.draw(PitchType.DUSTBOWL, new java.util.SplittableRandom(seed));
            assertEquals(before, PitchPreparation.draw(PitchType.DUSTBOWL, PitchRequest.AS_IT_COMES,
                    groundsperson(90, null), new java.util.SplittableRandom(seed)));
            assertEquals(before, PitchPreparation.draw(PitchType.DUSTBOWL, PitchRequest.of(PitchType.ROAD), null,
                    new java.util.SplittableRandom(seed)));
        }
    }

    @Test
    void aBetterGroundspersonGivesWhatsAskedForMoreOften() {
        assertEquals(PitchPreparation.BASE_CHANCE, PitchPreparation.chance(PitchType.ROAD, PitchType.BALANCED,
                groundsperson(Groundsperson.MIN_SKILL, null)), 0.01);
        double good = PitchPreparation.chance(PitchType.ROAD, PitchType.BALANCED, groundsperson(80, null));
        double specialist = PitchPreparation.chance(PitchType.ROAD, PitchType.BALANCED,
                groundsperson(80, PitchType.ROAD));
        double atHome = PitchPreparation.chance(PitchType.ROAD, PitchType.ROAD, groundsperson(80, PitchType.ROAD));
        assertTrue(good < specialist && specialist < atHome, good + " " + specialist + " " + atHome);
        assertEquals(PitchPreparation.MOST_CHANCE, PitchPreparation.chance(PitchType.ROAD, PitchType.ROAD,
                groundsperson(Groundsperson.MAX_SKILL, PitchType.ROAD)));

        Random random = new Random(3);
        int roads = 0;
        int tries = 2_000;
        for (int i = 0; i < tries; i++) {
            if (PitchPreparation.draw(PitchType.BALANCED, PitchRequest.of(PitchType.ROAD), groundsperson(80, null),
                    random).type() == PitchType.ROAD) {
                roads++;
            }
        }
        // Given as asked, or a road by chance anyway when it isn't
        double expected = good + (1 - good) * (1 - PitchPreparation.TRUE_TO_LEANING) * PitchPreparation.UNUSUAL;
        assertEquals(expected, (double) roads / tries, 0.03);
    }

    private static long count(PitchSurface surface, Class<? extends PitchFeature> kind) {
        return surface.features().stream().filter(kind::isInstance).count();
    }
}
