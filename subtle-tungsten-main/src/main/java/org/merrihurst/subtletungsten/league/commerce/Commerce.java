package org.merrihurst.subtletungsten.league.commerce;

import org.merrihurst.subtletungsten.league.finance.SponsorOffer;
import org.merrihurst.subtletungsten.league.finance.SponsorSlot;
import org.merrihurst.subtletungsten.league.finance.TicketPrices;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What the user has decided about the club's takings, and what the world has told them: the ticket prices they set,
 * the sponsors' offers waiting for an answer, the slots they've turned down this season and the crowd at each fixture.
 * <p>
 * The offers and prices belong to a club by id, so that a manager who changes club doesn't carry them over.
 *
 * @param chosenPrices the prices the user has set for a club's tickets, which the computer's rule no longer moves
 * @param offers       offers the user hasn't answered
 * @param declined     the slots the user turned down, which aren't offered again that season
 * @param crowds       the crowd at each fixture played at a ground, by fixture id, for the current season
 */
public record Commerce(Map<Integer, TicketPrices> chosenPrices, List<OpenOffer> offers, List<Declined> declined,
                       Map<Long, Crowd> crowds) {

    public static final Commerce NONE = new Commerce(Map.of(), List.of(), List.of(), Map.of());

    /**
     * An offer that has come in and is waiting. It lapses at the end of the week it came, when the club's commercial
     * staff take the best offer for each slot.
     *
     * @param negotiated whether the user has already tried for better terms, which they can't do twice
     */
    public record OpenOffer(int clubId, int season, int week, SponsorOffer offer, boolean negotiated) {
        public SponsorSlot slot() {
            return offer.slot();
        }

        public OpenOffer withOffer(SponsorOffer terms) {
            return new OpenOffer(clubId, season, week, terms, true);
        }
    }

    /**
     * A slot the user left vacant for a season.
     */
    public record Declined(int clubId, int season, SponsorSlot slot) {
    }

    /**
     * A day's crowd, averaged over a multi-day match.
     *
     * @param days each day's crowd of a multi-day match, in order, or none for a one-day match or a save from before
     *             they were kept
     */
    public record Crowd(int crowd, int capacity, List<Integer> days) {
        public Crowd {
            days = days == null ? List.of() : List.copyOf(days);
        }

        public Crowd(int crowd, int capacity) {
            this(crowd, capacity, List.of());
        }

        public int percentFull() {
            return capacity == 0 ? 0 : (int) Math.round(100.0 * crowd / capacity);
        }
    }

    public Commerce {
        chosenPrices = Map.copyOf(chosenPrices);
        offers = List.copyOf(offers);
        declined = List.copyOf(declined);
        crowds = Map.copyOf(crowds);
    }

    public Commerce withPrices(int clubId, TicketPrices price) {
        Map<Integer, TicketPrices> prices = new HashMap<>(chosenPrices);
        prices.put(clubId, price);
        return new Commerce(prices, offers, declined, crowds);
    }

    public Commerce withoutPrices(int clubId) {
        Map<Integer, TicketPrices> prices = new HashMap<>(chosenPrices);
        prices.remove(clubId);
        return new Commerce(prices, offers, declined, crowds);
    }

    public Commerce withOffers(List<OpenOffer> newOffers) {
        return new Commerce(chosenPrices, newOffers, declined, crowds);
    }

    public Commerce withDeclined(List<Declined> newDeclined) {
        return new Commerce(chosenPrices, offers, newDeclined, crowds);
    }

    public Commerce withCrowds(Map<Long, Crowd> newCrowds) {
        return new Commerce(chosenPrices, offers, declined, newCrowds);
    }

    /**
     * @return the crowds with these added, replacing any for the same fixture
     */
    public Commerce withCrowdsAdded(Map<Long, Crowd> added) {
        if (added.isEmpty()) {
            return this;
        }
        Map<Long, Crowd> all = new HashMap<>(crowds);
        all.putAll(added);
        return withCrowds(all);
    }

    /**
     * @return the club's open offers, in the order they came
     */
    public List<OpenOffer> offersFor(int clubId) {
        List<OpenOffer> mine = new ArrayList<>();
        for (OpenOffer open : offers) {
            if (open.clubId() == clubId) {
                mine.add(open);
            }
        }
        return mine;
    }
}
