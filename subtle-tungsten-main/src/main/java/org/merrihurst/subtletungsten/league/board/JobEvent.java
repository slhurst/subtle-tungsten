package org.merrihurst.subtletungsten.league.board;

/**
 * Something that happened in the job market, for the news. A manager who has left the game is no longer in the new
 * state, so look their name up in the one from before.
 */
public record JobEvent(Type type, int clubId, int managerId) {
    public enum Type {
        SACKED, RESIGNED, RETIRED, APPOINTED, OFFERED, REJECTED
    }
}
