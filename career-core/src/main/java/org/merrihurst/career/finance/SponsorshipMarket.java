package org.merrihurst.career.finance;

import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.Ground;
import org.merrihurst.career.model.Stand;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * The sponsors: what a club has to sell, what they'll offer for it and what becomes of their deals.
 */
public final class SponsorshipMarket {
    static final int MOST_OFFERS = 3;
    static final int LONGEST_DEAL = 5;

    private SponsorshipMarket() {
    }

    /**
     * @param kinds the kinds of sponsorship the club's sport sells
     * @return the slots with no deal for the season, in the same order every time
     */
    public static List<SponsorSlot> vacant(Ground ground, SponsorSlots kinds, List<Sponsorship> deals, int season) {
        List<SponsorSlot> slots = new ArrayList<>();
        for (SlotType type : kinds.all()) {
            if (type.perStand()) {
                for (Stand stand : ground.stands()) {
                    slots.add(new SponsorSlot(type, stand.name()));
                }
            } else {
                slots.add(new SponsorSlot(type, null));
            }
        }
        deals.stream().filter(d -> d.activeIn(season)).forEach(d -> slots.remove(d.slot()));
        return slots;
    }

    /**
     * @return what a slot is worth a year, before sponsors disagree about it
     * @param cupRounds the cup ties the club won last season, which put it in the public eye
     */
    public static long value(SlotType type, Division division, Popularity popularity, int cupRounds) {
        return Math.round(TierEconomics.of(division).shirtSponsor() * type.worth() * popularity.factor()
                * popularity.factor() * (1 + 0.05 * cupRounds));
    }

    /**
     * @param taken the names of sponsors already backing the club, which won't offer again
     * @return one to three offers for the slot, from different sponsors
     */
    public static List<SponsorOffer> offers(SponsorSlot slot, Division division, Popularity popularity,
                                            int cupRounds, Set<String> taken, RandomGenerator random) {
        long value = value(slot.type(), division, popularity, cupRounds);
        Set<String> names = new HashSet<>(taken);
        int count = 1 + random.nextInt(MOST_OFFERS);
        List<SponsorOffer> offers = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String name = SponsorNames.draw(names, random);
            names.add(name);
            long fee = Math.round(value * (0.75 + 0.5 * random.nextDouble()));
            int seasons = 1 + random.nextInt(LONGEST_DEAL);
            long promotion = division.top() ? 0 : Math.round(fee * 0.3 * random.nextDouble());
            long trophy = Math.round(fee * 0.25 * random.nextDouble());
            int cut = 10 + random.nextInt(31);
            boolean release = random.nextDouble() < 0.2;
            offers.add(new SponsorOffer(slot, name, seasons, fee, promotion, trophy, cut, release));
        }
        return offers;
    }

    /**
     * Pays bonuses, drops the deals that have run out, and judges the rest by how far the club will now be below the
     * division it signed them in: a sponsor that signed a club in that division has nothing to complain of, however
     * far it has been up and back since. A release clause is used only in a season that relegates the club.
     *
     * @param from the division the club has just played in
     * @param to   the division it plays in next season
     */
    public static SponsorSeasonEnd seasonEnd(List<Sponsorship> deals, int season, Division from, Division to,
                                             boolean trophy) {
        List<Sponsorship> kept = new ArrayList<>();
        List<Cash> bonuses = new ArrayList<>();
        for (Sponsorship deal : deals) {
            SponsorOffer terms = deal.terms();
            if (deal.activeIn(season)) {
                if (to.tier() < from.tier() && terms.promotionBonus() > 0) {
                    bonuses.add(new Cash(LedgerCategory.SPONSOR_BONUS, terms.promotionBonus(), deal.sponsor()));
                }
                if (trophy && terms.trophyBonus() > 0) {
                    bonuses.add(new Cash(LedgerCategory.SPONSOR_BONUS, terms.trophyBonus(), deal.sponsor()));
                }
            }
            if (deal.lastSeason() <= season) {
                continue;
            }
            Division signedIn = deal.signedIn() == null ? from : deal.signedIn();
            int below = Math.max(0, to.tier() - signedIn.tier());
            if (below > 0 && to.tier() > from.tier() && terms.releaseClause()) {
                continue;
            }
            // A deal whose club is as far below as before keeps its fee, which may have been cut under older rules
            long fee = below == Math.max(0, from.tier() - signedIn.tier()) ? deal.annualFee() : cut(terms, below);
            kept.add(new Sponsorship(terms, fee, deal.firstSeason(), deal.lastSeason(), signedIn));
        }
        return new SponsorSeasonEnd(kept, bonuses);
    }

    /**
     * @return the fee for a club so many divisions below the one it signed in, each taking the cut again
     */
    private static long cut(SponsorOffer terms, int below) {
        long fee = terms.annualFee();
        for (int i = 0; i < below; i++) {
            fee = fee * (100 - terms.relegationCut()) / 100;
        }
        return fee;
    }
}
