package org.merrihurst.subtletungsten.league.squad;

/**
 * A line of a player's career figures: some set of fixtures added up, in the sport's own shape, which its stat book
 * makes from each performance ({@link org.merrihurst.subtletungsten.league.sport.StatBook#line}) and shows.
 */
public interface CareerLine {

    /**
     * No fixtures at all, which adds to any sport's line as nothing.
     */
    CareerLine NONE = new None();

    /**
     * @return how many fixtures the line adds up
     */
    int matches();

    /**
     * @return this line and the other, of the same sport, added up
     */
    CareerLine plus(CareerLine other);

    /**
     * The empty line before a sport's first is added to it.
     */
    record None() implements CareerLine {
        @Override
        public int matches() {
            return 0;
        }

        @Override
        public CareerLine plus(CareerLine other) {
            return other;
        }
    }
}
