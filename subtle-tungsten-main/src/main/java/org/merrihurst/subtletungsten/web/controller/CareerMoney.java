package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.commerce.TicketService;
import org.merrihurst.subtletungsten.league.finance.TicketPrices;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * What the money pages share: their second menu, the way a refused change is answered and how amounts are written.
 */
final class CareerMoney {

    /**
     * The money pages, in menu order.
     */
    enum Tab {
        FINANCES("/career/finances", "Finances"),
        TICKETS("/career/tickets", "Ticket prices"),
        STAFF("/career/staff", "Staff"),
        SPONSORS("/career/sponsors", "Sponsors"),
        STADIUM("/career/stadium", "Stadium");

        private final String path;
        private final String label;

        Tab(String path, String label) {
            this.path = path;
            this.label = label;
        }
    }

    /**
     * A menu entry.
     */
    record TabView(String path, String label, boolean active) {
    }

    private CareerMoney() {
    }

    /**
     * What every money page has at its top: the career menu, and the money pages' own.
     */
    record Menu(CareerPages.Menu menu, List<TabView> tabs) implements PageModel.Part {
    }

    static Menu menu(Tab shown, Career career) {
        return new Menu(CareerPages.menu(CareerPages.Page.FINANCES, career), tabs(shown));
    }

    static List<TabView> tabs(Tab shown) {
        return Arrays.stream(Tab.values()).map(t -> new TabView(t.path, t.label, t == shown)).toList();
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
        return Arrays.stream(CompetitionFormat.values())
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
