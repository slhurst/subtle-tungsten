package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.subtletungsten.engine.FieldPlacement;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.Objects;

/**
 * Everything about one ball that a script of it is made from. It's the ball as saved, not as the page was told it, so
 * nothing has been rounded.
 *
 * @param result    what happened, with its trajectory and shot if they were modelled
 * @param keeper    the fielding side's wicketkeeper, or {@code null} if it has none
 * @param placement the field it was bowled to, and who was where
 * @param end       the end it was bowled towards
 * @param boundary  where the rope is all round
 * @param matchId   the match it was bowled in, which with the next three makes up what the engine didn't model
 * @param innings   which innings of the match it was, counting from 1
 * @param over      which over of the innings it was, counting from 1
 * @param delivery  its place among the over's deliveries, wides and no-balls included, counting from 1
 * @param celebration what the ball is the occasion for, as {@link MomentRule} found: a milestone or a win, which
 *                    the script goes on to show
 * @param category    whose game it was, which the script's players are drawn as
 */
public record MomentBall(BallResult result, Player bowler, Player keeper, FieldPlacement placement, End end,
                         Boundary boundary, long matchId, int innings, int over, int delivery,
                         Moment.Celebration celebration, Category category) {

    /** The rope of a match played at no particular ground, which is about the middle of the grounds' sizes. */
    public static final int DEFAULT_BOUNDARY_M = Boundary.REFERENCE_M;

    /** No ground is smaller: the ring's fielders and a fast bowler's run-up have to fit inside the rope. */
    public static final int MIN_BOUNDARY_M = 40;

    /**
     * A ball that is the occasion for nothing but itself.
     */
    public MomentBall(BallResult result, Player bowler, Player keeper, FieldPlacement placement, End end,
                      int boundaryM, long matchId, int innings, int over, int delivery) {
        this(result, bowler, keeper, placement, end, Boundary.round(boundaryM), matchId, innings, over, delivery,
                Moment.Celebration.NONE);
    }

    /**
     * A ball at a ground whose rope is round, and which is the occasion for nothing but itself.
     */
    public MomentBall(BallResult result, Player bowler, Player keeper, FieldPlacement placement, End end,
                      Boundary boundary, long matchId, int innings, int over, int delivery) {
        this(result, bowler, keeper, placement, end, boundary, matchId, innings, over, delivery,
                Moment.Celebration.NONE);
    }

    /**
     * @return how far the rope is on average, to the nearest metre
     */
    public int boundaryM() {
        return (int) Math.round(boundary.meanM());
    }

    /**
     * A men's ball.
     */
    public MomentBall(BallResult result, Player bowler, Player keeper, FieldPlacement placement, End end,
                      Boundary boundary, long matchId, int innings, int over, int delivery,
                      Moment.Celebration celebration) {
        this(result, bowler, keeper, placement, end, boundary, matchId, innings, over, delivery, celebration,
                Category.MEN);
    }

    public MomentBall {
        Objects.requireNonNull(category, "category");
        Objects.requireNonNull(result, "result");
        Objects.requireNonNull(celebration, "celebration");
        Objects.requireNonNull(bowler, "bowler");
        Objects.requireNonNull(placement, "placement");
        Objects.requireNonNull(end, "end");
        Objects.requireNonNull(boundary, "boundary");
        double nearest = boundary.radiiM().stream().mapToDouble(Double::doubleValue).min().orElseThrow();
        if (nearest < MIN_BOUNDARY_M) {
            throw new IllegalArgumentException("A boundary is at least " + MIN_BOUNDARY_M + " metres, not " + nearest);
        }
    }

    /**
     * @return the ball as the occasion the moment found for it, so that its script shows the celebration
     */
    public MomentBall withMoment(Moment moment) {
        return new MomentBall(result, bowler, keeper, placement, end, boundary, matchId, innings, over, delivery,
                moment.celebration(), category);
    }

    /**
     * @return the ball in the category's game, whose script shows its players
     */
    public MomentBall withCategory(Category category) {
        return new MomentBall(result, bowler, keeper, placement, end, boundary, matchId, innings, over, delivery,
                celebration, category);
    }

    /**
     * @return the number everything made up for this ball is drawn from, as a made-up shot is
     */
    long numbers() {
        return ((matchId * 31 + innings) * 1_009 + over) * 1_009 + delivery;
    }
}
