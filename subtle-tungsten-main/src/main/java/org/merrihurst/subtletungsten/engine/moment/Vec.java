package org.merrihurst.subtletungsten.engine.moment;

/**
 * A place in a moment's script, in metres from the middle of the pitch, on the axes the script's contract fixes: the
 * ball is bowled towards {@code +z}, {@code y} is up and {@code +x} is a right-hander's off side.
 */
record Vec(double x, double y, double z) {

    /** The striker's stumps, and by symmetry how far the bowler's are the other way. */
    static final double STUMPS_Z = 10.06;

    /** The striker's popping crease, which shots and fielders are measured from. */
    static final double CREASE_Z = 8.84;

    /** The ball's radius, so how high its middle is when it's on the ground. */
    static final double BALL_RADIUS = 0.036;

    static Vec onGround(double x, double z) {
        return new Vec(x, 0, z);
    }

    Vec atHeight(double height) {
        return new Vec(x, height, z);
    }

    /**
     * @return the place the given fraction of the way from here to there, which may be beyond it
     */
    Vec towards(Vec there, double fraction) {
        return new Vec(x + (there.x - x) * fraction, y + (there.y - y) * fraction, z + (there.z - z) * fraction);
    }

    /**
     * @return how far apart the two are on the ground, whatever their heights
     */
    double groundDistanceTo(Vec other) {
        return Math.hypot(other.x - x, other.z - z);
    }
}
