package org.merrihurst.subtletungsten.model;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;

import static org.junit.jupiter.api.Assertions.*;

class MatchFormatTest {

    @Test
    void everyNamedFormatIsFoundByItsName() {
        for (MatchType type : MatchType.values()) {
            assertSame(type, MatchType.valueOf(type.name()));
            assertEquals(type.name(), type.toString());
            assertEquals(type.name(), type.getName());
        }
    }

    @Test
    void theHundredIsAHundredBallsWithTwentyToABowler() {
        assertEquals(100, MatchType.HUNDRED.maxBalls());
        assertEquals(20, MatchType.HUNDRED.maxOversPerBowler(MatchType.HUNDRED.maxOvers())
                * MatchType.HUNDRED.ballsPerOver());
        assertEquals(InningsPhase.POWERPLAY, InningsPhase.of(MatchType.HUNDRED, 20, 4));
        assertEquals(InningsPhase.MIDDLE_OVERS, InningsPhase.of(MatchType.HUNDRED, 20, 5));
    }

    @Test
    void aT10BowlerMayBowlTwoOversAndThePowerplayLastsThree() {
        assertEquals(2, MatchType.T10.maxOversPerBowler(10));
        assertEquals(3, InningsPhase.powerplayOvers(MatchType.T10, 10));
        assertEquals(60, MatchType.T10.maxBalls());
    }

    @Test
    void setOversArePlayedAtTheNearestTempoWithAPowerplayInProportion() {
        MatchType fifteen = MatchType.limitedOvers(15);
        assertEquals(MatchType.Tempo.TWENTY20, fifteen.tempo());
        assertEquals(4, fifteen.powerplayOvers());
        assertEquals("15 overs", fifteen.getLabel());
        assertEquals(fifteen, MatchType.valueOf("OVERS_15"));
        MatchType forty = MatchType.limitedOvers(40);
        assertEquals(MatchType.Tempo.ONE_DAY, forty.tempo());
        assertEquals(8, forty.powerplayOvers());
        assertEquals(20, forty.fewestOvers());
    }

    @Test
    void twentyAndFiftySetOversAreTheStandardFormats() {
        assertSame(MatchType.TWENTY_OVER, MatchType.limitedOvers(20));
        assertSame(MatchType.FIFTY_OVER, MatchType.limitedOvers(50));
    }

    @Test
    void oversOutOfRangeAndUnknownNamesAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> MatchType.limitedOvers(4));
        assertThrows(IllegalArgumentException.class, () -> MatchType.limitedOvers(51));
        assertThrows(IllegalArgumentException.class, () -> MatchType.valueOf("OVERS_20"));
        assertThrows(IllegalArgumentException.class, () -> MatchType.valueOf("OVERS_x"));
        assertThrows(IllegalArgumentException.class, () -> MatchType.valueOf("T5"));
    }

    @Test
    void aStoppageInTheHundredIsMeasuredInItsOwnOvers() {
        RainRule rule = RainRule.of(MatchType.HUNDRED);
        // Fifty balls to come are between eight and nine overs' worth of a T20's curve, as runs rather than shares
        RainRule t20 = RainRule.of(MatchType.TWENTY_OVER);
        double left = rule.resources(10, 2);
        double runs = left * rule.averageScore();
        assertTrue(runs > t20.resources(8, 2) * t20.averageScore());
        assertTrue(runs < t20.resources(9, 2) * t20.averageScore());
        assertEquals(left - rule.resources(5, 2), rule.resourcesLost(10, 5, 2), 1e-12);
    }

    @Test
    void oversOfFiveBallsAreWrittenAsSuch() {
        assertEquals("2", Scorecard.formatOvers(10, 5));
        assertEquals("2.4", Scorecard.formatOvers(14, 5));
        assertEquals("7.50", Scorecard.formatRunsPerOver(30, 20, 5));
    }

    @Test
    void theRainRuleScalesToTheInningsItRevises() {
        for (MatchType type : new MatchType[]{MatchType.T10, MatchType.HUNDRED, MatchType.limitedOvers(35)}) {
            RainRule rule = RainRule.of(type);
            assertEquals(1, rule.resources(type.maxOvers(), 0), 1e-9);
            assertTrue(rule.resources(type.maxOvers() / 2, 0) < 1);
            assertTrue(rule.averageScore() > 0);
        }
        assertTrue(RainRule.of(MatchType.T10).averageScore() < RainRule.of(MatchType.TWENTY_OVER).averageScore());
    }
}
