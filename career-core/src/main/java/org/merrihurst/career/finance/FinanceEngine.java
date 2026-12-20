package org.merrihurst.career.finance;

import org.merrihurst.career.model.Contract;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.Ground;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Keeps clubs' books, a week at a time. Annual sums, from wages to sponsorship, are paid in weekly parts all year
 * round, so that a club has something coming in through the off-season.
 */
public final class FinanceEngine {
    /**
     * The season's weeks. A points deduction for going under after them comes off the next season's table.
     */
    public static final int SEASON_WEEKS = 24;

    /**
     * Twelve points, one four-day win.
     */
    public static final int ADMINISTRATION_POINTS = 12;

    static final int MOST_FORCED_SALES = 3;
    static final int SEATS_PER_BOX = 10;
    static final long UPKEEP_PER_SEAT = 12;
    static final long UPKEEP_FLOODLIGHTS = 40_000;
    static final long UPKEEP_PER_BOX = 2_000;
    static final long UPKEEP_FACILITIES = 3_000;

    private FinanceEngine() {
    }

    /**
     * Posts a week's income and costs, and sends a club that can't pay its wages into administration.
     */
    public static Settlement settle(ClubFinances finances, WeekAccounts week) {
        TierEconomics tier = TierEconomics.of(week.division());
        List<Cash> cash = new ArrayList<>(week.other());
        gameDays(cash, week, tier);
        annual(cash, week, LedgerCategory.CENTRAL, tier.centralMoney(), "Central money");
        annual(cash, week, LedgerCategory.GROUNDS_GRANT, StaffBudget.groundsGrant(week.division()), "Grounds grant");
        if (finances.parachute() != null) {
            annual(cash, week, LedgerCategory.PARACHUTE,
                    finances.parachute().annual(week.season(), week.division()), "Parachute payment");
        }
        for (Sponsorship deal : week.sponsorships()) {
            if (deal.activeIn(week.season())) {
                annual(cash, week, LedgerCategory.SPONSORSHIP, deal.annualFee(), deal.sponsor());
            }
        }
        long wages = week.contracts().stream()
                .filter(c -> c.clubId() == finances.clubId())
                .mapToLong(Contract::annualWage)
                .sum();
        annual(cash, week, LedgerCategory.WAGES, wages, "Wages");
        annual(cash, week, LedgerCategory.COACHING, week.staff().coaching(), "Coaching staff");
        annual(cash, week, LedgerCategory.MEDICAL, week.staff().medical(), "Medical staff");
        annual(cash, week, LedgerCategory.YOUTH, week.staff().youth(), "Youth");
        annual(cash, week, LedgerCategory.GROUNDSPERSON, week.groundsperson(), "Head groundsperson");
        annual(cash, week, LedgerCategory.GROUND_STAFF, week.staff().groundStaff(), "Ground staff");
        annual(cash, week, LedgerCategory.UPKEEP, upkeep(week.ground()), "Ground upkeep");
        cash.add(new Cash(LedgerCategory.TRAVEL, week.travelDays() * tier.trip(), "Travel"));

        List<BankLoan> loans = new ArrayList<>();
        for (BankLoan loan : finances.loans()) {
            cash.add(new Cash(LedgerCategory.LOAN_REPAYMENT, loan.due() - loan.interestDue(), "Loan repayment"));
            cash.add(new Cash(LedgerCategory.LOAN_INTEREST, loan.interestDue(), "Loan interest"));
            BankLoan after = loan.paid();
            if (!after.repaid()) {
                loans.add(after);
            }
        }

        ClubFinances settled = finances.withLoans(loans)
                .withLedger(finances.ledger().post(week.season(), week.week(), cash));
        return solvency(settled, week, tier);
    }

    private static void gameDays(List<Cash> cash, WeekAccounts week, TierEconomics tier) {
        Concessions spend = Concessions.of(week.division(), week.popularity(), week.sponsorships(), week.season());
        for (HostedDay day : week.hostedDays()) {
            if (!day.cup()) {
                cash.add(new Cash(LedgerCategory.GATE, day.crowd() * day.ticketPrice(), "Gate", day.side()));
            }
            // A cup tie's concessions are the home club's own, though its gate is shared
            cash.add(new Cash(LedgerCategory.CATERING,
                    Math.round(day.crowd() * spend.foodAndDrink(day.format(), day.sky())), "Food and drink",
                    day.side()));
            cash.add(new Cash(LedgerCategory.MERCHANDISE,
                    Math.round(day.crowd() * spend.merchandise(day.format())), "Programmes and the shop",
                    day.side()));
            // Boxes sell as well as the ground does
            double demand = week.ground().capacity() == 0 ? 0
                    : Math.min(1, (double) day.crowd() / week.ground().capacity());
            long places = Math.round(week.ground().hospitalityBoxes() * SEATS_PER_BOX * (0.3 + 0.7 * demand));
            if (day.crowd() > 0) {
                cash.add(new Cash(LedgerCategory.HOSPITALITY, places * tier.boxSeatPrice(), "Hospitality",
                        day.side()));
            }
        }
    }

    private static void annual(List<Cash> cash, WeekAccounts week, LedgerLine category, long annual,
                               String note) {
        cash.add(new Cash(category, Ledger.weeklyShare(annual, week.week()), note));
    }

    /**
     * @return what a ground costs to keep up for a year
     */
    public static long upkeep(Ground ground) {
        return ground.capacity() * UPKEEP_PER_SEAT
                + (ground.floodlights() ? UPKEEP_FLOODLIGHTS : 0)
                + ground.hospitalityBoxes() * UPKEEP_PER_BOX
                + (long) ground.facilities() * ground.facilities() * UPKEEP_FACILITIES
                + BuildingProject.upkeepBeyondBest(ground.facilities());
    }

    private static Settlement solvency(ClubFinances finances, WeekAccounts week, TierEconomics tier) {
        int clubId = finances.clubId();
        if (finances.administration() != null) {
            // Leaving takes a balance back in the black, though entering took only a breach of the overdraft, so a club
            // can't be docked again until it has fallen the whole way back through its allowance
            if (finances.balance() < 0) {
                return new Settlement(finances, List.of());
            }
            return new Settlement(finances.withAdministration(null),
                    List.of(new FinanceDecision.EmbargoLifted(clubId)));
        }
        if (finances.balance() >= -tier.overdraft()) {
            return new Settlement(finances, List.of());
        }
        List<FinanceDecision> decisions = new ArrayList<>();
        int season = week.week() > SEASON_WEEKS ? week.season() + 1 : week.season();
        decisions.add(new FinanceDecision.PointsDeduction(clubId, season, ADMINISTRATION_POINTS));
        decisions.add(new FinanceDecision.TransferEmbargo(clubId));
        // The sale aims to clear the whole deficit, not just the overdraft's breach, so the club comes out of it solvent
        List<Integer> sold = forcedSales(week.assets(), -finances.balance());
        if (!sold.isEmpty()) {
            decisions.add(new FinanceDecision.ForcedSale(clubId, sold));
        }
        return new Settlement(finances.withAdministration(
                new Administration(week.season(), week.week(), finances.balance(), tier.overdraft())), decisions);
    }

    private static List<Integer> forcedSales(List<SquadAsset> assets, long shortfall) {
        List<Integer> sold = new ArrayList<>();
        long raised = 0;
        for (SquadAsset asset : assets.stream()
                .sorted(Comparator.comparingLong(SquadAsset::value).reversed()
                        .thenComparingInt(SquadAsset::playerId))
                .toList()) {
            if (sold.size() == MOST_FORCED_SALES || raised >= shortfall) {
                break;
            }
            sold.add(asset.playerId());
            raised += asset.value();
        }
        return sold;
    }

    /**
     * @param position where the club finished in its division, from 1
     * @param clubs    how many clubs are in the division
     * @return the merit payment, to be posted at the season's end
     */
    public static Cash meritPayment(Division division, int position, int clubs) {
        if (position < 1 || position > clubs) {
            throw new IllegalArgumentException("No position " + position + " among " + clubs);
        }
        return new Cash(LedgerCategory.MERIT, TierEconomics.of(division).meritStep() * (clubs - position),
                "Merit payment");
    }

    /**
     * @return the season's memberships, to be posted before it starts
     */
    public static Cash memberships(Support support) {
        return new Cash(LedgerCategory.MEMBERSHIP,
                AttendanceModel.members(support) * AttendanceModel.membershipPrice(support), "Memberships");
    }

    /**
     * Starts the parachute payments of a club relegated from the County Championship at the end of a season.
     */
    public static ClubFinances relegatedFromTop(ClubFinances finances, int season) {
        return finances.withParachute(new Parachute(season));
    }

    /**
     * @return the most the club can borrow now
     */
    public static long borrowingLimit(ClubFinances finances, Division division) {
        return finances.embargoed() ? 0
                : Math.max(0, TierEconomics.of(division).creditLimit() - finances.debt());
    }

    /**
     * @throws IllegalArgumentException if it's more than the club can borrow
     */
    public static ClubFinances borrow(ClubFinances finances, Division division, long amount, int years, int season,
                                      int week) {
        if (amount > borrowingLimit(finances, division)) {
            throw new IllegalArgumentException("Club " + finances.clubId() + " can't borrow " + amount);
        }
        List<BankLoan> loans = new ArrayList<>(finances.loans());
        loans.add(BankLoan.of(amount, years).withId(finances.nextLoanId()));
        return finances.withLoans(loans).withLedger(finances.ledger()
                .post(season, week, List.of(new Cash(LedgerCategory.BORROWING, amount, "Bank loan"))));
    }
}
