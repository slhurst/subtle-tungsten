package org.merrihurst.subtletungsten.league.competition;

import java.time.DayOfWeek;
import java.util.Objects;

/**
 * When in its week a fixture is played.
 *
 * @param first   the first day of play
 * @param days    how many consecutive days it lasts, which may run into the next week
 * @param evening whether it starts in the evening
 */
public record MatchDays(DayOfWeek first, int days, boolean evening) {
    public MatchDays {
        Objects.requireNonNull(first, "first");
    }
}
