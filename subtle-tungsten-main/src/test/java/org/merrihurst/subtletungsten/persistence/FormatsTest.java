package org.merrihurst.subtletungsten.persistence;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FormatsTest {

    private static final JsonMapper JSON = JsonMapper.builder().addModule(Formats.module(CricketFormats.ALL)).build();

    @Test
    void aFormatIsSavedByItsNameAsTheEnumWas() {
        assertEquals("\"FOUR_DAY\"", JSON.writeValueAsString(CricketFormats.FOUR_DAY));
        Map<CompetitionFormat, Integer> days = new TreeMap<>(Map.of(CricketFormats.T20, 1, CricketFormats.FOUR_DAY, 4));
        assertEquals("{\"FOUR_DAY\":4,\"T20\":1}", JSON.writeValueAsString(days));
    }

    @Test
    void aFormatReadBackIsTheSportsOwn() {
        assertSame(CricketFormats.ONE_DAY, JSON.readValue("\"ONE_DAY\"", CompetitionFormat.class));
        Map<CompetitionFormat, Integer> days = JSON.readValue("{\"T20\":1}", new TypeReference<>() {
        });
        assertSame(CricketFormats.T20, days.keySet().iterator().next());
    }

    @Test
    void aFormatTheSportDoesntHaveIsRefused() {
        assertThrows(RuntimeException.class, () -> JSON.readValue("\"RACE\"", CompetitionFormat.class));
    }
}
