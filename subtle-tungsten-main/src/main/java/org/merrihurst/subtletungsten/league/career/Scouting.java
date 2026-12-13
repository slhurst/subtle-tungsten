package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.market.MarketBook;
import org.merrihurst.subtletungsten.league.market.TransferWindow;

import java.util.SplittableRandom;
import java.util.random.RandomGenerator;

/**
 * What the user's scouts make of whether a player would join their club. A club can't know that for sure until it asks,
 * so the market shows an impression instead: usually right, but wrong now and then about a player close to making up
 * his mind.
 * <p>
 * An impression is worked out from the career rather than saved, from a generator of its own, so it draws from no
 * other stream. It stays the same for a player through a window, so that looking again doesn't change the scouts'
 * minds, and is formed afresh for the next.
 */
public final class Scouting {

    /**
     * How far, at most, a scout's reading of a player's {@linkplain MarketBook#willingness willingness} is out. Most
     * readings are out by much less.
     */
    static final double MOST_MISREAD = 8;

    /**
     * How willing a player has to seem before a scout calls him keen, rather than one who might listen.
     */
    static final double KEEN = 6;

    private Scouting() {
    }

    /**
     * What a scout reports of a player's interest in joining, declared keenest first, which {@link #atLeast} relies on.
     */
    public enum Interest {
        KEEN("Keen"), MIGHT_LISTEN("Might listen"), UNLIKELY("Unlikely");

        private final String label;

        Interest(String label) {
            this.label = label;
        }

        /**
         * @return how the market describes it
         */
        public String label() {
            return label;
        }

        /**
         * @return whether this is as keen as {@code least} or keener
         */
        public boolean atLeast(Interest least) {
            return compareTo(least) <= 0;
        }
    }

    /**
     * @return what the user's scouts think of the player's interest in joining the club, this window
     */
    public static Interest impression(Career career, MarketBook book, int playerId, int clubId) {
        long window = Streams.of(career.seed(), Purpose.SCOUTING, career.season(),
                TransferWindow.latest(career.week()).ordinal()).nextLong();
        // Each player and club has a generator of their own, which the window's seed and both ids tell apart
        RandomGenerator scout = new SplittableRandom(window ^ ((long) playerId << 32 | clubId & 0xFFFF_FFFFL));
        // The sum of two draws errs by a little more often than by a lot
        double misread = (scout.nextDouble() + scout.nextDouble() - 1) * MOST_MISREAD;
        double seeming = book.willingness(playerId, clubId) + misread;
        if (seeming >= KEEN) {
            return Interest.KEEN;
        }
        return seeming >= 0 ? Interest.MIGHT_LISTEN : Interest.UNLIKELY;
    }
}
