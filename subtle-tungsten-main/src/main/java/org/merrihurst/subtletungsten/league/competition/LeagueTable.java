package org.merrihurst.subtletungsten.league.competition;

import org.merrihurst.subtletungsten.model.league.*;

import java.util.*;
import java.util.random.RandomGenerator;

/**
 * A division's table. Clubs level on points are separated by the sport's tie-breaks ({@link TableRules}), then by lots.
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
     * @param rules    the sport's tie-breaks and columns
     * @param lots     decides ties that nothing else can. Give it the same seed each time the table of a season is
     *                 worked out, so that the order doesn't change from one look to the next.
     */
    public static LeagueTable of(Division division, List<Integer> clubIds, List<Fixture> fixtures,
                                 Collection<FixtureResult> results, List<PointsDeduction> deductions,
                                 PointsRule system, TableRules rules, RandomGenerator lots) {
        Map<Integer, Tally> tallies = new HashMap<>();
        clubIds.forEach(club -> tallies.put(club, new Tally(club)));

        Map<Long, FixtureResult> played = new HashMap<>();
        results.forEach(result -> played.put(result.fixtureId(), result));
        List<Fixture> counted = fixtures.stream()
                .filter(fixture -> fixture.division() == division && played.containsKey(fixture.id())
                        && fixture.entrants().stream().allMatch(tallies::containsKey))
                .toList();
        List<Standings.Counted> events = new ArrayList<>();
        List<TableRules.Counted> withResults = new ArrayList<>();
        for (Fixture fixture : counted) {
            FixtureResult result = played.get(fixture.id());
            events.add(new Standings.Counted(fixture, result.classification()));
            withResults.add(new TableRules.Counted(fixture, result));
            fixture.entrants().forEach(club -> tallies.get(club).add(fixture.format(), result.classification()));
        }
        // The table pays from the whole result, so that a rule can read more of an event than its order. It's only
        // ever asked of the counted events, each of which has its result in played.
        PointsRule paid = (event, finish, entrant) -> system.points(event, played.get(event.id()), entrant);
        TableRules.Counting counting = rules.count(clubIds, withResults, paid);
        Map<Integer, Integer> deducted = new HashMap<>();
        for (PointsDeduction deduction : deductions) {
            if (tallies.containsKey(deduction.clubId())) {
                deducted.merge(deduction.clubId(), deduction.points(), Integer::sum);
            }
        }

        Standings table = Standings.of(clubIds, events, paid, deducted, counting.tieBreaks(), lots);

        List<Standing> standings = new ArrayList<>();
        for (int club : table.order()) {
            standings.add(tallies.get(club).standing(standings.size() + 1, table.pointsOf(club),
                    deducted.getOrDefault(club, 0), counting.detail(club)));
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

    private static final class Tally {
        private final int clubId;
        private int played;
        private int won;
        private int lost;
        private int tied;
        private int drawn;
        private int noResult;

        private Tally(int clubId) {
            this.clubId = clubId;
        }

        /**
         * Counts a match in the table's columns. Its points are the {@link PointsSystem}'s to give.
         */
        private void add(CompetitionFormat format, Classification finish) {
            played++;
            switch (finish.status()) {
                case FINISHED -> {
                    if (finish.won(clubId)) {
                        won++;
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
                    if (format.canBeDrawn()) {
                        drawn++;
                    } else {
                        noResult++;
                    }
                }
                case NOT_STARTED -> noResult++;
            }
        }

        private Standing standing(int position, int points, int deducted, Standing.Detail detail) {
            return new Standing(position, clubId, played, won, lost, tied, drawn, noResult, points, deducted,
                    detail);
        }
    }
}
