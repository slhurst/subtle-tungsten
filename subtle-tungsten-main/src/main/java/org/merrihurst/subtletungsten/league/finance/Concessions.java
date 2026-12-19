package org.merrihurst.subtletungsten.league.finance;

import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * What a club's spectators spend at the ground beyond their tickets, after what it costs the club to sell it: food and
 * drink, and programmes and the club shop. Both are paid per head, so a full ground earns more than its gate.
 *
 * @param foodAndDrink a spectator's spend on food and drink at a one-day match on a cloudy day
 * @param merchandise  a spectator's spend on programmes and in the shop at a one-day match, which is the division's
 *                     figure for a club of typical popularity
 * @param caterer      whether a sponsor sells its own food or drink at the ground
 * @param outfitter    whether the kit supplier makes sportswear, and so stocks the shop with replica kit
 */
public record Concessions(double foodAndDrink, double merchandise, boolean caterer, boolean outfitter) {

    /**
     * What a sponsor that sells food or drink adds to a spectator's spend on them: its stalls and its brand at the bar.
     */
    public static final double CATERER_LIFT = 1.2;

    /**
     * What a kit supplier that makes sportswear adds to the shop's takings, with replica shirts to sell.
     */
    public static final double OUTFITTER_LIFT = 1.3;

    /**
     * The trades, as {@link SponsorProfile} names them, of sponsors that sell food or drink at the ground.
     */
    private static final Set<String> CATERING_TRADES = Set.of("brewery", "cider maker", "food maker", "dairy");

    private static final String SPORTSWEAR = "sportswear maker";

    /**
     * @param deals the club's sponsorships, of which only those active in the season count
     * @return what a club's spectators spend this season
     */
    public static Concessions of(Division division, Popularity popularity, List<Sponsorship> deals, int season) {
        Objects.requireNonNull(popularity, "popularity");
        TierEconomics tier = TierEconomics.of(division);
        List<Sponsorship> active = deals.stream().filter(d -> d.activeIn(season)).toList();
        boolean caterer = active.stream().anyMatch(d -> caterer(d.sponsor()));
        boolean outfitter = active.stream()
                .anyMatch(d -> d.slot().type() == SlotType.KIT && outfitter(d.sponsor()));
        // A popular club's supporters buy its shirt, and there are more of them to buy it
        return new Concessions(tier.cateringPerHead() * (caterer ? CATERER_LIFT : 1),
                tier.merchandisePerHead() * popularity.factor() / Popularity.TYPICAL_FACTOR
                        * (outfitter ? OUTFITTER_LIFT : 1), caterer,
                outfitter);
    }

    /**
     * @return what a club's spectators spend, before any sponsor's part in it
     */
    public static Concessions of(Support support) {
        return support.division() == null ? new Concessions(0, 0, false, false)
                : of(support.division(), support.popularity(), List.of(), 0);
    }

    /**
     * @return whether a sponsor would sell its own food or drink at a club's ground
     */
    public static boolean caterer(String sponsor) {
        return CATERING_TRADES.contains(SponsorProfile.of(sponsor).trade());
    }

    /**
     * @return whether a sponsor would stock the club's shop, if it supplied the kit
     */
    public static boolean outfitter(String sponsor) {
        return SPORTSWEAR.equals(SponsorProfile.of(sponsor).trade());
    }

    /**
     * What a format's crowd spends is the format's own ({@link CompetitionFormat.Traits#foodAndDrink}). The sun sells
     * drink, and a grey day sends people home early.
     *
     * @param sky the day's forecast, or {@code null} for a typical day
     * @return a spectator's spend on food and drink
     */
    public double foodAndDrink(CompetitionFormat format, Sky sky) {
        double day = format.traits().foodAndDrink();
        double weather = sky == null ? 1 : switch (sky) {
            case CLEAR -> 1.15;
            case CLOUDY -> 1;
            case OVERCAST -> 0.85;
        };
        return foodAndDrink * day * weather;
    }

    /**
     * Some formats' crowds buy more than others' ({@link CompetitionFormat.Traits#merchandise}).
     *
     * @return a spectator's spend on programmes and in the shop
     */
    public double merchandise(CompetitionFormat format) {
        return merchandise * format.traits().merchandise();
    }

    /**
     * @return all a spectator spends beyond the ticket on a typical day of a format, for pricing and forecasts
     */
    public double perHead(CompetitionFormat format) {
        return foodAndDrink(format, null) + merchandise(format);
    }
}
