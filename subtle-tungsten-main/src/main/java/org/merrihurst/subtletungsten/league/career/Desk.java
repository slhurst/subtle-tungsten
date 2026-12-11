package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.market.Bid;
import org.merrihurst.subtletungsten.league.squad.Selection;
import org.merrihurst.subtletungsten.model.league.Fixture;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What the user has decided about their own club, for as long as it matters: the sides they've picked for fixtures yet to
 * be played, and the bids other clubs have made for their players, which lapse when the window moves on.
 *
 * @param picks     each picked side, by the id of the fixture it's for
 * @param approaches the bids for the user's players that are waiting for an answer, the highest of each player's only
 */
public record Desk(Map<Long, Selection> picks, List<Bid> approaches) {

    public static final Desk EMPTY = new Desk(Map.of(), List.of());

    public Desk {
        picks = picks == null ? Map.of() : Map.copyOf(picks);
        approaches = approaches == null ? List.of() : List.copyOf(approaches);
    }

    public Desk withPick(long fixtureId, Selection selection) {
        Map<Long, Selection> updated = new HashMap<>(picks);
        updated.put(fixtureId, selection);
        return new Desk(updated, approaches);
    }

    public Desk withoutPick(long fixtureId) {
        Map<Long, Selection> updated = new HashMap<>(picks);
        updated.remove(fixtureId);
        return new Desk(updated, approaches);
    }

    public Desk withApproaches(List<Bid> newApproaches) {
        return new Desk(picks, newApproaches);
    }

    /**
     * @return the desk once the fixtures have been played, which their picks were for
     */
    public Desk afterPlaying(List<Fixture> played) {
        Map<Long, Selection> updated = new HashMap<>(picks);
        played.forEach(f -> updated.remove(f.id()));
        return new Desk(updated, approaches);
    }

    /**
     * @return the approaches with the highest bid for each player, highest first
     */
    public static List<Bid> best(List<Bid> bids) {
        Map<Integer, Bid> highest = new HashMap<>();
        bids.forEach(b -> highest.merge(b.playerId(), b, (x, y) -> y.fee() > x.fee() ? y : x));
        return highest.values().stream().sorted(java.util.Comparator.comparingLong(Bid::fee).reversed()
                .thenComparingInt(Bid::playerId)).toList();
    }
}
