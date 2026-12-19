package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.commerce.TicketService;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.finance.TicketPrices;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Arrays;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * What the money pages share: their place in the menu, the way a refused change is answered and how amounts are written.
 */
final class CareerMoney {

    /**
     * The money pages, each one of the career's pages in the Money group.
     */
    enum Tab {
        FINANCES(CareerPages.Page.FINANCES), TICKETS(CareerPages.Page.TICKETS), STAFF(CareerPages.Page.STAFF),
        SPONSORS(CareerPages.Page.SPONSORS), STADIUM(CareerPages.Page.STADIUM);

        private final CareerPages.Page page;

        Tab(CareerPages.Page page) {
            this.page = page;
        }
    }

    private CareerMoney() {
    }

    /**
     * What every money page has at its top: the career's menu, whose second row is the money pages.
     */
    record Menu(CareerPages.Menu menu) implements PageModel.Part {
    }

    static Menu menu(Tab shown, Career career) {
        return new Menu(CareerPages.menu(shown.page, career));
    }

    static String percent(double fraction) {
        return Math.round(fraction * 100) + "%";
    }

    static String pounds(long amount) {
        return CareerPages.pounds(amount);
    }

    /**
     * @return what the club charges for a ticket in each format, in a line
     */
    static String ticketPrices(Career career, int club) {
        TicketPrices prices = career.money().ticketPrices(club, career.competition().divisions().get(club));
        return CricketFormats.ALL.stream()
                .map(f -> TicketService.label(f) + " " + pounds(prices.price(f)))
                .collect(Collectors.joining(", "));
    }

    /**
     * Runs a change the user asked for, answering a refusal with a 409 and its reason.
     */
    static void change(Runnable change) {
        change(() -> {
            change.run();
            return null;
        });
    }

    static <T> T change(Supplier<T> change) {
        try {
            return change.get();
        } catch (IllegalStateException | IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, String.valueOf(e.getMessage()));
        }
    }
}
