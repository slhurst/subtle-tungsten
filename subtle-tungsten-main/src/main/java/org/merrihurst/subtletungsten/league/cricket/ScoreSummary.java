package org.merrihurst.subtletungsten.league.cricket;

import java.util.List;
import java.util.Objects;

import org.merrihurst.career.model.FixtureResult;

/**
 * Cricket's account of a played fixture, which the career keeps with its result: each side's score and innings, and the
 * over rate each kept.
 *
 * @param innings        each innings in the order it was played; empty for a fixture summed up without its cricket,
 *                       such as one of the pre-history
 * @param homeOversShort how many overs the home side fell short of the over rate it had to bowl at, which costs it a
 *                       point each in the County Championship; 0 for a side that kept up, or a fixture of any other
 *                       format
 * @param awayOversShort likewise for the away side
 * @param conceded       the ids of the clubs that conceded the match before it began, having too few players to raise a
 *                       side ({@link ConcededMatch}); empty for a fixture that was played
 */
public record ScoreSummary(SideScore home, SideScore away, List<InningsScore> innings, int homeOversShort,
                           int awayOversShort, List<Integer> conceded) implements FixtureResult.Detail {

    public ScoreSummary {
        Objects.requireNonNull(home, "home");
        Objects.requireNonNull(away, "away");
        innings = innings == null ? List.of() : List.copyOf(innings);
        // An older save has none
        conceded = conceded == null ? List.of() : List.copyOf(conceded);
        if (homeOversShort < 0 || awayOversShort < 0) {
            throw new IllegalArgumentException("A side can't be a negative number of overs short");
        }
    }

    /**
     * A fixture that neither side conceded.
     */
    public ScoreSummary(SideScore home, SideScore away, List<InningsScore> innings, int homeOversShort,
                        int awayOversShort) {
        this(home, away, innings, homeOversShort, awayOversShort, List.of());
    }

    /**
     * Both sides' scores, without their innings, and both keeping up with the over rate.
     */
    public ScoreSummary(SideScore home, SideScore away) {
        this(home, away, List.of(), 0, 0);
    }

    /**
     * Both sides keeping up with the over rate.
     */
    public ScoreSummary(SideScore home, SideScore away, List<InningsScore> innings) {
        this(home, away, innings, 0, 0);
    }

    /**
     * @return a cricket result's scorecard
     * @throws ClassCastException if the result isn't cricket's
     */
    public static ScoreSummary of(FixtureResult result) {
        return (ScoreSummary) result.detail();
    }

    /**
     * Without the partnerships and dismissals, which are only for the records to see when the week is played, and would
     * add much to a history that only ever grows.
     */
    @Override
    public ScoreSummary forHistory() {
        return new ScoreSummary(home, away, innings.stream().map(InningsScore::forHistory).toList(), homeOversShort,
                awayOversShort, conceded);
    }

    /**
     * Only each innings' total, which is all a fixture list needs; the figures are kept with the fixture's full result.
     */
    @Override
    public ScoreSummary slim() {
        return new ScoreSummary(home, away, innings.stream().map(InningsScore::totalOnly).toList(), homeOversShort,
                awayOversShort, conceded);
    }
}
