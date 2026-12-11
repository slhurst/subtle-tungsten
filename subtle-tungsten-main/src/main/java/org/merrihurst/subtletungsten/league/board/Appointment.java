package org.merrihurst.subtletungsten.league.board;

/**
 * A manager in a job, and how far the board trusts them.
 */
public record Appointment(int clubId, int managerId, int confidence) {
}
