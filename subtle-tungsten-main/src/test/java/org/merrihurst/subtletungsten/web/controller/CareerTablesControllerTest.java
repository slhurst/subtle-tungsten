package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.league.cricket.CricketTable;
import com.samskivert.mustache.Mustache;
import org.junit.jupiter.api.Test;
import org.merrihurst.career.Career;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.Worlds;
import org.merrihurst.subtletungsten.league.cricket.PointsSystem;
import org.merrihurst.subtletungsten.league.cricket.PointsSystem.FormatPoints;
import org.merrihurst.career.competition.Standing;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.career.model.Division;
import org.merrihurst.subtletungsten.league.cricket.rules.Rule;
import org.merrihurst.subtletungsten.league.cricket.rules.RuleChange;
import org.merrihurst.subtletungsten.league.cricket.rules.Rulebook;
import org.merrihurst.subtletungsten.league.cricket.rules.SeasonRules;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.*;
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
    void theLeaguesRulesAndItsChangesAreListed() {
        Career founded = Worlds.founded();
        int season = founded.season();
        Career career = founded.withExtension(Rulebook.EXTENSION, Rulebook.EMPTY
                .with(new RuleChange(season - 1, Rule.DRAW_POINTS, 4, 5))
                .with(new RuleChange(season, Rule.OVERSEAS, 2, 3))
                .with(new RuleChange(season + 1, Rule.T20_ROUNDS, 11, 10)));
        List<CareerTablesController.RuleChangeView> changes = CareerTablesController.ruleChanges(career);
        assertEquals(List.of(new CareerTablesController.RuleChangeView(season,
                        "An XI may field three overseas players, not two.", true),
                new CareerTablesController.RuleChangeView(season - 1, "A drawn four-day match is worth 5 points, not 4.",
                        false)), changes, "a change for next season isn't listed until it holds");

        String page = render(Map.of("rows", List.of(), "rules", SeasonRules.of(career).describe(),
                "ruleChanges", changes));
        assertTrue(page.contains("<li>An XI may field no more than three overseas players.</li>"), page);
        assertTrue(page.contains("An XI may field three overseas players, not two. <span class=\"badge"), page);
        assertFalse(page.contains("hasn't changed a rule"), page);
        assertTrue(render(Map.of("rows", List.of(), "ruleChanges", List.of())).contains("hasn't changed a rule"));
    }

    @Test
    void onlyAClubWithPointsTakenOffShowsADeduction() {
        Career career = Worlds.founded();
        Clubs names = new Clubs(Worlds.CLUBS, career);
        CareerTablesController.Row docked = CareerTablesController.row(
                new Standing(1, 1, 2, 2, 0, 0, 0, 0, 8, 12, new CricketTable.Row(0, 0.5)), names, OptionalInt.empty(), null, List.of());
        CareerTablesController.Row clean = CareerTablesController.row(
                new Standing(2, 2, 2, 1, 1, 0, 0, 0, 4, 0, new CricketTable.Row(0, null)), names, OptionalInt.empty(), null, List.of());

        String page = render(List.of(docked, clean));

        assertTrue(page.contains("(-12)"), page);
        assertFalse(page.contains("(-0)"), page);
        assertEquals(1, page.split("Points deducted", -1).length - 1, page);
    }

    @Test
    void theSportsOwnColumnsAndTieBreaksAreItsRules() {
        Career career = Worlds.founded();
        CareerTablesController.Row row = CareerTablesController.row(
                new Standing(1, 1, 2, 2, 0, 0, 0, 0, 8, 0, new CricketTable.Row(1, 0.5)), new Clubs(Worlds.CLUBS, career),
                OptionalInt.empty(), null, List.of());
        String page = render(Map.of("rows", List.of(row), "columns", CricketTable.RULES.columns(),
                "tieBreaks", CricketTable.RULES.tieBreaks()));
        assertTrue(page.contains("<th class=\"text-end\"><abbr title=\"Four-day wins\">4d W</abbr></th>"
                + "<th class=\"text-end\"><abbr title=\"Net run rate\">NRR</abbr></th>"), page);
        assertTrue(page.contains("<td class=\"text-end\">1</td><td class=\"text-end\">+0.50</td>"), page);
        assertTrue(page.contains(">Clubs level on points are separated by wins in all formats,"), page);
    }

    @Test
    void theTopAndBottomPlacesAreMarkedAsTheDivisionsMovementHasThem() {
        assertEquals("st-up", CareerTablesController.zone(2, 12, CountyPyramid.TWO));
        assertNull(CareerTablesController.zone(3, 12, CountyPyramid.TWO));
        assertEquals("st-down", CareerTablesController.zone(11, 12, CountyPyramid.TWO));
        assertNull(CareerTablesController.zone(1, 18, CountyPyramid.ONE), "nobody goes up from the top");
        assertEquals("st-up", CareerTablesController.zone(1, 14, CountyPyramid.NATIONAL_NORTH));
        assertNull(CareerTablesController.zone(2, 14, CountyPyramid.NATIONAL_NORTH), "only the champions go up");
        assertNull(CareerTablesController.zone(14, 14, CountyPyramid.NATIONAL_NORTH), "and nobody goes down");
    }

    @Test
    void aClubsFormIsItsLastFiveLeagueResults() {
        Career career = Worlds.founded();
        assertEquals(Map.of(), CareerTablesController.form(career, CountyPyramid.TWO), "nothing is played before the season");
        CareerTablesController.Row row = CareerTablesController.row(
                new Standing(1, 1, 2, 2, 0, 0, 0, 0, 8, 0, new CricketTable.Row(0, 0.5)), new Clubs(Worlds.CLUBS, career),
                OptionalInt.empty(), "st-up", List.of(new CareerTablesController.FormView("W", "text-bg-success", "Won")));
        String page = render(List.of(row));
        assertTrue(page.contains("class=\"st-up\"") && page.contains("(Won)</span>"), page);
    }

    @Test
    void aDivisionOfManyFormatsOffersEachFormatsTable() {
        List<CareerTablesController.FormatChoice> choices = CareerTablesController.formatChoices(CountyPyramid.TWO,
                CricketFormats.ALL, CricketFormats.T20);
        assertEquals(List.of(
                new CareerTablesController.FormatChoice("All formats", "/career/tables?division=TWO", false),
                new CareerTablesController.FormatChoice("Four-day", "/career/tables?division=TWO&format=FOUR_DAY", false),
                new CareerTablesController.FormatChoice("One-day", "/career/tables?division=TWO&format=ONE_DAY", false),
                new CareerTablesController.FormatChoice("T20", "/career/tables?division=TWO&format=T20", true)),
                choices);
        assertEquals(List.of(), CareerTablesController.formatChoices(CountyPyramid.TWO, List.of(), null));
    }

    @Test
    void aDivisionWithoutTheFormatsTableShowsItsWholeTable() {
        assertEquals(CricketFormats.T20, CareerTablesController.format("T20", CricketFormats.ALL, CricketFormats.ALL));
        assertNull(CareerTablesController.format("T20", CricketFormats.ALL, List.of()));
        assertNull(CareerTablesController.format(null, CricketFormats.ALL, CricketFormats.ALL));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> CareerTablesController.format("NOPE", CricketFormats.ALL, CricketFormats.ALL));
    }

    @Test
    void aFormatsTableSaysItDecidesOnlyItsPrize() {
        String page = render(Map.of("rows", List.of(), "byFormat", true, "formats",
                CareerTablesController.formatChoices(CountyPyramid.TWO, CricketFormats.ALL, CricketFormats.T20),
                "format", "T20", "formatPrize", "£15,000"));
        assertTrue(page.contains("id=\"formats\"") && page.contains("T20 matches only"), page);
        assertTrue(page.contains("wins £15,000"), page);
        assertFalse(page.contains("id=\"zonesKey\""), "a format's table marks no places");
        assertFalse(render(List.of()).contains("id=\"formats\""), "no choice without formats to choose");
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
