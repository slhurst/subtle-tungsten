package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.players.Players;

import static org.junit.jupiter.api.Assertions.*;

class PlayerPagesTest {

    @Test
    void onlyAKeepersKeepingIsShown() {
        assertEquals(80, PlayerPages.keeping(Players.named("Keeper").keeper().fielding(50, 80).build()));
        assertNull(PlayerPages.keeping(Players.named("Batter").fielding(50, 80).build()),
                "everyone has a keeping rating, but only a keeper's means anything");
    }

    @Test
    void thePageSaysWhereAPlayerIsInTheirCareer() {
        assertEquals("Still developing", PlayerPages.stage(aged(20)));
        assertEquals("In their prime", PlayerPages.stage(aged(28)));
        assertEquals("Past their peak, and likely to decline", PlayerPages.stage(aged(31)));
        assertTrue(PlayerPages.stage(aged(36)).contains("may retire"));
    }

    private static LeaguePlayer aged(int age) {
        return new LeaguePlayer(1, new Cricketer(Players.named("Batter").batting(60).bowling(10).build()), age, "English", false, 60);
    }
}
