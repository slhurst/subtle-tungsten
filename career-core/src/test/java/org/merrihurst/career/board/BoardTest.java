package org.merrihurst.career.board;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.Tiers;
import org.merrihurst.career.motorsport.Careers;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BoardTest {

    @Test
    void theTargetFollowsTheWageBillInTheDivision() {
        List<SeasonTargets> targets = Board.setTargets(List.of(
                new ClubOutlook(1, Tiers.FIRST, 5_000_000, 10_000_000, 4_000_000),
                new ClubOutlook(2, Tiers.FIRST, 9_000_000, 10_000_000, -2_000_000),
                new ClubOutlook(3, Tiers.FIRST, 7_000_000, 0, 0),
                new ClubOutlook(4, Tiers.NORTH, 100_000, 100, 0),
                new ClubOutlook(5, Tiers.SECOND, 1, 1, 0),
                new ClubOutlook(6, Tiers.THIRD, 1, 1, 0)), Careers.SQUADS);
        assertTrue(targets.stream().allMatch(t -> t.raisedIn() == 0), "each season the budget can be asked about again");
        SeasonTargets richest = targets.stream().filter(t -> t.clubId() == 2).findFirst().orElseThrow();
        SeasonTargets poorest = targets.stream().filter(t -> t.clubId() == 1).findFirst().orElseThrow();
        SeasonTargets unknownIncome = targets.stream().filter(t -> t.clubId() == 3).findFirst().orElseThrow();
        assertEquals(1, richest.targetFinish());
        assertEquals(3, poorest.targetFinish());
        assertEquals(7, richest.cupRound());
        assertEquals(5, poorest.cupRound());
        assertEquals(6_500_000, richest.wageBudget());
        assertEquals(8_500_000, poorest.wageBudget());
        assertEquals(7_350_000, unknownIncome.wageBudget());
        assertTrue(targets.stream().allMatch(t -> t.wageBudget() > 0));
    }

    @Test
    void aRaisedBudgetIsTheLeastTheBoardAllowsNextSeason() {
        SeasonTargets fresh = new SeasonTargets(1, 4, 5, 1_000_000);
        SeasonTargets raised = new SeasonTargets(1, 2, 5, 1_300_000, 2);
        SeasonTargets kept = Board.keepingRaise(fresh, Optional.of(raised), 5_000_000, false);
        assertEquals(1_300_000, kept.wageBudget());
        assertEquals(4, kept.targetFinish(), "the targets are this season's");
        assertEquals(0, kept.raisedIn(), "and it can be asked again");
        assertEquals(1_200_000, Board.keepingRaise(fresh, Optional.of(raised), 400_000, false).wageBudget(),
                "no more than half the bank balance over the fresh budget");
        assertSame(fresh, Board.keepingRaise(fresh, Optional.of(raised), -100, false), "nothing if it's in debt");
        assertSame(fresh, Board.keepingRaise(fresh, Optional.of(raised), 5_000_000, true), "or embargoed");
        assertSame(fresh, Board.keepingRaise(fresh, Optional.of(new SeasonTargets(1, 2, 5, 1_300_000)), 5_000_000,
                false), "a budget that wasn't raised is worked out afresh");
        assertSame(fresh, Board.keepingRaise(fresh, Optional.of(new SeasonTargets(1, 2, 5, 900_000, 1)), 5_000_000,
                false));
        assertSame(fresh, Board.keepingRaise(fresh, Optional.empty(), 5_000_000, false));
    }

    @Test
    void theUsersBudgetIsntCutWhileTheirBooksAreForecastInCredit() {
        SeasonTargets fresh = new SeasonTargets(1, 4, 5, 1_000_000);
        SeasonTargets last = new SeasonTargets(1, 2, 5, 1_300_000);
        SeasonTargets kept = Board.notCut(fresh, Optional.of(last), 1);
        assertEquals(1_300_000, kept.wageBudget());
        assertEquals(4, kept.targetFinish(), "the targets are this season's");
        assertSame(fresh, Board.notCut(fresh, Optional.of(last), 0), "but it is when they're forecast to be broke");
        assertSame(fresh, Board.notCut(fresh, Optional.of(new SeasonTargets(1, 2, 5, 900_000)), 1),
                "and a bigger budget isn't held back");
        assertSame(fresh, Board.notCut(fresh, Optional.empty(), 1));
    }

    @Test
    void incomeTheBoardWasntToldOfRaisesTheBudgetByWhatItWouldHaveAllowed() {
        SeasonTargets raised = Board.withIncome(new SeasonTargets(1, 4, 5, 1_000_000, 1), 400_000);
        assertEquals(new SeasonTargets(1, 4, 5, 1_300_000, 1), raised);
    }

    @Test
    void confidenceFollowsResultsMoneyAndCrowds() {
        SeasonTargets targets = new SeasonTargets(1, 3, 5, 1000);
        int good = Board.review(60, targets, new ClubProgress(1, 1, 12, 10, 100, 900, 1.5));
        int bad = Board.review(60, targets, new ClubProgress(1, 12, 12, 10, -100, 2000, 0.5));
        assertTrue(good > 60);
        assertTrue(bad < 60);
        assertEquals(61, Board.review(60, targets, new ClubProgress(1, 12, 12, 0, 100, 900, 0)));
        assertEquals(100, Board.review(100, targets, new ClubProgress(1, 1, 12, 10, 100, 900, 1)));
        assertEquals(75, Board.cupReview(60, targets, 9, true));
        assertEquals(65, Board.cupReview(60, targets, 5, false));
        assertEquals(57, Board.cupReview(60, targets, 4, false));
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
        for (Division division : Tiers.PYRAMID.divisions()) {
            assertTrue(Reputation.of(division) >= Reputation.wantedBy(division));
        }
    }

    @Test
    void aManagerMeetingARealisticTargetKeepsTheBoard() {
        // Third against a target of second, a wage bill within budget and money in the bank: a bad week at most
        SeasonTargets targets = new SeasonTargets(1, 2, 5, 1_000_000);
        ClubProgress third = new ClubProgress(1, 3, 12, 20, 800_000, 900_000, 1);
        int confidence = 60;
        for (int week = 0; week < 30; week++) {
            confidence = Board.review(confidence, targets, third, 20, 1.25);
        }
        assertTrue(confidence >= SACKING_LIMIT, "confidence " + confidence);
        // Missing the target by more than the margin does cost
        ClubProgress ninth = new ClubProgress(1, 9, 12, 20, 800_000, 900_000, 1);
        assertTrue(Board.review(60, targets, ninth, 20, 1) < 60);
    }

    private static final int SACKING_LIMIT = Board.SACKING_CONFIDENCE + Board.PATIENCE_SPREAD;

    @Test
    void aNewManagerIsNotJudgedByResultsTheyHadNoHandIn() {
        SeasonTargets targets = new SeasonTargets(1, 2, 5, 1_000_000);
        ClubProgress bottom = new ClubProgress(1, 12, 12, 20, 800_000, 900_000, 1);
        assertTrue(Board.review(60, targets, bottom, 0, 1) > Board.review(60, targets, bottom, 20, 1));
    }

    @Test
    void boardsDifferInPatienceButEachIsSteady() {
        Set<Integer> limits = new HashSet<>();
        Set<Double> tempers = new HashSet<>();
        for (int club = 1; club <= 70; club++) {
            int limit = Board.sackingConfidence(club, club + 100);
            assertEquals(limit, Board.sackingConfidence(club, club + 100));
            assertTrue(Math.abs(limit - Board.SACKING_CONFIDENCE) <= Board.PATIENCE_SPREAD);
            limits.add(limit);
            double temper = Board.temper(club, club + 100);
            assertTrue(temper >= 0.75 && temper <= 1.25);
            tempers.add(temper);
        }
        assertTrue(limits.size() > 6, "limits " + limits);
        assertTrue(tempers.size() > 50);
    }
}
