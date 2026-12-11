package org.merrihurst.subtletungsten.league;

import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.List;
import java.util.Objects;

/**
 * One club's XI for a fixture.
 *
 * @param name           the club's name, as the result's summary and the match call it
 * @param xi             the eleven, in batting order. Any form they carry from earlier matches is on
 *                       {@link LeaguePlayer#player()}, and the match's own draw is added to it
 * @param wicketkeeperId which of them keeps wicket, or {@code null} for the first in the order who can
 */
public record FixtureSide(int clubId, String name, List<LeaguePlayer> xi, Integer wicketkeeperId) {
    public FixtureSide {
        Objects.requireNonNull(name, "name");
        xi = List.copyOf(xi);
        if (xi.size() != 11) {
            throw new IllegalArgumentException(name + " need 11 players, not " + xi.size());
        }
        if (wicketkeeperId != null) {
            int id = wicketkeeperId;
            if (xi.stream().noneMatch(p -> p.id() == id && p.player().wicketkeeper())) {
                throw new IllegalArgumentException("Player " + id + " can't keep wicket for " + name);
            }
        }
    }

    /**
     * @return the XI as the match engine sees it, with the club's id as the team's
     */
    Team team() {
        List<Player> players = xi.stream().map(LeaguePlayer::player).toList();
        if (wicketkeeperId == null) {
            return new Team(players, name, clubId);
        }
        int id = wicketkeeperId;
        Player keeper = xi.stream().filter(p -> p.id() == id).findFirst().orElseThrow().player();
        return new Team(players, name, clubId, keeper);
    }
}
