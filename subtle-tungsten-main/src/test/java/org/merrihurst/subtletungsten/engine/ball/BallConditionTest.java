package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;

import static org.junit.jupiter.api.Assertions.*;

class BallConditionTest {

    private static String name(MatchType type, int oversBowled) {
        return BallCondition.of(type, oversBowled).name();
    }

    @Test
    void aTestBallGoesFromNewThroughSoftToReversing() {
        assertEquals("New ball", name(MatchType.TEST, 0));
        assertEquals("New ball", name(MatchType.TEST, 6));
        assertEquals("Newish ball", name(MatchType.TEST, 7));
        assertEquals("Newish ball", name(MatchType.TEST, 14));
        assertEquals("Older ball", name(MatchType.TEST, 15));
        assertEquals("Going soft", name(MatchType.TEST, 16));
        assertEquals("Soft ball", name(MatchType.TEST, 25));
        assertEquals("Soft ball", name(MatchType.TEST, 40));
        assertEquals("Starting to reverse", name(MatchType.TEST, 41));
        assertEquals("Reversing", name(MatchType.TEST, 60));
    }

    @Test
    void aReplacementBallIsDescribedAsItPlays() {
        BallCondition replaced = BallCondition.of(MatchType.TEST, 5, 0, 20);
        assertEquals("Going soft", replaced.name());
        assertTrue(replaced.detail().startsWith("5 overs old, but a replacement that plays as if 20 overs old. "),
                replaced.detail());
        assertEquals(BallCondition.of(MatchType.TEST, 5, 0), BallCondition.of(MatchType.TEST, 5, 0, 5));
    }

    @Test
    void theNamesFollowWhatTheCalculatorGivesSeamers() {
        for (int age = 0; age < MatchType.OVERS_PER_TEST_BALL; age++) {
            double medium = AttributeBasedBallCalculator.ballAgeRating(BowlingStyle.MEDIUM, age);
            double fast = AttributeBasedBallCalculator.ballAgeRating(BowlingStyle.FAST, age);
            String name = name(MatchType.TEST, age);
            assertEquals(medium > 0, name.startsWith("New"), "new while it helps, at " + age);
            assertEquals(fast > medium, name.contains("Revers") || name.contains("revers"), "reversing at " + age);
        }
    }

    @Test
    void aTestsLaterNewBallsAreNumberedAndAnnouncedInAdvance() {
        assertEquals("Second new ball", name(MatchType.TEST, 80));
        assertEquals("Third new ball", name(MatchType.TEST, 160));
        assertEquals("Another new ball", name(MatchType.TEST, 240));
        assertFalse(BallCondition.of(MatchType.TEST, 69).detail().contains("due"));
        assertTrue(BallCondition.of(MatchType.TEST, 70).detail().endsWith("New ball due in 10 overs."));
        assertTrue(BallCondition.of(MatchType.TEST, 79).detail().endsWith("New ball due in 1 over."));
    }

    @Test
    void aFiftyOverInningsUsesABallFromEachEnd() {
        assertEquals("Brand new, with one in use from each end. Helping the seamers, a little less as it ages.",
                BallCondition.of(MatchType.FIFTY_OVER, 1).detail());
        assertEquals("Newish ball", name(MatchType.FIFTY_OVER, 29));
        assertEquals("Going soft", name(MatchType.FIFTY_OVER, 49));
    }

    @Test
    void aT20BallGoesSoftByTheEnd() {
        assertEquals("1 over old. Helping the seamers, a little less as it ages.",
                BallCondition.of(MatchType.TWENTY_OVER, 1).detail());
        assertEquals("Going soft", name(MatchType.TWENTY_OVER, 19));
    }
}
