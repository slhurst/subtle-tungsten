package org.merrihurst.subtletungsten.league.finance;

/**
 * Money borrowed to build with, repaid in equal weekly instalments.
 *
 * @param id        tells the club's loans apart whatever their terms, from 1; 0 until {@link ClubFinances} numbers it
 * @param principal the sum borrowed
 * @param repayment the usual weekly instalment, which covers interest
 * @param weeksLeft the instalments still to be paid
 * @param outstanding the part of the principal still owed
 * @param rate        the yearly interest it was agreed at, as a fraction; 0 reads as {@link #ORIGINAL_RATE}, which
 *                    is what every loan was lent at before a loan remembered its rate
 */
public record BankLoan(int id, long principal, long repayment, int weeksLeft, long outstanding, double rate) {
    /**
     * What the bank charges a year on a loan taken out now.
     */
    public static final double ANNUAL_RATE = 0.12;

    /**
     * What it charged the loans in saves from before they remembered their rate.
     */
    public static final double ORIGINAL_RATE = 0.07;

    public BankLoan {
        if (principal <= 0 || repayment <= 0 || weeksLeft < 0 || outstanding < 0) {
            throw new IllegalArgumentException("Not a loan: " + principal + ", " + repayment + ", " + weeksLeft + ", "
                    + outstanding);
        }
        rate = rate > 0 ? rate : ORIGINAL_RATE;
    }

    /**
     * A loan at {@link #ORIGINAL_RATE}.
     */
    public BankLoan(int id, long principal, long repayment, int weeksLeft, long outstanding) {
        this(id, principal, repayment, weeksLeft, outstanding, ORIGINAL_RATE);
    }

    /**
     * A loan that {@link ClubFinances} will number once it has one.
     */
    public BankLoan(long principal, long repayment, int weeksLeft, long outstanding) {
        this(0, principal, repayment, weeksLeft, outstanding);
    }

    public BankLoan withId(int newId) {
        return new BankLoan(newId, principal, repayment, weeksLeft, outstanding, rate);
    }

    public static BankLoan of(long principal, int years) {
        if (principal <= 0 || years <= 0) {
            throw new IllegalArgumentException("Can't borrow " + principal + " over " + years + " years");
        }
        int weeks = years * Ledger.WEEKS;
        double weekly = ANNUAL_RATE / Ledger.WEEKS;
        long repayment = (long) Math.ceil(principal * weekly / (1 - Math.pow(1 + weekly, -weeks)));
        return new BankLoan(0, principal, repayment, weeks, principal, ANNUAL_RATE);
    }

    /**
     * @return the interest in this week's instalment
     */
    public long interestDue() {
        return Math.round(outstanding * rate / Ledger.WEEKS);
    }

    /**
     * @return the interest still to be paid if the loan runs its course
     */
    public long interestToCome() {
        long total = 0;
        for (BankLoan loan = this; !loan.repaid(); loan = loan.paid()) {
            total += loan.interestDue();
        }
        return total;
    }

    /**
     * @return what's paid this week
     */
    public long due() {
        long interest = interestDue();
        return weeksLeft == 1 ? outstanding + interest : Math.min(repayment, outstanding + interest);
    }

    /**
     * @return the loan after this week's instalment
     */
    public BankLoan paid() {
        return new BankLoan(id, principal, repayment, weeksLeft - 1, outstanding - (due() - interestDue()), rate);
    }

    public boolean repaid() {
        return weeksLeft == 0 || outstanding <= 0;
    }
}
