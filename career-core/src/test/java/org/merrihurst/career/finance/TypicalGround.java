package org.merrihurst.career.finance;

import java.util.List;

import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.Ground;
import org.merrihurst.career.model.Stand;

/**
 * An ordinary club's ground in each division, for the tests of the money model: how many it seats, its boxes and its
 * facilities. It's public so that a sport's tests of the money can play a season at the same ground, as it plays there.
 */
public final class TypicalGround {

    private static final int[] SEATS = {15_000, 9_000, 6_000, 4_000, 1_600};
    private static final int[] BOXES = {20, 10, 5, 2, 0};
    private static final int[] FACILITIES = {4, 3, 3, 2, 1};

    private TypicalGround() {
    }

    public static Ground of(Division division) {
        return of(division, Ground.Playing.NONE);
    }

    /**
     * @param playing how the ground plays, which the money model never looks at
     */
    public static Ground of(Division division, Ground.Playing playing) {
        int tier = division.tier();
        int each = SEATS[tier - 1] / 2;
        return new Ground(1, "Ground", List.of(new Stand("North", each), new Stand("South", each)), tier <= 2,
                FACILITIES[tier - 1], BOXES[tier - 1], playing);
    }
}
