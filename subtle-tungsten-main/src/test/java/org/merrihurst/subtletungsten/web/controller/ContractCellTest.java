package org.merrihurst.subtletungsten.web.controller;

import com.samskivert.mustache.Mustache;
import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.Contract;
import org.merrihurst.career.sport.StatBook;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The squad's and the market's wide tables say a contract briefly, with part-time marked, and a player's style in
 * brief, so that their last columns stay on a laptop's page.
 */
class ContractCellTest {

    private static final StatBook.Style STYLE = new StatBook.Style("LHB SLA", "Left-handed batter, left-arm finger spin");

    @Test
    void aContractIsItsLastSeasonAndWage() {
        assertEquals("2028, £45,200", CareerPages.contract(new Contract(1, 2, 45_200, 2028, false)));
    }

    @Test
    void theSquadMarksAPartTimeContractAndShowsEachStyle() {
        String page = render("careerSquad", Map.of("players", List.of(row("Ames", false), row("Bains", true))));
        assertTrue(page.contains("<td>2028, £45,200 <abbr title=\"Part-time\">PT</abbr></td>"), page);
        assertTrue(page.contains("<td>2028, £45,200</td>"), "a full-time contract has no mark");
        assertTrue(page.contains("<abbr title=\"Left-handed batter, left-arm finger spin\">LHB SLA</abbr>"), page);
    }

    @Test
    void theMarketMarksAPartTimeContractAndShowsEachStyle() {
        String page = render("careerMarket", Map.of("anyResults", true,
                "results", List.of(found(1, true), found(2, false))));
        assertTrue(page.contains("<th>Style</th>"), page);
        assertTrue(page.contains("<abbr title=\"Left-handed batter, left-arm finger spin\">LHB SLA</abbr>"), page);
        assertTrue(page.contains("<td>2028, £45,200 <abbr title=\"Part-time\">PT</abbr></td>"), page);
        assertTrue(page.contains("<td>2028, £45,200</td>"), "a full-time contract has no mark");
        assertFalse(page.contains("Full-time"), page);
    }

    private static SquadController.PlayerRow row(String name, boolean fullTime) {
        return new SquadController.PlayerRow(1, name, "Spin bowler", STYLE, 25, "England", false, 60, List.of(),
                "2028, £45,200", fullTime, false, false, false, "+0", "Steady", "Settled", "Fresh", "Low", "Fit", false,
                "0", List.of(), 2028);
    }

    private static MarketController.Found found(int id, boolean partTime) {
        return new MarketController.Found(id, "Player " + id, "Spin bowler", STYLE, 25, "England", false, 60,
                List.of(), 70, "Kent", false, "2028, £45,200", partTime, "£1,000", "£1,000", "£10,000", "Keen", null,
                "50/50", "Management 50, tactics 50");
    }

    private static String render(String template, Map<String, Object> model) {
        return Mustache.compiler().defaultValue("").withLoader(ContractCellTest::template).loadTemplate(template)
                .execute(model);
    }

    private static Reader template(String name) {
        InputStream in = Objects.requireNonNull(
                ContractCellTest.class.getResourceAsStream("/templates/" + name + ".mustache"), name);
        return new InputStreamReader(in, StandardCharsets.UTF_8);
    }
}
