package org.merrihurst.subtletungsten.league.world;

import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.List;

/**
 * A club's players and their contracts with it.
 */
public record ClubRoster(int clubId, List<LeaguePlayer> players, List<Contract> contracts) {
    public ClubRoster {
        players = List.copyOf(players);
        contracts = List.copyOf(contracts);
    }
}
