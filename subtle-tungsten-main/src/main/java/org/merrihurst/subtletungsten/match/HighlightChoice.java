package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.engine.moment.Moment;
import org.merrihurst.subtletungsten.engine.moment.MomentThreshold;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.Arrays;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Which of a finished match's moments its reel plays (docs/3d-moments.md, "Highlights"): how big a moment has to be,
 * what kind of thing it has to be, which innings it has to be in, who has to have been in it, and how long the reel
 * may be. What the page asks for is never trusted to be one, so anything it can't read is the default, which is the
 * reel as it was before there was a choice.
 *
 * @param size    how much a moment has to weigh
 * @param kinds   what the ball has to have been
 * @param innings the only innings to take moments from, counting from 1, or {@code null} for every innings
 * @param player  the name of the only player whose moments are taken, as batter, bowler, fielder or the one out,
 *                or {@code null} for anyone's
 * @param length  how many moments the reel may have
 */
public record HighlightChoice(Size size, Kinds kinds, Integer innings, String player, Length length) {

    public static final HighlightChoice DEFAULT = new HighlightChoice(Size.BIG_MOMENTS, Kinds.ALL, null, null,
            Length.STANDARD);

    public HighlightChoice {
        size = size == null ? Size.BIG_MOMENTS : size;
        kinds = kinds == null ? Kinds.ALL : kinds;
        innings = innings != null && innings < 1 ? null : innings;
        player = player == null || player.isBlank() ? null : player;
        length = length == null ? Length.STANDARD : length;
    }

    /**
     * A choice of everyone's moments in a reel of the standard length.
     *
     * @param threshold how much a moment has to weigh, as the innings page's setting has it. {@link MomentThreshold#OFF}
     *                  is taken as the default, as a reel is only played when it's asked for
     */
    public HighlightChoice(MomentThreshold threshold, Kinds kinds, Integer innings) {
        this(Size.of(threshold), kinds, innings, null, Length.STANDARD);
    }

    /**
     * How big a moment has to be: the innings page's settings but {@code OFF}, under their names, so the page can
     * start the reel at the setting the browser remembers, and one bigger still that only a reel has. A reel is
     * watched when it's asked for, so it can afford to be choosier than play, which mustn't let a hundred pass by.
     */
    public enum Size {
        /**
         * Hundreds, five-wicket hauls, hat-tricks, records and the result, and any big moment lifted further by the
         * match being on the line or what rode on it: the weight of a five-wicket haul, {@code MomentRule}'s lightest
         * of these, which {@code MomentRuleTest} holds it to.
         */
        BIGGEST(85, "Only the biggest"),
        BIG_MOMENTS(MomentThreshold.BIG_MOMENTS.weight(), "Big moments"),
        EVERY_WICKET_AND_SIX(MomentThreshold.EVERY_WICKET_AND_SIX.weight(), "Every wicket and six");

        private final int weight;
        private final String label;

        Size(int weight, String label) {
            this.weight = weight;
            this.label = label;
        }

        /**
         * @return the size the innings page's setting is, {@link #BIG_MOMENTS} for {@code OFF} or {@code null}
         */
        public static Size of(MomentThreshold threshold) {
            return threshold == MomentThreshold.EVERY_WICKET_AND_SIX ? EVERY_WICKET_AND_SIX : BIG_MOMENTS;
        }

        public String label() {
            return label;
        }

        /**
         * @return the least a moment can weigh and still be in the reel
         */
        public int weight() {
            return weight;
        }

        boolean lets(Moment moment) {
            return moment.weight() >= weight;
        }
    }

    /**
     * How many moments a reel may have, the heaviest of those chosen. A long match has many more moments than anyone
     * wants to sit through, but someone who wants the story of a Test can have more of it.
     */
    public enum Length {
        SHORT(6, "Up to 6"),
        STANDARD(12, "Up to 12"),
        LONG(30, "Up to 30");

        private final int most;
        private final String label;

        Length(int most, String label) {
            this.most = most;
            this.label = label;
        }

        public int most() {
            return most;
        }

        public String label() {
            return label;
        }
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
        MILESTONES("Milestones and the result"),
        /** The balls that swung the chances of the result, and the one that settled it. */
        TURNING_POINTS("Turning points and the result");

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
         * @param moment the moment the ball was, whose kind settles a review, a milestone, a turning point or the
         *               result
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
                case TURNING_POINTS -> moment.kind() == Moment.Kind.SWING || moment.kind() == Moment.Kind.RESULT;
            };
        }
    }

    /**
     * Reads a choice of everyone's moments in a reel of the standard length, as {@link #parse(String, String, String,
     * String, String)} does.
     */
    public static HighlightChoice parse(String moments, String kinds, String innings) {
        return parse(moments, kinds, innings, null, null);
    }

    /**
     * Reads a choice as the page sends it, each part on its own, so one it can't read leaves the others standing.
     *
     * @param moments a {@link Size}'s name, which is a {@link MomentThreshold}'s for all but one, or {@code null}
     * @param kinds   a {@link Kinds}' name, or {@code null}
     * @param innings an innings' number, or {@code null} for every innings
     * @param player  a player's name, or {@code null} for anyone. One who wasn't in the match has no moments
     * @param length  a {@link Length}'s name, or {@code null}
     */
    public static HighlightChoice parse(String moments, String kinds, String innings, String player, String length) {
        Integer number = null;
        if (innings != null && innings.matches("\\d{1,2}")) {
            number = Integer.parseInt(innings);
        }
        return new HighlightChoice(named(Size.values(), moments, Size.BIG_MOMENTS),
                named(Kinds.values(), kinds, Kinds.ALL), number, player, named(Length.values(), length, Length.STANDARD));
    }

    private static <E extends Enum<E>> E named(E[] values, String name, E otherwise) {
        return Arrays.stream(values).filter(e -> e.name().equals(name)).findFirst().orElse(otherwise);
    }

    /**
     * @return whether the moment is heavy enough for this choice, whichever it is
     */
    boolean lets(Moment moment) {
        return size.lets(moment);
    }

    /**
     * @param inningsNumber which innings the moment was in, counting from 1
     * @param bowler        who bowled the ball
     * @return whether the moment is one this choice could show, whatever it weighs
     */
    boolean takes(int inningsNumber, Moment moment, BallResult ball, Player bowler) {
        return (innings == null || innings == inningsNumber) && kinds.takes(moment, ball)
                && (player == null || involved(ball, bowler).anyMatch(p -> p.name().equals(player)));
    }

    /**
     * A player is known by name, as {@code Player} equality has it, so two of one name in a match would be taken as
     * one.
     *
     * @return who had a part in the ball: the batter, the bowler, and any fielder or batter out, the non-striker
     * included if they were run out
     */
    static Stream<Player> involved(BallResult ball, Player bowler) {
        return Stream.of(ball.batter(), bowler, ball.fielder(), ball.wicket() ? ball.dismissed() : null)
                .filter(Objects::nonNull);
    }
}
