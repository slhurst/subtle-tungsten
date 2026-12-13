package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.EnumSet;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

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

    private static long count(PitchSurface surface, Class<? extends PitchFeature> kind) {
        return surface.features().stream().filter(kind::isInstance).count();
    }
}
