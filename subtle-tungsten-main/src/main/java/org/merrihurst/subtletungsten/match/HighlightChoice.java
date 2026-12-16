package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.engine.moment.Moment;
import org.merrihurst.subtletungsten.engine.moment.MomentThreshold;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;

import java.util.Arrays;

/**
 * Which of a finished match's moments its reel plays (docs/3d-moments.md, "Highlights"): how big a moment has to be,
 * what kind of thing it has to be, and which innings it has to be in. What the page asks for is never trusted to be
 * one, so anything it can't read is the default, which is the reel as it was before there was a choice.
 *
 * @param threshold how much a moment has to weigh, as the innings page's setting has it. {@link MomentThreshold#OFF}
 *                  is taken as the default, as a reel is only played when it's asked for
 * @param kinds     what the ball has to have been
 * @param innings   the only innings to take moments from, counting from 1, or {@code null} for every innings
 */
public record HighlightChoice(MomentThreshold threshold, Kinds kinds, Integer innings) {

    public static final HighlightChoice DEFAULT = new HighlightChoice(MomentThreshold.DEFAULT, Kinds.ALL, null);

    public HighlightChoice {
        threshold = threshold == null || threshold == MomentThreshold.OFF ? MomentThreshold.DEFAULT : threshold;
        kinds = kinds == null ? Kinds.ALL : kinds;
        innings = innings != null && innings < 1 ? null : innings;
    }

    /**
     * What a highlight has to have been, judged by the ball as well as its moment's kind, since a ball is given only
     * its most telling kind: a six that wins the match is a {@link Moment.Kind#RESULT}, but it's still a boundary.
     */
    public enum Kinds {
        /** Every kind of moment. */
        ALL("Everything"),
        /** Balls that took a wicket, were reviewed, or gave a chance that went down. */
        WICKETS("Wickets and chances"),
        /** Fours and sixes off the bat. */
        BOUNDARIES("Fours and sixes"),
        /** Fifties, hundreds, five-wicket hauls and the ball that ended the match. */
        MILESTONES("Milestones and the result");

        private final String label;

        Kinds(String label) {
            this.label = label;
        }

        /**
         * @return what the user reads the choice as
         */
        public String label() {
            return label;
        }

        /**
         * @param moment the moment the ball was, whose kind settles a review, a milestone or the result
         * @param ball   the ball, which settles a wicket, a chance or a boundary whatever its moment's kind. Runs
         *               all run off the bat count as a boundary, as {@code MomentRule} counts them as a four
         */
        public boolean takes(Moment moment, BallResult ball) {
            return switch (this) {
                case ALL -> true;
                case WICKETS -> ball.wicket() || ball.missed() != null || moment.kind() == Moment.Kind.REVIEW;
                case BOUNDARIES -> (ball.extra() == null || ball.extra() == Extra.NO_BALL)
                        && (ball.batterRuns() == 4 || ball.batterRuns() == 6);
                case MILESTONES -> moment.kind() == Moment.Kind.MILESTONE || moment.kind() == Moment.Kind.RECORD
                        || moment.kind() == Moment.Kind.RESULT;
            };
        }
    }

    /**
     * Reads a choice as the page sends it, each part on its own, so one it can't read leaves the others standing.
     *
     * @param moments a {@link MomentThreshold}'s name, or {@code null}
     * @param kinds   a {@link Kinds}' name, or {@code null}
     * @param innings an innings' number, or {@code null} for every innings
     */
    public static HighlightChoice parse(String moments, String kinds, String innings) {
        Kinds kind = Arrays.stream(Kinds.values()).filter(k -> k.name().equals(kinds)).findFirst().orElse(Kinds.ALL);
        Integer number = null;
        if (innings != null && innings.matches("\\d{1,2}")) {
            number = Integer.parseInt(innings);
        }
        return new HighlightChoice(MomentThreshold.parse(moments), kind, number);
    }

    /**
     * @param inningsNumber which innings the moment was in, counting from 1
     * @return whether the moment is one this choice could show, whatever it weighs
     */
    boolean takes(int inningsNumber, Moment moment, BallResult ball) {
        return (innings == null || innings == inningsNumber) && kinds.takes(moment, ball);
    }
}
