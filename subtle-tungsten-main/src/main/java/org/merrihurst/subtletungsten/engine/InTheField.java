package org.merrihurst.subtletungsten.engine;

/**
 * What the fielders, the keeper and the umpire bring to an over, beyond how good they are: how tired the fielders
 * are, whether they fumble, whether the keeper chooses where to stand, and whether the umpire is a little slower to
 * give out the captain of a side at its own ground. None of it draws from the ball calculator's stream.
 * <p>
 * The engine was calibrated before any of it, as {@link #AS_CALIBRATED} plays, which changes no ball and draws nothing
 * more, and that's how the simulator's neutral mode plays, as its seeded results are pinned.
 *
 * @param tiredness     how far the fielders have tired since the last break, from 0 when fresh to 1 at the end of a
 *                      long session (see {@link #of}). Tired fielders drop more catches and fumble more, and fresh ones
 *                      fewer
 * @param fumbles       whether fielders misfield and give away overthrows (see {@link Fumbling}), and the umpires
 *                      call the rare things {@link RareLaws} has
 * @param keeperChooses whether the keeper chooses to stand up to a medium pacer or back (see
 *                      {@code StandingUp}). Otherwise the odds are the usual mix of both
 * @param homeBatting   whether the batting side is at its own ground, where the umpire is a little slower to give its
 *                      captain out (see {@code FallibleUmpiring})
 * @param yetToBat      whether the fielding side has yet to bat in the match, so that penalty runs could open its innings
 */
public record InTheField(double tiredness, boolean fumbles, boolean keeperChooses, boolean homeBatting,
                         boolean yetToBat) {

    /**
     * As the engine was calibrated: fielders as tired as they are on average over a session, who never fumble, the
     * usual odds whoever keeps, and an umpire who favours nobody.
     */
    public static final InTheField AS_CALIBRATED = new InTheField(0.5, false, false, false);

    /**
     * The overs after which fielders are as tired as they get in a long match: a full two-hour session. A limited-overs
     * innings has no break, so its fielders tire over the whole of it instead, the shorter the innings the more
     * intensely.
     */
    public static final int SESSION_OVERS = 30;

    /**
     * How much more often than usual fully tired fielders drop catches and fumble, and how much less often fresh ones
     * do. The usual rate is for fielders halfway to tired, which the engine was calibrated with, so a catch an average
     * fielder drops 12% of the time on average goes down about 10% of the time early in a session and 14% late in it,
     * and a Test drops as many as before.
     */
    static final double TIRED_ERRORS = 0.2;

    public InTheField {
        if (!(tiredness >= 0 && tiredness <= 1)) {
            throw new IllegalArgumentException("Tiredness is from 0 to 1, not " + tiredness);
        }
    }

    /**
     * A side in the field that has already batted, or plays an innings on its own.
     */
    public InTheField(double tiredness, boolean fumbles, boolean keeperChooses, boolean homeBatting) {
        this(tiredness, fumbles, keeperChooses, homeBatting, false);
    }

    InTheField withYetToBat(boolean yetToBat) {
        return new InTheField(tiredness, fumbles, keeperChooses, homeBatting, yetToBat);
    }

    /**
     * Everything that comes after the engine's calibration, played.
     *
     * @param oversIntoSession the overs bowled since the last break, or since the innings began if there's been none
     *                         in it
     * @param sessionOvers     the overs by which the fielders are as tired as they get: {@link #SESSION_OVERS} in a
     *                         long match, and the innings' overs in a limited-overs one. Either way, they're halfway
     *                         there on average, as the engine was calibrated
     * @param homeBatting      whether the batting side is at its own ground
     */
    public static InTheField of(int oversIntoSession, int sessionOvers, boolean homeBatting) {
        return new InTheField(Math.clamp((double) oversIntoSession / sessionOvers, 0, 1), true, true, homeBatting);
    }

    /**
     * @return how many times as often as usual these fielders drop a catch, miss a stumping or fumble. Exactly 1
     * {@linkplain #AS_CALIBRATED as calibrated}, so that a chance is taken exactly as before fielders tired
     */
    double errors() {
        return 1 + 2 * TIRED_ERRORS * (tiredness - AS_CALIBRATED.tiredness);
    }
}
