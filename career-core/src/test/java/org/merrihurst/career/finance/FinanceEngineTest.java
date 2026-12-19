package org.merrihurst.career.finance;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Contract;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.Ground;
import org.merrihurst.career.model.Tiers;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FinanceEngineTest {

    /** A day's match, which draws a crowd, eats and buys as the money model's tables have it. */
    private static final CompetitionFormat MATCH = new CompetitionFormat("MATCH", 0, false);
    private static final Ground GROUND = TypicalGround.of(Tiers.FOURTH);

    private static WeekAccounts week(int week) {
        return WeekAccounts.of(1900, week, Tiers.FOURTH, GROUND);
    }

    @Test
    void aYearOfWeeklyPartsAddsUpExactly() {
        ClubFinances finances = ClubFinances.opening(1, 10_000_000);
        List<Contract> contracts = List.of(new Contract(1, 1, 100_001, 1900, true),
                new Contract(2, 2, 999_999, 1900, true));
        for (int w = 1; w <= Ledger.WEEKS; w++) {
            finances = FinanceEngine.settle(finances, week(w).withContracts(contracts)).finances();
        }
        assertEquals(-100_001, finances.ledger().total(1900, LedgerCategory.WAGES));
        assertEquals(-90_000, finances.ledger().total(1900, LedgerCategory.COACHING));
        assertEquals(TierEconomics.of(Tiers.FOURTH).centralMoney(), finances.ledger().total(1900, LedgerCategory.CENTRAL));
        assertEquals(35_000, finances.ledger().total(1900, LedgerCategory.GROUNDS_GRANT));
        assertEquals(-35_000, finances.ledger().total(1900, LedgerCategory.GROUND_STAFF));
        assertEquals(-FinanceEngine.upkeep(GROUND), finances.ledger().total(1900, LedgerCategory.UPKEEP));
        long sum = finances.ledger().entries().stream().mapToLong(LedgerEntry::amount).sum();
        assertEquals(10_000_000 + sum, finances.balance());
    }

    @Test
    void groundstaffBeyondTheStandardCostTheClubTheDifference() {
        StaffBudget more = StaffBudget.standard(Tiers.FOURTH).withGroundStaff(60_000);
        ClubFinances standard = ClubFinances.opening(1, 0);
        ClubFinances generous = ClubFinances.opening(1, 0);
        for (int w = 1; w <= Ledger.WEEKS; w++) {
            standard = FinanceEngine.settle(standard, week(w)).finances();
            generous = FinanceEngine.settle(generous, week(w).withStaff(more)).finances();
        }
        assertEquals(-25_000, generous.balance() - standard.balance());
    }

    @Test
    void homeDaysBringGateConcessionsAndHospitality() {
        ClubFinances after = FinanceEngine.settle(ClubFinances.opening(1, 0), week(1)
                .withDays(List.of(new HostedDay(1_000, 12, false, MATCH, null),
                        new HostedDay(2_000, 12, true, MATCH, null),
                        new HostedDay(0, 12, false, MATCH, null)), 2)).finances();
        TierEconomics tier = TierEconomics.of(Tiers.FOURTH);
        assertEquals(12_000, after.ledger().total(1900, LedgerCategory.GATE));
        assertEquals(Math.round(3_000 * tier.cateringPerHead()), after.ledger().total(1900, LedgerCategory.CATERING));
        // An ordinary following buys less in the shop than a typical club's
        assertEquals(Math.round(3_000 * tier.merchandisePerHead() * Popularity.ORDINARY.factor()
                        / Popularity.TYPICAL_FACTOR), after.ledger().total(1900, LedgerCategory.MERCHANDISE), 1);
        assertTrue(after.ledger().total(1900, LedgerCategory.HOSPITALITY) > 0);
        assertEquals(-6_000, after.ledger().total(1900, LedgerCategory.TRAVEL));
    }

    @Test
    void otherMoneyAndSponsorsArePosted() {
        SponsorOffer offer = new SponsorOffer(new SponsorSlot(SlotType.KIT, null), "Wrenfold Mills", 1, 52_000, 0,
                0, 20, false);
        ClubFinances after = FinanceEngine.settle(ClubFinances.opening(1, 0), week(1)
                .withSponsorships(List.of(Sponsorship.of(offer, 1900, Tiers.SECOND), Sponsorship.of(offer, 1950, Tiers.SECOND)))
                .withOther(List.of(new Cash(LedgerCategory.TRANSFER_FEE_IN, 5_000, "A. Player"),
                        new Cash(LedgerCategory.TRANSFER_FEE_OUT, 2_000, "B. Player")))).finances();
        assertEquals(1_000, after.ledger().total(1900, LedgerCategory.SPONSORSHIP));
        assertEquals(5_000, after.ledger().total(1900, LedgerCategory.TRANSFER_FEE_IN));
        assertEquals(-2_000, after.ledger().total(1900, LedgerCategory.TRANSFER_FEE_OUT));
    }

    @Test
    void clubThatCannotPayItsWagesGoesIntoAdministrationOnce() {
        ClubFinances broke = ClubFinances.opening(1, -300_000);
        List<SquadAsset> assets = List.of(new SquadAsset(1, 10_000), new SquadAsset(2, 90_000),
                new SquadAsset(3, 20_000), new SquadAsset(4, 15_000));
        Settlement settled = FinanceEngine.settle(broke, week(3).withAssets(assets));
        assertTrue(settled.finances().embargoed());
        assertEquals(List.of(new FinanceDecision.PointsDeduction(1, 1900, 12),
                new FinanceDecision.TransferEmbargo(1),
                new FinanceDecision.ForcedSale(1, List.of(2, 3, 4))), settled.decisions());
        assertEquals(0, FinanceEngine.borrowingLimit(settled.finances(), Tiers.FOURTH));
        assertTrue(FinanceEngine.settle(settled.finances(), week(4)).decisions().isEmpty());
    }

    @Test
    void offSeasonCollapseCostsNextSeasonsPoints() {
        Settlement settled = FinanceEngine.settle(ClubFinances.opening(1, -300_000), week(40));
        assertEquals(new FinanceDecision.PointsDeduction(1, 1901, 12), settled.decisions().getFirst());
        assertEquals(2, settled.decisions().size());
    }

    @Test
    void embargoIsLiftedOnceOutOfTheRed() {
        ClubFinances rescued = ClubFinances.opening(1, 500_000)
                .withAdministration(new Administration(1899, 30));
        Settlement settled = FinanceEngine.settle(rescued, week(1));
        assertFalse(settled.finances().embargoed());
        assertEquals(List.of(new FinanceDecision.EmbargoLifted(1)), settled.decisions());
        assertEquals(1, settled.decisions().getFirst().clubId());
    }

    @Test
    void loansAreRepaidWithInterest() {
        ClubFinances finances = FinanceEngine.borrow(ClubFinances.opening(1, 1_000_000), Tiers.FOURTH, 100_000, 1,
                1900, 1);
        assertEquals(1_100_000, finances.balance());
        assertEquals(100_000, finances.debt());
        assertEquals(1_100_000, FinanceEngine.borrowingLimit(finances, Tiers.FOURTH));
        for (int w = 1; w <= Ledger.WEEKS; w++) {
            finances = FinanceEngine.settle(finances, week(w)).finances();
        }
        assertTrue(finances.loans().isEmpty());
        long repaid = -finances.ledger().total(1900, LedgerCategory.LOAN_REPAYMENT);
        assertEquals(100_000, repaid, "the principal is what's repaid");
        long interest = -finances.ledger().total(1900, LedgerCategory.LOAN_INTEREST);
        assertTrue(interest > 6_000 && interest < 7_000, "interest " + interest);
        ClubFinances now = finances;
        assertThrows(IllegalArgumentException.class,
                () -> FinanceEngine.borrow(now, Tiers.FOURTH, 2_000_000, 5, 1900, 1));
        assertThrows(IllegalArgumentException.class, () -> BankLoan.of(0, 1));
        assertThrows(IllegalArgumentException.class, () -> new BankLoan(1, 1, -1, 1));
    }

    @Test
    void parachutePaysForTwoSeasonsBelowTheTop() {
        ClubFinances finances = FinanceEngine.relegatedFromTop(ClubFinances.opening(1, 0), 1899);
        Parachute parachute = finances.parachute();
        assertTrue(parachute.annual(1900, Tiers.SECOND) > parachute.annual(1901, Tiers.SECOND));
        assertTrue(parachute.annual(1901, Tiers.SECOND) > 0);
        assertEquals(0, parachute.annual(1902, Tiers.SECOND));
        assertEquals(0, parachute.annual(1899, Tiers.SECOND));
        assertEquals(0, parachute.annual(1900, Tiers.FIRST));
        ClubFinances paid = FinanceEngine.settle(finances, week(1)).finances();
        assertTrue(paid.ledger().total(1900, LedgerCategory.PARACHUTE) > 0);
    }

    @Test
    void championsAndPromotedClubsWinPrizesOnTopOfMerit() {
        assertEquals(List.of(LedgerCategory.MERIT, LedgerCategory.PRIZE, LedgerCategory.PRIZE),
                PrizeMoney.season(Tiers.SECOND, 1, 12, true).stream().map(Cash::category).toList());
        assertEquals(List.of(), PrizeMoney.season(Tiers.FIRST, 12, 12, false));
        for (Division division : Tiers.PYRAMID.divisions()) {
            assertTrue(PrizeMoney.champions(division) > PrizeMoney.promotion(division));
        }
    }

    @Test
    void meritRisesWithPosition() {
        assertTrue(FinanceEngine.meritPayment(Tiers.FIRST, 1, 12).amount()
                > FinanceEngine.meritPayment(Tiers.FIRST, 2, 12).amount());
        assertEquals(0, FinanceEngine.meritPayment(Tiers.FIRST, 12, 12).amount());
        assertThrows(IllegalArgumentException.class, () -> FinanceEngine.meritPayment(Tiers.FIRST, 13, 12));
    }

    @Test
    void oldLinesCanBeDroppedWithoutChangingTheBalance() {
        Ledger ledger = Ledger.opening(10)
                .post(1900, 1, List.of(new Cash(LedgerCategory.GATE, 5, "Gate")))
                .post(1901, 1, List.of(new Cash(LedgerCategory.WAGES, 3, "Wages")));
        Ledger compacted = ledger.compact(1901);
        assertEquals(12, compacted.balance());
        assertEquals(1, compacted.entries().size());
    }

    @Test
    void badInputsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> week(0));
        assertThrows(IllegalArgumentException.class, () -> week(53));
        assertThrows(IllegalArgumentException.class, () -> new Cash(LedgerCategory.GATE, -1, ""));
    }

    @Test
    void aLongLoanIsRepaidToExactlyNothing() {
        BankLoan loan = BankLoan.of(1_000_000, 10);
        int weeks = 0;
        long paid = 0;
        while (!loan.repaid()) {
            paid += loan.due();
            loan = loan.paid();
            weeks++;
        }
        assertEquals(520, weeks);
        assertEquals(0, loan.outstanding());
        assertTrue(paid > 1_000_000 && paid < 1_800_000);
    }

    @Test
    void forcedSalesFallShortWhenThereIsLittleToSell() {
        Settlement settled = FinanceEngine.settle(ClubFinances.opening(1, -300_000),
                week(3).withAssets(List.of(new SquadAsset(7, 1_000))));
        assertEquals(List.of(7), ((FinanceDecision.ForcedSale) settled.decisions().getLast()).playerIds());
    }

    @Test
    void clubBetweenTheOverdraftAndZeroStaysInAdministration() {
        ClubFinances inside = ClubFinances.opening(1, -100_000).withAdministration(new Administration(1900, 3));
        Settlement settled = FinanceEngine.settle(inside, week(4));
        assertTrue(settled.finances().embargoed());
        assertTrue(settled.decisions().isEmpty());
    }
}
