package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Follows an innings' partnerships ball by ball, so that the record book and the moment that goes past a record count
 * them alike. A partnership ends with a wicket, or when one of the pair leaves without one (retiring), after which the
 * pair that goes on starts afresh for the same wicket. Extras are part of it.
 */
public final class PartnershipTally {

    private static final int WICKETS = 10;

    /**
     * @param wicket   which wicket it's for, from 1 to 10
     * @param runs     what it has made
     * @param unbroken whether no wicket has ended it
     */
    public record Stand(int wicket, Player first, Player second, int runs, boolean unbroken) {
    }

    private final List<Stand> ended = new ArrayList<>();
    private Player first;
    private Player second;
    private int runs;
    private int wickets;

    /**
     * @return the partnership the ball was part of, as it stands after it
     */
    public Stand add(BallResult ball) {
        Player batter = ball.batter();
        Player partner = ball.nonStriker();
        if (first != null && partner != null && !samePair(batter, partner)) {
            end(true);
        }
        if (first == null) {
            first = batter;
            second = partner == null ? batter : partner;
        }
        runs += ball.runs();
        Stand stand = new Stand(Math.min(WICKETS, wickets + 1), first, second, runs, !ball.wicket());
        if (ball.wicket()) {
            end(false);
            wickets++;
        }
        return stand;
    }

    /**
     * @return every partnership that has scored, in the order they were made, the one still going last
     */
    public List<Stand> stands() {
        List<Stand> all = new ArrayList<>(ended);
        if (first != null && runs > 0) {
            all.add(new Stand(Math.min(WICKETS, wickets + 1), first, second, runs, true));
        }
        return all;
    }

    private boolean samePair(Player batter, Player partner) {
        return Objects.equals(batter, first) && Objects.equals(partner, second)
                || Objects.equals(batter, second) && Objects.equals(partner, first);
    }

    private void end(boolean unbroken) {
        if (runs > 0) {
            ended.add(new Stand(Math.min(WICKETS, wickets + 1), first, second, runs, unbroken));
        }
        first = null;
        second = null;
        runs = 0;
    }
}
