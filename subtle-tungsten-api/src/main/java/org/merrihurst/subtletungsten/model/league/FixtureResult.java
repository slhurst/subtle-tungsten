package org.merrihurst.subtletungsten.model.league;

import java.util.List;
import java.util.Objects;

/**
 * The summary of a played fixture, which is all a career keeps of one.
 *
 * @param classification how the two clubs finished, which is all the career's core knows of the result; cricket's
 *                       names for it are {@code league.versus.Outcome}'s
 * @param summary     the result in words, e.g. {@code Kent won by 4 wickets}
 * @param daysPlayed  the days on which there was play, which is what spectators paid for
 * @param innings     each innings in the order it was played; empty for a fixture summed up without its cricket, such
 *                    as one of the pre-history, or one saved before inningses were kept
 * @param homeOversShort how many overs the home side fell short of the over rate it had to bowl at, which costs it
 *                       a point each in the County Championship; 0 for a side that kept up, a fixture of any other
 *                       format, or one saved before over rates counted
 * @param awayOversShort likewise for the away side
 */
public record FixtureResult(long fixtureId, Classification classification, SideScore home, SideScore away,
                            List<PlayerPerformance> performances, String summary, int daysPlayed,
                            List<InningsScore> innings, int homeOversShort, int awayOversShort) {
    public FixtureResult {
        Objects.requireNonNull(classification, "classification");
        Objects.requireNonNull(home, "home");
        Objects.requireNonNull(away, "away");
        performances = List.copyOf(performances);
        innings = innings == null ? List.of() : List.copyOf(innings);
        if (homeOversShort < 0 || awayOversShort < 0) {
            throw new IllegalArgumentException("A side can't be a negative number of overs short");
        }
    }

    /**
     * A result in which both sides kept up with the over rate.
     */
    public FixtureResult(long fixtureId, Classification classification, SideScore home, SideScore away,
                         List<PlayerPerformance> performances, String summary, int daysPlayed,
                         List<InningsScore> innings) {
        this(fixtureId, classification, home, away, performances, summary, daysPlayed, innings, 0, 0);
    }

    public FixtureResult(long fixtureId, Classification classification, SideScore home, SideScore away,
                         List<PlayerPerformance> performances, String summary, int daysPlayed) {
        this(fixtureId, classification, home, away, performances, summary, daysPlayed, List.of());
    }

    /**
     * @return the result as the history of fixtures keeps it: without the partnerships and dismissals, which are only
     * for the records to see when the week is played, and would add much to a file that only ever grows
     */
    public FixtureResult forHistory() {
        return new FixtureResult(fixtureId, classification, home, away, performances, summary, daysPlayed,
                innings.stream().map(InningsScore::forHistory).toList(), homeOversShort, awayOversShort);
    }

    /**
     * @return the result as a career's snapshot keeps it: without the players' figures, which are kept with the
     * fixture's full result instead
     */
    public FixtureResult slim() {
        return new FixtureResult(fixtureId, classification, home, away, List.of(), summary, daysPlayed,
                innings.stream().map(InningsScore::totalOnly).toList(), homeOversShort, awayOversShort);
    }
}
