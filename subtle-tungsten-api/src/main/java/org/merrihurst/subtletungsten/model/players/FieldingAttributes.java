package org.merrihurst.subtletungsten.model.players;

/**
 * How well a player fields, out of 100. A rating of 100 is flawless: such a fielder never drops a catch, and such a
 * keeper never misses a stumping or lets a bye through.
 *
 * @param fielding how safely the player catches and how often the ball goes to them in a catching position
 * @param keeping  how well the player keeps wicket. Only the side's wicketkeeper's counts, so other players' is
 *                 whatever they were given, usually 0
 * @param speed    how quickly the player gets to the ball and returns it. Captains put their quickest fielders in the
 *                 deep, and they make more of the run outs
 * @param closeCatching how safely the player catches close to the bat: at slip, gully or short leg
 * @param throwing how strong and true the player's arm is, which deters the batters from a second run
 */
public record FieldingAttributes(int fielding, int keeping, int speed, int closeCatching, int throwing) {
    /**
     * The rating of an average international fielder or keeper, who drops catches, misses stumpings and lets through
     * byes at the usual rate.
     */
    public static final int AVERAGE_RATING = 70;

    /**
     * An average fielder and keeper, for players whose fielding nobody has rated.
     */
    public static final FieldingAttributes AVERAGE = new FieldingAttributes(AVERAGE_RATING, AVERAGE_RATING);

    public FieldingAttributes {
        if (outOfRange(fielding) || outOfRange(keeping) || outOfRange(speed) || outOfRange(closeCatching)
                || outOfRange(throwing)) {
            throw new IllegalArgumentException("fielding ratings must be between 0 and 100: " + fielding + ", "
                    + keeping + ", " + speed + ", " + closeCatching + ", " + throwing);
        }
    }

    /**
     * For a player whose close catching equals their catching and whose throwing equals their speed, as for anyone
     * nobody has rated them for.
     */
    public FieldingAttributes(int fielding, int keeping, int speed) {
        this(fielding, keeping, speed, fielding, speed);
    }

    /**
     * @return the same fielder, with the given close catching and throwing
     */
    public FieldingAttributes withCloseCatchingAndThrowing(int closeCatching, int throwing) {
        return new FieldingAttributes(fielding, keeping, speed, closeCatching, throwing);
    }

    /**
     * For a player whose speed nobody has rated, who is as quick as an average fielder. With everyone's speed equal,
     * fielders are placed exactly as they were before speed was rated.
     */
    public FieldingAttributes(int fielding, int keeping) {
        this(fielding, keeping, AVERAGE_RATING);
    }

    /**
     * Safe hands close to the bat are the nearest thing to keeping, but standing back for the quicks and up for the
     * spinners all day is another job, so somebody who doesn't do it is about half as good at it as they are there.
     *
     * @return how well the player would keep wicket, if they aren't a keeper but had to stand in as one. Their own
     * {@link #keeping} doesn't say, as nobody rates it
     */
    public int standInKeeping() {
        return closeCatching / 2;
    }

    /**
     * @return the same fielder, standing in as wicketkeeper
     */
    FieldingAttributes standingInAsKeeper() {
        return new FieldingAttributes(fielding, standInKeeping(), speed, closeCatching, throwing);
    }

    private static boolean outOfRange(int rating) {
        return rating < 0 || rating > 100;
    }
}
