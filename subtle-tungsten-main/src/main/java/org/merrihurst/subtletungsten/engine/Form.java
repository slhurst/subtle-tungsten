package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.random.RandomGenerator;

/**
 * Draws each player's form for a match (see {@link Player#form()}), so the same XI doesn't play exactly as well every
 * time. Form is centred on zero, so on average players play to their ratings.
 * <p>
 * The draws must come from their own generator, never the one that decides each ball: taking numbers from that stream
 * would change every seeded simulation's results, not only by the form itself.
 */
public final class Form {
    /**
     * The standard deviation of form, in rating points. Ratings shift the odds by about 1.5% a point (see
     * {@code BallOdds}), so a typical player's average moves by around 10% either way from match to match: enough to
     * notice over a series, but much less than the luck of the balls themselves.
     */
    static final double SPREAD = 6;

    /**
     * The furthest form can take a player from their rating, in either direction, so a rare extreme draw can't turn a
     * tail-ender into a star.
     */
    static final int LIMIT = 15;

    private Form() {
    }

    /**
     * @return a form, in rating points
     */
    public static int draw(RandomGenerator random) {
        return Math.clamp(Math.round(random.nextGaussian() * SPREAD), -LIMIT, LIMIT);
    }

    /**
     * For players who carry form from match to match: each one's form is drawn as {@link #drawFor} draws it, and added
     * to what they carry. A player carrying none gets exactly what {@link #drawFor} would give them, from the same
     * draws.
     *
     * @return the same team, in the same order, with each player's form for a match
     */
    public static Team drawOnto(Team team, RandomGenerator random) {
        return new Team(team.players().stream()
                .map(player -> player.withForm(Math.clamp(player.form() + draw(random), -LIMIT, LIMIT))).toList(),
                team.name(), team.id(), team.wicketkeeper());
    }

    /**
     * @return the same team, in the same order, with each player's form drawn for a match
     */
    public static Team drawFor(Team team, RandomGenerator random) {
        return new Team(team.players().stream().map(player -> player.withForm(draw(random))).toList(), team.name(),
                team.id(), team.wicketkeeper());
    }
}
