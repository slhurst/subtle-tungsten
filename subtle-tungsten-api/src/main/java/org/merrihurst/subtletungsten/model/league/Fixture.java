package org.merrihurst.subtletungsten.model.league;

import java.util.Objects;

/**
 * A match to be played. Its id is unique within a career and, with the career's seed, seeds the match.
 *
 * @param season       the year
 * @param week         the week of the season, from 1
 * @param division     the division it counts towards, or {@code null} for a cup tie
 * @param cupRound     the cup round, from 1 for the first qualifying round, or 0 for a league match
 * @param neutralVenue whether neither side is at home, as in a cup final
 */
public record Fixture(long id, int season, int week, CompetitionFormat format, Division division, int cupRound,
                      int homeClubId, int awayClubId, boolean neutralVenue) {
    public Fixture {
        Objects.requireNonNull(format, "format");
        if (cupRound < 0 || (division == null) == (cupRound == 0)) {
            throw new IllegalArgumentException("A fixture is either in a division or in a cup round");
        }
        if (homeClubId == awayClubId) {
            throw new IllegalArgumentException("A club can't play itself: " + homeClubId);
        }
    }

    public boolean isCup() {
        return cupRound > 0;
    }

    public boolean involves(int clubId) {
        return homeClubId == clubId || awayClubId == clubId;
    }
}
