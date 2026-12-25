package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.model.Difficulty;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.List;
import java.util.Objects;

/**
 * One club's XI for a fixture.
 *
 * @param name           the club's name, as the result's summary and the match call it
 * @param xi             the eleven, or as many as the club could find ({@link Team#FEWEST} at least), in batting order. Any form they carry from earlier matches is on
 *                       {@link LeaguePlayer#player()}, and the match's own draw is added to it
 * @param wicketkeeperId which of them keeps wicket, who stands in if none of them is a keeper, or {@code null} for the first in the order who can
 * @param reserves       the rest of the match squad, who can replace a concussed batter, in the order the selectors
 *                       would turn to them
 * @param captainId      which of them captains, or {@code null} for whoever would best captain them (see
 *                       {@link Team#bestCaptain}). Every club's side has a captain
 * @param captaincy      how well the computer's captain plays for this side, which only the user's opponents vary
 */
public record FixtureSide(int clubId, String name, List<LeaguePlayer> xi, Integer wicketkeeperId,
                          List<LeaguePlayer> reserves, Integer captainId, Difficulty captaincy) {

    /**
     * A side whose calls are made as well as the computer ordinarily makes them.
     */
    public FixtureSide(int clubId, String name, List<LeaguePlayer> xi, Integer wicketkeeperId,
                       List<LeaguePlayer> reserves, Integer captainId) {
        this(clubId, name, xi, wicketkeeperId, reserves, captainId, Difficulty.NORMAL);
    }

    /**
     * A side captained by whoever would best captain it.
     */
    public FixtureSide(int clubId, String name, List<LeaguePlayer> xi, Integer wicketkeeperId,
                       List<LeaguePlayer> reserves) {
        this(clubId, name, xi, wicketkeeperId, reserves, null);
    }

    /**
     * A side with nobody in reserve, captained by whoever would best captain it.
     */
    public FixtureSide(int clubId, String name, List<LeaguePlayer> xi, Integer wicketkeeperId) {
        this(clubId, name, xi, wicketkeeperId, List.of());
    }

    public FixtureSide {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(captaincy, "captaincy");
        xi = List.copyOf(xi);
        reserves = List.copyOf(reserves);
        if (xi.size() < Team.FEWEST || xi.size() > Team.FULL) {
            throw new IllegalArgumentException(name + " need " + Team.FEWEST + " to " + Team.FULL + " players, not "
                    + xi.size());
        }
        if (wicketkeeperId != null) {
            int id = wicketkeeperId;
            // Somebody may only stand in as keeper for a side that has none
            boolean needsStandIn = xi.stream().noneMatch(p -> Cricketer.player(p).wicketkeeper());
            if (xi.stream().noneMatch(p -> p.id() == id && (needsStandIn || Cricketer.player(p).wicketkeeper()))) {
                throw new IllegalArgumentException("Player " + id + " can't keep wicket for " + name);
            }
        }
        if (captainId != null) {
            int id = captainId;
            if (xi.stream().noneMatch(p -> p.id() == id)) {
                throw new IllegalArgumentException("Player " + id + " isn't in the " + name + " XI to captain it");
            }
        }
    }

    /**
     * @return this side, its calls made by the computer's captain as well as the difficulty says
     */
    public FixtureSide withCaptaincy(Difficulty level) {
        return new FixtureSide(clubId, name, xi, wicketkeeperId, reserves, captainId, level);
    }

    /**
     * @return the reserves as the match engine sees them
     */
    List<Player> reservePlayers() {
        return reserves.stream().map(Cricketer::player).toList();
    }

    /**
     * @return the XI as the match engine sees it, with the club's id as the team's, and its captain
     */
    Team team() {
        // Only the match's copy of somebody standing in has the gloves: they're no keeper to the career
        List<Player> players = xi.stream().map(p -> wicketkeeperId != null && p.id() == wicketkeeperId
                ? Cricketer.player(p).withTheGloves() : Cricketer.player(p)).toList();
        Team team;
        if (wicketkeeperId == null) {
            team = new Team(players, name, clubId);
        } else {
            team = new Team(players, name, clubId, player(wicketkeeperId));
        }
        return team.captainedBy(captainId == null ? Team.bestCaptain(players) : player(captainId));
    }

    private Player player(int id) {
        return Cricketer.player(xi.stream().filter(p -> p.id() == id).findFirst().orElseThrow());
    }
}
