package org.merrihurst.subtletungsten.league.finance;

/**
 * A club that couldn't pay its wages. It stays in administration, under a transfer embargo, until it's out of the red.
 *
 * @param season the season it went in
 * @param week   the week it went in
 */
public record Administration(int season, int week) {
}
