package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.competition.PointsSystem;
import org.merrihurst.subtletungsten.league.competition.PointsSystem.FormatPoints;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CareerTablesControllerTest {

    @Test
    void scoringSystemShowsThePointsTheTablesUse() {
        PointsSystem points = new PointsSystem(new FormatPoints(16, 8, 5, 3), new FormatPoints(4, 2, 0, 1),
                new FormatPoints(2, 1, 0, 1));
        assertEquals(List.of(new CareerTablesController.Scoring("four day", 16, 8, true, 5, 3),
                        new CareerTablesController.Scoring("one day", 4, 2, false, 0, 1),
                        new CareerTablesController.Scoring("t20", 2, 1, false, 0, 1)),
                CareerTablesController.scoring(points));
    }
}
