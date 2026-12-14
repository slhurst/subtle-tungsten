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

    private ShotZones() {
    }

    /**
     * @param trajectory the ball's path, or {@code null} if it wasn't modelled, when the other two don't count
     * @param hand       the batter's
     * @param speedInMph the bowler's, which decides how long a length is
     * @return the weight of each zone for a shot short of a six, in a new array
     */
    public static int[] shots(Trajectory trajectory, BattingHand hand, int speedInMph) {
        return weighted(SHOTS, trajectory, hand, speedInMph);
    }

    /**
     * Like {@link #shots}, for sixes.
     */
    public static int[] sixes(Trajectory trajectory, BattingHand hand, int speedInMph) {
        return weighted(SIXES, trajectory, hand, speedInMph);
    }

    private static int[] weighted(int[] base, Trajectory trajectory, BattingHand hand, int speedInMph) {
        if (trajectory == null) {
            return base.clone();
        }
        int[] multipliers = multipliers(trajectory, hand, speedInMph);
        // Not streams, here or below, as this is asked more than once a ball
        int[] weighted = new int[base.length];
        for (int i = 0; i < weighted.length; i++) {
            weighted[i] = base[i] * multipliers[i];
        }
        return weighted;
    }

    /**
     * @return what to multiply each zone's weight by for a ball that landed where this one did
     */
    private static int[] multipliers(Trajectory trajectory, BattingHand hand, int speedInMph) {
        int[] line = switch (Line.of(trajectory.landed(), hand)) {
            case WIDE_DOWN_LEG -> DOWN_LEG;
            case LEG -> ON_THE_PADS;
            case STUMPS -> AT_THE_STUMPS;
            case OFF_CHANNEL -> IN_THE_CHANNEL;
            case WIDE_OUTSIDE_OFF -> WIDE_OF_OFF;
        };
        int[] length = switch (Length.of(trajectory.landed(), speedInMph)) {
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
