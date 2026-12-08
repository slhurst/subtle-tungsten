package org.merrihurst.subtletungsten.model.field;

import java.util.Objects;

/**
 * A field set during an innings, which stays until the next change.
 *
 * @param ball    how many balls of the innings, wides and no-balls included, had been bowled when it was set, so the
 *                index, from 0, of the first ball bowled to it
 * @param setting the field set
 */
public record FieldChange(int ball, FieldSetting setting) {

    public FieldChange {
        if (ball < 0) {
            throw new IllegalArgumentException("ball can't be negative: " + ball);
        }
        Objects.requireNonNull(setting, "setting");
    }
}
