package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.field.Depth;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldReading;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;

import java.util.Objects;

/**
 * The rulebook for how a batter reads the field. It compares the field with the standard one for the phase and bowler,
 * as that's the field the odds are calibrated to, so the standard field always reads as {@link FieldReading#NONE} and
 * changes nothing. It draws no random numbers, so it answers the same way when asked again.
 * <ul>
 *     <li>A field set for the short ball, when the standard one isn't and the bowler is quick enough to bowl it (as
 *     {@link TargetChooser} judges both, so the batter reads the field as the bowler means it), is hooked by a batter
 *     told to attack, ducked by one told to defend, and otherwise hooked by a batter at least as good against the
 *     short ball as they are overall, and ducked by anyone weaker against it. It comes first, because the bowler
 *     will bowl short to it whatever else the field says.</li>
 *     <li>Two or more extra catchers round the bat are defended against with soft hands, unless the batter has been
 *     told to attack, or is set and not told to defend: then they hit over the catchers, who leave gaps in the
 *     ring.</li>
 *     <li>Two or more extra fielders on the rope are worked for singles, unless the batter has been told to attack,
 *     who keeps swinging, as at the death.</li>
 *     <li>A field with fewer on the rope than usual, and no extra catchers, is hit over the top by a set batter or one
 *     told to attack, as when the field comes up to save the single. Anyone else keeps playing as before.</li>
 *     <li>A side packed as {@link TargetChooser} counts it, when the standard field's isn't, is played against by
 *     making room or walking across to hit into the other, open side, unless the batter has been told to defend, who
 *     lets the line go by. Packed fields come after the others, as no preset packs a side, so only a field the user
 *     has moved fielders in is read this way.</li>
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
     * @param batting     the batter's abilities, of which their short-ball ability decides whether they hook or duck
     * @param bowlerMph   how fast the bowler is, which says whether they can bowl short to a field set for it
     */
    public static FieldReading read(Field field, Field standard, MatchType matchType, BattingAggression instruction,
                                    int ballsFaced, BattingAttributes batting, int bowlerMph) {
        Objects.requireNonNull(field, "field");
        Objects.requireNonNull(standard, "standard");
        Objects.requireNonNull(matchType, "matchType");
        Objects.requireNonNull(instruction, "instruction");
        Objects.requireNonNull(batting, "batting");
        if (bowlerMph >= TargetChooser.SHORT_BALL_MPH && TargetChooser.isSetForTheShortBall(field)
                && !TargetChooser.isSetForTheShortBall(standard)) {
            return switch (instruction) {
                case ATTACK -> FieldReading.HOOK;
                case DEFEND -> FieldReading.DUCK;
                case NEUTRAL -> batting.shortBallAbility() >= batting.overallRating()
                        ? FieldReading.HOOK : FieldReading.DUCK;
            };
        }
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
        int packed = packed(field);
        if (packed != 0 && packed(standard) != packed) {
            if (instruction == BattingAggression.DEFEND) {
                return FieldReading.NONE;
            }
            return packed > 0 ? FieldReading.INTO_THE_LEG_SIDE : FieldReading.INTO_THE_OFF_SIDE;
        }
        if (outfield < 0 && catchers <= 0 && goingForIt) {
            return FieldReading.TAKE_ON;
        }
        return FieldReading.NONE;
    }

    /**
     * @return 1 if the off side is packed, -1 if the leg side is, and 0 if neither, as {@link TargetChooser} counts
     * them when it moves the bowler's line towards the packed side
     */
    static int packed(Field field) {
        int legSide = field.count(Position::isLegSide);
        if (legSide >= TargetChooser.LEG_SIDE_FIELD) {
            return -1;
        }
        return Field.SIZE - legSide >= TargetChooser.OFF_SIDE_FIELD ? 1 : 0;
    }

    private static int count(Field field, Depth depth) {
        return field.count(position -> position.depth() == depth);
    }
}
