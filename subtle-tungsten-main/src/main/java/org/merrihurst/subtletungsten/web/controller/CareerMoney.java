package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.league.career.Career;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * What the money pages share: their second menu, the way a refused change is answered and how amounts are written.
 */
final class CareerMoney {

    /**
     * The money pages, in menu order.
     */
    enum Tab {
        FINANCES("tabFinances", "/career/finances", "Finances"),
        TICKETS("tabTickets", "/career/tickets", "Ticket prices"),
        SPONSORS("tabSponsors", "/career/sponsors", "Sponsors"),
        STADIUM("tabStadium", "/career/stadium", "Stadium");

        private final String flag;
        private final String path;
        private final String label;

        Tab(String flag, String path, String label) {
            this.flag = flag;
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

    static void menu(Map<String, Object> model, Tab shown, Career career) {
        CareerPages.menu(model, CareerPages.Page.FINANCES, career);
        List<TabView> tabs = Arrays.stream(Tab.values())
                .map(t -> new TabView(t.path, t.label, t == shown)).toList();
        model.put("tabs", tabs);
        model.put(shown.flag, true);
    }

    static String pounds(long amount) {
        return CareerPages.pounds(amount);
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
