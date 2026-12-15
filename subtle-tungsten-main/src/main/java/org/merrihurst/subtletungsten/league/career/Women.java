package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.market.MarketState;
import org.merrihurst.subtletungsten.league.world.ClubRoster;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * The women's game in a career ({@code docs/womens-cricket.md}): its pyramid, its market and the sides outside it.
 * It's kept apart from the men's, so that nothing that walks the men's divisions or market meets a woman, until each
 * part of the career has been taught what a women's side is.
 *
 * @param divisions where each women's side in the pyramid plays, by side id ({@code ClubIds.sideOf})
 * @param market    the women's players, the pyramid's sides' contracts with them, and those out of contract
 * @param outside   the women's sides outside the pyramid, which play as amateurs do, with their players
 */
public record Women(Map<Integer, Division> divisions, MarketState market, List<ClubRoster> outside) {

    /**
     * A career without women's sides yet, as one saved before there were any is until {@link WomensSides#found} gives
     * it its own.
     */
    public static final Women NONE = new Women(Map.of(), new MarketState(0, List.of(), List.of(), List.of(), List.of()),
            List.of());

    /**
     * The first id a woman can have. A men's player's is below it, so the men's ids, which a career hands out one
     * above the highest it has, are what they'd have been without women.
     */
    public static final int FIRST_PLAYER_ID = 5_000_000;

    public Women {
        divisions = Map.copyOf(divisions);
        Objects.requireNonNull(market, "market");
        outside = List.copyOf(outside);
    }

    /**
     * @return whether the career has its women's sides
     */
    public boolean founded() {
        return !divisions.isEmpty() || !outside.isEmpty();
    }

    /**
     * @return every woman in the career: the pyramid's and the free agents, then those of the sides outside it
     */
    public Stream<LeaguePlayer> players() {
        return Stream.concat(market.players().stream(), outside.stream().flatMap(r -> r.players().stream()));
    }
}
