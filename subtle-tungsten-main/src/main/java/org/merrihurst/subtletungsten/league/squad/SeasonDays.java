package org.merrihurst.subtletungsten.league.squad;

import org.merrihurst.subtletungsten.league.competition.SeasonCalendar;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Fixture;

/**
 * Numbers the days of a season, from 0 on the first Monday, so that rest between fixtures can be counted. A fixture
 * only says which week it's in; the day follows from the week's slots, which differ for the semi-professionals, whose
 * four-day matches straddle the weekend, and for the women ({@link SeasonCalendar#matchDays}).
 */
public final class SeasonDays {
    private SeasonDays() {
    }

    /**
     * @return the day the fixture starts
     */
    public static int start(Fixture fixture) {
        return SeasonCalendar.days(fixture).getFirst();
    }

    /**
     * @param daysPlayed the days on which there was play
     * @return the fixture's last day. A one-day fixture, or a washed out one, ends the day it starts
     */
    public static int end(Fixture fixture, int daysPlayed) {
        return start(fixture) + (CricketFormats.FOUR_DAY.equals(fixture.format()) ? Math.max(0, daysPlayed - 1) : 0);
    }
}
