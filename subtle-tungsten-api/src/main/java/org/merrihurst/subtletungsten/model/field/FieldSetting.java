package org.merrihurst.subtletungsten.model.field;

import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;

import java.util.Objects;

/**
 * A field as a captain has set it. Matches are saved with the positions' and preset's names.
 *
 * @param field    where the fielders stand
 * @param preset   the preset the field is, or as much of it as a short side can set, or was adjusted from, or {@code null} if it came from none
 * @param adjusted whether fielders have been moved, so the field stays as it is rather than following its preset to
 *                 another phase or bowler. It's always so for a field that none of its preset's versions gives, and
 *                 can be said of one that matches another phase's or bowler's version
 */
public record FieldSetting(Field field, FieldPreset preset, boolean adjusted) {

    /** Kept, as {@code values()} copies the array. */
    private static final InningsPhase[] PHASES = InningsPhase.values();

    private static final BowlingStyle[] STYLES = BowlingStyle.values();

    public FieldSetting {
        Objects.requireNonNull(field, "field");
        adjusted = adjusted || preset == null || !isVersion(field, preset);
    }

    /**
     * A field adjusted only if its preset doesn't give it.
     */
    public FieldSetting(Field field, FieldPreset preset) {
        this(field, preset, false);
    }

    private static boolean isVersion(Field field, FieldPreset preset) {
        // Not streams, as a simulated match makes a setting for every over
        for (InningsPhase phase : PHASES) {
            for (BowlingStyle style : STYLES) {
                if (preset.field(phase, style).thinnedTo(field.positions().size()).equals(field)) {
                    return true;
                }
            }
        }
        return false;
    }
}
