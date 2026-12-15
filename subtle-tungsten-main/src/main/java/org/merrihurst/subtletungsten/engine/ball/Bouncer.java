package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.pitch.Length;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;

import java.util.List;

/**
 * What counts as a bouncer, of which a format allows only so many an over (see {@link MatchType#getBouncersPerOver}).
 * The Laws count a ball that passes the batter above the shoulder. Heights aren't modelled, so it's a seamer's ball
 * that pitched short: a spinner's long hop sits up to be hit rather than rising at the batter.
 */
public final class Bouncer {

    private Bouncer() {
    }

    /**
     * @param trajectory where the ball landed, or {@code null} if that wasn't modelled, when it can't be a bouncer
     * @return whether the ball was a bouncer
     */
    public static boolean is(Trajectory trajectory, BowlingAttributes bowling) {
        return trajectory != null && !bowling.style().isSpin()
                && Length.of(trajectory.landed(), bowling.speedInMph()) == Length.SHORT;
    }

    /**
     * @return how many of the balls of an over were bouncers, counting any called no-balls, as an umpire counts them
     */
    public static int in(List<BallResult> balls, BowlingAttributes bowling) {
        int bouncers = 0;
        for (BallResult ball : balls) {
            if (is(ball.trajectory(), bowling)) {
                bouncers++;
            }
        }
        return bouncers;
    }
}
