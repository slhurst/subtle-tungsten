package org.merrihurst.career.squad;

import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.sport.StatBook;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * An award a player has won, counted for each season and competition it was won in.
 *
 * @param division the division, or {@code null} for the cup
 * @param count    how many times, which is more than one only for a match award
 */
public record Accolade(int season, Division division, Kind kind, int count) {

    public enum Kind {
        PLAYER_OF_THE_SEASON("Player of the Season"),
        YOUNG_PLAYER("Young Player of the Season"),
        TEAM_OF_THE_SEASON("Team of the Season"),
        PLAYER_OF_THE_MATCH("Player of the match");

        private final String label;

        Kind(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    /**
     * @return every player's accolades, by player id, with one more of the kind
     */
    public static Map<Integer, List<Accolade>> plus(Map<Integer, List<Accolade>> accolades, int playerId, int season,
                                                    Division division, Kind kind) {
        Map<Integer, List<Accolade>> updated = new HashMap<>(accolades);
        add(updated, playerId, season, division, kind);
        return ById.copyOf(updated);
    }

    private static void add(Map<Integer, List<Accolade>> accolades, int playerId, int season, Division division,
                            Kind kind) {
        List<Accolade> theirs = new ArrayList<>(accolades.getOrDefault(playerId, List.of()));
        boolean counted = false;
        for (int i = 0; i < theirs.size() && !counted; i++) {
            Accolade a = theirs.get(i);
            if (a.season() == season && a.division() == division && a.kind() == kind) {
                theirs.set(i, new Accolade(season, division, kind, a.count() + 1));
                counted = true;
            }
        }
        if (!counted) {
            theirs.add(new Accolade(season, division, kind, 1));
        }
        accolades.put(playerId, List.copyOf(theirs));
    }

    /**
     * Adds the fixture's player of the match to the accolades given, rather than to a copy of every player's, which a
     * week's hundreds of fixtures would each make.
     *
     * @param accolades every player's, by player id, which is changed
     * @param book      the sport's, which says who stood out
     */
    public static void add(Map<Integer, List<Accolade>> accolades, Fixture fixture, FixtureResult result,
                           StatBook book) {
        book.standout(fixture, result).ifPresent(p -> add(accolades, p.playerId(), fixture.season(),
                fixture.division(), Kind.PLAYER_OF_THE_MATCH));
    }
}
