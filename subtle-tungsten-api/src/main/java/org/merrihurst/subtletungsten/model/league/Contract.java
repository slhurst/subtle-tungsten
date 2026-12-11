package org.merrihurst.subtletungsten.model.league;

/**
 * A player's registration with a club. A player with none is a free agent.
 *
 * @param annualWage   in pounds
 * @param expirySeason the last season it covers
 * @param fullTime     whether they're a professional, so free for every fixture
 */
public record Contract(int playerId, int clubId, long annualWage, int expirySeason, boolean fullTime) {
}
