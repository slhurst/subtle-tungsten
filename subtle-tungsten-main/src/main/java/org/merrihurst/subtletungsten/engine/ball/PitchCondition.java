package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.PitchAttributes;

import java.util.ArrayList;
import java.util.List;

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

    public static PitchCondition of(PitchAttributes pitch) {
        PitchAttributes midway = PitchAttributes.MIDWAY;
        // Uneven bounce only ever rises as a match goes on, so unlike seam movement it says how worn the pitch is
        int wear = pitch.unevenBounce() - midway.unevenBounce();
        String name = wear <= -NOTABLE ? "Fresh pitch" : wear >= NOTABLE ? "Worn pitch" : "Used pitch";

        List<String> notes = new ArrayList<>();
        note(notes, pitch.seamMovement() - midway.seamMovement(), "movement for the seamers", "little seam movement");
        note(notes, pitch.spin() - midway.spin(), "turn for the spinners", "little turn");
        note(notes, wear, "uneven bounce", "true bounce");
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
