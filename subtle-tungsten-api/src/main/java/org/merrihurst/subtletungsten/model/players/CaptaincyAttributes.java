package org.merrihurst.subtletungsten.model.players;

/**
 * How well a player captains, out of 100. Only the captain's count, and only in a side that has one: a team with no
 * captain named plays as every side did before captains were, whatever its players' ratings. How the captain handles
 * pressure isn't here, as it's their {@linkplain BattingAttributes#composure() composure}.
 *
 * @param management how well the captain gets the best out of the rest of the side: above {@link #AVERAGE_RATING} they
 *                   play above themselves, below it beneath themselves
 * @param tactics    how often the captain makes the right call: who bowls, how the batters play, the field and the toss.
 *                   At 100 they always make it; the lower it is, the more often they don't
 */
public record CaptaincyAttributes(int management, int tactics) {
    /**
     * The rating of an average captain, whose management neither lifts nor lowers the side.
     */
    public static final int AVERAGE_RATING = 50;

    /**
     * An average captain, for players whose captaincy nobody has rated.
     */
    public static final CaptaincyAttributes AVERAGE = new CaptaincyAttributes(AVERAGE_RATING, AVERAGE_RATING);

    /**
     * The rating points a captain of the best management lifts each of the rest of their side by, and one of the
     * worst lowers them by: about 4% on the odds, less than a typical day's form, as it's spread over ten players and
     * the whole match. It's here, with the ratings, because both the match ({@code Captaincy.lift}) and the market
     * (what a captain is worth) go by it.
     */
    public static final double MANAGEMENT_POINTS = 3;

    public CaptaincyAttributes {
        if (management < 0 || management > 100 || tactics < 0 || tactics > 100) {
            throw new IllegalArgumentException("Captaincy ratings must be between 0 and 100: " + management + ", "
                    + tactics);
        }
    }
}
