package org.merrihurst.career.board;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.Division;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The managers' state as a save writes it, which the core leaves to the app's JSON.
 */
class ManagementStateJsonTest {

    @Test
    void theStateSurvivesJson() {
        Map<Integer, Division> clubs = new LinkedHashMap<>();
        int id = 1;
        for (Division division : CountyPyramid.PYRAMID.divisions()) {
            clubs.put(id++, division);
        }
        ManagementState started = JobMarket.withTargets(JobMarket.startAt(2000, "Sam", 1, clubs, new Random(1)),
                clubs.keySet().stream().map(club -> new SeasonTargets(club, 1, 5, 1_000_000)).toList());
        ManagementState state = JobMarket.resign(started, 3).state();
        JsonMapper mapper = JsonMapper.builder().build();
        assertEquals(state, mapper.readValue(mapper.writeValueAsString(state), ManagementState.class));
    }

    @Test
    void savesFromBeforeMatchesWereCountedReadAsSettledManagers() {
        Appointment old = JsonMapper.builder().disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES).build()
                .readValue("{\"clubId\":3,\"managerId\":9,\"confidence\":55}", Appointment.class);
        assertTrue(old.settled());
        assertEquals(55, old.confidence());
    }
}
