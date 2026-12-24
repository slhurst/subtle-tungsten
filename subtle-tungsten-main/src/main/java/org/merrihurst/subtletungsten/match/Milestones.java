package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The moments worth stopping for when the user plays several overs in a row, apart from wickets and breaks: a batter
 * reaching a fifty, a hundred and so on, and the batting side reaching a multiple of a hundred. They only decide when
 * play pauses, so there are deliberately few of them.
 */
final class Milestones {

    static final int BATTER_STEP = 50;
    static final int SIDE_STEP = 100;

    private Milestones() {
    }

    /**
     * Call it while holding the innings' lock.
     *
     * @return the milestones reached in the over just bowled, or bowled so far, in the order they came, e.g.
     * {@code "AN Cook reaches 50, England reach 200"}, or {@code null} if there were none
     */
    static String reached(Innings innings) {
        List<List<BallResult>> overs = new ArrayList<>();
        innings.getOvers().forEach(o -> overs.add(o.ballResults()));
        PartOver partOver = innings.getPartOver();
        if (partOver != null) {
            overs.add(partOver.balls());
        }

        int total = innings.getOpeningPenalties();
        Map<Player, Integer> scores = new HashMap<>();
        List<String> reached = new ArrayList<>();
        for (int i = 0; i < overs.size(); i++) {
            boolean latest = i == overs.size() - 1;
            for (BallResult ball : overs.get(i)) {
                int side = total;
                total += ball.runs();
                int batter = scores.getOrDefault(ball.batter(), 0);
                int score = batter + ball.batterRuns();
                scores.put(ball.batter(), score);
                if (!latest) {
                    continue;
                }
                if (passed(batter, score, BATTER_STEP)) {
                    reached.add(ball.batter().name() + " reaches " + score / BATTER_STEP * BATTER_STEP);
                }
                if (passed(side, total, SIDE_STEP)) {
                    reached.add(innings.getBattingTeam().name() + " reach " + total / SIDE_STEP * SIDE_STEP);
                }
            }
        }
        return reached.isEmpty() ? null : String.join(", ", reached);
    }

    private static boolean passed(int before, int after, int step) {
        return after / step > before / step;
    }
}
