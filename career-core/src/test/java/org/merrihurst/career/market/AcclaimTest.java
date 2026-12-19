package org.merrihurst.career.market;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.model.Tiers;
import org.merrihurst.career.motorsport.Careers;

import static org.junit.jupiter.api.Assertions.*;

class AcclaimTest {

    @Test
    void awardsRaiseWhatAPlayerIsWorthAndAsks() {
        LeaguePlayer player = Careers.driver(1, 70, 27);
        LeaguePlayer acclaimed = player.withAcclaim(10);
        assertTrue(PlayerValuation.value(acclaimed, Tiers.FIRST, 70, 2)
                > PlayerValuation.value(player, Tiers.FIRST, 70, 2));
        assertTrue(PlayerValuation.wage(acclaimed, Tiers.FIRST, 70) > PlayerValuation.wage(player, Tiers.FIRST, 70));
    }

    @Test
    void acclaimIsCapped() {
        assertEquals(LeaguePlayer.MOST_ACCLAIM,
                Careers.driver(1, 70, 27).withAcclaim(99).acclaim());
    }
}
