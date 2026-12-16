package org.merrihurst.subtletungsten.api.dto.toclient;

import java.util.List;

/**
 * How the chances of each result have moved over a match, for its chart.
 *
 * @param us           the match's player team, whose wins and losses the points count
 * @param them         the other side
 * @param points       where the chances stood, first first
 * @param turningPoint the ball of a finished match that moved them furthest, in words, or {@code null} while it's
 *                     being played or if no ball moved them much
 */
public record ChanceReport(String us, String them, List<Point> points, String turningPoint) {

    /**
     * @param overs the overs bowled in the match by then, a part of an over being a part of six balls
     * @param win   the chance in a hundred that {@code us} win
     * @param draw  that nobody does
     * @param loss  that {@code them} do
     */
    public record Point(double overs, int win, int draw, int loss) {
    }
}
