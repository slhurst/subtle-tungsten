package org.merrihurst.subtletungsten.league.cricket;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.league.NamedAthlete;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CricketerTest {

    @Test
    void aCareersPlayerIsTheCricketerTheyHold() {
        Player player = Players.named("A Batter").batting(60).build();
        LeaguePlayer held = new LeaguePlayer(1, new Cricketer(player), 25, "English", false, 70);
        assertEquals(player, Cricketer.player(held));
        assertEquals("A Batter", held.name());
    }

    @Test
    void anotherSportsPlayerIsNoCricketer() {
        LeaguePlayer driver = new LeaguePlayer(1, new NamedAthlete("A Driver"), 25, "English", false, 70);
        IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class, () -> Cricketer.player(driver));
        assertTrue(thrown.getMessage().startsWith("A Driver isn't a cricketer"), thrown.getMessage());
    }
}
