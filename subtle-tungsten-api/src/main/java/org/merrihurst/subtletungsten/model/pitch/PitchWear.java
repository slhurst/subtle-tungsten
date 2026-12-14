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
        Footmarks.Wear wear = new Footmarks.Wear();
        for (int n = 0; n < inningses.size(); n++) {
            Innings innings = inningses.get(n);
            int limit = n == inningses.size() - 1 ? over : Integer.MAX_VALUE;
            List<Over> overs = innings.getOvers();
            for (int i = 0; i < Math.min(overs.size(), limit); i++) {
                addFollowThroughs(wear, End.of(i), overs.get(i).bowler(), overs.get(i).ballResults());
            }
            PartOver partOver = innings.getPartOver();
            if (partOver != null && overs.size() < limit) {
                addFollowThroughs(wear, End.of(overs.size()), partOver.bowler(), partOver.balls());
            }
        }
        return wear.footmarks();
    }

    private static void addFollowThroughs(Footmarks.Wear wear, End bowledFrom, Player bowler,
                                          List<BallResult> balls) {
        BowlingAttributes bowling = bowler.bowlingAttributes();
        for (BallResult ball : balls) {
            if (ball.trajectory() != null) {
                wear.add(bowledFrom, bowling.arm(), ball.trajectory().angle(), bowling.speedInMph());
            }
        }
    }

    /**
     * The low patches and high spots of a surface that bowlers have found out about. They can't be seen, so one is only
     * known once {@value #BALLS_TO_LEARN_A_PATCH} balls landing on it have kept low or kicked, as the case may be. Only
     * a real patch is ever learnt, though an uneven pitch may supply some of the balls that give it away.
     */
    public static List<PitchFeature> learntPatches(PitchSurface surface, List<Innings> inningses) {
        List<PitchFeature> hidden = hidden(surface);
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
        return learnt(hidden, shown);
    }

    /**
     * @return the features of a surface that can't be seen, which are the ones there are to learn
     */
    private static List<PitchFeature> hidden(PitchSurface surface) {
        return surface.features().stream()
                .filter(f -> !(f instanceof PitchFeature.Crack))
                .toList();
    }

    private static List<PitchFeature> learnt(List<PitchFeature> hidden, int[] shown) {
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

    /**
     * Follows the wear of one match as it's played, for whoever plays a whole match over by over and would otherwise
     * work the wear out from every ball of it before each over. It gives exactly what {@link #footmarks} and
     * {@link #learntPatches} do, by the same sums in the same order, and only reads the overs bowled since it was last
     * asked.
     * <p>
     * It's for one match, whose inningses it's given each time, and isn't safe to share between threads. It relies on
     * a match only ever growing at its end: an over is added to the latest innings, or a new innings is begun. If it's
     * shown other inningses than the ones it has counted, or fewer of their overs, it starts again from the first ball.
     */
    public static final class Tracker {
        private final List<PitchFeature> hidden;
        private Footmarks.Wear wear = new Footmarks.Wear();
        private int[] shown;
        /** How many overs of each innings have been counted. Every innings but the last has been counted whole. */
        private final List<Integer> counted = new ArrayList<>();
        /** The inningses counted, to tell when it's shown another match's. */
        private final List<Innings> seen = new ArrayList<>();

        public Tracker(PitchSurface surface) {
            this.hidden = hidden(surface);
            this.shown = new int[hidden.size()];
        }

        /**
         * @return what {@link PitchWear#footmarks} gives for these inningses
         */
        public Footmarks footmarks(List<Innings> inningses) {
            catchUp(inningses);
            PartOver partOver = latestPartOver(inningses);
            if (partOver == null) {
                return wear.footmarks();
            }
            // A part-over may yet have balls added, so it's only counted for this answer
            Footmarks.Wear withPartOver = wear.copy();
            addFollowThroughs(withPartOver, End.of(inningses.getLast().getOvers().size()), partOver.bowler(),
                    partOver.balls());
            return withPartOver.footmarks();
        }

        /**
         * @return what {@link PitchWear#learntPatches} gives for these inningses, on the tracker's surface
         */
        public List<PitchFeature> learntPatches(List<Innings> inningses) {
            if (hidden.isEmpty()) {
                return List.of();
            }
            catchUp(inningses);
            PartOver partOver = latestPartOver(inningses);
            if (partOver == null) {
                return learnt(hidden, shown);
            }
            int[] withPartOver = shown.clone();
            countShown(withPartOver, hidden, End.of(inningses.getLast().getOvers().size()).opposite(),
                    partOver.balls());
            return learnt(hidden, withPartOver);
        }

        private static PartOver latestPartOver(List<Innings> inningses) {
            return inningses.isEmpty() ? null : inningses.getLast().getPartOver();
        }

        /**
         * Counts the overs bowled since the last time. An innings that isn't the latest is over, so its part-over, if
         * it was left with one, is counted with it.
         */
        private void catchUp(List<Innings> inningses) {
            if (!follows(inningses)) {
                wear = new Footmarks.Wear();
                shown = new int[hidden.size()];
                counted.clear();
                seen.clear();
            }
            for (int n = Math.max(0, counted.size() - 1); n < inningses.size(); n++) {
                Innings innings = inningses.get(n);
                List<Over> overs = innings.getOvers();
                int from = n < counted.size() ? counted.get(n) : 0;
                for (int i = from; i < overs.size(); i++) {
                    Over over = overs.get(i);
                    addFollowThroughs(wear, End.of(i), over.bowler(), over.ballResults());
                    countShown(shown, hidden, End.of(i).opposite(), over.ballResults());
                }
                PartOver partOver = innings.getPartOver();
                if (partOver != null && n < inningses.size() - 1) {
                    addFollowThroughs(wear, End.of(overs.size()), partOver.bowler(), partOver.balls());
                    countShown(shown, hidden, End.of(overs.size()).opposite(), partOver.balls());
                }
                if (n < counted.size()) {
                    counted.set(n, overs.size());
                } else {
                    counted.add(overs.size());
                    seen.add(innings);
                }
            }
        }

        /**
         * @return whether these inningses could be the ones counted so far with more play added
         */
        private boolean follows(List<Innings> inningses) {
            if (inningses.size() < counted.size()) {
                return false;
            }
            for (int n = 0; n < counted.size(); n++) {
                // The very innings, as another with as many overs would pass for it
                if (inningses.get(n) != seen.get(n)) {
                    return false;
                }
                int overs = inningses.get(n).getOvers().size();
                boolean latestCounted = n == counted.size() - 1;
                if (latestCounted ? overs < counted.get(n) : overs != counted.get(n)) {
                    return false;
                }
            }
            return true;
        }
    }
}
