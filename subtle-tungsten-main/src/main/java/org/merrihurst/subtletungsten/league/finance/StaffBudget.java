package org.merrihurst.subtletungsten.league.finance;

import org.merrihurst.subtletungsten.engine.Groundkeeping;
import org.merrihurst.subtletungsten.model.league.Division;

/**
 * What a club spends a year on its coaching, medical, youth and ground staff.
 *
 * @param groundStaff what the groundstaff, their covers and their machinery cost. The League pays every club a grant
 *                    of its division's standard ({@link #groundsGrant}), so a club spending the standard is no worse
 *                    off than before groundstaff were counted, and one spending more pays the difference
 */
public record StaffBudget(long coaching, long medical, long youth, long groundStaff) {

    public StaffBudget {
        if (coaching < 0 || medical < 0 || youth < 0 || groundStaff < 0) {
            throw new IllegalArgumentException("A club can't spend less than nothing on its staff");
        }
    }

    /**
     * @return what a club at this level ordinarily spends
     */
    public static StaffBudget standard(Division division) {
        return switch (division) {
            case ONE -> new StaffBudget(700_000, 350_000, 450_000, 250_000);
            case TWO -> new StaffBudget(300_000, 120_000, 200_000, 110_000);
            case THREE -> new StaffBudget(140_000, 60_000, 100_000, 50_000);
            case FOUR -> new StaffBudget(90_000, 40_000, 60_000, 35_000);
            case NATIONAL_NORTH, NATIONAL_SOUTH -> new StaffBudget(20_000, 6_000, 10_000, 6_000);
            case WOMEN_PREMIER, WOMEN_CHAMPIONSHIP, WOMEN_NORTH, WOMEN_SOUTH -> standard(division.standing());
        };
    }

    /**
     * @return what the League pays a club at this level a year towards its groundstaff: the standard spending
     */
    public static long groundsGrant(Division division) {
        return standard(division).groundStaff();
    }

    /**
     * @return everything the club spends on staff in a year
     */
    public long total() {
        return coaching + medical + youth + groundStaff;
    }

    /**
     * @return how well a club at this level keeps its ground with this budget: its groundstaff spending against the
     * division's standard, which is {@link Groundkeeping#STANDARD}
     */
    public Groundkeeping groundkeeping(Division division) {
        // Every division's standard is above nothing (StaffBudgetTest checks), so this is a number
        return Groundkeeping.of((double) groundStaff / standard(division).groundStaff());
    }

    /**
     * @return the medical spending against the division's standard: 1 at the standard, which carries a match's
     * tiredness as it always has ({@code AfterFixture.loadKept})
     */
    public double medicalShare(Division division) {
        return (double) medical / standard(division).medical();
    }

    /**
     * @return this budget for a club that has moved between divisions: each line keeps its share of the standard, so
     * a club spending the standard spends the new one
     */
    public StaffBudget movedTo(Division from, Division to) {
        StaffBudget was = standard(from);
        StaffBudget now = standard(to);
        return new StaffBudget(scaled(coaching, was.coaching, now.coaching), scaled(medical, was.medical, now.medical),
                scaled(youth, was.youth, now.youth), scaled(groundStaff, was.groundStaff, now.groundStaff));
    }

    private static long scaled(long spending, long was, long now) {
        return Math.round((double) spending * now / was);
    }

    public StaffBudget withCoaching(long coaching) {
        return new StaffBudget(coaching, medical, youth, groundStaff);
    }

    public StaffBudget withGroundStaff(long groundStaff) {
        return new StaffBudget(coaching, medical, youth, groundStaff);
    }
}
