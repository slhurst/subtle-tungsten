package org.merrihurst.subtletungsten.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MatchTypeTest {

    @Test
    void everyInningsStartsWithANewBall() {
        for (MatchType matchType : MatchType.values()) {
            assertEquals(0, matchType.ballAge(0), matchType.name());
        }
    }

    @Test
    void testsTakeANewBallEveryEightyOvers() {
        assertEquals(79, MatchType.TEST.ballAge(79));
        assertEquals(0, MatchType.TEST.ballAge(80));
        assertEquals(5, MatchType.TEST.ballAge(165));
    }

    @Test
    void fiftyOverInningsUseABallFromEachEnd() {
        assertEquals(0, MatchType.FIFTY_OVER.ballAge(1));
        assertEquals(1, MatchType.FIFTY_OVER.ballAge(2));
        assertEquals(24, MatchType.FIFTY_OVER.ballAge(49));
    }

    @Test
    void twentyOverInningsUseOneBall() {
        assertEquals(19, MatchType.TWENTY_OVER.ballAge(19));
    }

    @Test
    void aT20AllowsOneBouncerAnOverAndTheLongerFormatsTwo() {
        assertEquals(1, MatchType.TWENTY_OVER.getBouncersPerOver());
        assertEquals(2, MatchType.FIFTY_OVER.getBouncersPerOver());
        assertEquals(2, MatchType.FOUR_DAY.getBouncersPerOver());
        assertEquals(2, MatchType.TEST.getBouncersPerOver());
    }
}
