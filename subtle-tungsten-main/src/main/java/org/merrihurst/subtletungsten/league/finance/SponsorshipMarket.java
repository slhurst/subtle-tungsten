package org.merrihurst.subtletungsten.league.finance;

import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Ground;
import org.merrihurst.subtletungsten.model.league.Stand;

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
     * @return the slots with no deal for the season, in the same order every time
     */
    public static List<SponsorSlot> vacant(Ground ground, List<Sponsorship> deals, int season) {
        List<SponsorSlot> slots = new ArrayList<>();
        for (SlotType type : SlotType.values()) {
            if (type == SlotType.STAND_NAME) {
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
            long promotion = division == Division.ONE ? 0 : Math.round(fee * 0.3 * random.nextDouble());
            long trophy = Math.round(fee * 0.25 * random.nextDouble());
            int cut = 10 + random.nextInt(31);
            boolean release = random.nextDouble() < 0.2;
            offers.add(new SponsorOffer(slot, name, seasons, fee, promotion, trophy, cut, release));
        }
        return offers;
    }

    /**
     * Pays bonuses, cuts or ends the deals of a relegated club and drops those that have run out.
     */
    public static SponsorSeasonEnd seasonEnd(List<Sponsorship> deals, int season, boolean promoted,
                                             boolean relegated, boolean trophy) {
        List<Sponsorship> kept = new ArrayList<>();
        List<Cash> bonuses = new ArrayList<>();
        for (Sponsorship deal : deals) {
            SponsorOffer terms = deal.terms();
            if (deal.activeIn(season)) {
                if (promoted && terms.promotionBonus() > 0) {
                    bonuses.add(new Cash(LedgerCategory.SPONSOR_BONUS, terms.promotionBonus(), deal.sponsor()));
                }
                if (trophy && terms.trophyBonus() > 0) {
                    bonuses.add(new Cash(LedgerCategory.SPONSOR_BONUS, terms.trophyBonus(), deal.sponsor()));
                }
            }
            if (deal.lastSeason() <= season || relegated && terms.releaseClause()) {
                continue;
            }
            kept.add(relegated
                    ? new Sponsorship(terms, deal.annualFee() * (100 - terms.relegationCut()) / 100,
                            deal.firstSeason(), deal.lastSeason())
                    : deal);
        }
        return new SponsorSeasonEnd(kept, bonuses);
    }
}
