package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

/**
 * How far a request to {@link InningsCalculator} got. The innings itself holds the score and who is in; this says
 * whether play stopped, and why.
 */
public sealed interface OverOutcome {

    OverOutcome COMPLETE = new Complete();

    /**
     * The over was bowled to its end, and the innings goes on.
     */
    record Bowled(Over over) implements OverOutcome {
    }

    /**
     * A wicket, or a batter retiring hurt, stopped the over, so the batting side can choose who goes in next with
     * {@link InningsCalculator#sendInBatter}.
     *
     * @param partOver the over so far, with nobody on strike
     */
    record NeedsBatter(PartOver partOver) implements OverOutcome {
    }

    /**
     * A batter has been concussed, and the over waits for the batting side to choose who replaces them with
     * {@link InningsCalculator#replaceConcussed}, before the next batter goes in.
     *
     * @param partOver the over so far, its last ball the one that concussed the batter
     */
    record NeedsReplacement(PartOver partOver) implements OverOutcome {
    }

    /**
     * An appeal stopped the over, for the user to decide whether to review it with
     * {@link InningsCalculator#decideReview}.
     *
     * @param partOver the over so far, its last ball as the umpire gave it
     */
    record NeedsReview(PartOver partOver) implements OverOutcome {
    }

    /**
     * The innings is over, whether it ended just now or already had. Reported rather than refused, so the client
     * moves on to the end of the innings.
     */
    record Complete() implements OverOutcome {
    }

    /**
     * The request was refused, and the innings is as it was.
     *
     * @param reason why, for the user, e.g. {@code "JM Anderson bowled the last over! Please choose someone else"}
     */
    record Rejected(String reason) implements OverOutcome {
    }
}
