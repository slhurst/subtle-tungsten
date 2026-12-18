package org.merrihurst.subtletungsten.league.competition;

import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.merrihurst.subtletungsten.league.cricket.SideScore;
import org.merrihurst.subtletungsten.model.league.*;

import java.util.*;
import java.util.random.RandomGenerator;

/**
 * A division's table. Clubs level on points are separated by wins in all formats, then four-day wins, then the points
 * they took off each other, then net run rate (if all of those still level have one), then lots. The tables page
 * ({@code careerTables.mustache}) explains this order, so change it there too.
 *
 * @param standings from the top down
 */
public record LeagueTable(Division division, List<Standing> standings) {

    public LeagueTable {
        Objects.requireNonNull(division, "division");
        standings = List.copyOf(standings);
    }

    /**
     * @param clubIds  the clubs in the division
     * @param fixtures the season's fixtures; other divisions' and cup ties are ignored
     * @param results  the results so far; a fixture without one hasn't been played
     * @param lots     decides ties that nothing else can. Give it the same seed each time the table of a season is
     *                 worked out, so that the order doesn't change from one look to the next.
     */
    public static LeagueTable of(Division division, List<Integer> clubIds, List<Fixture> fixtures,
                                 Collection<FixtureResult> results, List<PointsDeduction> deductions,
                                 PointsSystem system, RandomGenerator lots) {
        Map<Integer, Tally> tallies = new HashMap<>();
        clubIds.forEach(club -> tallies.put(club, new Tally(club)));

        Map<Long, FixtureResult> played = new HashMap<>();
        results.forEach(result -> played.put(result.fixtureId(), result));
        List<Fixture> counted = fixtures.stream()
                .filter(fixture -> fixture.division() == division && played.containsKey(fixture.id())
                        && tallies.containsKey(fixture.homeClubId()) && tallies.containsKey(fixture.awayClubId()))
                .toList();
        List<Standings.Counted> events = new ArrayList<>();
        for (Fixture fixture : counted) {
            FixtureResult result = played.get(fixture.id());
            events.add(new Standings.Counted(fixture, result.classification()));
            ScoreSummary card = ScoreSummary.of(result);
            tallies.get(fixture.homeClubId()).add(fixture.format(), result.classification(), card.home(), card.away());
            tallies.get(fixture.awayClubId()).add(fixture.format(), result.classification(), card.away(), card.home());
        }
        Map<Integer, Integer> deducted = new HashMap<>();
        for (PointsDeduction deduction : deductions) {
            if (tallies.containsKey(deduction.clubId())) {
                deducted.merge(deduction.clubId(), deduction.points(), Integer::sum);
            }
        }

        Standings table = Standings.of(clubIds, events, system, deducted, List.of(
                TieBreak.byMost(club -> tallies.get(club).won),
                TieBreak.byMost(club -> tallies.get(club).fourDayWins),
                Standings.headToHead(events, system),
                level -> level.stream().allMatch(club -> tallies.get(club).netRunRate() != null)
                        ? Comparator.comparing(club -> tallies.get(club).netRunRate(), Comparator.reverseOrder())
                        : (_, _) -> 0), lots);

        List<Standing> standings = new ArrayList<>();
        for (int club : table.order()) {
            standings.add(tallies.get(club).standing(standings.size() + 1, table.pointsOf(club),
                    deducted.getOrDefault(club, 0)));
        }
        return new LeagueTable(division, standings);
    }

    /**
     * @return the clubs from the top down
     */
    public List<Integer> clubIds() {
        return standings.stream().map(Standing::clubId).toList();
    }

    public Standing standingOf(int clubId) {
        return standings.stream()
                .filter(standing -> standing.clubId() == clubId)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(clubId + " isn't in " + division.inSentence()));
    }

    /**
     * Whether a match in the format can be drawn. A multi-day match that isn't finished is a draw, and a limited-overs
     * one is a no result instead.
     */
    public static boolean canBeDrawn(CompetitionFormat format) {
        return format == CompetitionFormat.FOUR_DAY;
    }

    private static final class Tally {
        private final int clubId;
        private int played;
        private int won;
        private int lost;
        private int tied;
        private int drawn;
        private int noResult;
        private int fourDayWins;
        private int runsFor;
        private int ballsFor;
        private int runsAgainst;
        private int ballsAgainst;

        private Tally(int clubId) {
            this.clubId = clubId;
        }

        /**
         * Counts a match in the table's columns. Its points are the {@link PointsSystem}'s to give.
         */
        private void add(CompetitionFormat format, Classification finish, SideScore own, SideScore other) {
            boolean fourDay = format == CompetitionFormat.FOUR_DAY;
            played++;
            switch (finish.status()) {
                case FINISHED -> {
                    if (finish.won(clubId)) {
                        won++;
                        fourDayWins += fourDay ? 1 : 0;
                    } else if (finish.lost(clubId)) {
                        lost++;
                    } else if (finish.tied()) {
                        tied++;
                    } else {
                        throw new IllegalArgumentException(clubId + " wasn't in a match it's counted for: " + finish);
                    }
                }
                // Started but not finished: a draw in a multi-day match, and no result in any other
                case UNFINISHED -> {
                    if (canBeDrawn(format)) {
                        drawn++;
                    } else {
                        noResult++;
                    }
                }
                case NOT_STARTED -> noResult++;
            }
            if (!fourDay && finish.status() == Classification.Status.FINISHED) {
                runsFor += own.runs();
                ballsFor += own.netRunRateBalls();
                runsAgainst += other.runs();
                ballsAgainst += other.netRunRateBalls();
            }
        }

        private Double netRunRate() {
            if (ballsFor == 0 || ballsAgainst == 0) {
                return null;
            }
            return 6.0 * runsFor / ballsFor - 6.0 * runsAgainst / ballsAgainst;
        }

        private Standing standing(int position, int points, int deducted) {
            return new Standing(position, clubId, played, won, lost, tied, drawn, noResult, fourDayWins, points,
                    deducted, netRunRate());
        }
    }
}
