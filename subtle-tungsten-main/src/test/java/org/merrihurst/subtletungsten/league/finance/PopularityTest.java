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

    @Test
    void aFoundedFollowingGetsWhatItsStarsAndASeasonWouldBring() {
        double settled = 50 + Popularity.SETTLING;
        assertEquals(settled + 2 * Popularity.STAR_PULL, Popularity.ORDINARY.established(2).score());
        assertEquals(settled + Popularity.MOST_STARS * Popularity.STAR_PULL, Popularity.ORDINARY.established(9).score());
        assertEquals(100, new Popularity(95).established(5).score());
    }

    @Test
    void honoursLiftAFollowingWithinBounds() {
        assertEquals(50 + Popularity.HONOUR_LIFT, Popularity.ORDINARY.honoured().score());
        assertEquals(100, new Popularity(98).honoured().score());
    }

    @Test
    void aPopularClubDrawsManyTimesAnUnlovedOneAndATypicalOneAsItAlwaysDid() {
        assertEquals(Popularity.TYPICAL_FACTOR, new Popularity(Popularity.TYPICAL).factor(), 1e-9);
        assertTrue(new Popularity(90).factor() > 2 * new Popularity(60).factor());
        assertTrue(new Popularity(100).factor() > 3 && new Popularity(0).factor() > 0.05);
    }
}
