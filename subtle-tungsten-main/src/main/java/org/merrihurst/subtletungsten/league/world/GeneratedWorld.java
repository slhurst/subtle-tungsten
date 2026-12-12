package org.merrihurst.subtletungsten.league.world;

import org.merrihurst.subtletungsten.model.league.Club;
import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.Ground;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Everything generated for a new career: its amateur clubs, their grounds, every club's roster and the free agents.
 *
 * @param rosters    the county and city clubs' and then the amateurs'
 * @param freeAgents the players without a club when the career starts
 */
public record GeneratedWorld(List<Club> amateurClubs, List<Ground> amateurGrounds, List<ClubRoster> rosters,
                             List<LeaguePlayer> freeAgents) {
    public GeneratedWorld {
        amateurClubs = List.copyOf(amateurClubs);
        amateurGrounds = List.copyOf(amateurGrounds);
        rosters = List.copyOf(rosters);
        freeAgents = List.copyOf(freeAgents);
    }

    /**
     * @throws java.util.NoSuchElementException if the club has no roster
     */
    public ClubRoster roster(int clubId) {
        return rosters.stream().filter(r -> r.clubId() == clubId).findFirst().orElseThrow();
    }

    /**
     * @return the players of every roster, and then the free agents
     */
    public List<LeaguePlayer> players() {
        List<LeaguePlayer> players = new ArrayList<>(rosters.stream().flatMap(r -> r.players().stream()).toList());
        players.addAll(freeAgents);
        return players;
    }

    public List<Contract> contracts() {
        return rosters.stream().flatMap(r -> r.contracts().stream()).toList();
    }

    /**
     * @return every player's name, in a new set that can be added to, for generating more players
     */
    public Set<String> names() {
        return players().stream().map(p -> p.player().name()).collect(Collectors.toCollection(HashSet::new));
    }

    /**
     * @return an id no player has, and from which none do
     */
    public int nextPlayerId() {
        return players().stream().mapToInt(LeaguePlayer::id).max().orElse(0) + 1;
    }
}
