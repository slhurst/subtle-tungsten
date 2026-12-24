package org.merrihurst.subtletungsten.model.pitch;

import org.merrihurst.subtletungsten.model.players.BowlingAttributes;

import java.util.List;
import java.util.Objects;

/**
 * What kind of ball a delivery was: the bowler's stock ball, or one meant to look like it and do something else, which
 * the batter may or may not have picked. {@code docs/bowling-variations.md} has the design.
 *
 * @param kind   what was bowled
 * @param picked whether the batter saw what it was before playing it. Never for a stock ball, which hides nothing
 */
public record Variation(Kind kind, boolean picked) {

    /** The bowler's usual ball, as every one was before there were any others. */
    public static final Variation STOCK = new Variation(Kind.STOCK, false);

    public Variation {
        Objects.requireNonNull(kind, "kind");
        if (kind == Kind.STOCK && picked) {
            throw new IllegalArgumentException("There's nothing to pick about a stock ball");
        }
    }

    /**
     * The kinds of ball, each with its share of the bowler's usual pace.
     */
    public enum Kind {
        /** The ball the bowler usually bowls: a seamer's, or a spinner's that turns the way they turn it. */
        STOCK("stock ball", "", 1),
        /** A wrist spinner's that turns the other way. */
        GOOGLY("googly", "the googly", 0.98),
        /** A wrist spinner's that goes straight on, dipping late. */
        TOP_SPINNER("top-spinner", "a top-spinner", 1.02),
        /** A finger spinner's that goes straight on, a little quicker. */
        ARM_BALL("arm ball", "the arm ball", 1.08),
        /** A seamer's bowled with the same arm but much less pace. */
        SLOWER_BALL("slower ball", "a slower ball", 0.8),
        /** A seamer's with the fingers run down the side of it, so that it grips and moves off the pitch. */
        CUTTER("cutter", "a cutter", 0.93);

        private final String description;
        private final String called;
        private final double pace;

        Kind(String description, String called, double pace) {
            this.description = description;
            this.called = called;
            this.pace = pace;
        }

        /**
         * @return e.g. {@code "slower ball"}
         */
        public String description() {
            return description;
        }

        /**
         * @return what a commentator calls one, e.g. {@code "a slower ball"}, or nothing for a stock ball
         */
        public String called() {
            return called;
        }

        /**
         * @return how fast it is as a share of the bowler's usual speed
         */
        public double pace() {
            return pace;
        }
    }

    /**
     * Only a bowler with an accuracy or movement of their own has worked on anything but their stock ball (see
     * {@link BowlingAttributes#rated()}): a part-timer hasn't, nor has one written out without them, who bowls exactly
     * as everyone did before there were variations.
     *
     * @return the variations a bowler can bowl
     */
    public static List<Kind> repertoire(BowlingAttributes bowling) {
        if (!bowling.rated()) {
            return List.of();
        }
        return switch (bowling.style()) {
            case WRIST_SPIN -> WRIST_SPIN;
            case FINGER_SPIN -> FINGER_SPIN;
            case FAST, FAST_MEDIUM, MEDIUM_FAST, MEDIUM -> SEAM;
        };
    }

    // Kept rather than made each time, as a bowler's is looked up for every ball
    private static final List<Kind> WRIST_SPIN = List.of(Kind.GOOGLY, Kind.TOP_SPINNER);
    private static final List<Kind> FINGER_SPIN = List.of(Kind.ARM_BALL);
    private static final List<Kind> SEAM = List.of(Kind.SLOWER_BALL, Kind.CUTTER);
}
