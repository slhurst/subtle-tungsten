package org.merrihurst.subtletungsten.model.field;

/**
 * A slice of the ground between two angles, measured from straight past the bowler, positive towards the off side and
 * negative towards the leg side, so a zone means the same to either hand. Shots are sent to these zones, and each
 * {@link Position} covers one. How often a shot goes to each is for whoever sends them to say, in the order of the
 * constants. Behind the wicket, beyond 164 degrees either way, is the keeper's and in no zone.
 */
public enum Zone {
    STRAIGHT(-12, 12),
    MID_OFF(13, 35),
    COVER(36, 70),
    POINT(71, 100),
    BACKWARD_POINT(101, 130),
    THIRD_MAN(131, 164),
    MID_ON(-35, -13),
    MIDWICKET(-70, -36),
    SQUARE_LEG(-110, -71),
    FINE_LEG(-164, -111);

    private static final Zone[] ALL = values();

    private final int from;
    private final int to;

    Zone(int from, int to) {
        this.from = from;
        this.to = to;
    }

    /**
     * @return the smallest angle in the zone, in whole degrees
     */
    public int from() {
        return from;
    }

    /**
     * @return the largest angle in the zone, in whole degrees
     */
    public int to() {
        return to;
    }

    /**
     * @param angle in whole degrees, positive to the off side
     * @return the zone the angle is in
     * @throws IllegalArgumentException if it's behind the wicket, which is in no zone
     */
    public static Zone at(int angle) {
        // Not values(), which copies the array: this is asked of every fielder for every ball
        for (Zone zone : ALL) {
            if (angle >= zone.from && angle <= zone.to) {
                return zone;
            }
        }
        throw new IllegalArgumentException("No zone at " + angle + " degrees");
    }
}
