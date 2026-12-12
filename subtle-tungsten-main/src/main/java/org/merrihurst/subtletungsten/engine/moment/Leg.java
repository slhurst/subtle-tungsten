package org.merrihurst.subtletungsten.engine.moment;

/**
 * One stretch of the ball's path, between two places and two times. A script's times are whole milliseconds, so a
 * leg's are too, and the legs of a path meet exactly.
 *
 * @param bendM how far a ball in flight curves sideways, in metres towards {@code +x}: it sets off for a spot that far
 *              short of where it ends, and the curve comes late, as swing does
 */
record Leg(Kind kind, int fromMs, int toMs, Vec from, Vec to, double bendM) {

    private static final double GRAVITY = 9.81;

    /** How far through a roll the ball has come down from the bat to the grass. */
    private static final double DOWN_BY = 0.08;

    enum Kind {
        /** Through the air: steady over the ground, and up and down as gravity has it. */
        FLIGHT,
        /** Along the ground, slowing as it goes. */
        ROLL
    }

    Leg {
        if (toMs <= fromMs) {
            throw new IllegalArgumentException("A leg takes time: " + fromMs + " to " + toMs);
        }
    }

    static Leg flight(int fromMs, int toMs, Vec from, Vec to) {
        return new Leg(Kind.FLIGHT, fromMs, toMs, from, to, 0);
    }

    static Leg roll(int fromMs, int toMs, Vec from, Vec to) {
        return new Leg(Kind.ROLL, fromMs, toMs, from, to, 0);
    }

    /**
     * @return where the ball is at that time, which before the leg is its start and after it its end
     */
    Vec at(int ms) {
        double u = Math.clamp((ms - fromMs) / (double) (toMs - fromMs), 0, 1);
        if (kind == Kind.ROLL) {
            // It leaves the bat quickly and has lost half its speed by the end
            double gone = 1.5 * u - 0.5 * u * u;
            double falling = Math.max(0, 1 - u / DOWN_BY);
            Vec along = from.towards(to, gone);
            return along.atHeight(to.y() + (from.y() - to.y()) * falling * falling);
        }
        double seconds = (toMs - fromMs) / 1_000.0;
        Vec straight = from.towards(to, u);
        // With the ends and the time fixed, gravity leaves only one curve between them
        double height = straight.y() + GRAVITY / 2 * seconds * seconds * u * (1 - u);
        return new Vec(straight.x() + bendM * (u * u - u), height, straight.z());
    }

    /**
     * @return how fast a ball in flight is going as the leg ends, in metres a second each way, which is how it would
     * carry on if nothing stopped it
     */
    Vec velocityAtEnd() {
        double seconds = (toMs - fromMs) / 1_000.0;
        return new Vec((to.x() - from.x() + bendM) / seconds,
                (to.y() - from.y()) / seconds - GRAVITY / 2 * seconds, (to.z() - from.z()) / seconds);
    }

    /**
     * @return where a ball going that fast is after that long in the air
     */
    static Vec carriedOn(Vec from, Vec velocity, double seconds) {
        return new Vec(from.x() + velocity.x() * seconds,
                from.y() + velocity.y() * seconds - GRAVITY / 2 * seconds * seconds, from.z() + velocity.z() * seconds);
    }

    /**
     * @return how long something takes to fly that far when hit up at that angle, in seconds
     */
    static double hangTime(double metres, double degreesUp) {
        return Math.sqrt(2 * metres * Math.tan(Math.toRadians(degreesUp)) / GRAVITY);
    }
}
