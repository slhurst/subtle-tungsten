package org.merrihurst.subtletungsten.league.market;

/**
 * A player's answer to personal terms.
 *
 * @param terms  what they'd sign: the counter-offer, or the offer itself if accepted, or {@code null} if rejected
 * @param reason why, for showing to the user
 */
public record TermsResponse(Verdict verdict, PersonalTerms terms, String reason) {
}
