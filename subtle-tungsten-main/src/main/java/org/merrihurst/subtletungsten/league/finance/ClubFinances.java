package org.merrihurst.subtletungsten.league.finance;

import java.util.List;
import java.util.Objects;

/**
 * Where a club's money stands.
 *
 * @param parachute      its parachute payments, or {@code null} if it has had none
 * @param administration its administration, or {@code null} if it isn't in it
 */
public record ClubFinances(int clubId, Ledger ledger, List<BankLoan> loans, Parachute parachute,
                           Administration administration) {
    public ClubFinances {
        Objects.requireNonNull(ledger, "ledger");
        loans = numbered(loans);
    }

    /**
     * Gives each loan an id that's the club's alone and never reused while a loan is held, and numbers the loans of
     * saves from before they had ids, which all read as 0.
     */
    private static List<BankLoan> numbered(List<BankLoan> loans) {
        java.util.Set<Integer> used = new java.util.HashSet<>();
        boolean fine = loans.stream().allMatch(l -> l.id() > 0 && used.add(l.id()));
        if (fine) {
            return List.copyOf(loans);
        }
        List<BankLoan> result = new java.util.ArrayList<>();
        int next = 1;
        for (BankLoan loan : loans) {
            result.add(loan.withId(next++));
        }
        return List.copyOf(result);
    }

    /**
     * @return the id for a loan taken out now
     */
    public int nextLoanId() {
        return loans.stream().mapToInt(BankLoan::id).max().orElse(0) + 1;
    }

    public static ClubFinances opening(int clubId, long balance) {
        return new ClubFinances(clubId, Ledger.opening(balance), List.of(), null, null);
    }

    public long balance() {
        return ledger.balance();
    }

    /**
     * @return the principal still owed on building loans
     */
    public long debt() {
        return loans.stream().mapToLong(BankLoan::outstanding).sum();
    }

    /**
     * @return whether it may not buy players, take them on loan or borrow
     */
    public boolean embargoed() {
        return administration != null;
    }

    public ClubFinances withLedger(Ledger newLedger) {
        return new ClubFinances(clubId, newLedger, loans, parachute, administration);
    }

    public ClubFinances withLoans(List<BankLoan> newLoans) {
        return new ClubFinances(clubId, ledger, newLoans, parachute, administration);
    }

    public ClubFinances withParachute(Parachute newParachute) {
        return new ClubFinances(clubId, ledger, loans, newParachute, administration);
    }

    public ClubFinances withAdministration(Administration newAdministration) {
        return new ClubFinances(clubId, ledger, loans, parachute, newAdministration);
    }
}
