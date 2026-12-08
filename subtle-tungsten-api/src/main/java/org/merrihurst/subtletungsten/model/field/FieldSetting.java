package org.merrihurst.subtletungsten.model.field;

import java.util.Objects;

/**
 * A field as a captain has set it. Matches are saved with the positions' and preset's names.
 *
 * @param field  where the fielders stand
 * @param preset the preset the field is, or was adjusted from, or {@code null} if it came from none
 */
public record FieldSetting(Field field, FieldPreset preset) {

    public FieldSetting {
        Objects.requireNonNull(field, "field");
    }
}
