package org.merrihurst.subtletungsten.league.market;

import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
    public Map<Integer, String> names() {
        Map<Integer, String> names = new HashMap<>();
        players.forEach(p -> names.put(p.id(), p.name()));
        return names;
    }

    public MarketState withPlayers(List<LeaguePlayer> newPlayers) {
        return new MarketState(season, newPlayers, clubs, contracts, loans);
    }

    public MarketState withContracts(List<Contract> newContracts) {
        return new MarketState(season, players, clubs, newContracts, loans);
    }
}
