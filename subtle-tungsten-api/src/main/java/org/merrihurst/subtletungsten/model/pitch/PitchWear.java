package org.merrihurst.subtletungsten.model.pitch;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

/**
 * What the balls bowled so far have done to a pitch, worked out again from the innings' saved trajectories rather than
 * kept, so that nothing about the pitch's wear needs saving. It takes innings that needn't be a match's, such as the
 * batch simulator's. Each method reads the latest innings, so a caller with a match being played holds that innings'
 * lock.
 */
public final class PitchWear {

    /** One ball behaving oddly could happen anywhere on an uneven pitch, so it takes another to be sure. */
    private static final int BALLS_TO_LEARN_A_PATCH = 2;

    private PitchWear() {
    }

    /**
     * The rough bowled into the pitch. A ball without a trajectory, such as one saved before they were, leaves no mark,
     * as which side of the stumps it was bowled from isn't known.
     */
    public static Footmarks footmarks(List<Innings> inningses) {
        return footmarksBefore(inningses, Integer.MAX_VALUE);
    }

    /**
     * {@link #footmarks} as they were before an over of the latest innings, for describing a ball by the rough there
     * was when it was bowled.
     *
     * @param over the over's place in the latest innings, counting from 0
     */
    public static Footmarks footmarksBefore(List<Innings> inningses, int over) {
        List<Footmarks.FollowThrough> followThroughs = new ArrayList<>();
        for (int n = 0; n < inningses.size(); n++) {
            Innings innings = inningses.get(n);
            int limit = n == inningses.size() - 1 ? over : Integer.MAX_VALUE;
            List<Over> overs = innings.getOvers();
            for (int i = 0; i < Math.min(overs.size(), limit); i++) {
                addFollowThroughs(followThroughs, End.of(i), overs.get(i).bowler(), overs.get(i).ballResults());
            }
            PartOver partOver = innings.getPartOver();
            if (partOver != null && overs.size() < limit) {
                addFollowThroughs(followThroughs, End.of(overs.size()), partOver.bowler(), partOver.balls());
            }
        }
        return Footmarks.of(followThroughs);
    }

    private static void addFollowThroughs(List<Footmarks.FollowThrough> followThroughs, End bowledFrom, Player bowler,
                                          List<BallResult> balls) {
        BowlingAttributes bowling = bowler.bowlingAttributes();
        for (BallResult ball : balls) {
            if (ball.trajectory() != null) {
                followThroughs.add(new Footmarks.FollowThrough(bowledFrom, bowling.arm(), ball.trajectory().angle(),
                        bowling.speedInMph()));
            }
        }
    }

    /**
     * The low patches and high spots of a surface that bowlers have found out about. They can't be seen, so one is only
     * known once {@value #BALLS_TO_LEARN_A_PATCH} balls landing on it have kept low or kicked, as the case may be. Only
     * a real patch is ever learnt, though an uneven pitch may supply some of the balls that give it away.
     */
    public static List<PitchFeature> learntPatches(PitchSurface surface, List<Innings> inningses) {
        List<PitchFeature> hidden = surface.features().stream()
                .filter(f -> !(f instanceof PitchFeature.Crack))
                .toList();
        if (hidden.isEmpty()) {
            return List.of();
        }
        int[] shown = new int[hidden.size()];
        for (Innings innings : inningses) {
            List<Over> overs = innings.getOvers();
            for (int i = 0; i < overs.size(); i++) {
                countShown(shown, hidden, End.of(i).opposite(), overs.get(i).ballResults());
            }
            PartOver partOver = innings.getPartOver();
            if (partOver != null) {
                countShown(shown, hidden, End.of(overs.size()).opposite(), partOver.balls());
            }
        }
        return IntStream.range(0, hidden.size())
                .filter(i -> shown[i] >= BALLS_TO_LEARN_A_PATCH)
                .mapToObj(hidden::get)
                .toList();
    }

    private static void countShown(int[] shown, List<PitchFeature> hidden, End pitchedAt, List<BallResult> balls) {
        for (BallResult ball : balls) {
            Trajectory trajectory = ball.trajectory();
            if (trajectory == null) {
                continue;
            }
            for (int i = 0; i < shown.length; i++) {
                PitchFeature patch = hidden.get(i);
                if (patch.end() == pitchedAt && patch.bounceBias() == trajectory.bounce()
                        && patch.area().contains(trajectory.landed())) {
                    shown[i]++;
                }
            }
        }
    }
}
