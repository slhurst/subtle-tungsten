package org.merrihurst.subtletungsten.league.board;

/**
 * A job the user can take, until it expires.
 *
 * @param season when it was made
 * @param week   likewise
 */
public record JobOffer(int clubId, int season, int week) {
}
