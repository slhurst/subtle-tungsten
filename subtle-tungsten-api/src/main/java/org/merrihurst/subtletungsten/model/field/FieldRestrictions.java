package org.merrihurst.subtletungsten.model.field;

import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;

import java.util.Optional;

/**
 * The laws and playing conditions on where fielders may stand.
 */
public final class FieldRestrictions {

    /** The most fielders allowed behind square on the leg side, in every format. */
    public static final int MAX_BEHIND_SQUARE_ON_LEG_SIDE = 2;

    /** The most fielders allowed on the leg side in limited-overs cricket. */
    public static final int MAX_LEG_SIDE = 5;

    private FieldRestrictions() {
    }

    /**
     * @return the most fielders allowed outside the circle, which is all of them in a Test
     */
    public static int maxOutsideCircle(MatchType type, InningsPhase phase) {
        if (type.isMultiDay()) {
            return Field.SIZE;
        }
        return switch (phase) {
            case POWERPLAY -> 2;
            case MIDDLE_OVERS -> type == MatchType.FIFTY_OVER ? 4 : 5;
            case DEATH_OVERS -> 5;
            case NONE -> Field.SIZE;
        };
    }

    /**
     * @return why the field isn't allowed, as a sentence for the user, or empty if it is. Only the first broken rule
     * is given.
     */
    public static Optional<String> check(Field field, MatchType type, InningsPhase phase) {
        if (field.count(Position::isBehindSquareOnLegSide) > MAX_BEHIND_SQUARE_ON_LEG_SIDE) {
            return Optional.of("No more than " + MAX_BEHIND_SQUARE_ON_LEG_SIDE
                    + " fielders may be behind square on the leg side.");
        }
        if (!type.isMultiDay() && field.count(Position::isLegSide) > MAX_LEG_SIDE) {
            return Optional.of("No more than " + MAX_LEG_SIDE + " fielders may be on the leg side.");
        }
        int outside = maxOutsideCircle(type, phase);
        if (field.count(Position::isOutsideCircle) > outside) {
            return Optional.of("No more than " + outside + " fielders may be outside the circle now.");
        }
        return Optional.empty();
    }
}
