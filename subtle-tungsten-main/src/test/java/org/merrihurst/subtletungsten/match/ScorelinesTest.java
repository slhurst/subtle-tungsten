package org.merrihurst.subtletungsten.match;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ScorelinesTest {

    @Test
    void aSideThatIsNotChasingIsToldItsLead() {
        assertEquals("Kent 30/2 (10 ov), trail by 10", new Scorelines("Kent", null, -40, null, 6).line(30, 2, 60));
        assertEquals("Kent 40/2 (10.1 ov), scores level", new Scorelines("Kent", null, -40, null, 6).line(40, 2, 61));
        assertEquals("Kent 45/2 (10.2 ov), lead by 5", new Scorelines("Kent", null, -40, null, 6).line(45, 2, 62));
    }

    @Test
    void aSideBattingFirstIsToldOnlyItsScore() {
        assertEquals("Kent 0/0 (0 ov)", new Scorelines("Kent", null, null, 120, 6).line(0, 0, 0));
    }

    @Test
    void aChaseWithoutAnOversLimitIsToldOnlyTheRuns() {
        assertEquals("Kent 100/4 (40 ov), need 150 runs", new Scorelines("Kent", 250, 30, null, 6).line(100, 4, 240));
    }

    @Test
    void aChaseWithNoBallsLeftIsToldOnlyTheRuns() {
        assertEquals("Kent 150/9 (20 ov), need 3 runs", new Scorelines("Kent", 153, -152, 120, 6).line(150, 9, 120));
    }

    @Test
    void eitherSideOfABallIsTheScoreBeforeAndAfterIt() {
        assertEquals(new MatchState.Scoreline("Kent 10/0 (1.5 ov), need 11 runs from 103 balls",
                "Kent 14/0 (2 ov), need 7 runs from 102 balls"),
                new Scorelines("Kent", 21, -20, 114, 6).either(10, 0, 11, 14, 0, 12));
    }
}
