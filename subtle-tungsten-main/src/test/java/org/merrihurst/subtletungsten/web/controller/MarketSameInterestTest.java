package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class MarketSameInterestTest {

    private static MarketController.Found found(int id, String interest) {
        return new MarketController.Found(id, "Player " + id, "Batter", 25, "England", false, 50, 50, 20, "Right-arm",
                null, 60, "Kent", false, "2029", "£1,000", "£1,000", "£10,000", interest, null, "50/50",
                "Management 50, tactics 50; neither thrives under pressure nor wilts");
    }

    @Test
    void anInterestEveryPlayerSharesIsSaidOnce() {
        assertEquals("Unlikely", MarketController.sameInterest(List.of(found(1, "Unlikely"), found(2, "Unlikely"))));
    }

    @Test
    void interestsThatDifferKeepTheirColumn() {
        assertNull(MarketController.sameInterest(List.of(found(1, "Unlikely"), found(2, "Keen"))));
        assertNull(MarketController.sameInterest(List.of(found(1, "Unlikely"))), "one player's row says it well enough");
        assertNull(MarketController.sameInterest(List.of()));
    }
}
