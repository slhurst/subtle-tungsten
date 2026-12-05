package org.merrihurst.subtletungsten.model.players;

/**
 * How well a player fields, out of 100. A rating of 100 is flawless: such a fielder never drops a catch, and such a
 * keeper never misses a stumping or lets a bye through.
 *
 * @param fielding how safely the player catches and how often the ball goes to them in a catching position
 * @param keeping  how well the player keeps wicket. Only the side's wicketkeeper's counts, so other players' is
 *                 whatever they were given, usually 0
 */
public record FieldingAttributes(int fielding, int keeping) {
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
        if (fielding < 0 || fielding > 100 || keeping < 0 || keeping > 100) {
            throw new IllegalArgumentException("fielding ratings must be between 0 and 100: " + fielding + ", " + keeping);
        }
    }
}
