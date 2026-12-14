package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.CareerEngine;
import org.merrihurst.subtletungsten.league.career.CareerService;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.web.servlet.ModelAndView;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * What every career page shares: finding the client's career, the way back to the start if there isn't one, and the
 * menu across the top. Each page has a controller and a template of its own.
 */
final class CareerPages {

    /**
     * Where a page without a career sends the browser.
     */
    static final String START = "redirect:/career/new";

    /**
     * The pages in the menu across the top, in its order.
     */
    enum Page {
        HUB("/career", "Hub"), TABLES("/career/tables", "Tables"), STATS("/career/stats", "Stats"),
        FIXTURES("/career/fixtures", "Fixtures"),
        CUP("/career/cup", "Cup"), BOARD("/career/board", "Board"), JOBS("/career/jobs", "Jobs"),
        REVIEW("/career/review", "Season review"), HONOURS("/career/honours", "Honours"),
        CLUBS("/career/clubs", "Clubs"), SQUAD("/career/squad", "Squad"), MARKET("/career/market", "Market"),
        FINANCES("/career/finances", "Money");

        private final String path;
        private final String label;

        Page(String path, String label) {
            this.path = path;
            this.label = label;
        }
    }

    /**
     * An entry in the menu.
     *
     * @param active whether it's the page being shown
     */
    record Link(String path, String label, boolean active) {
    }

    /**
     * What every career page has at its top: the menu, and the season the career has reached.
     */
    record Menu(List<Link> careerNav, int season) implements PageModel.Part {
    }

    private CareerPages() {
    }

    /**
     * A page for the career's own pages: the client, their career and the model's menu.
     *
     * @param othersPending whether results were still being played before the career was read. A page that may start
     *                      them being played after that, as the hub does, asks again
     * @param career        empty if the client has none, in which case the page redirects to {@link #START}
     */
    record Visit(UUID clientId, boolean othersPending, Optional<Career> career) {
    }

    static Visit visit(ClientSession session, CareerService careers, HttpServletRequest request,
                       HttpServletResponse response) {
        UUID clientId = session.clientId(request, response);
        boolean othersPending = careers.othersPending(clientId);
        return new Visit(clientId, othersPending, careers.career(clientId));
    }

    static Menu menu(Page shown, Career career) {
        return new Menu(links(shown), career.season());
    }

    static List<Link> links(Page shown) {
        return Arrays.stream(Page.values()).map(p -> new Link(p.path, p.label, p == shown)).toList();
    }

    /**
     * @return where to send the browser if the page needs a career and a club that the client doesn't have
     */
    static Optional<ModelAndView> withClub(Visit visit) {
        if (visit.career().isEmpty()) {
            return Optional.of(new ModelAndView(START));
        }
        return visit.career().get().userClub().isPresent() ? Optional.empty()
                : Optional.of(new ModelAndView("redirect:/career"));
    }

    /**
     * @return how far the career has got, as its pages head themselves with it
     */
    static String when(Career career) {
        if (career.week() == 0) {
            return "Pre-season " + career.season();
        }
        return CareerEngine.seasonPlayed(career) ? "End of season " + career.season()
                : "Season " + career.season() + ", week " + career.week();
    }

    static String pounds(long amount) {
        return (amount < 0 ? "-" : "") + "£" + String.format(java.util.Locale.UK, "%,d", Math.abs(amount));
    }
}
