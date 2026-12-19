package org.merrihurst.career.market;

/**
 * How big a sport's squads are, which the market's limits and the computer's business go by. A club's own players never
 * drop below the minimum through business, nor its own and borrowed players rise above the maximum, whatever the
 * sport.
 *
 * @param side            how many play in an event, as the sport's line-up fields them: cricket's XI
 * @param hopefuls        how many of a squad, best first, hope to play, the side and those who travel with it, beyond
 *                        whom a club may lend its youngsters out
 * @param minimum         the fewest players a club may be left with
 * @param target          how many players a computer club would like, and renews and signs towards
 * @param maximum         the most players a club may hold, its borrowed players with its own
 * @param homeMinimum     the fewest home players a club may be left with, enough that a side is always legal however
 *                        many from overseas the sport lets it field
 * @param fullTimeMinimum how many full-time contracts a club in a professional division must hold, which a promoted
 *                        club has to find; no more than the fewest players it may have
 */
public record SquadSizes(int side, int hopefuls, int minimum, int target, int maximum, int homeMinimum,
                         int fullTimeMinimum) {

    public SquadSizes {
        if (side < 1 || hopefuls < side || minimum < hopefuls || target < minimum || maximum < target) {
            throw new IllegalArgumentException("Squad sizes out of order: side " + side + ", hopefuls " + hopefuls
                    + ", minimum " + minimum + ", target " + target + ", maximum " + maximum);
        }
        if (homeMinimum < 0 || homeMinimum > minimum || fullTimeMinimum < 0 || fullTimeMinimum > minimum) {
            throw new IllegalArgumentException("Home players " + homeMinimum + " or full-timers " + fullTimeMinimum
                    + " don't fit squads of at least " + minimum);
        }
    }
}
