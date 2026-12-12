package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.subtletungsten.engine.Strokeplay;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.players.BattingHand;

/**
 * Turns the engine's angles and reaches into metres. A {@code Shot} and a {@code Position} are measured from the
 * batter: an angle from straight past the bowler, positive to the off side, and a reach that's a percentage of the way
 * to the rope in that direction. The ground picture draws them so, and a moment must put them in the same places.
 *
 * @param boundaryM how far the rope is from the middle of the pitch
 * @param hand      the striker's, which decides which side the off side is
 */
record Outfield(int boundaryM, BattingHand hand) {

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
        double toRope = -along + Math.sqrt(along * along - BAT.z() * BAT.z() + (double) boundaryM * boundaryM);
        double metres = toRope * reach / 100;
        return Vec.onGround(x * metres, BAT.z() + z * metres);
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
