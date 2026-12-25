package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.career.Clubs;
import org.merrihurst.subtletungsten.league.cricket.records.Bests;
import org.merrihurst.subtletungsten.league.cricket.records.Records;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

/**
 * The lists of best performances as the records page and the season's review show them.
 */
final class BestsViews {

    private BestsViews() {
    }

    /**
     * @param figure  e.g. {@code 187*} or {@code 7 for 23}
     * @param who     who did it, or the side, for a total
     * @param details for whom, against whom and when, leaving out what the list already says
     * @param mine    whether it was the user's side's
     */
    record Row(int place, String figure, String who, String details, boolean mine) {
    }

    /**
     * One list under its heading, such as Highest scores.
     */
    record Board(String heading, List<Row> rows) {
    }

    /**
     * The lists of one format, or of one side.
     */
    record Group(String title, List<Board> boards) {
    }

    /**
     * What a list shows of a performance besides who did it, with the names already put to it.
     *
     * @param who   who did it, empty for a total
     * @param side  whether the list is a single side's, so the side needn't be said
     * @param when  the season or week, as the list wants it
     */
    record Shown(Bests.Kind kind, int value, int against, int wicket, String who, int clubId, int opponentId,
                 String when, boolean side) {
    }

    static String heading(Bests.Kind kind) {
        return switch (kind) {
            case SCORE -> "Highest scores";
            case FIGURES -> "Best figures";
            case MATCH_FIGURES -> "Best match figures";
            case PARTNERSHIP -> "Partnerships";
            case TOTAL -> "Highest totals";
        };
    }

    static String figure(Bests.Kind kind, int value, int against) {
        return switch (kind) {
            case SCORE, PARTNERSHIP -> value + (against == 1 ? "*" : "");
            case FIGURES, MATCH_FIGURES -> value + " for " + against;
            case TOTAL -> value + (against < 10 ? " for " + against : "");
        };
    }

    static Row row(int place, Shown s, Clubs names, OptionalInt mine) {
        String club = names.club(s.clubId()).name();
        String who = s.who().isEmpty() ? club : s.who();
        StringBuilder details = new StringBuilder();
        if (s.kind() == Bests.Kind.PARTNERSHIP) {
            details.append(Records.ordinal(s.wicket())).append(" wicket, ");
        }
        if (!s.side() && !s.who().isEmpty()) {
            details.append(club).append(' ');
        }
        details.append("v ").append(names.club(s.opponentId()).name()).append(", ").append(s.when());
        return new Row(place, figure(s.kind(), s.value(), s.against()), who, details.toString(),
                mine.isPresent() && mine.getAsInt() == s.clubId());
    }

    /**
     * @param side whether the list is a single side's
     * @return the list of the career's best performances, named
     */
    static Board board(Bests.Kind kind, List<Bests.Performance> top, Map<Integer, String> players, Clubs names,
                       OptionalInt mine, boolean side) {
        List<Row> rows = new ArrayList<>();
        for (Bests.Performance p : top) {
            String who = String.join(" and ", p.by().stream()
                    .map(id -> players.getOrDefault(id, "A former player")).toList());
            rows.add(row(rows.size() + 1, new Shown(kind, p.value(), p.against(), p.wicket(), who, p.clubId(),
                    p.opponentId(), String.valueOf(p.season()), side), names, mine));
        }
        return new Board(heading(kind), rows);
    }
}
