package org.merrihurst.subtletungsten.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PitchAttributesTest {

    @Test
    void progressOutsideTheMatchIsClamped() {
        assertEquals(PitchAttributes.FRESH, PitchAttributes.at(-1, 5));
        assertEquals(PitchAttributes.WORN, PitchAttributes.at(2, 5));
    }

    @Test
    void wearsSteadilyFromFreshToWorn() {
        assertEquals(PitchAttributes.FRESH, PitchAttributes.at(0, 5));
        assertEquals(new PitchAttributes(45, 35, 40), PitchAttributes.at(0.5, 5));
        assertEquals(PitchAttributes.WORN, PitchAttributes.at(1, 5));
    }

    @Test
    void midwayIsHalfwayThroughTheMatch() {
        assertEquals(PitchAttributes.at(0.5), PitchAttributes.MIDWAY);
        assertEquals((PitchAttributes.FRESH.spin() + PitchAttributes.WORN.spin()) / 2, PitchAttributes.MIDWAY.spin());
        assertEquals((PitchAttributes.FRESH.unevenBounce() + PitchAttributes.WORN.unevenBounce()) / 2,
                PitchAttributes.MIDWAY.unevenBounce());
        assertEquals((PitchAttributes.FRESH.seamMovement() + PitchAttributes.WORN.seamMovement()) / 2,
                PitchAttributes.MIDWAY.seamMovement());
    }

    @Test
    void seamMovementFallsThroughEachDayAndEachDayStartsLower() {
        // Five days: each falls by 50 / 3 and the night gives half of it back
        double[] starts = {70, 61.67, 53.33, 45, 36.67};
        double[] ends = {53.33, 45, 36.67, 28.33, 20};
        for (int day = 0; day < 5; day++) {
            assertEquals(Math.round(starts[day]), PitchAttributes.at(day / 5.0, 5).seamMovement(), "start of day " + day);
            assertEquals(Math.round(ends[day]), PitchAttributes.at((day + 0.999_999) / 5, 5).seamMovement(),
                    "end of day " + day);
        }
        assertEquals(PitchAttributes.WORN, PitchAttributes.at(1, 5));
    }

    @Test
    void onlySeamMovementFollowsTheDays() {
        PitchAttributes twoDays = PitchAttributes.at(0.3, 2);
        PitchAttributes fiveDays = PitchAttributes.at(0.3, 5);
        assertEquals(twoDays.unevenBounce(), fiveDays.unevenBounce());
        assertEquals(twoDays.spin(), fiveDays.spin());
    }

    @Test
    void aOneDayPitchBarelyWears() {
        assertEquals(PitchAttributes.MIDWAY, PitchAttributes.at(0.5));
        // 30% of the way from midway to fresh, and to worn: seam 45 +/- 7.5, bounce 35 -/+ 7.5 and spin 40 -/+ 4.5
        assertEquals(new PitchAttributes(53, 28, 36), PitchAttributes.at(0));
        assertEquals(new PitchAttributes(38, 43, 45), PitchAttributes.at(1));
    }

    @Test
    void seamMovementAveragesOutToMidwayWhateverTheDays() {
        for (int days = 1; days <= 5; days++) {
            int steps = 100_000;
            double total = 0;
            for (int i = 0; i < steps; i++) {
                total += PitchAttributes.at((i + 0.5) / steps, days).seamMovement();
            }
            assertEquals(PitchAttributes.MIDWAY.seamMovement(), total / steps, 0.05, days + " days");
        }
    }

    @Test
    void aMatchHasAtLeastOneDay() {
        assertThrows(IllegalArgumentException.class, () -> PitchAttributes.at(0.5, 0));
    }
}
