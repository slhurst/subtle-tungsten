package org.merrihurst.subtletungsten.league.finance;

import org.merrihurst.subtletungsten.model.league.Division;

/**
 * What a club spends a year on its coaching, medical and youth staff.
 */
public record StaffBudget(long coaching, long medical, long youth) {
    /**
     * @return what a club at this level ordinarily spends
     */
    public static StaffBudget standard(Division division) {
        return switch (division) {
            case ONE -> new StaffBudget(700_000, 350_000, 450_000);
            case TWO -> new StaffBudget(300_000, 120_000, 200_000);
            case THREE -> new StaffBudget(140_000, 60_000, 100_000);
            case FOUR -> new StaffBudget(90_000, 40_000, 60_000);
            case NATIONAL_NORTH, NATIONAL_SOUTH -> new StaffBudget(20_000, 6_000, 10_000);
        };
    }
}
