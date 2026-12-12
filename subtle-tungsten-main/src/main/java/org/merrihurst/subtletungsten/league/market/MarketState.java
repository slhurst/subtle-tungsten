package org.merrihurst.subtletungsten.league.market;

import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.List;

/**
 * Everything the market works from. A career need only keep the contracts and loans from it: the players and clubs are
 * the caller's.
 *
 * @param season the season being played, or about to be
 */
public record MarketState(int season, List<LeaguePlayer> players, List<MarketClub> clubs, List<Contract> contracts,
                          List<PlayerLoan> loans) {
    public MarketState {
        players = List.copyOf(players);
        clubs = List.copyOf(clubs);
        contracts = List.copyOf(contracts);
        loans = List.copyOf(loans);
    }

    /**
     * @return each player's name by id, for callers that look up many
     */
    public java.util.Map<Integer, String> names() {
        java.util.Map<Integer, String> names = new java.util.HashMap<>();
        players.forEach(p -> names.put(p.id(), p.player().name()));
        return names;
    }
}
