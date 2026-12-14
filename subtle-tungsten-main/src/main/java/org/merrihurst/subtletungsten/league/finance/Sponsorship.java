package org.merrihurst.subtletungsten.league.finance;

import org.merrihurst.subtletungsten.model.league.Division;

/**
 * A deal a club has signed. The terms are those of the {@link SponsorOffer} it accepted, though the fee is cut while
 * the club plays below the division it signed in.
 *
 * @param firstSeason the first season it pays for
 * @param lastSeason  the last
 * @param signedIn    the division the club was in when it signed, or {@code null} for a deal saved before that was
 *                    kept, which counts as signed in the division of the next season to end
 */
public record Sponsorship(SponsorOffer terms, long annualFee, int firstSeason, int lastSeason, Division signedIn) {
    public static Sponsorship of(SponsorOffer offer, int firstSeason, Division signedIn) {
        return new Sponsorship(offer, offer.annualFee(), firstSeason, firstSeason + offer.seasons() - 1, signedIn);
    }

    public SponsorSlot slot() {
        return terms.slot();
    }

    public String sponsor() {
        return terms.sponsor();
    }

    public boolean activeIn(int season) {
        return season >= firstSeason && season <= lastSeason;
    }
}
