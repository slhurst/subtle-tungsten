package org.merrihurst.subtletungsten.league.finance;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PopularityTest {

    @Test
    void risesFasterThanItFalls() {
        double up = Popularity.ORDINARY.weekly(1, 0, 0).score() - 50;
        double down = 50 - Popularity.ORDINARY.weekly(0, 0, 0).score();
        assertTrue(up > down && down > 0);
    }

    @Test
    void cupRunsAndStarsHelp() {
        assertTrue(Popularity.ORDINARY.weekly(0.5, 3, 2).score() > 50);
    }

    @Test
    void movesWithPromotionAndRelegationWithinBounds() {
        assertEquals(60, Popularity.ORDINARY.promoted().score());
        assertEquals(46, Popularity.ORDINARY.relegated().score());
        assertEquals(100, new Popularity(95).promoted().score());
        assertEquals(0, new Popularity(1).relegated().score());
        assertThrows(IllegalArgumentException.class, () -> new Popularity(101));
        assertThrows(IllegalArgumentException.class, () -> new Popularity(Double.NaN));
    }
}
