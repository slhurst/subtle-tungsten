package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MainControllerTest {

    private static final Scorecard SCORECARD = new Scorecard("England", "South Africa", 10, 0, "2", "5.00",
            List.of(new Scorecard.Batter("AN Cook", "not out", 8, 9, 1, 0),
                    new Scorecard.Batter("AD Hales", "not out", 2, 3, 0, 0)),
            List.of(), Scorecard.Extras.NONE, List.of(), false, null);

    @Test
    void ballsFacedFollowTheRunsInBrackets() {
        assertEquals("(9)", MainController.ballsFaced(SCORECARD, "AN Cook"));
        assertEquals("(3)", MainController.ballsFaced(SCORECARD, "AD Hales"));
    }

    @Test
    void aBatterNotOnTheCardHasFacedNoBalls() {
        assertEquals("(0)", MainController.ballsFaced(SCORECARD, "JE Root"));
    }
}
