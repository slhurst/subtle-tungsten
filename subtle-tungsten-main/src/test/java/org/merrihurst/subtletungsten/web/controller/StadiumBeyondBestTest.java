package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.finance.BuildingProject;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StadiumBeyondBestTest {

    @Test
    void aPavilionBelowTheGradedBestIsToldNothing() {
        assertNull(CareerStadiumController.beyondBest(BuildingProject.BEST_FACILITIES - 1));
    }

    @Test
    void aPavilionAtTheGradedBestIsToldWhatTheNextStandardCostsAndDoes() {
        String text = CareerStadiumController.beyondBest(BuildingProject.BEST_FACILITIES);
        assertTrue(text.contains("£6,000,000 and £300,000 a year more to keep up"), text);
        assertTrue(text.contains("half as much"), text);
    }
}
