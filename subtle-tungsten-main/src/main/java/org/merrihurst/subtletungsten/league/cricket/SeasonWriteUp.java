package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.BoardReport;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.board.UserSeason;
import org.merrihurst.career.competition.ClubMove;
import org.merrihurst.career.honours.Honour;
import org.merrihurst.subtletungsten.league.cricket.records.Bests;
import org.merrihurst.subtletungsten.league.cricket.records.Records;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * The press's written review of a finished season ({@code docs/press.md}), made from the season's honours and, if the
 * user had a job, their entry for it. It's worked out whenever it's read, so every season that kept a
 * {@link SeasonReview} has one. The review is of the men's season, like the page it's on; a women's side's manager
 * still has their own side's finish told.
 */
public final class SeasonWriteUp {

    private SeasonWriteUp() {
    }

    /**
     * @param yours the user's season, if they had a job then
     * @return the paragraphs, none for a season that kept no review
     */
    public static List<String> of(Honour honour, Optional<UserSeason> yours, Clubs names) {
        SeasonReview review = SeasonReview.of(honour);
        if (review == null) {
            return List.of();
        }
        List<String> paragraphs = new ArrayList<>();
        honours(honour, names).ifPresent(paragraphs::add);
        movement(honour, names).ifPresent(paragraphs::add);
        players(review, names).ifPresent(paragraphs::add);
        bests(review, names).ifPresent(paragraphs::add);
        yours.map(season -> yours(season, honour, review, names)).ifPresent(paragraphs::add);
        return List.copyOf(paragraphs);
    }

    private static Optional<String> honours(Honour honour, Clubs names) {
        List<String> said = new ArrayList<>();
        Integer champions = honour.champions().get(CountyPyramid.ONE);
        List<SeasonReview.Row> top = SeasonReview.of(honour).tables().getOrDefault(CountyPyramid.ONE, List.of());
        if (champions != null) {
            String name = names.club(champions).name();
            if (top.size() > 1) {
                int margin = top.get(0).points() - top.get(1).points();
                String second = names.club(top.get(1).clubId()).name();
                said.add(margin == 0 ? name + " are county champions, level on points with " + second + "."
                        : name + " are county champions, " + margin + (margin == 1 ? " point" : " points")
                        + " clear of " + second + ".");
            } else {
                said.add(name + " are county champions.");
            }
        }
        if (honour.cupWinner() != 0) {
            String winner = names.club(honour.cupWinner()).name();
            said.add(champions != null && champions == honour.cupWinner()
                    ? winner + " completed the double with the Challenge Cup."
                    : winner + " lifted the Challenge Cup.");
        }
        return said.isEmpty() ? Optional.empty() : Optional.of(String.join(" ", said));
    }

    private static Optional<String> movement(Honour honour, Clubs names) {
        List<String> up = moved(honour, ClubMove.Reason.PROMOTED, names);
        List<String> down = moved(honour, ClubMove.Reason.RELEGATED, names);
        List<String> said = new ArrayList<>();
        if (!up.isEmpty()) {
            said.add("Going up: " + list(up) + ".");
        }
        if (!down.isEmpty()) {
            said.add("Going down: " + list(down) + ".");
        }
        return said.isEmpty() ? Optional.empty() : Optional.of(String.join(" ", said));
    }

    private static List<String> moved(Honour honour, ClubMove.Reason reason, Clubs names) {
        return honour.moves().stream().filter(m -> m.reason() == reason)
                .map(m -> names.club(m.clubId()).name()).toList();
    }

    private static Optional<String> players(SeasonReview review, Clubs names) {
        String said = review.awards().stream().map(a -> {
            String club = a.clubId() == 0 ? "" : " of " + names.club(a.clubId()).name();
            return switch (a.title()) {
                case SeasonReview.TOP_RUN_SCORER -> a.player() + club + " was the season's leading run-scorer with " + a.figure()
                        + ".";
                case SeasonReview.TOP_WICKET_TAKER -> a.player() + club + " led the bowlers with " + a.figure() + ".";
                default -> "";
            };
        }).filter(s -> !s.isEmpty()).collect(Collectors.joining(" "));
        return said.isEmpty() ? Optional.empty() : Optional.of(said);
    }

    /**
     * The four-day season's best innings, figures and stand, which are the ones the game remembers longest.
     */
    private static Optional<String> bests(SeasonReview review, Clubs names) {
        List<String> said = new ArrayList<>();
        top(review, Bests.Kind.SCORE, 0).ifPresent(b -> said.add("The best four-day innings was " + b.who() + "'s "
                + score(b) + " for " + names.club(b.clubId()).name() + " against "
                + names.club(b.opponentId()).name() + "."));
        top(review, Bests.Kind.FIGURES, 0).ifPresent(b -> said.add(b.who() + " had the best figures, " + b.value()
                + " for " + b.against() + " for " + names.club(b.clubId()).name() + "."));
        top(review, Bests.Kind.PARTNERSHIP, 0).ifPresent(b -> said.add(b.who() + " put on the biggest stand, "
                + score(b) + " for the " + Records.ordinal(b.wicket()) + " wicket."));
        return said.isEmpty() ? Optional.empty() : Optional.of(String.join(" ", said));
    }

    private static Optional<SeasonReview.Best> top(SeasonReview review, Bests.Kind kind, int clubId) {
        SeasonReview.BestList list = review.best(kind, CricketFormats.FOUR_DAY, clubId);
        return list == null ? Optional.empty() : Optional.of(list.top().getFirst());
    }

    private static String score(SeasonReview.Best best) {
        return best.value() + (best.against() == 1 ? " not out" : "");
    }

    private static String yours(UserSeason season, Honour honour, SeasonReview review, Clubs names) {
        String club = names.club(season.clubId()).name();
        List<String> said = new ArrayList<>();
        String finish = BoardReport.ordinal(season.finalPosition()) + " of " + season.clubsInDivision();
        Optional<SeasonReview.Row> row = SeasonReview.of(honour).tables().getOrDefault(season.division(), List.of()).stream()
                .filter(r -> r.clubId() == season.clubId()).findFirst();
        said.add(club + " finished " + finish + " in " + season.division().inSentence()
                + row.map(r -> ", winning " + r.won() + " and losing " + r.lost() + " of " + r.played()).orElse("")
                + ".");
        if (season.champions()) {
            said.add("They go down in the books as champions.");
        } else if (season.promoted()) {
            said.add("Promotion is theirs, and a harder league waits.");
        } else if (season.relegated()) {
            said.add("Relegation will take some getting over.");
        }
        if (season.cupWinner()) {
            said.add("The cup is in the cabinet too.");
        }
        if (season.targetFinish() > 0) {
            int better = season.targetFinish() - season.finalPosition();
            said.add(better > 0 ? "That beat what the board asked for."
                    : better == 0 ? "That is exactly what the board asked for."
                    : "The board had wanted " + BoardReport.ordinal(season.targetFinish()) + ".");
        }
        top(review, Bests.Kind.SCORE, season.clubId()).ifPresent(b -> said.add("Their best four-day innings was "
                + b.who() + "'s " + score(b) + "."));
        top(review, Bests.Kind.FIGURES, season.clubId()).ifPresent(b -> said.add("Their best figures were "
                + b.who() + "'s " + b.value() + " for " + b.against() + "."));
        return String.join(" ", said);
    }

    private static String list(List<String> names) {
        return names.size() == 1 ? names.getFirst()
                : String.join(", ", names.subList(0, names.size() - 1)) + " and " + names.getLast();
    }
}
