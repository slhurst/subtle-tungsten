package org.merrihurst.career;

import org.merrihurst.career.finance.Administration;

import java.util.Locale;

/**
 * How the news says why a club has gone into administration.
 */
final class InsolvencyNews {

    private InsolvencyNews() {
    }

    static String reason(Administration administration) {
        return String.format(Locale.UK, " (\u00a3%,d overdrawn, past the limit of \u00a3%,d)",
                -administration.balance(), administration.overdraft());
    }
}
