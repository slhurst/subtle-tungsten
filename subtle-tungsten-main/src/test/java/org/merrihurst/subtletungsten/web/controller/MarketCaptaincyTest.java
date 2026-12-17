package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.players.CaptaincyAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MarketCaptaincyTest {

    private final Player unrated = Players.named("Unrated").batting(60).build();

    @Test
    void aRatedCaptainShowsTheirRatings() {
        Player rated = unrated.withCaptaincy(new CaptaincyAttributes(70, 60));
        assertEquals("70/60", MarketController.captaincy(rated));
        assertEquals(SquadPickController.captaincyInFull(rated), MarketController.captaincyInFull(rated));
    }

    @Test
    void anUnratedPlayerShowsNoRatings() {
        assertEquals(MarketController.UNRATED_CAPTAINCY, MarketController.captaincy(unrated));
        assertEquals("Not rated", MarketController.captaincyInFull(unrated));
    }

    @Test
    void anAverageCaptainWhoseComposureIsRatedShowsTheirRatings() {
        Player steady = Players.named("Steady").batting(60).composure(70).build();
        assertEquals("50/50", MarketController.captaincy(steady));
    }
}
