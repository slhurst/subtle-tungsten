package org.merrihurst.subtletungsten.model.league;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/**
 * An event to be played: a match between two clubs, or a race with a whole field. Its id is unique within a career
 * and, with the career's seed, seeds the event.
 * <p>
 * The core knows only who the entrants are. What their order means is the sport's: a two-sided sport lists the side
 * at home first, and only {@code league.versus} reads it that way, so the core never asks which club is at home.
 *
 * @param season       the year
 * @param week         the week of the season, from 1
 * @param division     the division it counts towards, or {@code null} for a cup tie
 * @param cupRound     the cup round, from 1 for the first qualifying round, or 0 for a league match
 * @param entrants     the clubs taking part, at least two and none twice, in the order the sport gives them
 * @param neutralVenue whether no entrant is at home, as in a cup final
 */
public record Fixture(long id, int season, int week, CompetitionFormat format, Division division, int cupRound,
                      List<Integer> entrants, boolean neutralVenue) {
    public Fixture {
        Objects.requireNonNull(format, "format");
        if (cupRound < 0 || (division == null) == (cupRound == 0)) {
            throw new IllegalArgumentException("A fixture is either in a division or in a cup round");
        }
        entrants = List.copyOf(entrants);
        if (entrants.size() < 2) {
            throw new IllegalArgumentException("An event needs at least two entrants: " + entrants);
        }
        if (new HashSet<>(entrants).size() != entrants.size()) {
            throw new IllegalArgumentException("An entrant can't be entered twice: " + entrants);
        }
    }

    /** A fixture between two clubs, the first named being the one at home unless the venue is neutral. */
    public Fixture(long id, int season, int week, CompetitionFormat format, Division division, int cupRound,
                   int first, int second, boolean neutralVenue) {
        this(id, season, week, format, division, cupRound, List.of(first, second), neutralVenue);
    }

    public boolean isCup() {
        return cupRound > 0;
    }

    public boolean involves(int clubId) {
        return entrants.contains(clubId);
    }

    /**
     * @return the entrants the given club plays against, in the fixture's order: one in a match between two sides,
     * the rest of the field in a race
     * @throws IllegalArgumentException if the club isn't in the fixture
     */
    public List<Integer> opponents(int clubId) {
        if (!involves(clubId)) {
            throw new IllegalArgumentException("Club " + clubId + " isn't in fixture " + id);
        }
        return entrants.stream().filter(e -> e != clubId).toList();
    }
}
