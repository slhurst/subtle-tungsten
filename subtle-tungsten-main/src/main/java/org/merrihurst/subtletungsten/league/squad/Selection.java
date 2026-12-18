package org.merrihurst.subtletungsten.league.squad;

import org.merrihurst.subtletungsten.league.cricket.Cricketer;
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
 * @param captainId who captains, or {@code null} for whoever of the XI would best captain it (see
 *                  {@link Team#bestCaptain}), as the computer's selectors choose and a career saved before captains
 *                  reads
 */
public record Selection(List<Integer> squad, List<Integer> xi, int keeperId, Integer captainId) {
    public Selection {
        squad = List.copyOf(squad);
        xi = List.copyOf(xi);
        if (!xi.contains(keeperId)) {
            throw new IllegalArgumentException("The keeper " + keeperId + " isn't in the XI");
        }
        if (captainId != null && !xi.contains(captainId)) {
            throw new IllegalArgumentException("The captain " + captainId + " isn't in the XI");
        }
    }

    /**
     * A selection whose captain is whoever of the XI would best captain it.
     */
    public Selection(List<Integer> squad, List<Integer> xi, int keeperId) {
        this(squad, xi, keeperId, null);
    }

    /**
     * The side as the club captain, if they play, leads it. A club captain captains whenever they're in the XI, so
     * they take the place of whoever was chosen for the fixture; one who isn't picked leaves the fixture's choice as
     * it was.
     *
     * @param clubCaptain the id of the club's appointed captain, or {@code null} if it has none
     */
    public Selection captainedBy(Integer clubCaptain) {
        return clubCaptain == null || !xi.contains(clubCaptain) || clubCaptain.equals(captainId) ? this
                : new Selection(squad, xi, keeperId, clubCaptain);
    }

    /**
     * @return the id of who captains: the one chosen, or whoever of the XI would best captain it, or {@code null} if
     * nobody would (see {@link Team#bestCaptain})
     */
    public Integer captainIn(List<Candidate> roster) {
        if (captainId != null) {
            return captainId;
        }
        Map<Integer, Candidate> candidates = byId(roster);
        Player best = Team.bestCaptain(xi.stream().map(id -> Cricketer.player(candidates.get(id).player())).toList());
        return best == null ? null
                : xi.stream().filter(id -> Cricketer.player(candidates.get(id).player()).equals(best)).findFirst().orElseThrow();
    }

    /**
     * @param roster the club's players, with their condition
     * @return the match squad, whose default XI is the selected one
     */
    public Squad matchSquad(List<Candidate> roster, String name, long id) {
        Map<Integer, Player> players = byId(roster).entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, e -> Cricketer.player(e.getValue().player())));
        return new Squad(squad.stream().map(players::get).toList(), name, id,
                xi.stream().map(player -> players.get(player).name()).collect(Collectors.toSet()));
    }

    /**
     * @return the XI as the match engine plays it, in each player's form for the day, drawn in batting order
     */
    public Team team(List<Candidate> roster, String name, long id, RandomGenerator random) {
        Map<Integer, Candidate> candidates = byId(roster);
        List<Player> players = xi.stream().map(candidates::get)
                .map(c -> Cricketer.player(c.player()).withForm(c.condition().matchForm(random)))
                .toList();
        Team team = new Team(players, name, id, players.get(xi.indexOf(keeperId)));
        return team.captainedBy(captainId == null ? Team.bestCaptain(players) : players.get(xi.indexOf(captainId)));
    }

    private static Map<Integer, Candidate> byId(List<Candidate> roster) {
        Function<Candidate, LeaguePlayer> player = Candidate::player;
        return roster.stream().collect(Collectors.toMap(player.andThen(LeaguePlayer::id), Function.identity()));
    }
}
