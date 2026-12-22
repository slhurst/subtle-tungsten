package org.merrihurst.subtletungsten.model.players;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BowlingDetailTest {

    private static final BowlingDetail EVERYTHING = new BowlingDetail(10, -10, 8, 6, -6, 12);

    private static final BowlingAttributes SEAMER = new BowlingAttributes(60, BowlingArm.RIGHT,
            BowlingStyle.FAST_MEDIUM, 82, 64, 70);

    private static final BowlingAttributes SPINNER = new BowlingAttributes(60, BowlingArm.LEFT,
            BowlingStyle.FINGER_SPIN, 52, 64, 70);

    @Test
    void aBowlerWithNoDetailHasEachAtItsHeadline() {
        assertEquals(BowlingDetail.NEUTRAL, SEAMER.detail());
        assertEquals(70, SEAMER.swing());
        assertEquals(70, SEAMER.seam());
        assertEquals(60, SEAMER.bounce());
        assertEquals(60, SEAMER.flight());
        assertEquals(60, SEAMER.variation());
        assertEquals(60, SEAMER.composure());
    }

    @Test
    void aSeamerHasSwingSeamAndBounceButNoFlightOrVariation() {
        BowlingAttributes detailed = SEAMER.withDetail(EVERYTHING);

        assertEquals(80, detailed.swing());
        assertEquals(60, detailed.seam());
        assertEquals(68, detailed.bounce());
        assertEquals(60, detailed.flight());
        assertEquals(60, detailed.variation());
        assertEquals(72, detailed.composure());
    }

    @Test
    void aSpinnerHasFlightAndVariationButNoSwingSeamOrBounce() {
        BowlingAttributes detailed = SPINNER.withDetail(EVERYTHING);

        assertEquals(70, detailed.swing());
        assertEquals(70, detailed.seam());
        assertEquals(60, detailed.bounce());
        assertEquals(66, detailed.flight());
        assertEquals(54, detailed.variation());
        assertEquals(72, detailed.composure());
    }

    @Test
    void ratingsStayBetweenNoneAndAHundred() {
        BowlingAttributes best = new BowlingAttributes(95, BowlingArm.RIGHT, BowlingStyle.FAST, 90, 95, 95)
                .withDetail(new BowlingDetail(20, -100, 20, 0, 0, 20));

        assertEquals(100, best.swing());
        assertEquals(0, best.seam());
        assertEquals(100, best.composure());
    }

    @Test
    void theDetailIsKeptThroughOtherChanges() {
        BowlingAttributes detailed = SEAMER.withDetail(EVERYTHING);

        assertEquals(EVERYTHING, detailed.withStaminaAndDeath(40, 50).detail());
        assertEquals(EVERYTHING, detailed.atWomensSpeed().detail());
        assertEquals(EVERYTHING.swing(), detailed.atWomensSpeed().swing() - detailed.movement());
    }

    @Test
    void noDetailIsNone() {
        assertEquals(BowlingDetail.NEUTRAL, new BowlingAttributes(60, BowlingArm.RIGHT, BowlingStyle.MEDIUM, 70, 60,
                60, 60, 60, null).detail());
    }

    @Test
    void aGapIsNoWiderThanTheScale() {
        assertThrows(IllegalArgumentException.class, () -> new BowlingDetail(101, 0, 0, 0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new BowlingDetail(0, 0, 0, 0, 0, -101));
    }
}
