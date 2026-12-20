package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class MarketWealthTextTest {

    @Test
    void aClubThatIsntRichIsToldNothing() {
        assertNull(MarketController.wealthText(1));
        assertNull(MarketController.wealthText(1.004));
    }

    @Test
    void aRichClubIsToldHowMuchMoreItsAsked() {
        assertEquals("Everyone knows what you have in the bank: players ask you 35% more in wages than they ask most"
                + " clubs, your own players included when they renew, and clubs ask 35% more for their players.",
                MarketController.wealthText(1.35));
    }
}
