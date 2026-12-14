package org.merrihurst.subtletungsten.league.board;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WageRequestTest {

    private static final SeasonTargets TARGETS = new SeasonTargets(1, 4, 5, 1_000_000);

    private static long rise(int confidence, long balance) {
        return WageRequest.ask(TARGETS, confidence, balance, false, 0).targets().wageBudget() - 1_000_000;
    }

    @Test
    void theMoreTheBoardBelievesInYouTheMoreItGivesAndItExpectsMoreBack() {
        WageRequest.Answer answer = WageRequest.ask(TARGETS, 80, 5_000_000, false, 0);
        assertTrue(answer.granted());
        assertEquals(new SeasonTargets(1, 3, 5, 1_150_000, 1), answer.targets());
        assertEquals(100_000, rise(60, 5_000_000));
        assertEquals(50_000, rise(40, 5_000_000));
        assertEquals(1, WageRequest.ask(new SeasonTargets(1, 1, 5, 1_000_000), 80, 5_000_000, false, 0).targets()
                .targetFinish(), "there's nothing above first");
    }

    @Test
    void theBankLimitsTheRise() {
        assertEquals(60_000, rise(80, 120_000));
        assertFalse(WageRequest.ask(TARGETS, 80, 30_000, false, 0).granted());
    }

    @Test
    void aBoardCanSayNo() {
        assertFalse(WageRequest.ask(TARGETS, 39, 5_000_000, false, 0).granted());
        assertFalse(WageRequest.ask(TARGETS, 80, -1, false, 0).granted());
        assertFalse(WageRequest.ask(TARGETS, 80, 5_000_000, true, 0).granted());
        WageRequest.Answer no = WageRequest.ask(TARGETS, 0, 0, false, 0);
        assertSame(TARGETS, no.targets());
        assertFalse(no.refusal().isBlank());
    }

    @Test
    void itRaisesTheBudgetOnceInEachHalfOfASeason() {
        SeasonTargets first = WageRequest.ask(TARGETS, 80, 5_000_000, false, 0).targets();
        assertFalse(WageRequest.ask(first, 80, 5_000_000, false, 11).granted());
        WageRequest.Answer second = WageRequest.ask(first, 80, 5_000_000, false, 12);
        assertTrue(second.granted());
        assertFalse(WageRequest.ask(second.targets(), 80, 5_000_000, false, 20).granted());
        assertFalse(WageRequest.ask(second.targets(), 80, 5_000_000, false, 5).granted());
    }
}
