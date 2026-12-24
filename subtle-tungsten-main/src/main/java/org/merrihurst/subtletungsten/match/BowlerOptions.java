package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.api.dto.toclient.PlayControls.BowlerOption;
import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;

import java.util.List;

/**
 * Describes each bowler the user could choose for the next over: their figures, the overs they have left and how tired
 * they are.
 */
final class BowlerOptions {

    /**
     * The rating points lost at which a bowler counts as tired, rather than only tiring.
     */
    static final double TIRED_AT = 6;

    /**
     * The rating points lost at which a bowler counts as exhausted.
     */
    static final double EXHAUSTED_AT = 12;

    /**
     * The tiredness that fills the gauge. {@link Workload} costs nothing up to 1.8 and 6 rating points for each unit
     * beyond, so this is where the cost reaches {@link #EXHAUSTED_AT}.
     */
    private static final double FULL_GAUGE = 3.8;

    private BowlerOptions() {
    }

    /**
     * Call it while holding the innings' lock.
     *
     * @param offered   who to select to begin with
     * @param suggested who the computer's captain would bowl
     */
    static List<BowlerOption> of(Innings innings, List<Player> bowlers, Workload workload, Scorecard scorecard,
                                 Player offered, Player suggested) {
        List<Over> overs = innings.getOvers();
        Player lastBowler = overs.isEmpty() ? null : overs.getLast().bowler();
        return bowlers.stream().map(bowler -> {
            double cost = workload.ratingCost(bowler, overs);
            double tiredness = workload.tiredness(bowler, overs).total();
            int percent = (int) Math.min(100, Math.round(tiredness / FULL_GAUGE * 100));
            return new BowlerOption(bowler.name(), bowler.bowlingAttributes().bowlingType(),
                    bowler.bowlingAttributes().overallRating(), figures(scorecard, bowler),
                    oversLeft(innings, bowler), describe(cost), percent,
                    unavailable(innings, bowler, lastBowler), bowler.equals(offered), bowler.equals(suggested));
        }).toList();
    }

    private static String figures(Scorecard scorecard, Player bowler) {
        return scorecard.bowlers().stream().filter(b -> b.name().equals(bowler.name())).findFirst()
                .map(b -> b.overs() + "-" + b.maidens() + "-" + b.runs() + "-" + b.wickets())
                .orElse("Yet to bowl");
    }

    private static String oversLeft(Innings innings, Player bowler) {
        int allowance = innings.getMaxOversPerBowler();
        if (allowance == Integer.MAX_VALUE) {
            return null;
        }
        long left = Math.max(0, allowance - innings.getOvers().stream().filter(o -> o.bowler().equals(bowler)).count());
        return left + (left == 1 ? " over left" : " overs left");
    }

    static String describe(double ratingCost) {
        long points = Math.round(ratingCost);
        // A cost that rounds to nothing isn't worth warning about
        if (points == 0) {
            return "Fresh";
        }
        String word = ratingCost < TIRED_AT ? "Tiring" : ratingCost < EXHAUSTED_AT ? "Tired" : "Exhausted";
        return word + ", rating down " + points;
    }

    private static String unavailable(Innings innings, Player bowler, Player lastBowler) {
        if (innings.getUnfit().contains(bowler)) {
            return "Injured";
        }
        if (innings.isBarred(bowler)) {
            return "Bowled an earlier super over";
        }
        if (innings.hasBowledOutAllowance(bowler)) {
            return "Bowled out";
        }
        return bowler.equals(lastBowler) ? "Bowled the last over" : null;
    }
}
