package org.merrihurst.subtletungsten.model.players;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BattingPreferenceTest {

    @Test
    void eachPlaceInTheOrderBelongsToOneRole() {
        assertEquals(BattingRole.OPENER, BattingRole.at(1));
        assertEquals(BattingRole.OPENER, BattingRole.at(2));
        assertEquals(BattingRole.TOP_ORDER, BattingRole.at(3));
        assertEquals(BattingRole.TOP_ORDER, BattingRole.at(4));
        assertEquals(BattingRole.MIDDLE_ORDER, BattingRole.at(5));
        assertEquals(BattingRole.MIDDLE_ORDER, BattingRole.at(7));
        assertEquals(BattingRole.LOWER_ORDER, BattingRole.at(8));
        assertEquals(BattingRole.LOWER_ORDER, BattingRole.at(11));
        // A replacement for a concussed batter can bat twelfth
        assertEquals(BattingRole.LOWER_ORDER, BattingRole.at(12));
        assertThrows(IllegalArgumentException.class, () -> BattingRole.at(0));
    }

    @Test
    void rolesAreAsFarApartAsTheyAreDownTheCard() {
        assertEquals(0, BattingRole.OPENER.stepsFrom(BattingRole.OPENER));
        assertEquals(3, BattingRole.OPENER.stepsFrom(BattingRole.LOWER_ORDER));
        assertEquals(1, BattingRole.MIDDLE_ORDER.stepsFrom(BattingRole.TOP_ORDER));
    }

    @Test
    void aBatterPlaysAboveThemselvesInTheirRoleAndBelowOutOfIt() {
        BattingPreference strong = new BattingPreference(BattingRole.OPENER, BattingPreference.MOST);
        assertEquals(BattingPreference.IN_ROLE_POINTS, strong.ratingPoints(1));
        assertEquals(-BattingPreference.OUT_OF_ROLE_POINTS, strong.ratingPoints(3));
        assertEquals(-3 * BattingPreference.OUT_OF_ROLE_POINTS, strong.ratingPoints(9));
    }

    @Test
    void aWeakerPreferenceMattersLess() {
        BattingPreference mild = new BattingPreference(BattingRole.LOWER_ORDER, 20);
        BattingPreference strong = new BattingPreference(BattingRole.LOWER_ORDER, 80);
        assertEquals(4 * mild.ratingPoints(9), strong.ratingPoints(9), 1e-9);
        assertEquals(4 * mild.ratingPoints(1), strong.ratingPoints(1), 1e-9);
        assertTrue(strong.ratingPoints(1) < mild.ratingPoints(1));
    }

    @Test
    void noPreferenceMakesNoDifferenceAnywhere() {
        assertTrue(BattingPreference.NONE.none());
        for (int position = 1; position <= 11; position++) {
            assertEquals(0, BattingPreference.NONE.ratingPoints(position));
        }
        assertEquals("No preference", BattingPreference.NONE.inWords());
    }

    @Test
    void onlyAPreferenceForARoleHasAStrength() {
        assertThrows(IllegalArgumentException.class, () -> new BattingPreference(BattingRole.OPENER, 0));
        assertThrows(IllegalArgumentException.class, () -> new BattingPreference(null, 50));
        assertThrows(IllegalArgumentException.class, () -> new BattingPreference(BattingRole.OPENER, 101));
        assertThrows(IllegalArgumentException.class, () -> new BattingPreference(BattingRole.OPENER, -1));
    }

    @Test
    void aPreferenceIsDescribedByHowStrongItIs() {
        assertEquals("Mild preference for opening", new BattingPreference(BattingRole.OPENER, 10).inWords());
        assertEquals("Firm preference for batting in the middle order",
                new BattingPreference(BattingRole.MIDDLE_ORDER, 50).inWords());
        assertEquals("Strong preference for batting in the lower order",
                new BattingPreference(BattingRole.LOWER_ORDER, 90).inWords());
        assertEquals("Top order", BattingRole.TOP_ORDER.label());
    }

    @Test
    void aPlayerReadBackWithoutAPreferenceHasNone() {
        Player player = new Player("Old Save", new BattingAttributes(50), new BowlingAttributes(50), false, 0,
                FieldingAttributes.AVERAGE, CaptaincyAttributes.AVERAGE, null);
        assertSame(BattingPreference.NONE, player.preference());
        BattingPreference opener = new BattingPreference(BattingRole.OPENER, 60);
        Player prefers = player.withPreference(opener);
        assertEquals(opener, prefers.withForm(3).withFielding(FieldingAttributes.AVERAGE)
                .withCaptaincy(CaptaincyAttributes.AVERAGE).preference());
    }
}
