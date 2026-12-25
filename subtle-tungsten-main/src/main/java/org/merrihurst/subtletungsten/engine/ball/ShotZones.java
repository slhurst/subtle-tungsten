package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.model.pitch.Length;
import org.merrihurst.subtletungsten.model.pitch.Line;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.BattingHand;

/**
 * How often shots go to each {@link Zone}. It's in the engine so that what a field is worth (see {@link FieldEffect})
 * and where the page draws each ball use the same numbers. The weights are only relative to each other, in the order of
 * {@code Zone}'s constants, and a ball with a trajectory is more likely to go where its line and length would send it.
 */
public final class ShotZones {

    /*
     * How often a shot goes to each zone, relative to the others, in the order of Zone's constants. Sixes mostly go in
     * front of the wicket, so they have their own.
     */
    private static final int[] SHOTS = {12, 12, 18, 10, 6, 8, 12, 18, 12, 10};
    private static final int[] SIXES = {18, 12, 8, 3, 1, 3, 14, 25, 12, 4};

    /*
     * How much more or less often a shot goes to each zone, in the order of SHOTS, for the line and length of the ball.
     * They're in tenths, so 10 leaves a zone as it was. Straight balls are played straight, wide ones are hit to the
     * side they're on, full ones are driven and short ones cut and pulled.
     */
    private static final int[] DOWN_LEG = {3, 2, 1, 1, 1, 1, 8, 15, 25, 30};
    private static final int[] ON_THE_PADS = {8, 6, 3, 2, 2, 3, 15, 18, 18, 20};
    private static final int[] AT_THE_STUMPS = {14, 12, 8, 6, 6, 8, 13, 13, 10, 10};
    private static final int[] IN_THE_CHANNEL = {10, 13, 15, 13, 13, 15, 7, 6, 4, 3};
    private static final int[] WIDE_OF_OFF = {4, 8, 20, 25, 22, 18, 2, 2, 1, 1};

    private static final int[] FULL_TOSS = {12, 12, 12, 5, 4, 4, 12, 18, 12, 6};
    private static final int[] YORKER = {15, 12, 6, 4, 6, 12, 12, 8, 8, 15};
    private static final int[] FULL = {16, 16, 15, 7, 6, 8, 14, 11, 7, 7};
    private static final int[] GOOD = {10, 10, 10, 10, 10, 10, 10, 10, 10, 10};
    private static final int[] BACK_OF_LENGTH = {7, 8, 10, 15, 14, 12, 8, 11, 14, 12};
    private static final int[] SHORT = {3, 3, 5, 18, 15, 15, 4, 18, 22, 18};

    private static final int LENGTHS = Length.values().length;

    /** Where {@link #byLanding} keeps the weights of a ball that wasn't modelled. */
    private static final int USUAL = Line.values().length * LENGTHS;

    private static final int[][] SHOTS_BY_LANDING = byLanding(SHOTS);
    private static final int[][] SIXES_BY_LANDING = byLanding(SIXES);

    private ShotZones() {
    }

    /**
     * @param trajectory the ball's path, or {@code null} if it wasn't modelled, when the other two don't count
     * @param hand       the batter's
     * @param speedInMph the bowler's, which decides how long a length is
     * @return the weight of each zone for a shot short of a six, in a new array
     */
    public static int[] shots(Trajectory trajectory, BattingHand hand, int speedInMph) {
        return weighted(SHOTS_BY_LANDING, trajectory, hand, speedInMph);
    }

    /**
     * Like {@link #shots}, for sixes.
     */
    public static int[] sixes(Trajectory trajectory, BattingHand hand, int speedInMph) {
        return weighted(SIXES_BY_LANDING, trajectory, hand, speedInMph);
    }

    private static int[] weighted(int[][] byLanding, Trajectory trajectory, BattingHand hand, int speedInMph) {
        if (trajectory == null) {
            return byLanding[USUAL].clone();
        }
        return byLanding[index(Line.of(trajectory.landed(), hand), Length.of(trajectory.landed(), speedInMph))]
                .clone();
    }

    /**
     * Every line and length's weights, worked out once: there are only thirty of them, and they're asked for several
     * times a ball.
     *
     * @return the weights by {@link #index}, with the base's own, for a ball that wasn't modelled, last
     */
    private static int[][] byLanding(int[] base) {
        int[][] byLanding = new int[USUAL + 1][];
        for (Line line : Line.values()) {
            for (Length length : Length.values()) {
                int[] multipliers = multipliers(line, length);
                int[] weighted = new int[base.length];
                for (int i = 0; i < weighted.length; i++) {
                    weighted[i] = base[i] * multipliers[i];
                }
                byLanding[index(line, length)] = weighted;
            }
        }
        byLanding[USUAL] = base;
        return byLanding;
    }

    private static int index(Line line, Length length) {
        return line.ordinal() * LENGTHS + length.ordinal();
    }

    /**
     * @return what to multiply each zone's weight by for a ball that landed on this line and length
     */
    private static int[] multipliers(Line onLine, Length ofLength) {
        int[] line = switch (onLine) {
            case WIDE_DOWN_LEG -> DOWN_LEG;
            case LEG -> ON_THE_PADS;
            case STUMPS -> AT_THE_STUMPS;
            case OFF_CHANNEL -> IN_THE_CHANNEL;
            case WIDE_OUTSIDE_OFF -> WIDE_OF_OFF;
        };
        int[] length = switch (ofLength) {
            case FULL_TOSS -> FULL_TOSS;
            case YORKER -> YORKER;
            case FULL -> FULL;
            case GOOD -> GOOD;
            case BACK_OF_LENGTH -> BACK_OF_LENGTH;
            case SHORT -> SHORT;
        };
        int[] multipliers = new int[SHOTS.length];
        for (int i = 0; i < multipliers.length; i++) {
            multipliers[i] = line[i] * length[i];
        }
        return multipliers;
    }
}
