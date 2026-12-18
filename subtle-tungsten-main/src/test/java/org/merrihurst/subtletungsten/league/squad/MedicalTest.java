package org.merrihurst.subtletungsten.league.squad;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MedicalTest {

    @Test
    void theStandardSpendingCarriesTirednessAsBefore() {
        assertEquals(1.0, Medical.loadKept(1));
        assertEquals(1 + Medical.LOAD_PER_MEDICAL_SHARE, Medical.loadKept(0), 1e-12);
        assertEquals(1 - Medical.LOAD_PER_MEDICAL_SHARE, Medical.loadKept(Medical.MOST_MEDICAL_SHARE), 1e-12);
    }

    @Test
    void spendingBeyondTwiceTheStandardBuysNothingMore() {
        assertEquals(Medical.loadKept(Medical.MOST_MEDICAL_SHARE), Medical.loadKept(5));
        assertEquals(Medical.loadKept(0), Medical.loadKept(-1));
    }

    @Test
    void aLayOffIsShortenedUpToTheFullSpending() {
        assertEquals(0, Medical.layOffSaving(0));
        assertEquals(Medical.MEDICAL_SAVING / 2, Medical.layOffSaving(Medical.FULL_MEDICAL_SPENDING / 2), 1e-12);
        assertEquals(Medical.MEDICAL_SAVING, Medical.layOffSaving(Medical.FULL_MEDICAL_SPENDING));
        assertEquals(Medical.MEDICAL_SAVING, Medical.layOffSaving(10 * Medical.FULL_MEDICAL_SPENDING));
    }
}
