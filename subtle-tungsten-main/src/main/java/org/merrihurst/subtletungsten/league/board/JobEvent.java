package org.merrihurst.subtletungsten.league.board;

/**
 * Something that happened in the job market, for the news. A manager who has left the game is no longer in the new
 * state, so look their name up in the one from before.
 *
 * @param fromClubId where a headhunted manager came from, which is owed {@code compensation}. Read it only for
 *                   {@link Type#HEADHUNTED}: for anything else it's 0, which isn't a club.
 * @param compensation in pounds, what the appointing club pays the one it took its manager from
 */
public record JobEvent(Type type, int clubId, int managerId, int fromClubId, long compensation) {
    public enum Type {
        SACKED, RESIGNED, RETIRED, APPOINTED, OFFERED, REJECTED,
        /** A club has appointed a computer manager who was in work elsewhere: {@code clubId} is the new club. */
        HEADHUNTED
    }

    public JobEvent(Type type, int clubId, int managerId) {
        this(type, clubId, managerId, 0, 0);
    }
}
