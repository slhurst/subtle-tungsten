package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.SuperOver;
import org.merrihurst.subtletungsten.model.SuperOvers;
import org.merrihurst.subtletungsten.model.TieBreak;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.ArrayList;
import java.util.List;

/**
 * What the pages say of a tied match's super overs: the page a super over starts from, where the user names their
 * batters, and the part of a match's end page that leads to the next one or says how they settled it.
 */
final class SuperOverPage {

    private static final List<String> PLACES = List.of("Opens, facing first", "Opens, at the other end",
            "In at the first wicket");

    private SuperOverPage() {
    }

    /**
     * The page before a super over.
     *
     * @param saveWarning     what to tell the user if the match isn't being saved, if it isn't
     * @param heading         which super over it is
     * @param battingFirst    whether the user's side bats first
     * @param places          the batters to name, in the order they go in
     * @param oppositionThree who the other side sends in, in order
     * @param ruledOut        what an earlier super over has ruled out, if there's been one
     * @param error           why the batters named were refused, if they were
     */
    record Page(long matchId, String saveWarning, String heading, String playerTeam, String oppositionTeam,
                boolean battingFirst, List<Place> places, List<Batter> oppositionThree, String ruledOut,
                String error) {
    }

    /**
     * A place in the order to fill.
     *
     * @param field   the id of its choice
     * @param choices who may fill it
     */
    record Place(String field, String label, List<Choice> choices) {
    }

    record Choice(String name, int rating, boolean chosen) {
    }

    record Batter(String name, int rating) {
    }

    /**
     * @param named the batters to show as chosen, or none for the side's best
     * @param error why they were refused, if they were
     */
    static Page of(Match superOver, List<String> named, String error, String saveWarning) {
        SuperOver rules = superOver.superOver();
        Team mine = superOver.playerTeam();
        List<Player> eligible = rules.eligible(mine);
        List<String> chosen = named.size() == SuperOver.BATTERS ? named
                : rules.best(mine).stream().map(Player::name).toList();
        List<Place> places = new ArrayList<>();
        for (int i = 0; i < SuperOver.BATTERS; i++) {
            String inPlace = chosen.get(i);
            places.add(new Place("batter" + (i + 1), PLACES.get(i), eligible.stream()
                    .map(p -> new Choice(p.name(), rating(p), p.name().equals(inPlace))).toList()));
        }
        return new Page(superOver.id(), saveWarning, heading(rules.number()), mine.name(),
                superOver.opposingTeam().name(), rules.battingFirstId() == mine.id(), places,
                rules.best(superOver.opposingTeam()).stream().map(p -> new Batter(p.name(), rating(p))).toList(),
                rules.number() == 1 ? null
                        : "Nobody out in an earlier super over can bat, and nobody who bowled one can bowl.", error);
    }

    private static int rating(Player player) {
        return player.battingAttributes().overallRating();
    }

    private static String heading(int number) {
        return number == 1 ? "Super over" : "Super over " + number;
    }

    /**
     * What a match's end page offers after a tie, or says of the super overs that followed one.
     *
     * @param tiedMatchId the match they settle
     * @param offer       what the button that plays the next one says, or {@code null} if there's none to play
     * @param note        what's to come, or how they came out, or {@code null} if the headline says so
     * @param required    whether the career waits for it, so there's nothing else to go on to
     * @param after       whether this is a super over's own end page, which leads back to the match
     */
    record Panel(long tiedMatchId, String offer, String note, boolean required, boolean after) {
    }

    /**
     * @param shown the match whose end page it is: the one the super overs settle, or one of them
     * @return what the page says of super overs, or {@code null} if it has nothing to say
     */
    static Panel panel(Match shown, SuperOvers superOvers) {
        long tied = superOvers.match().id();
        boolean after = shown.isSuperOver();
        if (superOvers.due()) {
            boolean another = !superOvers.played().isEmpty();
            boolean underWay = superOvers.underWay().isPresent();
            String offer = underWay ? "Carry on with the super over"
                    : another ? "Play another super over" : "Play the super over";
            String note = another && !underWay ? "That's level too, so there's another super over."
                    : superOvers.awaited() ? "The tie has to have a winner, so it goes to a super over."
                    : "You can settle it with a super over.";
            return new Panel(tied, offer, note, superOvers.awaited(), after);
        }
        if (superOvers.played().isEmpty()) {
            return null;
        }
        String note = superOvers.allTied() && superOvers.match().tieBreak().rule()
                == TieBreak.Rule.MUST_BE_SETTLED
                ? "Every super over was tied, so a bowl-out settles it."
                // The settled match's own headline already says who won
                : after || superOvers.winner().isEmpty() ? superOvers.summary() + "." : null;
        return new Panel(tied, null, note, false, after);
    }
}
