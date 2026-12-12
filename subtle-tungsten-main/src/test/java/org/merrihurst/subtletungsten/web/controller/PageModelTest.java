package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PageModelTest {

    private record Shared(String title, int season) implements PageModel.Part {
    }

    private record Page(Shared shared, String club, Integer confidence, List<String> news) {
    }

    private record Clash(Shared shared, int season) {
    }

    private record Named(String club) implements PageModel.Part {
    }

    private record Twice(Named first, Named second) {
    }

    private enum NotARecord implements PageModel.Part {
        ONLY
    }

    private record Odd(NotARecord part) {
    }

    @Test
    void eachComponentIsPutUnderItsName() {
        Map<String, Object> model = PageModel.of(new Page(new Shared("Tables", 1890), "Kent", 70, List.of("Won")));
        assertEquals(Map.of("title", "Tables", "season", 1890, "club", "Kent", "confidence", 70,
                "news", List.of("Won")), model);
    }

    @Test
    void aNullComponentIsLeftOutSoASectionTreatsItAsFalse() {
        Map<String, Object> model = PageModel.of(new Page(null, "Kent", null, List.of()));
        assertFalse(model.containsKey("confidence"));
        assertFalse(model.containsKey("title"), "a missing part puts nothing");
        assertEquals("Kent", model.get("club"));
    }

    @Test
    void twoValuesForOneNameAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> PageModel.of(new Clash(new Shared("Tables", 1890), 1891)));
        assertThrows(IllegalArgumentException.class, () -> PageModel.of(new Twice(new Named("Kent"),
                new Named("Essex"))));
    }

    @Test
    void onlyARecordCanBeAPart() {
        assertThrows(IllegalArgumentException.class, () -> PageModel.of(new Odd(NotARecord.ONLY)));
    }

    @Test
    void theViewHoldsTheModel() {
        assertEquals("careerTables", PageModel.view("careerTables", new Named("Kent")).getViewName());
        assertEquals(Map.of("club", "Kent"), PageModel.view("careerTables", new Named("Kent")).getModel());
    }

    @Test
    void aPageJoinsWhatSpringHasPutInTheModel() {
        Map<String, Object> model = new java.util.HashMap<>(Map.of("careerMatch", true));
        assertEquals(Map.of("careerMatch", true, "club", "Kent"),
                PageModel.view("careerTables", new Named("Kent"), model).getModel());
        assertThrows(IllegalArgumentException.class, () -> PageModel.view("careerTables", new Named("Essex"), model));
    }
}
