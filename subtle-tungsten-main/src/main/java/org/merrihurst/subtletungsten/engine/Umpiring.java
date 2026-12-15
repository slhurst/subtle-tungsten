package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.random.RandomGenerator;

/**
 * Gives the umpire's decision on appeals for LBW and catches behind. The ball calculator and {@link Fielding} decide
 * what really happened; the umpire sometimes gets it wrong, either way, and a review can put it right.
 * <p>
 * Like {@link Fielding}, it draws from a generator of its own rather than the ball calculator's, so the umpire doesn't
 * change which numbers decide the balls.
 */
@FunctionalInterface
public interface Umpiring {

    /**
     * @param ball        what really happened, once fielded
     * @param bowlingTeam whose keeper takes catches behind; if {@code null}, the ball is left as it is
     * @return the ball as it is, or, if there was an appeal, as the umpire gave it, with the
     * {@linkplain BallResult#appeal() appeal} awaiting a review
     */
    BallResult umpire(BallResult ball, Team bowlingTeam, MatchType matchType);

    /**
     * As {@link #umpire(BallResult, Team, MatchType)}, by an umpire who may lean a little towards the captain of the
     * side batting at its own ground.
     *
     * @param homeCaptain whether the ball's batter is the home side's captain. An umpire who doesn't lean ignores it
     */
    default BallResult umpire(BallResult ball, Team bowlingTeam, MatchType matchType, boolean homeCaptain) {
        return umpire(ball, bowlingTeam, matchType);
    }

    /**
     * @return an umpire who is never wrong and never troubled by an appeal, so who changes no ball and draws nothing:
     * play is exactly as it was before there were reviews
     */
    static Umpiring perfect() {
        return (ball, _, _) -> ball;
    }

    /**
     * For the app, which isn't seeded: each thread draws from its own {@link ThreadLocalRandom}.
     */
    static Umpiring unseeded() {
        return new FallibleUmpiring(ThreadLocalRandom::current);
    }

    /**
     * For a seeded simulation. The generator isn't thread-safe, so it must only be used for one innings at a time.
     */
    static Umpiring seeded(RandomGenerator random) {
        Objects.requireNonNull(random, "random");
        return new FallibleUmpiring(() -> random);
    }
}
