package org.merrihurst.subtletungsten.league.motorsport;

import org.merrihurst.subtletungsten.league.finance.LedgerLine;

/**
 * The motorsport's own lines in a team's ledger, placed between the career's. Its sponsors and prize money are the
 * career's own lines, which any sport has.
 */
enum MotorsportLine implements LedgerLine {
    CAR_DEVELOPMENT(false, 205);

    private final boolean income;
    private final int place;

    MotorsportLine(boolean income, int place) {
        this.income = income;
        this.place = place;
    }

    @Override
    public boolean income() {
        return income;
    }

    @Override
    public int place() {
        return place;
    }
}
