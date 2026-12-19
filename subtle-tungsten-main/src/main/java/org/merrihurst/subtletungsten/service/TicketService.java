package org.merrihurst.subtletungsten.service;

import org.merrihurst.subtletungsten.league.career.UserEdit;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.finance.TicketPrices;
import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.merrihurst.subtletungsten.league.commerce.TicketDesk;
import org.springframework.stereotype.Component;

import static org.merrihurst.subtletungsten.league.commerce.TicketDesk.*;

import java.util.UUID;

/**
 * The price of a ticket in each format, which the user sets for their club. Until they do, the club's rule moves the
 * prices with the crowds.
 */
@Component
public class TicketService {

    private final CareerRepository careers;
    private final ClubRepository clubs;

    public TicketService(CareerRepository careers, ClubRepository clubs) {
        this.careers = careers;
        this.clubs = clubs;
    }

    public Report report(Career career) {
        return TicketDesk.report(career, new Clubs(clubs, career));
    }


    /**
     * Sets the club's ticket prices for every home day from now on.
     *
     * @throws IllegalArgumentException if any is absurdly cheap or dear
     */
    public void set(UUID clientId, TicketPrices prices) {
        Edits.edit(careers, clientId, career -> TicketDesk.set(career, prices));
    }

    /**
     * Hands the prices back to the club's rule, which moves them with the crowds at the next season's start.
     */
    public void reset(UUID clientId) {
        Edits.edit(careers, clientId, career -> {
            int club = UserEdit.club(career);
            return career.withMoney(career.money().withCommerce(career.money().commerce().withoutPrices(club)));
        });
    }
}
