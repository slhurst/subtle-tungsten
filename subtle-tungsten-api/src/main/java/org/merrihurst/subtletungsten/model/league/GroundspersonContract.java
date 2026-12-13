package org.merrihurst.subtletungsten.model.league;

/**
 * A head groundsperson's employment by a club. A groundsperson with none is free to be hired.
 *
 * @param annualWage   in pounds
 * @param expirySeason the last season it covers
 */
public record GroundspersonContract(int groundspersonId, int clubId, long annualWage, int expirySeason) {
}
