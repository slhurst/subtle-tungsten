package org.merrihurst.subtletungsten.league.competition;

import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Fixture;

import java.time.DayOfWeek;
import java.util.List;

/**
 * The template of the 24-week season, from April to September, which is the same every year. Weeks are numbered from 1
 * and start on a Monday.
 * <p>
 * The professionals play four-day matches from Monday to Thursday, T20s on Friday evenings and 50-over matches on
 * Sundays, with the cup midweek in place of the four-day match. The National League's players have day jobs, so its
 * four-day matches run from Friday to Monday. Those fill the weekend, so it has its own set of weeks: its T20s (on
 * Saturday evenings) and 50-over matches share the thirteen weekends with no four-day match.
 * <p>
 * A club can play in more than one format in a week, as in week 8 of the professional template. That's deliberate: the
 * formats fall on different days, and a club plays at most one match a day.
 */
public final class SeasonCalendar {
    public static final int WEEKS = 24;

    private static final List<Integer> FOUR_DAY = List.of(1, 2, 4, 6, 8, 9, 17, 20, 21, 22, 23);
    private static final List<Integer> T20 = List.of(8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18);
    private static final List<Integer> ONE_DAY = List.of(1, 3, 5, 8, 10, 13, 15, 18, 21, 22, 24);

    private static final List<Integer> SEMI_PRO_FOUR_DAY = List.of(2, 3, 4, 6, 7, 12, 13, 19, 20, 22, 23);
    private static final List<Integer> SEMI_PRO_T20 = List.of(5, 8, 9, 10, 11, 14, 15, 16, 17, 18, 21);
    private static final List<Integer> SEMI_PRO_ONE_DAY = List.of(1, 5, 8, 9, 10, 11, 14, 16, 18, 21, 24);

    /** The cup's weeks, from the first qualifying round to the final. */
    private static final List<Integer> CUP = List.of(3, 5, 7, 10, 12, 14, 16, 19, 24);
    private static final List<Integer> RESERVE = List.of(11, 13, 15, 18);
    /** Easter, May Day, Whitsun and the August bank holiday. */
    private static final List<Integer> HOLIDAYS = List.of(1, 5, 8, 21);

    private SeasonCalendar() {
    }

    /**
     * @param professional whether it's for the League's divisions, not the National League
     * @return the weeks that can hold a round of the format, in order
     */
    public static List<Integer> leagueWeeks(CompetitionFormat format, boolean professional) {
        return switch (format) {
            case FOUR_DAY -> professional ? FOUR_DAY : SEMI_PRO_FOUR_DAY;
            case ONE_DAY -> professional ? ONE_DAY : SEMI_PRO_ONE_DAY;
            case T20 -> professional ? T20 : SEMI_PRO_T20;
        };
    }

    public static int cupWeek(CupRound round) {
        return CUP.get(round.ordinal());
    }

    /**
     * @return the weeks whose midweek is kept free for rearranged matches
     */
    public static List<Integer> reserveWeeks() {
        return RESERVE;
    }

    /**
     * @return the weeks whose weekend is a holiday one, where derbies go if they can
     */
    public static List<Integer> holidayWeeks() {
        return HOLIDAYS;
    }

    /**
     * @param professional whether it's a match in one of the League's divisions; ignored for a cup tie, which is always
     *                     played midweek
     */
    public static MatchDays matchDays(Fixture fixture, boolean professional) {
        if (fixture.isCup()) {
            return new MatchDays(DayOfWeek.WEDNESDAY, 1, false);
        }
        return switch (fixture.format()) {
            case FOUR_DAY -> new MatchDays(professional ? DayOfWeek.MONDAY : DayOfWeek.FRIDAY, 4, false);
            case ONE_DAY -> new MatchDays(DayOfWeek.SUNDAY, 1, false);
            case T20 -> new MatchDays(professional ? DayOfWeek.FRIDAY : DayOfWeek.SATURDAY, 1, true);
        };
    }
}
