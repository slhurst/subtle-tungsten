package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.history.History;
import org.merrihurst.subtletungsten.league.world.ClubRoster;
import org.merrihurst.subtletungsten.model.league.Club;
import org.merrihurst.subtletungsten.model.league.Ground;

import java.util.List;
import java.util.Optional;

/**
 * What the career generated that isn't in the static data: the cup's amateur clubs, their grounds and their squads.
 * They exist only for the cup, so nothing in the world changes them. The history is the League's before the career, for
 * the honours and records pages.
 */
public record World(List<Club> amateurClubs, List<Ground> amateurGrounds, List<ClubRoster> amateurRosters,
                    Optional<History> history) {

    public World {
        amateurClubs = List.copyOf(amateurClubs);
        amateurGrounds = List.copyOf(amateurGrounds);
        amateurRosters = List.copyOf(amateurRosters);
        history = history == null ? Optional.empty() : history;
    }

    public Optional<Club> amateur(int clubId) {
        return amateurClubs.stream().filter(c -> c.id() == clubId).findFirst();
    }

    public Optional<Ground> amateurGround(int clubId) {
        return amateurGrounds.stream().filter(g -> g.clubId() == clubId).findFirst();
    }

    public Optional<ClubRoster> amateurRoster(int clubId) {
        return amateurRosters.stream().filter(r -> r.clubId() == clubId).findFirst();
    }
}
