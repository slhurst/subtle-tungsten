package org.merrihurst.subtletungsten.service;


import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.merrihurst.subtletungsten.league.commerce.FinanceDesk;
import org.springframework.stereotype.Component;

import static org.merrihurst.subtletungsten.league.commerce.FinanceDesk.*;

import java.util.UUID;

/**
 * The user's club's books: the ledger by category, the wage bill against the board's budget, a forecast of the
 * season's end, how near the club is to trouble and its bank loans.
 */
@Component
public class FinanceService {

    private final CareerRepository careers;

    public FinanceService(CareerRepository careers) {
        this.careers = careers;
    }

    /**
     * Pays off a bank loan now from the club's cash.
     *
     * @param index       which of {@link Report#loans()}
     * @param outstanding what the page showed as owing, so that a stale page can't pay off a different loan
     * @throws IllegalArgumentException if there's no such loan or the club hasn't the cash
     */
    public void repay(UUID clientId, int index, long outstanding) {
        Edits.edit(careers, clientId, career -> FinanceDesk.repay(career, index, outstanding));
    }
}
