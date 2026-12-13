package org.merrihurst.subtletungsten.model.pitch;

import java.util.Optional;

/**
 * What the home club asks its head groundsperson to prepare: a type of pitch, or nothing in particular, which leaves
 * it to the ground.
 *
 * @param type the type asked for, or {@code null} to take the pitch as it comes
 */
public record PitchRequest(PitchType type) {

    /** Nothing asked for: the pitch is prepared as it always was. */
    public static final PitchRequest AS_IT_COMES = new PitchRequest(null);

    public static PitchRequest of(PitchType type) {
        return type == null ? AS_IT_COMES : new PitchRequest(type);
    }

    /**
     * @return the type asked for, if one was
     */
    public Optional<PitchType> asked() {
        return Optional.ofNullable(type);
    }

    /**
     * @return whether it's for a pitch that favours one sort of bowler heavily, which an inspector looks hard at
     */
    public boolean extreme() {
        return type == PitchType.DUSTBOWL || type == PitchType.GREEN_SEAMER;
    }
}
