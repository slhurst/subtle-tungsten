package org.merrihurst.subtletungsten.model.league;

import java.util.List;
import java.util.Objects;

/**
 * The summary of a played fixture, which is all a career keeps of one.
 *
 * @param summary     the result in words, e.g. {@code Kent won by 4 wickets}
 * @param daysPlayed  the days on which there was play, which is what spectators paid for
 */
public record FixtureResult(long fixtureId, Outcome outcome, SideScore home, SideScore away,
                            List<PlayerPerformance> performances, String summary, int daysPlayed) {
    public FixtureResult {
        Objects.requireNonNull(outcome, "outcome");
        Objects.requireNonNull(home, "home");
        Objects.requireNonNull(away, "away");
        performances = List.copyOf(performances);
    }
}
