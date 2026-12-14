package org.merrihurst.subtletungsten.league.finance;

/**
 * A club that couldn't pay its wages. It stays in administration, under a transfer embargo, until it's out of the red.
 *
 * @param balance   the balance that put it there, or 0 in a save from before it was remembered
 * @param overdraft the limit it had gone past, or 0 likewise
 *
 * @param season the season it went in
 * @param week   the week it went in
 */
public record Administration(int season, int week, long balance, long overdraft) {

    public Administration(int season, int week) {
        this(season, week, 0, 0);
    }
}
