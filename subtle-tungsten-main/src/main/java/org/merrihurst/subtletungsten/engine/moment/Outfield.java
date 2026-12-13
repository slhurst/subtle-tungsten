package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.subtletungsten.engine.Strokeplay;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.players.BattingHand;

/**
 * Turns the engine's angles and reaches into metres. A {@code Shot} and a {@code Position} are measured from the
 * batter: an angle from straight past the bowler, positive to the off side, and a reach that's a percentage of the way
 * to the rope in that direction. The ground picture draws them so, and a moment must put them in the same places.
 *
 * @param boundary where the rope is, by the ground's bearings
 * @param towards  the end the ball was bowled towards, which decides which way round the ground is
 * @param hand     the striker's, which decides which side the off side is
 */
record Outfield(Boundary boundary, End towards, BattingHand hand) {

    /** How many times a place on a rope that isn't round is worked out again from the last, which is plenty. */
    private static final int REFINEMENTS = 4;

    /**
     * An outfield with a round rope that far from the middle of the pitch.
     */
    Outfield(int boundaryM, BattingHand hand) {
        this(Boundary.round(boundaryM), End.A, hand);
    }

    /**
     * @return how far the rope is on average, to the nearest metre
     */
    int boundaryM() {
        return (int) Math.round(boundary.meanM());
    }

    /**
     * @return how far the rope is from the middle of the pitch in the direction of {@code place}, which the script
     * has with the ball always bowled towards {@code +z}
     */
    double ropeM(Vec place) {
        if (boundary.circular()) {
            return boundary.meanM();
        }
        // Bowled towards A, +z is towards A, whose bearing is 0; bowled towards B, the ground is the other way round
        int turn = towards == End.A ? 1 : -1;
        return boundary.distanceTowards(Math.toDegrees(Math.atan2(turn * place.x(), turn * place.z())));
    }

    private static final Vec BAT = Vec.onGround(0, Vec.CREASE_Z);

    /**
     * @return {@code +1} if the striker's off side is towards {@code +x}, as a right-hander's is, or {@code -1}
     */
    int offSign() {
        return hand == BattingHand.LEFT ? -1 : 1;
    }

    /**
     * @param angle degrees from straight past the bowler, positive to the off side
     * @param reach a percentage of the way from the bat to the rope, which over 100 is beyond it
     * @return the place on the ground
     */
    Vec spot(int angle, double reach) {
        // The bearing the page draws: clockwise from straight past the bowler, seen from behind the striker
        double bearing = Math.toRadians(offSign() * angle);
        double x = Math.sin(bearing);
        double z = -Math.cos(bearing);
        // The rope is a circle about the middle of the pitch, so it's nearer behind the striker than in front
        double along = BAT.z() * z;
        double rope = boundary.circular() ? boundary.meanM() : ropeM(Vec.onGround(x, z));
        double toRope = toRope(along, rope);
        if (!boundary.circular()) {
            // The rope's distance from the middle depends on where it's met, so where that is is found by going there
            for (int i = 0; i < REFINEMENTS; i++) {
                toRope = toRope(along, ropeM(Vec.onGround(x * toRope, BAT.z() + z * toRope)));
            }
        }
        double metres = toRope * reach / 100;
        return Vec.onGround(x * metres, BAT.z() + z * metres);
    }

    private static double toRope(double along, double rope) {
        return -along + Math.sqrt(along * along - BAT.z() * BAT.z() + rope * rope);
    }

    /**
     * @return where a fielder in that position stands
     */
    Vec place(Position position) {
        return spot(position.angle(), Strokeplay.reach(position));
    }

    /**
     * @return where the bat is for the purposes of angles and reaches
     */
    static Vec bat() {
        return BAT;
    }
}
