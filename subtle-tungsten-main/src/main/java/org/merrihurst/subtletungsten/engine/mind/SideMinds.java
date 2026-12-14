package org.merrihurst.subtletungsten.engine.mind;

import com.google.common.collect.ImmutableCollection;
import com.google.common.collect.ImmutableMap;
import org.merrihurst.subtletungsten.engine.ball.Pressure;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.Objects;
import java.util.function.Function;

/**
 * A side's dressing room: the mind of each player in its XI, and the captain who makes the side's decisions.
 */
public final class SideMinds {

    private final Team team;
    private final Captain captain;
    private final ImmutableMap<Player, PlayerMind> minds;

    /**
     * @param mind makes the mind of each player in the XI
     */
    public SideMinds(Team team, Captain captain, Function<Player, PlayerMind> mind) {
        this.team = Objects.requireNonNull(team, "team");
        this.captain = Objects.requireNonNull(captain, "captain");
        ImmutableMap.Builder<Player, PlayerMind> builder = ImmutableMap.builderWithExpectedSize(team.players().size());
        for (Player player : team.players()) {
            PlayerMind playerMind = mind.apply(player);
            if (!player.equals(playerMind.player())) {
                throw new IllegalArgumentException("The mind made for " + player.name() + " is "
                        + playerMind.player().name() + "'s");
            }
            builder.put(player, playerMind);
        }
        this.minds = builder.buildOrThrow();
    }

    public Team team() {
        return team;
    }

    public Captain captain() {
        return captain;
    }

    /**
     * @return whether the player is in this side's XI
     */
    public boolean includes(Player player) {
        return minds.containsKey(player);
    }

    /**
     * @throws IllegalArgumentException if the player isn't in this side's XI
     */
    public PlayerMind mind(Player player) {
        PlayerMind mind = minds.get(player);
        if (mind == null) {
            throw new IllegalArgumentException(player.name() + " isn't in the " + team.name() + " XI");
        }
        return mind;
    }

    /**
     * @return the minds of the XI, in the order the team lists its players
     */
    public ImmutableCollection<PlayerMind> minds() {
        return minds.values();
    }

    /**
     * Shows the ball to every player in the side.
     */
    public void observe(BallResult ball) {
        // A side's players start from one pressure and see the same balls, so it's worked out again only for a player
        // who feels another
        Pressure before = null;
        Pressure after = null;
        // Looked up once, where each of the eleven asked whether the batter was them
        PlayerMind batter = ball.batter() == null ? null : minds.get(ball.batter());
        for (PlayerMind mind : minds.values()) {
            if (after == null || !mind.pressure().equals(before)) {
                before = mind.pressure();
                after = before.after(ball);
            }
            mind.observe(ball, after, mind == batter);
        }
    }

    /**
     * Tells every player in the side that play has resumed after a break.
     */
    public void observeBreak() {
        minds.values().forEach(PlayerMind::observeBreak);
    }
}
