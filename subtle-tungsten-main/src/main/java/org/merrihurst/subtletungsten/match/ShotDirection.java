package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;
import org.merrihurst.subtletungsten.engine.FieldPlacement;
import org.merrihurst.subtletungsten.engine.Strokeplay;
import org.merrihurst.subtletungsten.engine.ball.ShotZones;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.SplittableRandom;

/**
 * Where each delivery went, for the page to draw. The engine decides it (see {@link Strokeplay}) for every ball that
 * lands somewhere, and it's saved with the ball. A ball saved before then has none, so one is made up for it, as the
 * engine would have placed it, from the match, innings, over and delivery numbers. The same delivery therefore always
 * goes the same way, even after a refresh, and the engine's random generators are never drawn from.
 */
final class ShotDirection {

    private ShotDirection() {
    }

    /**
     * @param matchId  the match it was bowled in
     * @param innings  which innings of the match it was, counting from 1
     * @param over     which over of the innings it was, counting from 1
     * @param delivery its place among the over's deliveries, wides and no-balls included, counting from 1, so that a
     *                 ball bowled again doesn't repeat the one it replaces. It must be counted from the over's first
     *                 ball every time, or a delivery would move when asked about again
     * @param ball     what happened off it
     * @param bowler   who bowled it
     * @param keeper   the fielding side's wicketkeeper, or {@code null} if it has none
     * @param trajectory the ball's path, or {@code null} if it wasn't modelled
     * @param placement  the field it was bowled to, and who was where
     * @return where the ball went, or {@code null} if it went nowhere: left alone, missed, or a dismissal at the stumps
     */
    static MatchState.Shot of(long matchId, int innings, int over, int delivery, BallResult ball, Player bowler,
                              Player keeper, Trajectory trajectory, FieldPlacement placement) {
        BattingHand hand = ball.batter().battingAttributes().hand();
        Shot shot = ball.shot();
        if (shot == null) {
            SplittableRandom random = new SplittableRandom(((matchId * 31 + innings) * 1_009 + over) * 1_009 + delivery);
            int speed = bowler.bowlingAttributes().speedInMph();
            // Sixes mostly go in front of the wicket, which the engine finds by where its shots are aimed
            int[] weights = ball.batterRuns() >= 6 ? ShotZones.sixes(trajectory, hand, speed)
                    : ShotZones.shots(trajectory, hand, speed);
            shot = Strokeplay.place(random, ball, Strokeplay.aim(random, weights), placement, bowler, keeper);
        }
        if (shot.nowhere()) {
            return null;
        }
        int bearing = FieldViews.bearing(shot.angle(), hand);
        Position at = shot.fielder();
        return at == null ? new MatchState.Shot(bearing, shot.reach(), shot.aerial(), region(shot.angle(), shot.reach()))
                : new MatchState.Shot(bearing, shot.reach(), shot.aerial(), at.label(), at.name());
    }

    /**
     * @return what that part of the field is called
     */
    static String region(int angle, int reach) {
        int round = Math.abs(angle);
        boolean off = angle > 0;
        if (round <= 12) {
            return "straight";
        }
        if (round > 164) {
            return "behind the wicket";
        }
        if (round <= 35) {
            return off ? "mid-off" : "mid-on";
        }
        if (round <= 70) {
            return off ? "cover" : "midwicket";
        }
        if (!off) {
            return round <= 110 ? "square leg" : "fine leg";
        }
        if (round <= 100) {
            return "point";
        }
        if (round <= 130) {
            return "backward point";
        }
        return reach < 40 ? "the slips" : "third man";
    }
}
