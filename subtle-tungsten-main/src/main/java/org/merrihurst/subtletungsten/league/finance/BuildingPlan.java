package org.merrihurst.subtletungsten.league.finance;

/**
 * A project a computer club has decided on.
 *
 * @param borrow how much of the cost to borrow; the rest comes from the bank balance
 */
public record BuildingPlan(BuildingProject project, long cost, long borrow) {
    public static final int LOAN_YEARS = 10;
}
