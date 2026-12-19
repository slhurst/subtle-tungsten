package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.commerce.Commerce;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.finance.Popularity;
import org.merrihurst.subtletungsten.league.finance.SlotType;
import org.merrihurst.subtletungsten.league.finance.Sponsorship;
import org.merrihurst.subtletungsten.league.finance.Stadium;
import org.merrihurst.subtletungsten.league.finance.StaffBudget;
import org.merrihurst.subtletungsten.league.finance.TicketPrices;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Every club's money, by club id, with the things that bring it in: sponsors, the ground, the crowd's liking and the
 * price of a ticket in each format.
 *
 * @param fills each club's recent crowds as a share of its ground, newest last, which its ticket prices and building
 *              follow
 * @param commerce what the user has chosen about prices and sponsors, and the crowds at each fixture (a save from
 *                 before it existed has none)
 */
public record Money(Map<Integer, ClubFinances> finances, Map<Integer, List<Sponsorship>> sponsorships,
                    Map<Integer, Stadium> stadiums, Map<Integer, Popularity> popularity,
                    Map<Integer, TicketPrices> ticketPrices, Map<Integer, StaffBudget> staff,
                    Map<Integer, List<Double>> fills, Commerce commerce) {

    public Money(Map<Integer, ClubFinances> finances, Map<Integer, List<Sponsorship>> sponsorships,
                 Map<Integer, Stadium> stadiums, Map<Integer, Popularity> popularity,
                 Map<Integer, TicketPrices> ticketPrices, Map<Integer, StaffBudget> staff,
                 Map<Integer, List<Double>> fills) {
        this(finances, sponsorships, stadiums, popularity, ticketPrices, staff, fills, Commerce.NONE);
    }

    public Money {
        finances = Map.copyOf(finances);
        sponsorships = Map.copyOf(sponsorships);
        stadiums = Map.copyOf(stadiums);
        popularity = Map.copyOf(popularity);
        ticketPrices = Map.copyOf(ticketPrices);
        staff = Map.copyOf(staff);
        fills = Map.copyOf(fills);
        commerce = commerce == null ? Commerce.NONE : commerce;
    }

    /**
     * @return what the club charges, or what a club at its level usually does if it hasn't set a price yet
     */
    public TicketPrices ticketPrices(int clubId, Division division, Collection<CompetitionFormat> formats) {
        TicketPrices prices = ticketPrices.get(clubId);
        return prices != null ? prices : TicketPrices.usual(division, formats);
    }

    public Money withFinances(Map<Integer, ClubFinances> newFinances) {
        return new Money(newFinances, sponsorships, stadiums, popularity, ticketPrices, staff, fills, commerce);
    }

    public Money withSponsorships(Map<Integer, List<Sponsorship>> newSponsorships) {
        return new Money(finances, newSponsorships, stadiums, popularity, ticketPrices, staff, fills, commerce);
    }

    public Money withStadiums(Map<Integer, Stadium> newStadiums) {
        return new Money(finances, sponsorships, newStadiums, popularity, ticketPrices, staff, fills, commerce);
    }

    public Money withPopularity(Map<Integer, Popularity> newPopularity) {
        return new Money(finances, sponsorships, stadiums, newPopularity, ticketPrices, staff, fills, commerce);
    }

    public Money withTicketPrices(Map<Integer, TicketPrices> newPrices) {
        return new Money(finances, sponsorships, stadiums, popularity, newPrices, staff, fills, commerce);
    }

    public Money withStaff(Map<Integer, StaffBudget> newStaff) {
        return new Money(finances, sponsorships, stadiums, popularity, ticketPrices, newStaff, fills, commerce);
    }

    public Money withFills(Map<Integer, List<Double>> newFills) {
        return new Money(finances, sponsorships, stadiums, popularity, ticketPrices, staff, newFills, commerce);
    }

    public Money withCommerce(Commerce newCommerce) {
        return new Money(finances, sponsorships, stadiums, popularity, ticketPrices, staff, fills, newCommerce);
    }

    /**
     * @return who has a club's slot of a kind in a season, such as the name on its shirts, if anyone has
     */
    public Optional<String> sponsor(int clubId, SlotType type, int season) {
        return sponsorships.getOrDefault(clubId, List.of()).stream()
                .filter(deal -> deal.slot().type() == type && deal.activeIn(season)).map(Sponsorship::sponsor)
                .findFirst();
    }
}
