package org.merrihurst.subtletungsten.league.competition;

/**
 * The season's length, which every sport's calendar shares: 24 weeks, from April to September, numbered from 1 and
 * starting on a Monday. Which weeks and days hold what is the sport's own (cricket's is
 * {@code league.cricket.CricketCalendar}), and a career asks its {@link CompetitionStructure} for them.
 */
public final class SeasonCalendar {
    public static final int WEEKS = 24;

    private SeasonCalendar() {
    }
}
