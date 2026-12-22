package org.merrihurst.subtletungsten.league.cricket.records;

import org.merrihurst.career.Career;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.Division;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.stream.Collectors;

/**
 * The records of the user's club, and of the competitions it plays in, that have been broken lately, which the hub
 * shows the user once ({@code docs/record-books.md}, "Breaking a record"). Nothing is saved for them: a list of
 * {@link Bests} keeps when each of its performances was made, so the best was a record broken if it went above one
 * made before it.
 */
public final class BrokenRecords {

    private BrokenRecords() {
    }

    /**
     * One record broken.
     *
     * @param text   what it is and who broke it, in a sentence
     * @param season the year it was broken
     * @param week   the week of the season
     */
    public record Broken(String text, int season, int week) {
        public Broken {
            Objects.requireNonNull(text, "text");
        }

        /**
         * @return when it was broken, as one number that orders them, which {@code recordsBroken.js} compares. A season
         * has far fewer than a hundred weeks, so the week never runs into the season
         */
        public int stamp() {
            return season * 100 + week;
        }
    }

    /**
     * @param career the career, with the user's game as {@code WomensSeason.forUser} gives it
     * @return the records of the user's club, its division and the cup broken in this season or the last, which stand
     * still, in the order the lists were started. None if the user has no club
     */
    public static List<Broken> of(Career career, Clubs clubs) {
        OptionalInt managed = career.userClub();
        if (managed.isEmpty() || !career.sport().extensions().contains(Bests.EXTENSION)) {
            return List.of();
        }
        int club = managed.getAsInt();
        Category category = career.userCategory();
        Division division = career.competition().divisions().get(club);
        Map<Integer, String> players = Records.names(career);
        List<Broken> broken = new ArrayList<>();
        for (Bests.Board board : career.extension(Bests.EXTENSION).boards()) {
            Bests.Key key = board.key();
            String whose = whose(key, club, category, division, career, clubs);
            if (whose == null || board.top().isEmpty()) {
                continue;
            }
            Bests.Performance best = board.top().getFirst();
            if (best.season() >= career.season() - 1 && best.value() >= key.kind().floor(key.format())
                    && board.top().stream().anyMatch(p -> stamp(p) < stamp(best))) {
                broken.add(new Broken(describe(key, best, whose, players, clubs), best.season(), best.week()));
            }
        }
        return List.copyOf(broken);
    }

    /**
     * @return whose records a list is, in the possessive, if it's the user's club's or one of the competitions it
     * plays in, or else {@code null}
     */
    private static String whose(Bests.Key key, int club, Category category, Division division, Career career,
                                Clubs clubs) {
        if (key.category() != category) {
            return null;
        }
        return switch (key.reach()) {
            case CLUB -> key.club() == club ? clubs.club(club).name() + "'s" : null;
            case COMPETITION -> Bests.CUP.equals(key.competition())
                    ? "The " + career.sport().structure().cupName(category) + "'s"
                    : division != null && division.name().equals(key.competition())
                    ? capitalised(division.inSentence()) + "'s" : null;
            default -> null;
        };
    }

    private static int stamp(Bests.Performance performance) {
        return performance.season() * 100 + performance.week();
    }

    private static String describe(Bests.Key key, Bests.Performance best, String whose, Map<Integer, String> players,
                                   Clubs clubs) {
        String game = (key.category() == Category.WOMEN ? "women's " : "")
                + CricketFormats.pick(key.format(), "four-day", "one-day", "T20");
        String who = best.by().stream().map(id -> players.getOrDefault(id, "A former player"))
                .collect(Collectors.joining(" and "));
        String side = clubs.club(best.clubId()).name();
        // A club's own list needn't say who it was for
        String forSide = key.reach() == Bests.Reach.CLUB ? "" : " for " + side;
        String against = " against " + clubs.club(best.opponentId()).name();
        return switch (key.kind()) {
            case SCORE -> whose + " highest " + game + " score: " + who + ", " + best.value()
                    + (best.against() == 1 ? " not out" : "") + forSide + against;
            case FIGURES -> whose + " best " + game + " figures: " + who + ", " + best.value() + " for "
                    + best.against() + forSide + against;
            case MATCH_FIGURES -> whose + " best " + game + " match figures: " + who + ", " + best.value() + " for "
                    + best.against() + forSide + against;
            case PARTNERSHIP -> whose + " highest " + game + " partnership: " + who + ", " + best.value()
                    + (best.against() == 1 ? " unbroken" : "") + " for the " + Records.ordinal(best.wicket())
                    + " wicket" + forSide + against;
            case TOTAL -> whose + " highest " + game + " total: "
                    + (key.reach() == Bests.Reach.CLUB ? "" : side + "'s ") + best.value()
                    + (best.against() >= 10 ? " all out" : " for " + best.against()) + against;
        };
    }

    private static String capitalised(String words) {
        return words.isEmpty() ? words : Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }
}
