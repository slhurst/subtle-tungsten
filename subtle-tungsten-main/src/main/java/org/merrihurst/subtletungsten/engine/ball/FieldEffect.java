package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldPreset;

import java.util.Objects;

/**
 * The field a ball is bowled to, and what it does to the odds. This is what a {@link Delivery} and
 * {@code OverCalculator.Conditions} carry: {@link #of} wraps a {@link Field} a captain has set, and {@link #STANDARD}
 * stands for the standard field of whatever phase and bowler the ball turns out to have.
 * <p>
 * A field is only ever measured against the standard one, so that the standard field leaves the odds exactly as the
 * phase's calibration has them (see {@code BallOdds.inPhase}).
 */
public sealed interface FieldEffect {

    /** {@link FieldPreset#STANDARD}, which changes nothing. */
    FieldEffect STANDARD = new Standard();

    static FieldEffect of(Field field) {
        return new Placed(field);
    }

    /** The standard field for the phase and bowler. */
    record Standard() implements FieldEffect {
    }

    /** A field that has been set, which may be the same as a standard one. */
    record Placed(Field field) implements FieldEffect {
        public Placed {
            Objects.requireNonNull(field, "field");
        }
    }
}
