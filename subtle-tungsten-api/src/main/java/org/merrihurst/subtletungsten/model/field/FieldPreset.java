package org.merrihurst.subtletungsten.model.field;

import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicReferenceArray;

import static org.merrihurst.subtletungsten.model.field.Position.*;

/**
 * The fields captains commonly set, each with a name. {@link #STANDARD} differs by phase and between pace and spin, and
 * is what other fields are to be measured against. The rest are each one field, except {@link #POWERPLAY} and
 * {@link #DEATH}, which differ between pace and spin.
 * <p>
 * Whether a preset is on offer is for {@link #suits} to say: its field is only sure to be legal where it suits.
 */
public enum FieldPreset {
    ATTACKING("Attacking", "Three slips, a gully and a short leg: catches over saving runs.") {
        @Override
        Field place(InningsPhase phase, BowlingStyle style) {
            return Field.of(FIRST_SLIP, SECOND_SLIP, THIRD_SLIP, GULLY, SHORT_LEG, COVER, MID_OFF, MID_ON, LONG_LEG);
        }

        @Override
        boolean isFor(InningsPhase phase, BowlingStyle style) {
            return !style.isSpin();
        }
    },
    STANDARD("Standard", "The usual field for this stage of the innings.") {
        @Override
        Field place(InningsPhase phase, BowlingStyle style) {
            boolean spin = style.isSpin();
            return switch (phase) {
                case NONE -> spin
                        ? Field.of(FIRST_SLIP, SHORT_LEG, POINT, COVER, MID_OFF, MID_ON, MIDWICKET, SQUARE_LEG,
                        SHORT_FINE_LEG)
                        : Field.of(FIRST_SLIP, SECOND_SLIP, GULLY, POINT, COVER, MID_OFF, MID_ON, MIDWICKET,
                        LONG_LEG);
                case POWERPLAY -> spin
                        ? Field.of(FIRST_SLIP, POINT, COVER, EXTRA_COVER, MID_OFF, MID_ON, MIDWICKET,
                        SHORT_FINE_LEG, DEEP_SQUARE_LEG)
                        : Field.of(FIRST_SLIP, SECOND_SLIP, GULLY, COVER, MID_OFF, MID_ON, MIDWICKET,
                        SHORT_THIRD_MAN, LONG_LEG);
                case MIDDLE_OVERS -> spin
                        ? Field.of(FIRST_SLIP, POINT, COVER, MID_OFF, MIDWICKET, SHORT_FINE_LEG, DEEP_COVER,
                        LONG_ON, DEEP_MIDWICKET)
                        : Field.of(FIRST_SLIP, POINT, COVER, MID_OFF, MID_ON, MIDWICKET, DEEP_THIRD_MAN, LONG_LEG,
                        DEEP_SQUARE_LEG);
                case DEATH_OVERS -> spin
                        ? Field.of(SHORT_THIRD_MAN, POINT, COVER, SQUARE_LEG, SHORT_FINE_LEG, DEEP_COVER, LONG_OFF,
                        LONG_ON, DEEP_MIDWICKET)
                        : Field.of(SHORT_THIRD_MAN, POINT, COVER, EXTRA_COVER, MID_OFF, MIDWICKET, LONG_ON,
                        DEEP_MIDWICKET, LONG_LEG);
            };
        }

        @Override
        boolean isFor(InningsPhase phase, BowlingStyle style) {
            return true;
        }
    },
    DEFENSIVE("Defensive", "One slip, with sweepers and both long fielders out to save boundaries.") {
        @Override
        Field place(InningsPhase phase, BowlingStyle style) {
            return Field.of(FIRST_SLIP, COVER, EXTRA_COVER, MIDWICKET, SHORT_FINE_LEG, DEEP_POINT, LONG_OFF, LONG_ON,
                    DEEP_MIDWICKET);
        }

        @Override
        boolean isFor(InningsPhase phase, BowlingStyle style) {
            return !style.isSpin();
        }
    },
    SHORT_BALL_TRAP("Short-ball trap", "Catchers and boundary riders on the leg side, waiting for the pull.") {
        @Override
        Field place(InningsPhase phase, BowlingStyle style) {
            return Field.of(FIRST_SLIP, GULLY, COVER, MID_OFF, MIDWICKET, LEG_GULLY, SHORT_LEG, LONG_LEG,
                    DEEP_SQUARE_LEG);
        }

        @Override
        boolean isFor(InningsPhase phase, BowlingStyle style) {
            return !style.isSpin();
        }
    },
    SPIN_ATTACKING("Spin attacking", "Men round the bat for the turning ball, and a ring saving one.") {
        @Override
        Field place(InningsPhase phase, BowlingStyle style) {
            return Field.of(FIRST_SLIP, LEG_SLIP, SHORT_LEG, SILLY_POINT, POINT, COVER, MID_OFF, MID_ON, MIDWICKET);
        }

        @Override
        boolean isFor(InningsPhase phase, BowlingStyle style) {
            return style.isSpin();
        }
    },
    SPIN_DEFENSIVE("Spin defensive", "Four out on the rope for a batter taking on the spinner.") {
        @Override
        Field place(InningsPhase phase, BowlingStyle style) {
            return Field.of(POINT, COVER, MIDWICKET, SQUARE_LEG, SHORT_FINE_LEG, DEEP_COVER, LONG_OFF, LONG_ON,
                    DEEP_MIDWICKET);
        }

        @Override
        boolean isFor(InningsPhase phase, BowlingStyle style) {
            return style.isSpin();
        }
    },
    POWERPLAY("Powerplay", "Two out, with catchers behind the bat while the ball is new.") {
        @Override
        Field place(InningsPhase phase, BowlingStyle style) {
            return style.isSpin()
                    ? Field.of(FIRST_SLIP, POINT, COVER, MID_OFF, MID_ON, MIDWICKET, SHORT_FINE_LEG, DEEP_COVER,
                    DEEP_MIDWICKET)
                    : Field.of(FIRST_SLIP, SECOND_SLIP, POINT, COVER, MID_OFF, MID_ON, MIDWICKET, DEEP_THIRD_MAN,
                    LONG_LEG);
        }

        @Override
        boolean isFor(InningsPhase phase, BowlingStyle style) {
            return phase == InningsPhase.POWERPLAY;
        }
    },
    DEATH("Death", "Five out and no slip, to keep the boundaries down.") {
        @Override
        Field place(InningsPhase phase, BowlingStyle style) {
            // A spinner's usual field at the death already has four out, mostly straight, where a spinner is hit, so the
            // fifth goes to square leg for the slog-sweep rather than to the pace bowler's long leg and deep point.
            return style.isSpin()
                    ? Field.of(POINT, COVER, MIDWICKET, SHORT_FINE_LEG, DEEP_COVER, LONG_OFF, LONG_ON, DEEP_MIDWICKET,
                    DEEP_SQUARE_LEG)
                    : Field.of(SHORT_THIRD_MAN, COVER, EXTRA_COVER, SQUARE_LEG, LONG_LEG, DEEP_POINT, LONG_OFF,
                    LONG_ON, DEEP_MIDWICKET);
        }

        @Override
        boolean isFor(InningsPhase phase, BowlingStyle style) {
            return phase == InningsPhase.DEATH_OVERS;
        }
    },
    SAVE_THE_SINGLE("Save the single", "Everyone in the ring, when a run or two would settle it.") {
        @Override
        Field place(InningsPhase phase, BowlingStyle style) {
            return Field.of(POINT, COVER, EXTRA_COVER, MID_OFF, MID_ON, MIDWICKET, SQUARE_LEG, SHORT_FINE_LEG,
                    SHORT_THIRD_MAN);
        }

        @Override
        boolean isFor(InningsPhase phase, BowlingStyle style) {
            return true;
        }
    };

    private final String label;
    private final String description;
    /**
     * The preset's field for each phase and style, kept once placed: a field never changes, and the standard one is
     * asked for on every ball. Two threads may both place one, and either's will do.
     */
    private final AtomicReferenceArray<Field> placed;
    /** Not a constant, as an enum's constants are made before its static fields are. */
    private final int styles = BowlingStyle.values().length;

    FieldPreset(String label, String description) {
        this.label = label;
        this.description = description;
        this.placed = new AtomicReferenceArray<>(InningsPhase.values().length * styles);
    }

    public String label() {
        return label;
    }

    /**
     * @return what the field is for, in a sentence
     */
    public String description() {
        return description;
    }

    /**
     * @param phase the phase of the innings, {@link InningsPhase#NONE} in a Test
     * @param style the bowler's
     * @return where this preset puts the fielders
     */
    public Field field(InningsPhase phase, BowlingStyle style) {
        int index = phase.ordinal() * styles + style.ordinal();
        Field field = placed.get(index);
        if (field == null) {
            field = place(phase, style);
            placed.set(index, field);
        }
        return field;
    }

    /**
     * Places the fielders afresh, which {@link #field} does only once for a phase and style.
     */
    abstract Field place(InningsPhase phase, BowlingStyle style);

    /**
     * @return whether this preset is meant for the phase and bowler, whatever the restrictions say
     */
    abstract boolean isFor(InningsPhase phase, BowlingStyle style);

    /**
     * @return whether the preset is meant for the phase and bowler, and is legal there
     */
    public boolean suits(MatchType type, InningsPhase phase, BowlingStyle style) {
        return isFor(phase, style) && FieldRestrictions.check(field(phase, style), type, phase).isEmpty();
    }

    /**
     * @return the presets to offer, in the order they're declared. {@link #STANDARD} is always among them.
     */
    public static List<FieldPreset> suiting(MatchType type, InningsPhase phase, BowlingStyle style) {
        return Arrays.stream(values()).filter(preset -> preset.suits(type, phase, style)).toList();
    }
}
