package org.merrihurst.subtletungsten.model.pitch;

/**
 * How the ball came off the pitch compared with what the batter expected from its length.
 */
public enum Bounce {
    /** It stayed lower than it should have, which brings the stumps and pads into play. */
    KEPT_LOW,
    /** It bounced as its length said it would. */
    TRUE,
    /** It climbed more than it should have, which finds the shoulder of the bat and the gloves. */
    STEEP
}
