package org.merrihurst.subtletungsten.league.squad;

import org.merrihurst.subtletungsten.league.sport.StatBook;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;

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
        Map<Integer, List<Accolade>> updated = new HashMap<>(accolades);
        updated.put(playerId, List.copyOf(theirs));
        return ById.copyOf(updated);
    }

    /**
     * @param book the sport's, which says who stood out
     * @return the accolades with the fixture's player of the match added
     */
    public static Map<Integer, List<Accolade>> after(Map<Integer, List<Accolade>> accolades, Fixture fixture,
                                                     FixtureResult result, StatBook book) {
        return book.standout(fixture, result)
                .map(p -> plus(accolades, p.playerId(), fixture.season(), fixture.division(), Kind.PLAYER_OF_THE_MATCH))
                .orElse(accolades);
    }
}
