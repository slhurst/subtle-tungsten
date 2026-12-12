package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class MarketWageRoomTextTest {

    @Test
    void roomIsSaidAsWhatCanBeAdded() {
        assertEquals("add £1,200 to your wage bill", MarketController.wageRoomText(1_200));
    }

    @Test
    void noRoomLeftIsNotOverBudget() {
        assertEquals("add £0 to your wage bill", MarketController.wageRoomText(0));
    }

    @Test
    void beingOverBudgetIsNotANegativeAmount() {
        String text = MarketController.wageRoomText(-16_706);
        assertFalse(text.contains("-"));
        assertEquals("add nothing to your wage bill, which is £16,706 over the board's budget", text);
    }
}
