package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.finance.Popularity;
import org.merrihurst.subtletungsten.league.finance.Sponsorship;
import org.merrihurst.subtletungsten.league.finance.Stadium;
import org.merrihurst.subtletungsten.league.finance.StaffBudget;

import java.util.List;
import java.util.Map;

/**
 * Every club's money, by club id, with the things that bring it in: sponsors, the ground, the crowd's liking and the
 * price of a ticket.
 *
 * @param fills each club's recent crowds as a share of its ground, newest last, which its ticket prices and building
 *              follow
 */
public record Money(Map<Integer, ClubFinances> finances, Map<Integer, List<Sponsorship>> sponsorships,
                    Map<Integer, Stadium> stadiums, Map<Integer, Popularity> popularity,
                    Map<Integer, Long> ticketPrices, Map<Integer, StaffBudget> staff,
                    Map<Integer, List<Double>> fills) {

    public Money {
        finances = Map.copyOf(finances);
        sponsorships = Map.copyOf(sponsorships);
        stadiums = Map.copyOf(stadiums);
        popularity = Map.copyOf(popularity);
        ticketPrices = Map.copyOf(ticketPrices);
        staff = Map.copyOf(staff);
        fills = Map.copyOf(fills);
    }

    public Money withFinances(Map<Integer, ClubFinances> newFinances) {
        return new Money(newFinances, sponsorships, stadiums, popularity, ticketPrices, staff, fills);
    }

    public Money withSponsorships(Map<Integer, List<Sponsorship>> newSponsorships) {
        return new Money(finances, newSponsorships, stadiums, popularity, ticketPrices, staff, fills);
    }

    public Money withStadiums(Map<Integer, Stadium> newStadiums) {
        return new Money(finances, sponsorships, newStadiums, popularity, ticketPrices, staff, fills);
    }

    public Money withPopularity(Map<Integer, Popularity> newPopularity) {
        return new Money(finances, sponsorships, stadiums, newPopularity, ticketPrices, staff, fills);
    }

    public Money withTicketPrices(Map<Integer, Long> newPrices) {
        return new Money(finances, sponsorships, stadiums, popularity, newPrices, staff, fills);
    }

    public Money withStaff(Map<Integer, StaffBudget> newStaff) {
        return new Money(finances, sponsorships, stadiums, popularity, ticketPrices, newStaff, fills);
    }

    public Money withFills(Map<Integer, List<Double>> newFills) {
        return new Money(finances, sponsorships, stadiums, popularity, ticketPrices, staff, newFills);
    }
}
