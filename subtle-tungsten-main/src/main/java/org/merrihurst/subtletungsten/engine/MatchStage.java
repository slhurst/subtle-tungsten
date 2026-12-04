package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.Match;

import java.util.Objects;

/**
 * What the computer's captain can see of where a match has got to, from which it judges the conditions. It's
 * deliberately not the pitch itself.
 *
 * @param progress     how far through its scheduled time the match is, from 0 at the start to 1 at the end
 * @param firstSession whether the next over is in the first session of a day, when there's moisture in the pitch
 * @param workload     how much the fielding side's bowlers have bowled, so how tired they are
 */
public record MatchStage(double progress, boolean firstSession, Workload workload) {

    /**
     * The stage to assume when an innings isn't part of a match: halfway, and not in any particular session, so it
     * favours neither seam nor spin, with every bowler fresh at the start of the innings and no breaks.
     */
    public static final MatchStage NO_MATCH = new MatchStage(0.5, false);

    public MatchStage {
        Objects.requireNonNull(workload, "workload");
    }

    /**
     * A stage whose bowlers start the innings fresh, with no breaks.
     */
    public MatchStage(double progress, boolean firstSession) {
        this(progress, firstSession, Workload.NONE);
    }

    public static MatchStage of(Match match) {
        return new MatchStage(match.progress(), match.isFirstSessionOfDay(), Workload.of(match));
    }

    /**
     * @return this stage, with the bowlers' workload replaced
     */
    public MatchStage withWorkload(Workload workload) {
        return new MatchStage(progress, firstSession, workload);
    }
}
