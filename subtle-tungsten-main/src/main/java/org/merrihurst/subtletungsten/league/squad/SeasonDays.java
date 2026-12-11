package org.merrihurst.subtletungsten.league.squad;

import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Fixture;

/**
 * Numbers the days of a season, from 0 on the first Monday, so that rest between fixtures can be counted. A fixture
 * only says which week it's in; the day follows from the week's slots, which differ for the semi-professionals, whose
 * four-day matches straddle the weekend.
 */
public final class SeasonDays {
    private static final int WEDNESDAY = 2;
    private static final int FRIDAY = 4;
    private static final int SATURDAY = 5;
    private static final int SUNDAY = 6;

    private SeasonDays() {
    }

    /**
     * @return the day the fixture starts
     */
    public static int start(Fixture fixture) {
        int monday = (fixture.week() - 1) * 7;
        if (fixture.isCup()) {
            return monday + WEDNESDAY;
        }
        boolean professional = fixture.division().professional();
        return monday + switch (fixture.format()) {
            case FOUR_DAY -> professional ? 0 : FRIDAY;
            case T20 -> professional ? FRIDAY : SATURDAY;
            case ONE_DAY -> SUNDAY;
        };
    }

    /**
     * @param daysPlayed the days on which there was play
     * @return the fixture's last day. A one-day fixture, or a washed out one, ends the day it starts
     */
    public static int end(Fixture fixture, int daysPlayed) {
        return start(fixture) + (fixture.format() == CompetitionFormat.FOUR_DAY ? Math.max(0, daysPlayed - 1) : 0);
    }
}
