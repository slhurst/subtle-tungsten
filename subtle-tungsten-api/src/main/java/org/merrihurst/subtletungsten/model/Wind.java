package org.merrihurst.subtletungsten.model;

/**
 * The wind over the ground on a day of a match, taken as steady through that day. {@link #CALM} is how every match was played
 * before the wind counted, so it changes nothing. What it does to the ball is the engine's to say
 * ({@code engine.ball.Breeze} and {@code WindOdds}).
 *
 * @param mph     how strong it is, in miles an hour
 * @param towards the bearing it blows towards, in whole degrees from 0 to 359. Bearings are the ground's, as a
 *                {@link org.merrihurst.subtletungsten.model.ground.Boundary}'s are, with 0 straight beyond end A. A calm
 *                has no direction, so it's always 0
 */
public record Wind(double mph, int towards) {

    /** No wind at all. */
    public static final Wind CALM = new Wind(0, 0);

    /** Stronger than any wind play goes on in, so a save can't bring in something absurd. */
    static final double MOST_MPH = 60;

    public Wind {
        if (!(mph >= 0 && mph <= MOST_MPH)) {
            throw new IllegalArgumentException("A wind can't be " + mph + " mph");
        }
        towards = mph == 0 ? 0 : Math.floorMod(towards, 360);
    }

    public boolean calm() {
        return mph == 0;
    }

    /**
     * @param bearing a direction on the ground, in degrees
     * @return how hard it blows that way, in miles an hour: all of it straight downwind, none of it across, and
     * negative for something going into it. Exactly 0 when it's calm
     */
    public double along(double bearing) {
        return calm() ? 0 : mph * Math.cos(Math.toRadians(towards - bearing));
    }
}
