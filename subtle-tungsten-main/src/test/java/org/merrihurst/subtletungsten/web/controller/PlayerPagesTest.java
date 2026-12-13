package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.players.Players;

import static org.junit.jupiter.api.Assertions.*;

class PlayerPagesTest {

    @Test
    void onlyAKeepersKeepingIsShown() {
        assertEquals(80, PlayerPages.keeping(Players.named("Keeper").keeper().fielding(50, 80).build()));
        assertNull(PlayerPages.keeping(Players.named("Batter").fielding(50, 80).build()),
                "everyone has a keeping rating, but only a keeper's means anything");
    }
}
