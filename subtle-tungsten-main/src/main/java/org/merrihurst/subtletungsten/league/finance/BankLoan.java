package org.merrihurst.subtletungsten.league.finance;

/**
 * Money borrowed to build with, repaid in equal weekly instalments.
 *
 * @param id        tells the club's loans apart whatever their terms, from 1; 0 until {@link ClubFinances} numbers it
 * @param principal the sum borrowed
 * @param repayment the usual weekly instalment, which covers interest
 * @param weeksLeft the instalments still to be paid
 * @param outstanding the part of the principal still owed
 */
public record BankLoan(int id, long principal, long repayment, int weeksLeft, long outstanding) {
    public static final double ANNUAL_RATE = 0.07;

    public BankLoan {
        if (principal <= 0 || repayment <= 0 || weeksLeft < 0 || outstanding < 0) {
            throw new IllegalArgumentException("Not a loan: " + principal + ", " + repayment + ", " + weeksLeft + ", "
                    + outstanding);
        }
    }

    /**
     * A loan that {@link ClubFinances} will number once it has one.
     */
    public BankLoan(long principal, long repayment, int weeksLeft, long outstanding) {
        this(0, principal, repayment, weeksLeft, outstanding);
    }

    public BankLoan withId(int newId) {
        return new BankLoan(newId, principal, repayment, weeksLeft, outstanding);
    }

    public static BankLoan of(long principal, int years) {
        if (principal <= 0 || years <= 0) {
            throw new IllegalArgumentException("Can't borrow " + principal + " over " + years + " years");
        }
        int weeks = years * Ledger.WEEKS;
        double rate = ANNUAL_RATE / Ledger.WEEKS;
        long repayment = (long) Math.ceil(principal * rate / (1 - Math.pow(1 + rate, -weeks)));
        return new BankLoan(principal, repayment, weeks, principal);
    }

    /**
     * @return what's paid this week
     */
    long due() {
        long interest = Math.round(outstanding * ANNUAL_RATE / Ledger.WEEKS);
        return weeksLeft == 1 ? outstanding + interest : Math.min(repayment, outstanding + interest);
    }

    /**
     * @return the loan after this week's instalment
     */
    BankLoan paid() {
        long interest = Math.round(outstanding * ANNUAL_RATE / Ledger.WEEKS);
        return new BankLoan(id, principal, repayment, weeksLeft - 1, outstanding - (due() - interest));
    }

    boolean repaid() {
        return weeksLeft == 0 || outstanding <= 0;
    }
}
