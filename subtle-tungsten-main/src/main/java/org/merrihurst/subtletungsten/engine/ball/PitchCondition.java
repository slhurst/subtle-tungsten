package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.pitch.RollerEffect;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The state of the pitch in words, for the user, who isn't shown its ratings. As in
 * {@link AttributeBasedBallCalculator}, each attribute is judged against a {@link PitchAttributes#MIDWAY} pitch.
 *
 * @param name   e.g. {@code "Fresh pitch"}
 * @param detail what it's offering, in a sentence
 */
public record PitchCondition(String name, String detail) {

    /**
     * How many points from midway an attribute must be before it's worth remarking on.
     */
    private static final int NOTABLE = 10;

    /**
     * How far through a match a crack has opened enough to be seen.
     */
    public static final double CRACKS_SHOW = 0.3;

    public static PitchCondition of(PitchAttributes pitch) {
        return of(pitch, PitchAttributes.MIDWAY);
    }

    /**
     * The pitch with its type and the features that can be seen. Low patches and high spots can't be.
     *
     * @param pitch    how it's playing as a whole
     * @param progress how far through the match it is
     */
    public static PitchCondition of(PitchSurface surface, PitchAttributes pitch, double progress) {
        PitchType type = surface.type();
        // Wear is judged against this type's own curve, but what the pitch offers against a typical pitch, so that
        // a dustbowl turns from the start without being called worn
        PitchCondition condition = of(pitch, type.at(0.5, 1));
        String detail = type == PitchType.BALANCED ? condition.detail()
                : "A " + type.label().toLowerCase(Locale.ROOT) + ". " + condition.detail();
        return new PitchCondition(condition.name(), detail + cracks(surface, progress));
    }

    /**
     * As {@link #of(PitchSurface, PitchAttributes, double)}, for a pitch that rollers may have been used on: it's still
     * called as worn as it is underneath, and what it offers is as the roller has left it.
     *
     * @param unrolled how it would be playing as a whole if no roller had been used on it
     */
    public static PitchCondition of(PitchSurface surface, PitchAttributes unrolled, double progress,
                                    RollerEffect rolled) {
        String name = of(surface, unrolled, progress).name();
        return new PitchCondition(name, of(surface, rolled.apply(unrolled), progress).detail()
                + RollerCondition.now(rolled));
    }

    /**
     * @return a sentence on the type of pitch, for before play, with a space before it, or an empty string for a
     * balanced one, which there's nothing to say about
     */
    public static String report(PitchType type) {
        return type == PitchType.BALANCED ? "" : " The pitch is a " + type.label().toLowerCase(Locale.ROOT) + ".";
    }

    /**
     * The pitch as it's reported before a match, for picking a side: what sort it is, what it should offer at first
     * and what more as it wears, and whether it's expected to crack. Low patches and high spots aren't mentioned, as
     * they can't be seen.
     *
     * @param days how many days its wear is spread over ({@link org.merrihurst.subtletungsten.model.MatchType#pitchDays})
     * @return e.g. {@code "A green seamer. Expect movement for the seamers, true bounce and little turn at first, then
     * uneven bounce as it wears."}
     */
    public static String preview(PitchSurface surface, int days) {
        PitchType type = surface.type();
        PitchAttributes midway = PitchAttributes.MIDWAY;
        List<String> first = notes(type.at(0, days), midway);
        List<String> later = new ArrayList<>(notes(type.at(1, days), midway));
        later.removeAll(first);
        String offer;
        if (later.isEmpty()) {
            offer = "Expect " + (first.isEmpty() ? "nothing much either way for bat or ball" : list(first));
        } else {
            offer = "Expect " + (first.isEmpty() ? "nothing much either way" : list(first)) + " at first, then "
                    + list(later) + " as it wears";
        }
        long cracks = surface.features().stream().filter(PitchFeature.Crack.class::isInstance).count();
        String opening = cracks == 0 ? "" : cracks == 1 ? " A crack is likely to open as it dries."
                : " Cracks are likely to open as it dries.";
        String sort = type == PitchType.BALANCED ? "A good, even pitch. "
                : "A " + type.label().toLowerCase(Locale.ROOT) + ". ";
        return sort + offer + "." + opening;
    }

    private static String list(List<String> items) {
        return items.size() == 1 ? items.getFirst()
                : String.join(", ", items.subList(0, items.size() - 1)) + " and " + items.getLast();
    }

    private static List<String> notes(PitchAttributes pitch, PitchAttributes midway) {
        List<String> notes = new ArrayList<>();
        note(notes, pitch.seamMovement() - midway.seamMovement(), "movement for the seamers", "little seam movement");
        note(notes, pitch.spin() - midway.spin(), "turn for the spinners", "little turn");
        note(notes, pitch.unevenBounce() - midway.unevenBounce(), "uneven bounce", "true bounce");
        return notes;
    }

    private static String cracks(PitchSurface surface, double progress) {
        List<PitchFeature> cracks = surface.features().stream().filter(PitchFeature.Crack.class::isInstance).toList();
        if (progress < CRACKS_SHOW || cracks.isEmpty()) {
            return "";
        }
        boolean bothEnds = cracks.stream().map(PitchFeature::end).distinct().count() > 1;
        return (cracks.size() == 1 ? " A crack has" : " Cracks have") + " opened up at "
                + (bothEnds ? "both ends." : "one end.");
    }

    /**
     * @param typical this type of pitch halfway through a match, which says how worn it is now
     */
    private static PitchCondition of(PitchAttributes pitch, PitchAttributes typical) {
        PitchAttributes midway = PitchAttributes.MIDWAY;
        // Uneven bounce only ever rises as a match goes on, but for a roller, so unlike seam movement it says how worn
        // the pitch is
        int wear = pitch.unevenBounce() - typical.unevenBounce();
        String name = wear <= -NOTABLE ? "Fresh pitch" : wear >= NOTABLE ? "Worn pitch" : "Used pitch";

        List<String> notes = notes(pitch, midway);
        String detail = notes.isEmpty() ? "nothing much either way for bat or ball" : String.join(", ", notes);
        return new PitchCondition(name, Character.toUpperCase(detail.charAt(0)) + detail.substring(1) + ".");
    }

    private static void note(List<String> notes, int aboveMidway, String more, String less) {
        if (aboveMidway >= NOTABLE) {
            notes.add(more);
        } else if (aboveMidway <= -NOTABLE) {
            notes.add(less);
        }
    }
}
