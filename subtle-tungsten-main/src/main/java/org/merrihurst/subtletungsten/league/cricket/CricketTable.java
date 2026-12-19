package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.competition.PointsRule;
import org.merrihurst.subtletungsten.league.competition.Standing;
import org.merrihurst.subtletungsten.league.competition.Standings;
import org.merrihurst.subtletungsten.league.competition.TableRules;
import org.merrihurst.subtletungsten.league.competition.TieBreak;
import org.merrihurst.subtletungsten.league.sport.StatBook;
import org.merrihurst.subtletungsten.league.versus.Sides;
import org.merrihurst.subtletungsten.model.league.Classification;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Cricket's table: clubs level on points are separated by wins in all formats, then four-day wins, then the points
 * they took off each other, then net run rate (if all of those still level have one). What the tables page says
 * ({@link #tieBreaks()}) explains this order, so change it with it.
 */
public final class CricketTable implements TableRules {

    public static final CricketTable RULES = new CricketTable();

    private static final List<StatBook.Column> COLUMNS = List.of(
            new StatBook.Column("4d W", null, "Four-day wins", true),
            new StatBook.Column("NRR", null, "Net run rate", true));

    private CricketTable() {
    }

    @Override
    public List<StatBook.Column> columns() {
        return COLUMNS;
    }

    @Override
    public String tieBreaks() {
        return "Clubs level on points are separated by wins in all formats, then four-day wins, then the points they"
                + " took off each other, then net run rate in the limited-overs matches, then by drawing lots.";
    }

    /**
     * A club's row as cricket shows it.
     *
     * @param netRunRate across the limited-overs matches with a result, or {@code null} if there aren't any
     */
    public record Row(int fourDayWins, Double netRunRate) implements Standing.Detail {

        /** The cricket columns of a row of a table drawn up by these rules. */
        public static Row of(Standing standing) {
            if (standing.detail() instanceof Row row) {
                return row;
            }
            throw new IllegalArgumentException("Club " + standing.clubId() + "'s row wasn't drawn up by cricket's rules: "
                    + standing.detail());
        }

        /**
         * @return its four-day wins, and its net run rate to two places with its sign, or nothing without one
         */
        @Override
        public List<StatBook.Cell> cells() {
            return List.of(new StatBook.Cell(String.valueOf(fourDayWins), true),
                    new StatBook.Cell(netRunRate == null ? "" : String.format("%+.2f", netRunRate), true));
        }
    }

    @Override
    public Counting count(List<Integer> clubIds, List<Counted> events, PointsRule points) {
        Map<Integer, Tally> tallies = new HashMap<>();
        clubIds.forEach(club -> tallies.put(club, new Tally()));
        List<Standings.Counted> finishes = events.stream()
                .map(counted -> new Standings.Counted(counted.fixture(), counted.result().classification()))
                .toList();
        for (Counted counted : events) {
            ScoreSummary card = ScoreSummary.of(counted.result());
            CompetitionFormat format = counted.fixture().format();
            Classification finish = counted.result().classification();
            int home = Sides.home(counted.fixture());
            int away = Sides.away(counted.fixture());
            tallies.get(home).add(home, format, finish, card.home(), card.away());
            tallies.get(away).add(away, format, finish, card.away(), card.home());
        }
        List<TieBreak> tieBreaks = List.of(
                TieBreak.byMost(club -> tallies.get(club).won),
                TieBreak.byMost(club -> tallies.get(club).fourDayWins),
                Standings.headToHead(finishes, points),
                level -> level.stream().allMatch(club -> tallies.get(club).netRunRate() != null)
                        ? Comparator.comparing(club -> tallies.get(club).netRunRate(), Comparator.reverseOrder())
                        : (_, _) -> 0);
        return new Counting() {
            @Override
            public List<TieBreak> tieBreaks() {
                return tieBreaks;
            }

            @Override
            public Standing.Detail detail(int clubId) {
                Tally tally = tallies.get(clubId);
                return new Row(tally.fourDayWins, tally.netRunRate());
            }
        };
    }

    private static final class Tally {
        private int won;
        private int fourDayWins;
        private int runsFor;
        private int ballsFor;
        private int runsAgainst;
        private int ballsAgainst;

        private void add(int clubId, CompetitionFormat format, Classification finish, SideScore own,
                         SideScore other) {
            boolean fourDay = CricketFormats.FOUR_DAY.equals(format);
            if (finish.status() != Classification.Status.FINISHED) {
                return;
            }
            if (finish.won(clubId)) {
                won++;
                fourDayWins += fourDay ? 1 : 0;
            }
            if (!fourDay) {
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
    }
}
