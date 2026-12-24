package org.merrihurst.subtletungsten.model.pitch;

import org.merrihurst.subtletungsten.model.PitchAttributes;

import java.util.List;
import java.util.Objects;

/**
 * What the rollers used on a pitch so far are doing to it now ({@code docs/pitch-model.md}, "The roller"). It follows
 * from the few choices saved with the inningses, never from the balls, so whoever follows a match over by over and
 * whoever reads the whole of it afresh have the same one.
 *
 * @param latest     the last roller used, whose flattening this is, or {@link Roller#NONE} if there wasn't one or it
 *                   has worn off
 * @param flattening how much of a fresh heavy rolling's flattening is left, from 0 to 1
 * @param moisture   how much of the moisture a heavy roller can bring up is in the surface, from 0 to 1
 * @param breakUp    how much the rollings have hastened the pitch's break-up, where 1 is what one heavy rolling does
 *                   to a badly cracked pitch at the very end of a match
 */
public record RollerEffect(Roller latest, double flattening, double moisture, double breakUp) {

    /** A pitch that hasn't been rolled, or not so that it matters, which plays exactly as it would have. */
    public static final RollerEffect NONE = new RollerEffect(Roller.NONE, 0, 0, 0);

    /**
     * How many overs a rolling's flattening takes to wear off, evenly. Most of it has gone after the first hour or so.
     */
    public static final int LASTS_OVERS = 20;

    /** How far through a match there's no moisture left under the surface for a roller to bring up. */
    static final double DRIED_OUT = 0.35;

    /** How far through a match a pitch is dry enough for rolling to start breaking it up. */
    static final double BREAKS_FROM = 0.4;

    /** How much a pitch with no cracks breaks up under the roller, against a badly cracked one, and what each adds. */
    private static final double UNCRACKED_SHARE = 0.25;
    private static final double SHARE_PER_CRACK = 0.25;

    /** The most any number of rollings can hasten the break-up by. */
    private static final double MOST_BREAK_UP = 2;

    /**
     * The share of the uneven bounce, and of the turn, that a heavy roller takes out at first. A seamer is worth 0.8
     * rating points for each point of uneven bounce, so on a worn pitch, at about 50, this starts at 5 points and
     * averages half that while it lasts.
     */
    private static final double BOUNCE_FLATTENED = 0.12;
    private static final double SPIN_FLATTENED = 0.08;

    /** The share of the seam movement again that all the moisture a heavy roller can bring up adds. */
    private static final double SEAM_FROM_MOISTURE = 0.2;

    /** The points of uneven bounce and spin a {@link #breakUp} of 1 adds, for the rest of the match. */
    private static final double BREAK_UP_BOUNCE = 5;
    private static final double BREAK_UP_SPIN = 4;

    public RollerEffect {
        Objects.requireNonNull(latest, "latest");
    }

    /**
     * @param rollings  the match's rollings so far, in order
     * @param surface   the pitch, whose cracks are what a roller opens up
     * @param elapsed   how much of the match's time has gone, in overs
     * @param scheduled how much it's scheduled for
     */
    public static RollerEffect of(List<Rolled> rollings, PitchSurface surface, int elapsed, int scheduled) {
        Roller latest = Roller.NONE;
        double flattening = 0;
        double moisture = 0;
        double breakUp = 0;
        for (Rolled rolled : rollings) {
            double weight = rolled.roller().weight();
            if (weight == 0) {
                // Leaving it alone doesn't undo an earlier rolling
                continue;
            }
            double left = Math.clamp(1 - (double) (elapsed - rolled.elapsed()) / LASTS_OVERS, 0, 1);
            double progress = (double) rolled.elapsed() / scheduled;
            // A later rolling takes the place of an earlier one's flattening unless it was the lighter
            if (left > 0 && weight * left >= flattening) {
                flattening = weight * left;
                latest = rolled.roller();
            }
            moisture = Math.max(moisture, weight * left * Math.max(0, 1 - progress / DRIED_OUT));
            // It shows only as the flattening that hides it wears off
            breakUp += weight * (1 - left) * dryness(progress) * cracked(surface);
        }
        return latest == Roller.NONE && breakUp == 0 ? NONE
                : new RollerEffect(latest, flattening, moisture, Math.min(breakUp, MOST_BREAK_UP));
    }

    /**
     * What this roller would do to a pitch if it were used now.
     *
     * @param progress how far through the match it is, from 0 to 1
     * @return its flattening and moisture as they'd be at first, with the break-up it would have hastened by the time
     * they'd worn off
     */
    public static RollerEffect expected(Roller roller, PitchSurface surface, double progress) {
        double weight = roller.weight();
        return weight == 0 ? NONE : new RollerEffect(roller, weight,
                weight * Math.max(0, 1 - progress / DRIED_OUT), weight * dryness(progress) * cracked(surface));
    }

    private static double dryness(double progress) {
        return Math.clamp((progress - BREAKS_FROM) / (1 - BREAKS_FROM), 0, 1);
    }

    private static double cracked(PitchSurface surface) {
        int cracks = 0;
        for (PitchFeature feature : surface.features()) {
            if (feature instanceof PitchFeature.Crack) {
                cracks++;
            }
        }
        return Math.min(1, UNCRACKED_SHARE + SHARE_PER_CRACK * cracks);
    }

    /**
     * @param unrolled how the pitch as a whole, or a spot on it with its features and rough, would play unrolled
     * @return how it plays, which is {@code unrolled} itself for {@link #NONE}. The flattening takes a share of
     * whatever is there, so it quietens a crack or the rough in proportion
     */
    public PitchAttributes apply(PitchAttributes unrolled) {
        if (flattening == 0 && breakUp == 0) {
            return unrolled;
        }
        return new PitchAttributes(
                rating(unrolled.seamMovement() * (1 + SEAM_FROM_MOISTURE * moisture)),
                rating((unrolled.unevenBounce() + BREAK_UP_BOUNCE * breakUp) * (1 - BOUNCE_FLATTENED * flattening)),
                rating((unrolled.spin() + BREAK_UP_SPIN * breakUp) * (1 - SPIN_FLATTENED * flattening)));
    }

    private static int rating(double value) {
        return (int) Math.clamp(Math.round(value), 0, 100);
    }
}
