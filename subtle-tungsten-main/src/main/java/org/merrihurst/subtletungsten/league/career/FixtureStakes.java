package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.engine.moment.Stakes;
import org.merrihurst.subtletungsten.league.competition.CupRound;
import org.merrihurst.subtletungsten.league.competition.LeagueTable;
import org.merrihurst.subtletungsten.league.competition.PointsSystem;
import org.merrihurst.subtletungsten.league.competition.Standing;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;

import java.util.List;
import java.util.Set;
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
final class FixtureStakes {

    static final Stakes CUP_TIE = new Stakes(5);
    static final Stakes CUP_SEMI_FINAL = new Stakes(10);
    static final Stakes CUP_FINAL = new Stakes(15);
    static final Stakes TITLE = new Stakes(15);
    static final Stakes PROMOTION_OR_RELEGATION = new Stakes(10);

    /** A club's last few league fixtures are its run-in, when the table is near enough settled for one to decide it. */
    static final int RUN_IN = 3;

    /** How many go up from a division of the League, and how many go down. */
    private static final int PLACES = 2;

    private FixtureStakes() {
    }

    static Stakes of(Career career, Fixture fixture) {
        if (fixture.isCup()) {
            return switch (CupRound.of(fixture.cupRound())) {
                case FINAL -> CUP_FINAL;
                case SEMI_FINAL -> CUP_SEMI_FINAL;
                default -> CUP_TIE;
            };
        }
        Division division = fixture.division();
        Competition competition = career.competition();
        Set<Long> played = competition.results().stream().map(FixtureResult::fixtureId).collect(Collectors.toSet());
        List<Fixture> left = competition.fixtures().stream()
                .filter(f -> f.division() == division && !played.contains(f.id())).toList();
        LeagueTable table = null;
        Stakes stakes = Stakes.NONE;
        for (int club : List.of(fixture.homeClubId(), fixture.awayClubId())) {
            List<Fixture> own = left.stream().filter(f -> f.involves(club)).toList();
            if (own.size() > RUN_IN) {
                continue;
            }
            // Only worked out for a fixture in somebody's run-in, as it reads every result of the season
            table = table == null ? Tables.of(career, division) : table;
            int toPlayFor = own.stream().mapToInt(f -> PointsSystem.STANDARD.of(f.format()).win()).sum();
            Stakes clubs = of(table, club, toPlayFor);
            stakes = clubs.lift() > stakes.lift() ? clubs : stakes;
        }
        return stakes;
    }

    private static Stakes of(LeagueTable table, int club, int toPlayFor) {
        Division division = table.division();
        int size = table.standings().size();
        // The County Championship's leaders play for the title; every other division's for promotion, the National League's
        // regions sending up only their champions
        if (division == Division.ONE && inReach(table, club, 1, toPlayFor)) {
            return TITLE;
        }
        boolean up = division != Division.ONE
                && inReach(table, club, division.professional() ? PLACES : 1, toPlayFor);
        boolean down = division.professional() && inReach(table, club, size - PLACES, toPlayFor);
        return up || down ? PROMOTION_OR_RELEGATION : Stakes.NONE;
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
