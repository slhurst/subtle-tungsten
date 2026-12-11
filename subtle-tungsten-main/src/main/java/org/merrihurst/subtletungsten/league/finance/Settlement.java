package org.merrihurst.subtletungsten.league.finance;

import java.util.List;

/**
 * A week's accounts, settled.
 */
public record Settlement(ClubFinances finances, List<FinanceDecision> decisions) {
}
