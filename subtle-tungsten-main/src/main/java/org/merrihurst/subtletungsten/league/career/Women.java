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
 * The women's game in a career ({@code docs/womens-cricket.md}): its competition, its market and the sides outside
 * the pyramid. It's kept apart from the men's, so that nothing that walks the men's divisions or market meets a woman,
 * until each part of the career has been taught what a women's side is; a part that has can look at the women's game
 * as a career of its own.
 *
 * @param competition where each women's side in the pyramid plays, by side id ({@code ClubIds.sideOf}), and its
 *                    fixtures, results and honours
 * @param market      the women's players, the pyramid's sides' contracts with them, and those out of contract
 * @param outside     the women's sides outside the pyramid, which play as amateurs do, with their players
 */
public record Women(Competition competition, MarketState market, List<ClubRoster> outside) {

    /**
     * A career without women's sides yet, as one saved before there were any is until {@link WomensSides#found} gives
     * it its own.
     */
    public static final Women NONE = new Women(Women.competition(Map.of()),
            new MarketState(0, List.of(), List.of(), List.of(), List.of()), List.of());

    /**
     * The first id a woman can have. A men's player's is below it, so the men's ids, which a career hands out one
     * above the highest it has, are what they'd have been without women.
     */
    public static final int FIRST_PLAYER_ID = 5_000_000;

    /**
     * The first id a women's fixture can have, for the same reason: a fixture's id seeds its draws and names its match.
     * A result is told to be the women's by its id alone ({@link WomensSeason#isWomens}), so the men's must stay below.
     */
    public static final long FIRST_FIXTURE_ID = 500_000_000;

    public Women {
        Objects.requireNonNull(competition, "competition");
        Objects.requireNonNull(market, "market");
        outside = List.copyOf(outside);
    }

    /**
     * @return the women's game with its market changed
     */
    public Women withMarket(MarketState newMarket) {
        return new Women(competition, newMarket, outside);
    }

    /**
     * @return a women's competition before anything has been played in it
     */
    static Competition competition(Map<Integer, Division> divisions) {
        return competition(divisions, List.of());
    }

    /**
     * @param honours the Women's League's past
     */
    static Competition competition(Map<Integer, Division> divisions, List<Honour> honours) {
        return new Competition(divisions, List.of(), List.of(), List.of(), CupState.start(), List.of(),
                FIRST_FIXTURE_ID, honours);
    }

    /**
     * @return where each women's side in the pyramid plays, by side id
     */
    public Map<Integer, Division> divisions() {
        return competition.divisions();
    }

    /**
     * @return whether the career has its women's sides
     */
    public boolean founded() {
        return !divisions().isEmpty() || !outside.isEmpty();
    }

    /**
     * @return every woman in the career: the pyramid's and the free agents, then those of the sides outside it
     */
    public Stream<LeaguePlayer> players() {
        return Stream.concat(market.players().stream(), outside.stream().flatMap(r -> r.players().stream()));
    }
}
