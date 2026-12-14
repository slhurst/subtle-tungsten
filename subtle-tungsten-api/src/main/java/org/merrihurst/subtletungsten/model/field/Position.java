package org.merrihurst.subtletungsten.model.field;

/**
 * Where a fielder can stand. A position is relative to the batter: its angle is measured from straight past the bowler,
 * positive to the off side, so a field mirrors itself for a left-hander without being set again. The bowler and keeper
 * have no position, as theirs are fixed. Matches are to be saved with these names, so once they are, renaming one needs
 * a new save format.
 */
public enum Position {
    FIRST_SLIP("first slip", 163, Depth.CLOSE),
    SECOND_SLIP("second slip", 157, Depth.CLOSE),
    THIRD_SLIP("third slip", 151, Depth.CLOSE),
    FOURTH_SLIP("fourth slip", 145, Depth.CLOSE),
    GULLY("gully", 125, Depth.CLOSE),
    LEG_SLIP("leg slip", -160, Depth.CLOSE),
    LEG_GULLY("leg gully", -125, Depth.CLOSE),
    SHORT_LEG("short leg", -75, Depth.CLOSE),
    SILLY_POINT("silly point", 80, Depth.CLOSE),
    SILLY_MID_OFF("silly mid-off", 25, Depth.CLOSE),
    SILLY_MID_ON("silly mid-on", -25, Depth.CLOSE),
    POINT("point", 90, Depth.RING),
    COVER_POINT("cover point", 75, Depth.RING),
    COVER("cover", 60, Depth.RING),
    EXTRA_COVER("extra cover", 45, Depth.RING),
    MID_OFF("mid-off", 20, Depth.RING),
    MID_ON("mid-on", -20, Depth.RING),
    MIDWICKET("midwicket", -55, Depth.RING),
    SQUARE_LEG("square leg", -90, Depth.RING),
    SHORT_FINE_LEG("short fine leg", -140, Depth.RING),
    SHORT_THIRD_MAN("short third man", 145, Depth.RING),
    LONG_LEG("long leg", -145, Depth.DEEP),
    DEEP_THIRD_MAN("deep third man", 145, Depth.DEEP),
    DEEP_POINT("deep point", 95, Depth.DEEP),
    DEEP_COVER("deep cover", 60, Depth.DEEP),
    LONG_OFF("long off", 20, Depth.DEEP),
    LONG_ON("long on", -20, Depth.DEEP),
    COW_CORNER("cow corner", -38, Depth.DEEP),
    DEEP_MIDWICKET("deep midwicket", -55, Depth.DEEP),
    DEEP_SQUARE_LEG("deep square leg", -90, Depth.DEEP);

    private final String label;
    private final int angle;
    private final Depth depth;
    /** Worked out once, as it's asked of every fielder for every ball. */
    private final Zone zone;

    Position(String label, int angle, Depth depth) {
        this.label = label;
        this.angle = angle;
        this.depth = depth;
        this.zone = Zone.at(angle);
    }

    /**
     * @return the position as people call it, in lower case for use mid-sentence, e.g. {@code second slip}
     */
    public String label() {
        return label;
    }

    /**
     * @return degrees from straight past the bowler, positive to the off side and negative to the leg side
     */
    public int angle() {
        return angle;
    }

    public Depth depth() {
        return depth;
    }

    /**
     * @return the zone of the ground this position covers
     */
    public Zone zone() {
        return zone;
    }

    public boolean isLegSide() {
        return angle < 0;
    }

    /**
     * @return whether it's one of the leg-side positions behind square, whose number the laws limit. Square itself
     * isn't behind it.
     */
    public boolean isBehindSquareOnLegSide() {
        return angle < -90;
    }

    public boolean isOutsideCircle() {
        return depth == Depth.DEEP;
    }
}
