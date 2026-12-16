package org.merrihurst.subtletungsten.model.players;

import com.google.common.base.Preconditions;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * Teams are identified by {@code id} alone, so equality ignores the name and players.
 *
 * @param wicketkeeper who keeps wicket: one of the players able to, or {@code null} if the team has none
 * @param captain      who captains: one of the players, or {@code null} if nobody has been named, when the side plays
 *                     as every side did before captains were, its decisions all by the engine's rules of thumb
 */
public record Team(List<Player> players, String name, long id, Player wicketkeeper, Player captain) {
    public Team {
        Preconditions.checkArgument(players.size() == 11, "Teams have 11 players");
        if (wicketkeeper != null) {
            int index = players.indexOf(wicketkeeper);
            Preconditions.checkArgument(index >= 0 && players.get(index).wicketkeeper(),
                    "%s can't keep wicket for %s", wicketkeeper.name(), name);
            // The team's own copy of the player, which may differ from the one passed in, e.g. in form
            wicketkeeper = players.get(index);
        }
        if (captain != null) {
            int index = players.indexOf(captain);
            Preconditions.checkArgument(index >= 0, "%s isn't in the %s XI to captain it", captain.name(), name);
            captain = players.get(index);
        }
    }

    /**
     * A team with nobody named as captain.
     */
    public Team(List<Player> players, String name, long id, Player wicketkeeper) {
        this(players, name, id, wicketkeeper, null);
    }

    /**
     * @return the same team, captained by {@code captain}, or by nobody if it's {@code null}
     */
    public Team captainedBy(Player captain) {
        return new Team(players, name, id, wicketkeeper, captain);
    }

    /**
     * @return the same team, with each player replaced by what {@code change} makes of them, in the same order: the
     * same players, as players are equal by name, in form for a match, say. The keeper and captain are kept
     */
    public Team withEach(UnaryOperator<Player> change) {
        return new Team(players.stream().map(change).toList(), name, id, wicketkeeper, captain);
    }

    /**
     * A team kept for by the first wicketkeeper in the batting order, if it has one.
     */
    public Team(List<Player> players, String name, long id) {
        this(players, name, id, players.stream().filter(Player::wicketkeeper).findFirst().orElse(null));
    }

    /**
     * @return the XI with {@code in} in place of {@code out}, batting where they did. The keeper keeps wicket still,
     * unless it's them who is replaced, when the first wicketkeeper left in the order takes over. The captain captains
     * still, unless it's them who is replaced, when the best captain left takes over (see {@link #bestCaptain})
     * @throws IllegalArgumentException if {@code out} isn't in the XI, or {@code in} already is
     */
    public Team withReplacement(Player out, Player in) {
        int index = players.indexOf(out);
        Preconditions.checkArgument(index >= 0, "%s isn't in the %s XI", out.name(), name);
        Preconditions.checkArgument(!players.contains(in), "%s is already in the %s XI", in.name(), name);
        List<Player> replaced = new ArrayList<>(players);
        replaced.set(index, in);
        Team team = out.equals(wicketkeeper) ? new Team(List.copyOf(replaced), name, id)
                : new Team(List.copyOf(replaced), name, id, wicketkeeper);
        if (captain == null) {
            return team;
        }
        // The replacement has only just arrived, so the vice-captain is one of the others
        return team.captainedBy(out.equals(captain)
                ? bestCaptain(team.players().stream().filter(p -> !p.equals(in)).toList()) : captain);
    }

    /**
     * @return who of the players would best captain them, as a side's selectors would choose: the best manager and
     * tactician, steadiest under pressure, and between equals the first of them in the list. {@code null} if nobody
     * has rated how any of them would captain, as for the static sides: so such a side names no captain, and plays as
     * every side did before captains were
     */
    public static Player bestCaptain(List<Player> players) {
        Player best = null;
        int bestScore = Integer.MIN_VALUE;
        for (Player player : players) {
            BattingAttributes batting = player.battingAttributes();
            if (player.captaincy().equals(CaptaincyAttributes.AVERAGE)
                    && batting.composure() == batting.overallRating()) {
                continue;
            }
            int score = captaincyScore(player);
            if (score > bestScore) {
                best = player;
                bestScore = score;
            }
        }
        return best;
    }

    /**
     * @return how well the player would captain, as the selectors weigh it (see {@link #bestCaptain}): their
     * management and tactics, and how much steadier than their batting they are under pressure. Higher is better
     */
    public static int captaincyScore(Player player) {
        BattingAttributes batting = player.battingAttributes();
        return player.captaincy().management() + player.captaincy().tactics()
                + batting.composure() - batting.overallRating();
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Team team && id == team.id;
    }

    @Override
    public int hashCode() {
        return Long.hashCode(id);
    }
}
