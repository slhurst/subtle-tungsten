package org.merrihurst.subtletungsten.league.market;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.Role;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import static org.junit.jupiter.api.Assertions.*;

class AcclaimTest {

    @Test
    void awardsRaiseWhatAPlayerIsWorthAndAsks() {
        LeaguePlayer player = MarketWorld.player(1, Role.BATTER, 70, 27, false);
        LeaguePlayer acclaimed = player.withAcclaim(10);
        assertTrue(PlayerValuation.value(acclaimed, CountyPyramid.ONE, 70, 2)
                > PlayerValuation.value(player, CountyPyramid.ONE, 70, 2));
        assertTrue(PlayerValuation.wage(acclaimed, CountyPyramid.ONE, 70) > PlayerValuation.wage(player, CountyPyramid.ONE, 70));
    }

    @Test
    void acclaimIsCapped() {
        assertEquals(LeaguePlayer.MOST_ACCLAIM,
                MarketWorld.player(1, Role.BATTER, 70, 27, false).withAcclaim(99).acclaim());
    }
}
