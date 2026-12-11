package org.merrihurst.subtletungsten.league.finance;

import java.util.List;

/**
 * Something a club's finances force on it, for whoever runs the world to carry out.
 */
public sealed interface FinanceDecision {
    int clubId();

    /**
     * Points to be taken off the club in a season's table.
     *
     * @param season the season whose table it comes off, which is the next one if the club went under in the off-season
     */
    record PointsDeduction(int clubId, int season, int points) implements FinanceDecision {
    }

    /**
     * No signings or loans in until the embargo is lifted.
     */
    record TransferEmbargo(int clubId) implements FinanceDecision {
    }

    /**
     * Players who must be sold, most valuable first.
     */
    record ForcedSale(int clubId, List<Integer> playerIds) implements FinanceDecision {
    }

    record EmbargoLifted(int clubId) implements FinanceDecision {
    }
}
