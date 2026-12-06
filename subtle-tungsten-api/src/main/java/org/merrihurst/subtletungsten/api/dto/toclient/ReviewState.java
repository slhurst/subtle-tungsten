package org.merrihurst.subtletungsten.api.dto.toclient;

/**
 * The reviews in the innings in progress.
 *
 * @param battingReviews how many the batting side has left
 * @param bowlingReviews how many the bowling side has left
 * @param decision       the umpire's decision the user's side has to review or accept, e.g.
 *                       {@code "HM Amla is given out: lbw b Broad"}, or {@code null} if play isn't waiting for that
 * @param feeling        how sure their player is that the umpire is wrong, or {@code null} likewise
 * @param verdict        what came of the latest review in the over shown, by either side, or {@code null} if there
 *                       wasn't one
 */
public record ReviewState(int battingReviews, int bowlingReviews, String decision, String feeling, String verdict) {
}
