package org.merrihurst.career.world;

import org.merrihurst.career.model.Contract;
import org.merrihurst.career.model.LeaguePlayer;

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
