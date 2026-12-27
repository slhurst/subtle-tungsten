package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.sport.StatBook;
import org.merrihurst.subtletungsten.league.cricket.CricketStatBook;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TableHeadingTest {

    private static final StatBook BOOK = CricketStatBook.INSTANCE;

    /** The headings marked as sorted, each with its direction. */
    private static Map<String, String> marked(List<TableHeading> headings) {
        return headings.stream().filter(h -> h.sorted() != null)
                .collect(Collectors.toMap(TableHeading::heading, TableHeading::sorted));
    }

    private static List<TableHeading> squad(String order) {
        return SquadController.headings(BOOK, SquadController.SquadOrder.of(order, BOOK));
    }

    private static List<TableHeading> market(String order, boolean finer) {
        return MarketController.headings(BOOK, "/career/market?q=&sort=", order, finer, true);
    }

    @Test
    void theSquadMarksOnlyTheColumnItsSortedBy() {
        assertEquals(Map.of("Ability", "descending"), marked(squad(null)));
        assertEquals(Map.of("Ability", "descending"), marked(squad("NONSENSE")));
        assertEquals(Map.of("Player", "ascending"), marked(squad("NAME")));
        assertEquals(Map.of("Age", "ascending"), marked(squad("AGE")));
        assertEquals(Map.of("Form", "descending"), marked(squad("FORM")));
        assertEquals(Map.of("Contract", "ascending"), marked(squad("CONTRACT")));
        assertEquals(Map.of("Bowl", "descending"), marked(squad("BOWLING")));
    }

    @Test
    void theMarketMarksOnlyTheColumnItsSortedBy() {
        assertEquals(Map.of("Ability", "descending"), marked(market("ABILITY", false)));
        assertEquals(Map.of("Age", "ascending"), marked(market("AGE", false)));
        assertEquals(Map.of("Pot", "descending"), marked(market("POTENTIAL", false)));
        assertEquals(Map.of("Keep", "descending"), marked(market("KEEPING", false)));
        assertEquals(Map.of("Close catching", "descending"), marked(market("CLOSE_CATCHING", true)));
    }

    @Test
    void theTitleAndTheKeySayTheSame() {
        TableHeading bat = new TableHeading("Bat", "Batting rating", "best first", "/x", null, true);
        assertEquals("Batting rating, best first", bat.title());
        assertEquals("Batting rating. Sorts best first", bat.explained());
        TableHeading age = new TableHeading("Age", null, "youngest first", "/x", null, true);
        assertEquals("Youngest first", age.title());
        assertEquals("Sorts youngest first", age.explained());
        assertEquals("Injury risk", TableHeading.words("Risk", "Injury risk").title());
        assertNull(TableHeading.words("Role", null).title());
        assertNull(TableHeading.words("Role", null).explained());
    }

    @Test
    void cricketsStyleKeySpellsOutEachAbbreviationOnce() {
        List<String> brief = BOOK.styleKey().stream().map(StatBook.Style::brief).toList();
        assertEquals(List.of("RHB", "LHB", "RF", "RFM", "RMF", "RM", "OB", "LB", "LF", "LFM", "LMF", "LM", "SLA", "LWS"),
                brief);
        assertTrue(Stream.of(new StatBook.Style("RHB", "Right-handed batter"),
                new StatBook.Style("LWS", "Left-arm wrist spin")).allMatch(BOOK.styleKey()::contains));
    }
}
