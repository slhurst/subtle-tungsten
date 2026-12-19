package org.merrihurst.subtletungsten.league.commerce;

import org.merrihurst.subtletungsten.league.career.UserEdit;
import org.merrihurst.subtletungsten.league.commerce.UserFinance;
import org.merrihurst.subtletungsten.league.commerce.Commerce;
import org.merrihurst.subtletungsten.league.commerce.Labels;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.NewsItem;
import org.merrihurst.subtletungsten.league.career.Purpose;
import org.merrihurst.subtletungsten.league.career.Streams;
import org.merrihurst.subtletungsten.league.commerce.Commerce.Declined;
import org.merrihurst.subtletungsten.league.commerce.Commerce.OpenOffer;
import org.merrihurst.subtletungsten.league.finance.SponsorOffer;
import org.merrihurst.subtletungsten.league.finance.SponsorSlot;
import org.merrihurst.subtletungsten.league.finance.Sponsorship;
import org.merrihurst.subtletungsten.league.finance.SponsorshipMarket;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The user's club's sponsors: accepting, declining and haggling over the offers that come in.
 *
 * <p>These are the rules; the app's {@code SponsorService} makes them under the career's lock.
 */
public final class SponsorDesk {

    private SponsorDesk() {
    }

    /**
     * Where the generators for haggling start, well clear of the slots' (see {@link UserFinance#slotKey}).
     */
    public static final int NEGOTIATION_STREAMS = 500_000;
    /**
     * How much more a sponsor pays when the user's haggling works.
     */
    public static final double RAISE = 1.08;
    public static final double WILL_RAISE = 0.55;
    public static final double WILL_HOLD = 0.85;

    /**
     * What came of asking for more.
     */
    public enum Outcome {
        /** The sponsor agreed to a higher fee. */
        RAISED,
        /** The sponsor stood by its offer, which is still open. */
        HELD,
        /** The sponsor withdrew its offer. */
        WALKED
    }

    /**
     * @param deals  the club's deals, in force or to come
     * @param offers the offers waiting for an answer
     * @param vacant the slots with no deal for the season that nobody has offered for yet
     */
    public record Report(List<Sponsorship> deals, List<OpenOffer> offers, List<SponsorSlot> vacant, int season) {
    }

    public static Report report(Career career) {
        int club = UserEdit.club(career);
        List<Sponsorship> deals = career.money().sponsorships().getOrDefault(club, List.of()).stream()
                .filter(d -> d.lastSeason() >= career.season()).toList();
        Commerce commerce = career.money().commerce();
        List<OpenOffer> offers = commerce.offersFor(club);
        List<SponsorSlot> vacant = SponsorshipMarket.vacant(career.money().stadiums().get(club).ground(), deals,
                career.season()).stream()
                .filter(s -> offers.stream().noneMatch(o -> o.slot().equals(s))).toList();
        return new Report(deals, offers, vacant, career.season());
    }

    public static Career accept(Career career, String key) {
        OpenOffer open = find(career, key);
        return UserFinance.sign(career, open.clubId(), open.offer(), "You agreed");
    }

    public static Career decline(Career career, String key) {
        OpenOffer open = find(career, key);
        Commerce commerce = career.money().commerce();
        List<OpenOffer> rest = commerce.offers().stream()
                .filter(o -> !(o.clubId() == open.clubId() && o.slot().equals(open.slot()))).toList();
        List<Declined> declined = new ArrayList<>(commerce.declined());
        declined.add(new Declined(open.clubId(), career.season(), open.slot()));
        return career.withMoney(career.money().withCommerce(commerce.withOffers(rest).withDeclined(declined)));
    }

    public static UserEdit.Result<Outcome> negotiate(Career career, String key) {
        OpenOffer open = find(career, key);
        if (open.negotiated()) {
            throw new IllegalArgumentException("You've already tried to negotiate with " + open.offer().sponsor());
        }
        double roll = Streams.of(career.seed(), Purpose.SPONSORS, career.season(), career.week(),
                NEGOTIATION_STREAMS + Math.floorMod(key.hashCode(), NEGOTIATION_STREAMS)).nextDouble();
        Commerce commerce = career.money().commerce();
        List<OpenOffer> offers = new ArrayList<>();
        Outcome outcome = roll < WILL_RAISE ? Outcome.RAISED : roll < WILL_HOLD ? Outcome.HELD : Outcome.WALKED;
        for (OpenOffer existing : commerce.offers()) {
            if (!existing.equals(open)) {
                offers.add(existing);
            } else if (outcome == Outcome.RAISED) {
                SponsorOffer terms = existing.offer();
                offers.add(existing.withOffer(new SponsorOffer(terms.slot(), terms.sponsor(), terms.seasons(),
                        Math.round(terms.annualFee() * RAISE), terms.promotionBonus(), terms.trophyBonus(),
                        terms.relegationCut(), terms.releaseClause())));
            } else if (outcome == Outcome.HELD) {
                // Holding firm still counts as the one try
                offers.add(existing.withOffer(existing.offer()));
            }
        }
        Career changed = career.withMoney(career.money().withCommerce(commerce.withOffers(offers)));
        if (outcome == Outcome.WALKED) {
            // The slot isn't offered again this season, or a sponsor could be pushed away and come straight back
            List<Declined> declined = new ArrayList<>(commerce.declined());
            declined.add(new Declined(open.clubId(), career.season(), open.slot()));
            changed = changed.withMoney(changed.money().withCommerce(changed.money().commerce()
                    .withDeclined(declined))).withNews(List.of(new NewsItem(career.season(), career.week(),
                    open.offer().sponsor() + " withdrew their offer for the "
                            + Labels.slot(open.slot()).toLowerCase(Locale.ROOT)
                            + " when you pushed for more")));
        }
        return new UserEdit.Result<>(changed, outcome);
    }

    private static OpenOffer find(Career career, String key) {
        int club = UserEdit.club(career);
        return career.money().commerce().offersFor(club).stream()
                .filter(o -> Labels.key(o.slot(), o.offer().sponsor()).equals(key)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("That offer is no longer open"));
    }
}
