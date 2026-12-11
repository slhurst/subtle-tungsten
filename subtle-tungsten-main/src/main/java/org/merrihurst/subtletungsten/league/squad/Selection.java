package org.merrihurst.subtletungsten.league.squad;

import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Squad;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

/**
 * A club's match squad and XI for a fixture.
 *
 * @param squad    the match squad's player ids, the XI first
 * @param xi       the XI's player ids, in batting order
 * @param keeperId who keeps wicket
 */
public record Selection(List<Integer> squad, List<Integer> xi, int keeperId) {
    public Selection {
        squad = List.copyOf(squad);
        xi = List.copyOf(xi);
        if (!xi.contains(keeperId)) {
            throw new IllegalArgumentException("The keeper " + keeperId + " isn't in the XI");
        }
    }

    /**
     * @param roster the club's players, with their condition
     * @return the match squad, whose default XI is the selected one
     */
    public Squad matchSquad(List<Candidate> roster, String name, long id) {
        Map<Integer, Player> players = byId(roster).entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, e -> e.getValue().player().player()));
        return new Squad(squad.stream().map(players::get).toList(), name, id,
                xi.stream().map(player -> players.get(player).name()).collect(Collectors.toSet()));
    }

    /**
     * @return the XI as the match engine plays it, in each player's form for the day, drawn in batting order
     */
    public Team team(List<Candidate> roster, String name, long id, RandomGenerator random) {
        Map<Integer, Candidate> candidates = byId(roster);
        List<Player> players = xi.stream().map(candidates::get)
                .map(c -> c.player().player().withForm(c.condition().matchForm(random)))
                .toList();
        return new Team(players, name, id, players.get(xi.indexOf(keeperId)));
    }

    private static Map<Integer, Candidate> byId(List<Candidate> roster) {
        Function<Candidate, LeaguePlayer> player = Candidate::player;
        return roster.stream().collect(Collectors.toMap(player.andThen(LeaguePlayer::id), Function.identity()));
    }
}
