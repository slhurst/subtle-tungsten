package org.merrihurst.subtletungsten.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.*;

class RainRuleTest {

    private final RainRule fifty = RainRule.of(MatchType.FIFTY_OVER);
    private final RainRule twenty = RainRule.of(MatchType.TWENTY_OVER);

    @Test
    void multiDayMatchesHaveNoRule() {
        assertThrows(IllegalArgumentException.class, () -> RainRule.of(MatchType.TEST));
        assertThrows(IllegalArgumentException.class, () -> RainRule.of(MatchType.FOUR_DAY));
    }

    @ParameterizedTest
    @EnumSource(value = MatchType.class, names = {"FIFTY_OVER", "TWENTY_OVER"})
    void aFullInningsHasAllItsResourcesAndAFinishedOneNone(MatchType type) {
        RainRule rule = RainRule.of(type);
        assertEquals(1, rule.resources(type.getMaxOvers(), 0));
        for (int wickets = 0; wickets <= 10; wickets++) {
            assertEquals(0, rule.resources(0, wickets));
        }
        assertEquals(0, rule.resources(type.getMaxOvers(), 10));
    }

    @ParameterizedTest
    @EnumSource(value = MatchType.class, names = {"FIFTY_OVER", "TWENTY_OVER"})
    void fewerOversOrMoreWicketsNeverMeanMoreResources(MatchType type) {
        for (Category category : Category.values()) {
            neverMore(type, RainRule.of(type, category));
        }
    }

    @ParameterizedTest
    @EnumSource(value = MatchType.class, names = {"FIFTY_OVER", "TWENTY_OVER"})
    void aWomensMatchHasItsOwnRule(MatchType type) {
        assertSame(RainRule.of(type), RainRule.of(type, Category.MEN));
        assertTrue(RainRule.of(type, Category.WOMEN).averageScore() < RainRule.of(type).averageScore());
        assertThrows(IllegalArgumentException.class, () -> RainRule.of(MatchType.FOUR_DAY, Category.WOMEN));
    }

    private static void neverMore(MatchType type, RainRule rule) {
        for (int overs = 0; overs <= type.getMaxOvers(); overs++) {
            for (int wickets = 0; wickets <= 10; wickets++) {
                double here = rule.resources(overs, wickets);
                assertTrue(here >= 0 && here <= 1, here + " with " + overs + " overs, " + wickets + " down");
                if (overs > 0) {
                    assertTrue(rule.resources(overs - 1, wickets) <= here,
                            "With " + overs + " overs, " + wickets + " down");
                }
                if (wickets < 10) {
                    assertTrue(rule.resources(overs, wickets + 1) <= here,
                            "With " + overs + " overs, " + wickets + " down");
                }
            }
        }
    }

    @Test
    void resourcesRejectImpossiblePositions() {
        assertThrows(IllegalArgumentException.class, () -> twenty.resources(-1, 0));
        assertThrows(IllegalArgumentException.class, () -> twenty.resources(21, 0));
        assertThrows(IllegalArgumentException.class, () -> twenty.resources(10, -1));
        assertThrows(IllegalArgumentException.class, () -> twenty.resources(10, 11));
    }

    @Test
    void aStoppageTakesTheDifferenceItMakes() {
        assertEquals(fifty.resources(30, 3) - fifty.resources(20, 3), fifty.resourcesLost(30, 20, 3));
        assertEquals(fifty.resources(30, 3), fifty.resourcesLost(30, 0, 3));
        assertEquals(0, fifty.resourcesLost(30, 30, 3));
        assertThrows(IllegalArgumentException.class, () -> fifty.resourcesLost(20, 21, 0));
    }

    @ParameterizedTest
    @EnumSource(value = MatchType.class, names = {"FIFTY_OVER", "TWENTY_OVER"})
    void withNoStoppageTheTargetIsOneMoreThanTheScore(MatchType type) {
        RainRule rule = RainRule.of(type);
        for (int score = 0; score <= 500; score++) {
            assertEquals(score + 1, rule.target(score, 1, 1));
        }
    }

    @Test
    void equalLossesLeaveTheTargetAlone() {
        // The same resources, lost in one stoppage or two, differ only by rounding
        double once = 1 - twenty.resourcesLost(18, 12, 0);
        double twice = 1 - twenty.resourcesLost(18, 15, 0) - twenty.resourcesLost(15, 12, 0);
        for (int score = 0; score <= 300; score++) {
            assertEquals(score + 1, twenty.target(score, once, twice));
            assertEquals(score + 1, twenty.target(score, twice, once));
        }
    }

    @Test
    void aSideWithLessToBatWithHasItsTargetScaledDown() {
        assertEquals(101, fifty.target(200, 1, 0.5));
        assertEquals(1, fifty.target(200, 1, 0));
    }

    @Test
    void aSideWithMoreToBatWithHasRunsAddedAtAnAverageRate() {
        int expected = (int) Math.floor(200 + fifty.averageScore() * 0.25) + 1;
        assertEquals(expected, fifty.target(200, 0.75, 1));
    }

    @Test
    void aTargetNeedsAFirstInnings() {
        assertThrows(IllegalArgumentException.class, () -> fifty.target(-1, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> fifty.target(100, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> fifty.target(100, 1, -0.1));
        assertThrows(IllegalArgumentException.class, () -> fifty.target(100, Double.NaN, 1));
    }

    @Test
    void theParScoreRisesAsResourcesAreUsed() {
        assertEquals(0, twenty.parScore(160, 1, 1, 20, 0));
        assertTrue(twenty.parScore(160, 1, 1, 10, 2) < twenty.parScore(160, 1, 1, 5, 2));
        // Losing wickets puts the par score up, as more of the innings has gone
        assertTrue(twenty.parScore(160, 1, 1, 10, 2) < twenty.parScore(160, 1, 1, 10, 6));
    }

    @Test
    void onceNoResourcesAreLeftTheParScoreIsOneShortOfTheTarget() {
        double second = 1 - twenty.resourcesLost(20, 15, 0);
        assertEquals(twenty.target(160, 1, second) - 1, twenty.parScore(160, 1, second, 0, 4));
        assertEquals(twenty.target(160, 1, second) - 1, twenty.parScore(160, 1, second, 7, 10));
    }
}
