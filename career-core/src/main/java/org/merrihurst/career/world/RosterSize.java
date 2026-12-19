package org.merrihurst.career.world;

/**
 * How big a club's roster is made at a standard, and how many of it come from overseas, each drawn between its bounds.
 *
 * @param smallest       the fewest players, at least the sport's {@link AthleteGenerator#roster} and one more
 * @param largest        the most players
 * @param fewestOverseas the fewest from overseas
 * @param mostOverseas   the most from overseas, who are never the roster's specialists
 */
public record RosterSize(int smallest, int largest, int fewestOverseas, int mostOverseas) {

    public RosterSize {
        if (smallest < 1 || largest < smallest || fewestOverseas < 0 || mostOverseas < fewestOverseas) {
            throw new IllegalArgumentException("Roster of " + smallest + " to " + largest + " with " + fewestOverseas
                    + " to " + mostOverseas + " from overseas");
        }
    }
}
