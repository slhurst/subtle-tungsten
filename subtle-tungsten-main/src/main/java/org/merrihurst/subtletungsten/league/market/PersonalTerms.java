package org.merrihurst.subtletungsten.league.market;

/**
 * A contract offered to, or asked for by, a player.
 *
 * @param seasons how many seasons it covers, counting the one it starts in
 */
public record PersonalTerms(long annualWage, int seasons, boolean fullTime) {
}
