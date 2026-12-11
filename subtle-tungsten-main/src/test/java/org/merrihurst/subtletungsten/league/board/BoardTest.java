package org.merrihurst.subtletungsten.league.board;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.league.Division;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BoardTest {

    @Test
    void theTargetFollowsTheWageBillInTheDivision() {
        List<SeasonTargets> targets = Board.setTargets(List.of(
                new ClubOutlook(1, Division.ONE, 5_000_000, 10_000_000, 4_000_000),
                new ClubOutlook(2, Division.ONE, 9_000_000, 10_000_000, -2_000_000),
                new ClubOutlook(3, Division.ONE, 7_000_000, 0, 0),
                new ClubOutlook(4, Division.NATIONAL_NORTH, 100_000, 100, 0),
                new ClubOutlook(5, Division.TWO, 1, 1, 0),
                new ClubOutlook(6, Division.THREE, 1, 1, 0)));
        SeasonTargets richest = targets.stream().filter(t -> t.clubId() == 2).findFirst().orElseThrow();
        SeasonTargets poorest = targets.stream().filter(t -> t.clubId() == 1).findFirst().orElseThrow();
        SeasonTargets unknownIncome = targets.stream().filter(t -> t.clubId() == 3).findFirst().orElseThrow();
        assertEquals(1, richest.targetFinish());
        assertEquals(3, poorest.targetFinish());
        assertEquals(7, richest.cupRound());
        assertEquals(5, poorest.cupRound());
        assertEquals(5_500_000, richest.wageBudget());
        assertEquals(7_500_000, poorest.wageBudget());
        assertEquals(7_350_000, unknownIncome.wageBudget());
        assertTrue(targets.stream().allMatch(t -> t.wageBudget() > 0));
    }

    @Test
    void confidenceFollowsResultsMoneyAndCrowds() {
        SeasonTargets targets = new SeasonTargets(1, 3, 5, 1000);
        int good = Board.review(60, targets, new ClubProgress(1, 1, 12, 10, 100, 900, 1.5));
        int bad = Board.review(60, targets, new ClubProgress(1, 12, 12, 10, -100, 2000, 0.5));
        assertTrue(good > 60);
        assertTrue(bad < 55);
        assertEquals(61, Board.review(60, targets, new ClubProgress(1, 12, 12, 0, 100, 900, 0)));
        assertEquals(100, Board.review(100, targets, new ClubProgress(1, 1, 12, 10, 100, 900, 1)));
        assertEquals(75, Board.cupReview(60, targets, 9, true));
        assertEquals(65, Board.cupReview(60, targets, 5, false));
        assertEquals(54, Board.cupReview(60, targets, 4, false));
    }

    @Test
    void theSeasonsEndWeighsPromotionAndRelegation() {
        SeasonTargets targets = new SeasonTargets(1, 6, 5, 1000);
        assertEquals(100, Board.seasonReview(60, targets, new SeasonOutcome(1, 1, 12, true, true, false, false, 5)));
        assertEquals(17, Board.seasonReview(60, targets, new SeasonOutcome(1, 12, 12, false, false, true, false, 5)));
    }

    @Test
    void reputationGrowsWithSuccess() {
        SeasonTargets targets = new SeasonTargets(1, 6, 5, 1000);
        assertEquals(44, Reputation.afterSeason(10, targets,
                new SeasonOutcome(1, 1, 12, true, true, false, true, 9)));
        assertEquals(36, Reputation.afterSeason(50, targets,
                new SeasonOutcome(1, 12, 12, false, false, true, false, 5)));
        assertEquals(0, Reputation.afterSacking(5));
        assertEquals(7, Reputation.afterResigning(10));
        for (Division division : Division.values()) {
            assertTrue(Reputation.of(division) >= Reputation.wantedBy(division));
        }
    }
}
