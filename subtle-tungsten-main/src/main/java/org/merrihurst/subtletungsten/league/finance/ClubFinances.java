package org.merrihurst.subtletungsten.league.finance;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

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
        Set<Integer> used = new HashSet<>();
        boolean[] keeps = new boolean[loans.size()];
        boolean allKept = true;
        for (int i = 0; i < keeps.length; i++) {
            keeps[i] = loans.get(i).id() > 0 && used.add(loans.get(i).id());
            allKept &= keeps[i];
        }
        if (allKept) {
            return List.copyOf(loans);
        }
        // Loans that already have an id keep it, as notices pair loans by id from one week to the next
        int next = used.stream().mapToInt(Integer::intValue).max().orElse(0) + 1;
        List<BankLoan> result = new ArrayList<>();
        for (int i = 0; i < keeps.length; i++) {
            result.add(keeps[i] ? loans.get(i) : loans.get(i).withId(next++));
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
