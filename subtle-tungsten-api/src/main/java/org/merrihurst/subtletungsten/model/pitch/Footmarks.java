package org.merrihurst.subtletungsten.model.pitch;

import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingArm;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The rough that bowlers' follow-throughs have scuffed into the pitch. A bowler scuffs the end they bowl from, to one
 * side of the stumps, and it's bowlers from the other end who can then land the ball in it. It's worked out from the
 * balls bowled rather than kept, so it never needs saving. {@code docs/pitch-model.md} has the plan it's part of.
 *
 * @param patches the rough there is, at most one on each side of each end
 */
public record Footmarks(List<Rough> patches) {

    /** An unmarked pitch, which leaves every surface as it was. */
    public static final Footmarks NONE = new Footmarks(List.of());

    /*
     * A follow-through lands past the popping crease and veers off the protected area down the middle, so the rough
     * is around a spinner's good length, from just outside a stump outwards.
     */
    private static final double CENTRE_FROM_STUMPS_M = 3.5;
    private static final double CENTRE_LINE_CM = 40;

    /** The wear from one ball by a spinner, and by a fast bowler, who lands much harder. */
    private static final double SPIN_WEAR = 1;
    private static final double PACE_WEAR = 3;

    /**
     * The wear that makes rough half as deep as it can get: about two days of one end's bowling in a multi-day match,
     * so that limited-overs matches only scratch the surface.
     */
    private static final double HALF_DEPTH_WEAR = 900;

    /**
     * What the deepest rough adds on a pitch that has completely dried. Tuned with {@code MatchCalibration}, whole
     * Tests played as the app plays them: twice this much spin only took runs per wicket in the fourth innings from
     * 90% of the first innings' to 89%, while it gave spinners two fifths of the fourth innings' wickets and stumpings
     * near 5% of them. The pitch's uneven bounce, which every seamer gets, does most of the late-match work instead.
     * The turn they add carries balls past {@link WideLines#TEST}, so a change here needs those lines checked against
     * the neutral rate of wides.
     */
    private static final int MAX_EXTRA_SPIN = 40;

    /**
     * The uneven bounce the deepest rough adds on a dry pitch. It was 40 until a four-day match's fourth innings came
     * out just above 85% of the first's runs per wicket; at 55 that's about 83%, and a Test's barely moves.
     */
    private static final int MAX_EXTRA_BOUNCE = 55;

    /** How much of that it already does at the start of a match, while the soil around it still holds together. */
    private static final double FRESH_PITCH_SHARE = 0.4;

    public Footmarks {
        patches = List.copyOf(patches);
    }

    /**
     * One ball's follow-through. Wides and no-balls count too, as the bowler runs through just the same.
     *
     * @param bowledFrom the end the bowler ran in from, which is the end they scuff
     * @param arm        which arm they bowl with
     * @param angle      which side of the stumps they bowled from
     * @param speedInMph how fast they bowl
     */
    public record FollowThrough(End bowledFrom, BowlingArm arm, Angle angle, int speedInMph) {
        public FollowThrough {
            Objects.requireNonNull(bowledFrom, "bowledFrom");
            Objects.requireNonNull(arm, "arm");
            Objects.requireNonNull(angle, "angle");
        }
    }

    /**
     * A patch of rough.
     *
     * @param end    the end of the pitch it's at
     * @param centre the middle of it, measured like any other {@link PitchSpot} at that end
     * @param depth  how badly it's scuffed, from 0 for unmarked towards 1
     */
    public record Rough(End end, PitchSpot centre, double depth) {

        /**
         * How deep rough has to be before it shows: about half a dozen overs by a fast bowler from one end.
         */
        public static final double VISIBLE_DEPTH = 0.1;

        /** How far the patch reaches either side of its centre, along the pitch. */
        public static final double HALF_LENGTH_M = 1.5;

        /** How far the patch reaches either side of its centre, across the pitch. */
        public static final double HALF_WIDTH_CM = 25;

        public Rough {
            Objects.requireNonNull(end, "end");
            Objects.requireNonNull(centre, "centre");
            if (!(depth >= 0 && depth <= 1)) {
                throw new IllegalArgumentException("depth must be from 0 to 1, not " + depth);
            }
        }

        /**
         * @return whether a spot at the given end is in this patch, including on its edge
         */
        public boolean covers(End spotEnd, PitchSpot spot) {
            return spotEnd == end
                    && Math.abs(spot.fromStumpsM() - centre.fromStumpsM()) <= HALF_LENGTH_M
                    && Math.abs(spot.lineCm() - centre.lineCm()) <= HALF_WIDTH_CM;
        }
    }

    /**
     * The rough left by these balls. Their order doesn't matter.
     */
    public static Footmarks of(List<FollowThrough> balls) {
        Wear wear = new Wear();
        for (FollowThrough ball : balls) {
            wear.add(ball.bowledFrom(), ball.arm(), ball.angle(), ball.speedInMph());
        }
        return wear.footmarks();
    }

    /**
     * The wear of the balls bowled so far, to which more can be added, so that the rough can be had after every over
     * of a match without adding up the whole match again. It isn't safe to share between threads.
     * <p>
     * Each side of each end keeps a compensated sum, exactly as {@code DoubleStream.sum} adds, which is how the wear
     * was first added up: the rough it gives is the same to the last bit, as a seeded match needs it to be.
     */
    public static final class Wear {
        private static final End[] ENDS = End.values();

        /** For each side of each end, the sum so far and what rounding has lost from it. */
        private final double[] sums = new double[ENDS.length * 2];
        private final double[] lost = new double[ENDS.length * 2];

        public Wear() {
        }

        private Wear(Wear other) {
            System.arraycopy(other.sums, 0, sums, 0, sums.length);
            System.arraycopy(other.lost, 0, lost, 0, lost.length);
        }

        /**
         * Adds one ball's follow-through (see {@link FollowThrough}) to this wear, changing it.
         * It takes the follow-through's parts rather than one made of them, as this is called for every ball of a
         * match.
         */
        public void add(End bowledFrom, BowlingArm arm, Angle angle, int speedInMph) {
            int index = bowledFrom.ordinal() * 2 + (side(arm, angle) < 0 ? 0 : 1);
            double value = wear(speedInMph) - lost[index];
            double sum = sums[index];
            double next = sum + value;
            lost[index] = (next - sum) - value;
            sums[index] = next;
        }

        /**
         * @return wear that starts as this is and can be added to without changing it
         */
        public Wear copy() {
            return new Wear(this);
        }

        /**
         * @return the rough there is so far
         */
        public Footmarks footmarks() {
            List<Rough> patches = new ArrayList<>();
            for (End end : ENDS) {
                for (int side = 0; side < 2; side++) {
                    int index = end.ordinal() * 2 + side;
                    double wear = sums[index] - lost[index];
                    if (wear > 0) {
                        patches.add(new Rough(end,
                                new PitchSpot(CENTRE_FROM_STUMPS_M, (side == 0 ? -1 : 1) * CENTRE_LINE_CM),
                                wear / (wear + HALF_DEPTH_WEAR)));
                    }
                }
            }
            return new Footmarks(patches);
        }
    }

    /**
     * How the pitch plays at a spot once any rough there is allowed for: it turns more and bounces less evenly, and
     * more so as the pitch dries. Seam movement is left as it was.
     *
     * @param surface  how the pitch would play there without the rough
     * @param end      the end the spot is at, which is the one the ball is bowled towards
     * @param spot     where the ball lands
     * @param progress how far through the match it is, from 0 to 1, which is how far the pitch has dried; values
     *                 outside that range are clamped to it
     * @return the surface with the rough's effect, or {@code surface} itself where there's none
     */
    public PitchAttributes apply(PitchAttributes surface, End end, PitchSpot spot, double progress) {
        double dryness = FRESH_PITCH_SHARE + (1 - FRESH_PITCH_SHARE) * Math.clamp(progress, 0, 1);
        // The first patch is the only one: the two sides of an end are further apart than a patch is wide.
        for (int i = 0; i < patches.size(); i++) {
            Rough rough = patches.get(i);
            if (rough.covers(end, spot)) {
                double effect = rough.depth() * dryness;
                return new PitchAttributes(
                        surface.seamMovement(),
                        add(surface.unevenBounce(), effect * MAX_EXTRA_BOUNCE),
                        add(surface.spin(), effect * MAX_EXTRA_SPIN));
            }
        }
        return surface;
    }

    private static int add(int rating, double extra) {
        return (int) Math.min(100, rating + Math.round(extra));
    }

    /**
     * Which side of the stumps at their own end a bowler scuffs, as the sign of {@link PitchSpot#lineCm()} there. A
     * right-armer over the wicket runs through on the side that's outside a left-hander's off stump, which is positive;
     * changing either the arm or the angle swaps sides.
     */
    private static int side(BowlingArm arm, Angle angle) {
        boolean rightArm = arm == BowlingArm.RIGHT;
        boolean over = angle.over();
        return rightArm == over ? 1 : -1;
    }

    private static double wear(int speedInMph) {
        // The same speeds separate a spinner's lengths from a fast bowler's.
        double pace = Math.clamp(
                (speedInMph - Length.SPIN_MPH) / (double) (Length.PACE_MPH - Length.SPIN_MPH), 0, 1);
        return SPIN_WEAR + (PACE_WEAR - SPIN_WEAR) * pace;
    }
}
