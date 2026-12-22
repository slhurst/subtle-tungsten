package org.merrihurst.career.model;

import java.util.Objects;

/**
 * What one player did in one event. Everyone picked has one, even if they did nothing the sport counts.
 *
 * @param captain whether they captained their side, which the winter counts as experience of the job
 * @param figures what the sport counts of what they did, which only the sport reads
 */
public record PlayerPerformance(int playerId, int clubId, boolean captain, Figures figures) {

    /**
     * A sport's own account of a performance. The career keeps it with the result and hands it back to the sport,
     * which is the only one that looks inside.
     */
    public interface Figures {

        /**
         * @return the figures as the history of fixtures keeps them, which is kept for good, so should leave out
         * what's only needed while the week is played
         */
        default Figures forHistory() {
            return this;
        }
    }

    /**
     * @return the performance as the history of fixtures keeps it (see {@link Figures#forHistory})
     */
    public PlayerPerformance forHistory() {
        Figures kept = figures.forHistory();
        return kept == figures ? this : new PlayerPerformance(playerId, clubId, captain, kept);
    }

    public PlayerPerformance {
        Objects.requireNonNull(figures, "figures");
    }

    /**
     * A performance by someone who didn't captain.
     */
    public PlayerPerformance(int playerId, int clubId, Figures figures) {
        this(playerId, clubId, false, figures);
    }
}
