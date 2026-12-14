package org.merrihurst.subtletungsten.web.controller;

import com.samskivert.mustache.Mustache;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.Worlds;
import org.merrihurst.subtletungsten.league.competition.PointsSystem;
import org.merrihurst.subtletungsten.league.competition.PointsSystem.FormatPoints;
import org.merrihurst.subtletungsten.league.competition.Standing;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    @Test
    void onlyAClubWithPointsTakenOffShowsADeduction() {
        Career career = Worlds.founded();
        Clubs names = new Clubs(Worlds.CLUBS, career);
        CareerTablesController.Row docked = CareerTablesController.row(
                new Standing(1, 1, 2, 2, 0, 0, 0, 0, 0, 8, 12, 0.5), names, OptionalInt.empty());
        CareerTablesController.Row clean = CareerTablesController.row(
                new Standing(2, 2, 2, 1, 1, 0, 0, 0, 0, 4, 0, null), names, OptionalInt.empty());

        String page = render(List.of(docked, clean));

        assertTrue(page.contains("(-12)"), page);
        assertFalse(page.contains("(-0)"), page);
        assertEquals(1, page.split("Points deducted", -1).length - 1, page);
    }

    @Test
    void thePageSaysWhenResultsAreStillComingIn() {
        assertTrue(render(Map.of("othersPending", true)).contains("Results still coming in"));
        assertFalse(render(Map.of("othersPending", false)).contains("Results still coming in"));
    }

    private static String render(List<CareerTablesController.Row> rows) {
        return render(Map.of("title", "Division One", "rows", rows));
    }

    private static String render(Map<String, Object> model) {
        Mustache.Compiler compiler = Mustache.compiler().defaultValue("")
                .withLoader(CareerTablesControllerTest::template);
        return compiler.loadTemplate("careerTables").execute(model);
    }

    private static Reader template(String name) {
        InputStream in = Objects.requireNonNull(
                CareerTablesControllerTest.class.getResourceAsStream("/templates/" + name + ".mustache"), name);
        return new InputStreamReader(in, StandardCharsets.UTF_8);
    }
}
