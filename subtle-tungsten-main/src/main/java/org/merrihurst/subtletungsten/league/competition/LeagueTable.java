package org.merrihurst.subtletungsten.league.competition;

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
        List<Integer> drawn = new ArrayList<>(clubIds.stream().sorted().toList());
        Collections.shuffle(drawn, lots);
        Map<Integer, Integer> lotOf = new HashMap<>();
        drawn.forEach(club -> lotOf.put(club, lotOf.size()));

        Map<Long, FixtureResult> played = new HashMap<>();
        results.forEach(result -> played.put(result.fixtureId(), result));
        List<Fixture> counted = fixtures.stream()
                .filter(fixture -> fixture.division() == division && played.containsKey(fixture.id())
                        && tallies.containsKey(fixture.homeClubId()) && tallies.containsKey(fixture.awayClubId()))
                .toList();
        for (Fixture fixture : counted) {
            FixtureResult result = played.get(fixture.id());
            tallies.get(fixture.homeClubId()).add(fixture.format(), result.classification(), result.home(),
                    result.away(), system);
            tallies.get(fixture.awayClubId()).add(fixture.format(), result.classification(), result.away(),
                    result.home(), system);
        }
        for (PointsDeduction deduction : deductions) {
            Tally tally = tallies.get(deduction.clubId());
            if (tally != null) {
                tally.deducted += deduction.points();
            }
        }

        Comparator<Tally> record = Comparator.comparingInt(Tally::total)
                .thenComparingInt(tally -> tally.won)
                .thenComparingInt(tally -> tally.fourDayWins)
                .reversed();
        List<Tally> ordered = new ArrayList<>();
        for (List<Tally> level : grouped(tallies.values(), record)) {
            Map<Integer, Integer> headToHead = headToHead(level, counted, played, system);
            Comparator<Tally> between = Comparator.comparing((Tally tally) -> headToHead.get(tally.clubId)).reversed();
            for (List<Tally> stillLevel : grouped(level, between)) {
                Comparator<Tally> byLot = Comparator.comparingInt(tally -> lotOf.get(tally.clubId));
                if (stillLevel.stream().allMatch(tally -> tally.netRunRate() != null)) {
                    byLot = Comparator.comparing(Tally::netRunRate, Comparator.reverseOrder()).thenComparing(byLot);
                }
                stillLevel.stream().sorted(byLot).forEach(ordered::add);
            }
        }

        List<Standing> standings = new ArrayList<>();
        for (Tally tally : ordered) {
            standings.add(tally.standing(standings.size() + 1));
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

    /** Sorts, then splits into the runs that the comparator can't separate. */
    private static List<List<Tally>> grouped(Collection<Tally> tallies, Comparator<Tally> order) {
        List<List<Tally>> groups = new ArrayList<>();
        for (Tally tally : tallies.stream().sorted(order).toList()) {
            if (groups.isEmpty() || order.compare(groups.getLast().getFirst(), tally) != 0) {
                groups.add(new ArrayList<>());
            }
            groups.getLast().add(tally);
        }
        return groups;
    }

    private static Map<Integer, Integer> headToHead(List<Tally> level, List<Fixture> fixtures,
                                                    Map<Long, FixtureResult> results, PointsSystem system) {
        Map<Integer, Tally> among = new HashMap<>();
        level.forEach(tally -> among.put(tally.clubId, new Tally(tally.clubId)));
        for (Fixture fixture : fixtures) {
            Tally home = among.get(fixture.homeClubId());
            Tally away = among.get(fixture.awayClubId());
            if (home != null && away != null) {
                FixtureResult result = results.get(fixture.id());
                home.add(fixture.format(), result.classification(), result.home(), result.away(), system);
                away.add(fixture.format(), result.classification(), result.away(), result.home(), system);
            }
        }
        Map<Integer, Integer> points = new HashMap<>();
        among.forEach((club, tally) -> points.put(club, tally.points));
        return points;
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
        private int points;
        private int deducted;
        private int runsFor;
        private int ballsFor;
        private int runsAgainst;
        private int ballsAgainst;

        private Tally(int clubId) {
            this.clubId = clubId;
        }

        private void add(CompetitionFormat format, Classification finish, SideScore own, SideScore other,
                         PointsSystem system) {
            PointsSystem.FormatPoints worth = system.of(format);
            boolean fourDay = format == CompetitionFormat.FOUR_DAY;
            played++;
            switch (finish.status()) {
                case FINISHED -> {
                    if (finish.won(clubId)) {
                        won++;
                        fourDayWins += fourDay ? 1 : 0;
                        points += worth.win();
                    } else if (finish.lost(clubId)) {
                        lost++;
                    } else if (finish.tied()) {
                        tied++;
                        points += worth.tie();
                    } else {
                        throw new IllegalArgumentException(clubId + " wasn't in a match it's counted for: " + finish);
                    }
                }
                // Started but not finished: a draw in a multi-day match, and no result in any other
                case UNFINISHED -> {
                    if (canBeDrawn(format)) {
                        drawn++;
                        points += worth.draw();
                    } else {
                        noResult++;
                        points += worth.washedOut();
                    }
                }
                case NOT_STARTED -> {
                    noResult++;
                    points += worth.washedOut();
                }
            }
            if (!fourDay && finish.status() == Classification.Status.FINISHED) {
                runsFor += own.runs();
                ballsFor += own.netRunRateBalls();
                runsAgainst += other.runs();
                ballsAgainst += other.netRunRateBalls();
            }
        }

        private int total() {
            return points - deducted;
        }

        private Double netRunRate() {
            if (ballsFor == 0 || ballsAgainst == 0) {
                return null;
            }
            return 6.0 * runsFor / ballsFor - 6.0 * runsAgainst / ballsAgainst;
        }

        private Standing standing(int position) {
            return new Standing(position, clubId, played, won, lost, tied, drawn, noResult, fourDayWins, total(),
                    deducted, netRunRate());
        }
    }
}
