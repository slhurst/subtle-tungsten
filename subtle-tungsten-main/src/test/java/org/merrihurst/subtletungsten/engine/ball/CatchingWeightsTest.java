package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.field.Depth;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CatchingWeightsTest {

    private static final int[] SHOTS = ShotZones.shots(null, null, 0);

    @Test
    void theDeepFieldersShareIsTheirShareOfTheWeights() {
        List<Zone> aims = new ArrayList<>(List.of(Zone.values()));
        // Not aimed anywhere, too
        aims.add(null);
        boolean someInTheDeep = false;
        for (FieldPreset preset : FieldPreset.values()) {
            Field field = preset.field(InningsPhase.MIDDLE_OVERS, BowlingStyle.FAST);
            for (Zone towards : aims) {
                double[] weights = CatchingWeights.of(field.positions(), SHOTS, towards, CatchingWeights.NO_GROUND);
                double all = 0;
                double deep = 0;
                for (int i = 0; i < weights.length; i++) {
                    all += weights[i];
                    deep += field.positions().get(i).depth() == Depth.DEEP ? weights[i] : 0;
                }
                double fieldersShare = (1 - 1.0 / CatchingWeights.KEEPER_CATCHES_ONE_IN)
                        * (1 - 1.0 / CatchingWeights.CAUGHT_AND_BOWLED_ONE_IN);
                double expected = deep == 0 ? 0 : fieldersShare * deep / all;

                assertEquals(expected, CatchingWeights.inTheDeep(field, SHOTS, towards),
                        preset + " towards " + towards);
                someInTheDeep |= expected > 0;
            }
        }
        assertTrue(someInTheDeep);
    }
}
