package org.merrihurst.career.finance;

/**
 * The ledger's lines that every career has, whatever its sport. They're listed in the order a club's accounts show
 * them.
 */
public enum LedgerCategory implements LedgerLine {
    GATE(true),
    MEMBERSHIP(true),
    CENTRAL(true),
    /** What the League pays towards a club's groundstaff, at its division's standard spending. */
    GROUNDS_GRANT(true),
    /** What the League pays for where a club finishes in its division. */
    MERIT(true),
    /** What the League pays a club for winning its division, and for being promoted. */
    PRIZE(true),
    PARACHUTE(true),
    SPONSORSHIP(true),
    SPONSOR_BONUS(true),
    HOSPITALITY(true),
    /** What spectators spend on food and drink, after its cost. */
    CATERING(true),
    /** What spectators spend on programmes and in the club shop, after their cost. */
    MERCHANDISE(true),
    CUP_PRIZE(true),
    CUP_GATE(true),
    TRANSFER_FEE_IN(true),
    LOAN_FEE_IN(true),
    /** A borrowing club's share of a loaned player's wage. */
    LOAN_WAGE_IN(true),
    /** What a club is paid when another takes its manager. */
    MANAGER_COMPENSATION_IN(true),
    /** Money borrowed from a bank, which is cash in but no earnings. */
    BORROWING(true),
    WAGES(false),
    LOAN_WAGE_OUT(false),
    COACHING(false),
    MEDICAL(false),
    YOUTH(false),
    /** A club's head groundsperson's wage. */
    GROUNDSPERSON(false),
    /** What a club spends on its groundstaff, their covers and their machinery, beyond its head groundsperson. */
    GROUND_STAFF(false),
    UPKEEP(false),
    TRAVEL(false),
    /** The part of a bank loan's instalment that pays off what was borrowed (older saves' include the interest). */
    LOAN_REPAYMENT(false),
    /** What the bank charges for its loans. */
    LOAN_INTEREST(false),
    TRANSFER_FEE_OUT(false),
    /** What a club pays a player it releases before his contract ends. */
    SEVERANCE(false),
    LOAN_FEE_OUT(false),
    MANAGER_COMPENSATION_OUT(false),
    BUILDING(false),
    /**
     * What a computer club's owners once took out of cash it had no use for, which is no running cost. Nothing posts it
     * now, but a saved ledger may still hold it.
     */
    DIVIDEND(false);

    private final boolean income;

    LedgerCategory(boolean income) {
        this.income = income;
    }

    @Override
    public boolean income() {
        return income;
    }

    @Override
    public int place() {
        return (ordinal() + 1) * 10;
    }

    /**
     * @return whether it counts towards a profit or loss. Borrowing, repaying what was borrowed, building and paying the
     * owners move cash about without being earnings or running costs.
     */
    @Override
    public boolean earnings() {
        return this != BORROWING && this != LOAN_REPAYMENT && this != BUILDING && this != DIVIDEND;
    }
}
