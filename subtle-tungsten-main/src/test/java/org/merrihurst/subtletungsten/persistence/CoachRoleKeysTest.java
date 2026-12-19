package org.merrihurst.subtletungsten.persistence;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.Coach;
import org.merrihurst.career.model.CoachRole;
import org.merrihurst.subtletungsten.league.cricket.CricketCoaches;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CoachRoleKeysTest {

    private static final JsonMapper JSON = JsonMapper.builder()
            .addModule(CoachRoleKeys.module(CricketCoaches.ROLES)).build();

    @Test
    void aRoleIsSavedByItsKeyAsTheEnumWas() {
        assertEquals("\"BATTING\"", JSON.writeValueAsString(CricketCoaches.BATTING));
        Coach coach = new Coach(3, "Ann Nets", 44, CricketCoaches.BOWLING, 61);
        String json = JSON.writeValueAsString(coach);
        assertEquals(coach, JSON.readValue(json, Coach.class));
    }

    @Test
    void aRoleReadBackIsTheSportsOwnWordsAndAll() {
        CoachRole head = JSON.readValue("\"HEAD\"", CoachRole.class);
        assertSame(CricketCoaches.HEAD, head);
        assertEquals("Head coach", head.label());
    }

    @Test
    void aRoleTheSportDoesntHaveIsRefused() {
        assertThrows(RuntimeException.class, () -> JSON.readValue("\"ENGINEER\"", CoachRole.class));
        assertThrows(RuntimeException.class, () -> JSON.readValue("7", CoachRole.class));
    }
}
