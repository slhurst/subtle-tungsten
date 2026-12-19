package org.merrihurst.subtletungsten.league.cricket.groundspeople;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.pitch.PitchRequest;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class PitchRequestsTest {

    @Test
    void aFixturesOwnRequestComesBeforeTheStandingOne() {
        PitchRequests requests = PitchRequests.NONE.withStanding(7, CricketFormats.T20, PitchType.ROAD)
                .withSingle(100, PitchType.DUSTBOWL);
        assertEquals(PitchRequest.of(PitchType.DUSTBOWL), requests.of(7, 100, CricketFormats.T20));
        assertEquals(PitchRequest.of(PitchType.ROAD), requests.of(7, 101, CricketFormats.T20));
        assertEquals(PitchRequest.AS_IT_COMES, requests.of(7, 101, CricketFormats.FOUR_DAY));
        assertEquals(PitchRequest.AS_IT_COMES, requests.of(8, 101, CricketFormats.T20));
    }

    @Test
    void askingForNothingTakesARequestAway() {
        PitchRequests requests = PitchRequests.NONE.withStanding(7, CricketFormats.T20, PitchType.ROAD)
                .withSingle(100, PitchType.DUSTBOWL);
        PitchRequests cleared = requests.withStanding(7, CricketFormats.T20, null).withSingle(100, null);
        assertNull(cleared.standing(7, CricketFormats.T20));
        assertEquals(PitchRequests.NONE, cleared);
    }

    @Test
    void aPlayedFixturesRequestIsForgotten() {
        PitchRequests requests = PitchRequests.NONE.withSingle(100, PitchType.DUSTBOWL)
                .withSingle(101, PitchType.ROAD);
        assertEquals(PitchRequests.NONE.withSingle(101, PitchType.ROAD), requests.without(Set.of(100L, 5L)));
        assertSame(requests, requests.without(Set.of(5L)));
        assertEquals(PitchRequests.NONE, new PitchRequests(null, null));
    }

    @Test
    void aSeasonsEndKeepsOnlyTheStandingRequests() {
        PitchRequests requests = PitchRequests.NONE.withStanding(1, CricketFormats.T20, PitchType.ROAD)
                .withSingle(7L, PitchType.DUSTBOWL);
        PitchRequests ended = requests.standingOnly();
        assertEquals(PitchRequest.AS_IT_COMES, ended.of(1, 7L, CricketFormats.FOUR_DAY));
        assertEquals(PitchRequest.of(PitchType.ROAD), ended.of(1, 7L, CricketFormats.T20));
        assertSame(ended, ended.standingOnly());
    }
}
