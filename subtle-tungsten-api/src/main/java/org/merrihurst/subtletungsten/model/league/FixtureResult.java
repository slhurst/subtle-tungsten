package org.merrihurst.subtletungsten.model.league;

import java.util.List;
import java.util.Objects;

/**
 * The summary of a played fixture, which is all a career keeps of one.
 *
 * @param summary     the result in words, e.g. {@code Kent won by 4 wickets}
 * @param daysPlayed  the days on which there was play, which is what spectators paid for
 * @param innings     each innings in the order it was played; empty for a fixture summed up without its cricket, such
 *                    as one of the pre-history, or one saved before inningses were kept
 */
public record FixtureResult(long fixtureId, Outcome outcome, SideScore home, SideScore away,
                            List<PlayerPerformance> performances, String summary, int daysPlayed,
                            List<InningsScore> innings) {
    public FixtureResult {
        Objects.requireNonNull(outcome, "outcome");
        Objects.requireNonNull(home, "home");
        Objects.requireNonNull(away, "away");
        performances = List.copyOf(performances);
        innings = innings == null ? List.of() : List.copyOf(innings);
    }

    public FixtureResult(long fixtureId, Outcome outcome, SideScore home, SideScore away,
                         List<PlayerPerformance> performances, String summary, int daysPlayed) {
        this(fixtureId, outcome, home, away, performances, summary, daysPlayed, List.of());
    }

    /**
     * @return the result as a career's snapshot keeps it: without the players' figures, which are kept with the
     * fixture's full result instead
     */
    public FixtureResult slim() {
        return new FixtureResult(fixtureId, outcome, home, away, List.of(), summary, daysPlayed,
                innings.stream().map(InningsScore::totalOnly).toList());
    }
}
