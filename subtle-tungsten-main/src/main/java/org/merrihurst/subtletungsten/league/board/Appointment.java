package org.merrihurst.subtletungsten.league.board;

/**
 * A manager in a job, and how far the board trusts them.
 *
 * @param matches the league matches the manager has taken charge of at this club, up to the {@code seen}th of the
 *                season. A save from before this was recorded reads as null, which means the manager was in post long
 *                enough to have been judged already.
 * @param seen    the league matches the club had played this season when the board last reviewed
 */
public record Appointment(int clubId, int managerId, int confidence, Integer matches, int seen) {
    public Appointment {
        if (matches == null) {
            matches = Board.GRACE_MATCHES;
        }
    }

    /**
     * A manager who has yet to take charge of a match.
     */
    public Appointment(int clubId, int managerId, int confidence) {
        this(clubId, managerId, confidence, 0, 0);
    }

    /**
     * @param played the league matches the club has played this season
     * @return this, with the matches since the last review counted as the manager's
     */
    public Appointment reviewed(int confidence, int played) {
        int more = Math.max(0, played - seen);
        return new Appointment(clubId, managerId, confidence, matches + more, Math.max(seen, played));
    }

    /**
     * @return this at the start of a new season, when the club's played count goes back to nothing
     */
    public Appointment newSeason() {
        return new Appointment(clubId, managerId, confidence, matches, 0);
    }

    /**
     * @return whether the manager has had long enough for the board to judge by results
     */
    public boolean settled() {
        return matches >= Board.GRACE_MATCHES;
    }
}
