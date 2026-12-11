package org.merrihurst.subtletungsten.league.finance;

/**
 * A deal a club has signed. The terms are those of the {@link SponsorOffer} it accepted, though a relegation may since
 * have cut the fee.
 *
 * @param firstSeason the first season it pays for
 * @param lastSeason  the last
 */
public record Sponsorship(SponsorOffer terms, long annualFee, int firstSeason, int lastSeason) {
    public static Sponsorship of(SponsorOffer offer, int firstSeason) {
        return new Sponsorship(offer, offer.annualFee(), firstSeason, firstSeason + offer.seasons() - 1);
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
