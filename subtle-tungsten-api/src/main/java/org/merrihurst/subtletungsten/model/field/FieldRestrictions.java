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
            case MIDDLE_OVERS -> type.tempo() == MatchType.Tempo.ONE_DAY ? 4 : 5;
            case DEATH_OVERS -> 5;
            case NONE -> Field.SIZE;
        };
    }

    /**
     * As {@link #maxOutsideCircle(MatchType, InningsPhase)}, for a side that may be behind the over rate, which in a
     * T20 has one fewer fielder allowed outside the circle.
     *
     * @param behindTheRate whether the side is behind the over rate (see the engine's {@code OverRate})
     */
    public static int maxOutsideCircle(MatchType type, InningsPhase phase, boolean behindTheRate) {
        int most = maxOutsideCircle(type, phase);
        return behindTheRate && most < Field.SIZE ? most - 1 : most;
    }

    /**
     * @return why the field isn't allowed, as a sentence for the user, or empty if it is. Only the first broken rule
     * is given.
     */
    public static Optional<String> check(Field field, MatchType type, InningsPhase phase) {
        return check(field, type, phase, false);
    }

    /**
     * As {@link #check(Field, MatchType, InningsPhase)}, for a side that may be behind the over rate.
     */
    public static Optional<String> check(Field field, MatchType type, InningsPhase phase, boolean behindTheRate) {
        if (field.count(Position::isBehindSquareOnLegSide) > MAX_BEHIND_SQUARE_ON_LEG_SIDE) {
            return Optional.of("No more than " + MAX_BEHIND_SQUARE_ON_LEG_SIDE
                    + " fielders may be behind square on the leg side.");
        }
        if (!type.isMultiDay() && field.count(Position::isLegSide) > MAX_LEG_SIDE) {
            return Optional.of("No more than " + MAX_LEG_SIDE + " fielders may be on the leg side.");
        }
        int outside = maxOutsideCircle(type, phase, behindTheRate);
        if (field.count(Position::isOutsideCircle) > outside) {
            return Optional.of("No more than " + outside + " fielders may be outside the circle now"
                    + (behindTheRate && outside < maxOutsideCircle(type, phase) ? ", as you're behind the over rate."
                    : "."));
        }
        return Optional.empty();
    }
}
