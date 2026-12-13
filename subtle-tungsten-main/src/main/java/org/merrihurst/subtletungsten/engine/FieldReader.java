package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.field.Depth;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldReading;
import org.merrihurst.subtletungsten.model.players.BattingAggression;

import java.util.Objects;

/**
 * The rulebook for how a batter reads the field. It compares the field with the standard one for the phase and bowler,
 * as that's the field the odds are calibrated to, so the standard field always reads as {@link FieldReading#NONE} and
 * changes nothing. It draws no random numbers, so it answers the same way when asked again.
 * <ul>
 *     <li>Two or more extra catchers round the bat are defended against with soft hands, unless the batter has been
 *     told to attack, or is set and not told to defend: then they hit over the catchers, who leave gaps in the
 *     ring.</li>
 *     <li>Two or more extra fielders on the rope are worked for singles, unless the batter has been told to attack,
 *     who keeps swinging, as at the death.</li>
 *     <li>A field with fewer on the rope than usual, and no extra catchers, is hit over the top by a set batter or one
 *     told to attack, as when the field comes up to save the single. Anyone else keeps playing as before.</li>
 * </ul>
 */
public final class FieldReader {

    /** How many more catchers, or fielders on the rope, than the standard field it takes for a batter to notice. */
    static final int NOTICED = 2;

    private FieldReader() {
    }

    /**
     * @param field       the field set
     * @param standard    the standard field for the phase and bowler
     * @param instruction how the batter has been told to play
     * @param ballsFaced  how many balls the batter has faced this innings, which says whether they're set, as
     *                    {@link FieldChooser} counts it
     */
    public static FieldReading read(Field field, Field standard, MatchType matchType, BattingAggression instruction,
                                    int ballsFaced) {
        Objects.requireNonNull(field, "field");
        Objects.requireNonNull(standard, "standard");
        Objects.requireNonNull(matchType, "matchType");
        Objects.requireNonNull(instruction, "instruction");
        int catchers = count(field, Depth.CLOSE) - count(standard, Depth.CLOSE);
        int outfield = count(field, Depth.DEEP) - count(standard, Depth.DEEP);
        boolean set = ballsFaced >= (matchType.isMultiDay()
                ? FieldChooser.SET_IN_MULTI_DAY : FieldChooser.SET_IN_LIMITED_OVERS);
        boolean attacking = instruction == BattingAggression.ATTACK;
        boolean goingForIt = attacking || (set && instruction != BattingAggression.DEFEND);
        if (catchers >= NOTICED) {
            return goingForIt ? FieldReading.TAKE_ON : FieldReading.SOFT_HANDS;
        }
        if (outfield >= NOTICED) {
            return attacking ? FieldReading.NONE : FieldReading.WORK_SINGLES;
        }
        if (outfield < 0 && catchers <= 0 && goingForIt) {
            return FieldReading.TAKE_ON;
        }
        return FieldReading.NONE;
    }

    private static int count(Field field, Depth depth) {
        return field.count(position -> position.depth() == depth);
    }
}
