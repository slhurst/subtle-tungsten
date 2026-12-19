package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.career.Tables;
import org.merrihurst.subtletungsten.league.career.Competition;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.engine.moment.Stakes;
import org.merrihurst.subtletungsten.league.competition.CompetitionStructure;
import org.merrihurst.subtletungsten.league.competition.LeagueTable;
import org.merrihurst.subtletungsten.league.competition.Standing;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * What rides on a fixture beyond the fixture, which lifts the weight of its moments ({@code docs/3d-moments.md}): a
 * cup tie, more the later the round, and a league fixture in the run-in that can still decide a title, promotion or
 * relegation.
 * <p>
 * Whether a league fixture can decide anything is judged cheaply, from the table as it stands. A club is still in a
 * fight if the club on the other side of the line (the last one in the places if it's outside them, the first one
 * outside if it's in them) is no further off than the points the club can still win. That's generous, as it takes no
 * account of who the others have left to play, and errs towards showing a moment.
 */
public final class FixtureStakes {

    static final Stakes CUP_TIE = new Stakes(5);
    static final Stakes CUP_SEMI_FINAL = new Stakes(10);
    public static final Stakes CUP_FINAL = new Stakes(15);
    public static final Stakes TITLE = new Stakes(15);
    public static final Stakes PROMOTION_OR_RELEGATION = new Stakes(10);

    /** A club's last few league fixtures are its run-in, when the table is near enough settled for one to decide it. */
    public static final int RUN_IN = 3;

    /** How many go up from a division of the League, and how many go down. */
    private static final int PLACES = 2;

    /** What a club can still win, or has still to avoid, the most pressing first. */
    public enum Fight { TITLE, RELEGATION, PROMOTION }

    private FixtureStakes() {
    }

    public static Stakes of(Career career, Fixture fixture) {
        if (fixture.isCup()) {
            CompetitionStructure structure = career.sport().structure();
            if (structure.isFinal(fixture.cupRound())) {
                return CUP_FINAL;
            }
            return structure.isFinal(fixture.cupRound() + 1) ? CUP_SEMI_FINAL : CUP_TIE;
        }
        Stakes stakes = Stakes.NONE;
        for (int club : fixture.entrants()) {
            Stakes clubs = of(fights(career, fixture, club));
            stakes = clubs.lift() > stakes.lift() ? clubs : stakes;
        }
        return stakes;
    }

    /**
     * What a league fixture can still decide for one of its clubs, as the table stands in the career: nothing before
     * the club's run-in, and nothing for a cup tie.
     */
    public static Set<Fight> fights(Career career, Fixture fixture, int club) {
        return fights(career, fixture, club, () -> Tables.of(career, fixture.division()));
    }

    /**
     * As {@link #fights(Career, Fixture, int)}, for a caller that has the division's table already.
     *
     * @param standings the table of the fixture's division, asked for only in the club's run-in
     */
    public static Set<Fight> fights(Career career, Fixture fixture, int club, Supplier<LeagueTable> standings) {
        if (fixture.isCup()) {
            return Set.of();
        }
        Division division = fixture.division();
        Competition competition = career.competition();
        Set<Long> played = competition.results().stream().map(FixtureResult::fixtureId).collect(Collectors.toSet());
        List<Fixture> own = competition.fixtures().stream()
                .filter(f -> f.division() == division && f.involves(club) && !played.contains(f.id())).toList();
        if (own.size() > RUN_IN) {
            return Set.of();
        }
        // Only worked out for a fixture in somebody's run-in, as it reads every result of the season
        LeagueTable table = standings.get();
        int toPlayFor = own.stream().mapToInt(f -> career.sport().points().most(f)).sum();
        return fights(table, club, toPlayFor);
    }

    private static Stakes of(Set<Fight> fights) {
        if (fights.contains(Fight.TITLE)) {
            return TITLE;
        }
        return fights.isEmpty() ? Stakes.NONE : PROMOTION_OR_RELEGATION;
    }

    private static Set<Fight> fights(LeagueTable table, int club, int toPlayFor) {
        Division division = table.division();
        int size = table.standings().size();
        // The County Championship's leaders play for the title; every other division's for promotion, the National
        // League's regions sending up only their champions
        if (division.top() && inReach(table, club, 1, toPlayFor)) {
            return Set.of(Fight.TITLE);
        }
        Set<Fight> fights = EnumSet.noneOf(Fight.class);
        if (!division.top() && inReach(table, club, division.professional() ? PLACES : 1, toPlayFor)) {
            fights.add(Fight.PROMOTION);
        }
        if (division.professional() && inReach(table, club, size - PLACES, toPlayFor)) {
            fights.add(Fight.RELEGATION);
        }
        return fights;
    }

    /**
     * @param line how many places are above the line
     * @return whether the club could still cross the line, or be caught by the club the other side of it
     */
    private static boolean inReach(LeagueTable table, int club, int line, int toPlayFor) {
        List<Standing> standings = table.standings();
        if (line < 1 || line >= standings.size()) {
            return false;
        }
        Standing own = table.standingOf(club);
        Standing rival = standings.get(own.position() <= line ? line : line - 1);
        return Math.abs(own.points() - rival.points()) <= toPlayFor;
    }
}
