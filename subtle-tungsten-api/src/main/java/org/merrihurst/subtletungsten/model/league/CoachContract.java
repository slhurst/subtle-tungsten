package org.merrihurst.subtletungsten.model.league;

/**
 * A coach's employment by a club. A coach with none is free to be hired.
 *
 * @param annualWage   in pounds
 * @param expirySeason the last season it covers
 */
public record CoachContract(int coachId, int clubId, long annualWage, int expirySeason) {
}
