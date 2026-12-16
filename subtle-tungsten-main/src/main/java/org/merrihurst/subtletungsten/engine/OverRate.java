package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.field.Depth;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldRestrictions;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.List;

/**
 * How long the fielding side takes over its overs, and what being slow costs it. The engine otherwise measures a
 * match's time in overs, so this is the least that tells a slow side from a quick one: each over takes a time set by
 * how far its bowler runs in, and a little more for every ball bowled again and every boundary fetched back. The
 * time a wicket, a review or a break takes is allowed for in the laws, so it isn't counted. It's worked out from the
 * overs alone, so it draws nothing and nothing about it needs saving.
 * <ul>
 *     <li>In a T20, a side whose finished overs have taken longer than the whole innings was scheduled to has one
 *     fewer fielder allowed outside the circle for the rest of the innings (see {@link #behind}).</li>
 *     <li>In the County Championship, a side that bowls fewer than {@link #CHAMPIONSHIP_OVERS_AN_HOUR} overs an hour
 *     over a match loses a point for each over it was short (see {@link #oversShort}).</li>
 * </ul>
 */
public final class OverRate {

    /**
     * The minutes a T20 innings is scheduled to take for each of its overs: 85 minutes for 20 overs.
     */
    static final double T20_MINUTES_PER_OVER = 85 / 20.0;

    /**
     * The overs an hour a Championship side must bowl.
     */
    public static final int CHAMPIONSHIP_OVERS_AN_HOUR = 16;

    /** The minutes a ball bowled again takes. */
    static final double EXTRA_BALL_MINUTES = 0.4;

    /** The minutes fetching the ball back from the boundary takes. */
    static final double BOUNDARY_MINUTES = 0.25;

    /**
     * How many minutes quicker a red-ball over is than a white-ball one by the same bowler: there are fewer field
     * changes and conferences between balls. It's set so that about one Championship side in nine falls short in a
     * match, mostly those that bowl little spin, by two or three overs, as {@code InningsSimulator.playMatch} plays
     * the static squads. At the white-ball times, T20 sides fall behind in about a quarter of innings.
     */
    static final double RED_BALL_SAVING = 0.55;

    private OverRate() {
    }

    /**
     * @return the minutes an over by a bowler of this style takes, before any ball bowled again or boundary: a long
     * run-up takes longer to walk back to, and a spinner's over goes by quickest
     */
    static double minutesFor(Player bowler, MatchType type) {
        double white = switch (bowler.bowlingAttributes().style()) {
            case FAST -> 4.5;
            case FAST_MEDIUM -> 4.3;
            case MEDIUM_FAST -> 4.1;
            case MEDIUM -> 3.9;
            case FINGER_SPIN, WRIST_SPIN -> 3.3;
        };
        return type.isMultiDay() ? white - RED_BALL_SAVING : white;
    }

    /**
     * @return the minutes the over took that count against the fielding side
     */
    public static double minutes(Over over, MatchType type) {
        // An over of fewer balls takes that much less
        double minutes = minutesFor(over.bowler(), type) * (type.ballsPerOver() / 6.0);
        List<BallResult> balls = over.ballResults();
        for (int i = 0; i < balls.size(); i++) {
            BallResult ball = balls.get(i);
            if (!ball.isLegal()) {
                minutes += EXTRA_BALL_MINUTES;
            }
            int boundary = ball.extra() == Extra.WIDE ? ball.runs() - 1 : ball.batterRuns();
            if (boundary == 4 || boundary == 6) {
                minutes += BOUNDARY_MINUTES;
            }
        }
        return minutes;
    }

    /**
     * @return whether the fielding side is behind the over rate for the over to come, so has one fewer fielder
     * allowed outside the circle for it: the innings is a T20's, and its overs so far have taken longer than the
     * whole innings was scheduled to. It stays behind for the rest of the innings
     */
    public static boolean behind(Innings innings) {
        return behind(innings.getMatchType(), innings.getMaxOvers(), innings.getOvers());
    }

    /**
     * As {@link #behind(Innings)}, for an innings of {@code maxOvers} whose finished overs are {@code overs}.
     */
    public static boolean behind(MatchType type, int maxOvers, List<Over> overs) {
        if (type.tempo() != MatchType.Tempo.TWENTY20) {
            return false;
        }
        double scheduled = maxOvers * T20_MINUTES_PER_OVER * (type.ballsPerOver() / 6.0);
        double taken = 0;
        for (int i = 0; i < overs.size(); i++) {
            taken += minutes(overs.get(i), type);
        }
        return taken > scheduled;
    }

    /**
     * @param bowled every over a side bowled in a Championship match
     * @return how many whole overs short of {@link #CHAMPIONSHIP_OVERS_AN_HOUR} an hour the side was over the time
     * they took, or 0 if it kept up
     */
    public static int oversShort(List<Over> bowled) {
        double minutes = 0;
        for (int i = 0; i < bowled.size(); i++) {
            minutes += minutes(bowled.get(i), MatchType.FOUR_DAY);
        }
        double due = minutes / 60 * CHAMPIONSHIP_OVERS_AN_HOUR;
        return Math.max(0, (int) Math.floor(due - bowled.size()));
    }

    /**
     * Brings one fielder in from the deep to the ring. Of the moves the T20 restrictions allow, it's the shortest to
     * a free position on the same side of the wicket and of square, so the field changes as little as it can, or
     * failing that the shortest to anywhere else in the ring.
     *
     * @return the field with one fewer outside the circle, or the field itself if nobody is out there
     */
    public static Field broughtIn(Field field) {
        Field best = field;
        int nearest = Integer.MAX_VALUE;
        for (Position deep : field.positions()) {
            if (!deep.isOutsideCircle()) {
                continue;
            }
            for (Position ring : Position.values()) {
                if (ring.depth() != Depth.RING || field.has(ring)) {
                    continue;
                }
                boolean alike = ring.isLegSide() == deep.isLegSide()
                        && ring.isBehindSquareOnLegSide() == deep.isBehindSquareOnLegSide();
                // Any move to the same side and of square beats any other, however far
                int apart = Math.abs(ring.angle() - deep.angle());
                int distance = Math.min(apart, 360 - apart) + (alike ? 0 : 1000);
                Field moved = field.move(deep, ring);
                if (distance < nearest
                        && FieldRestrictions.check(moved, MatchType.TWENTY_OVER, InningsPhase.NONE).isEmpty()) {
                    best = moved;
                    nearest = distance;
                }
            }
        }
        return best;
    }
}
