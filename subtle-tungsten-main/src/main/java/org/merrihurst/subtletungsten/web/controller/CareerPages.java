package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.CareerService;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.web.servlet.ModelAndView;

import java.util.Map;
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
     * The page the menu marks as the one being shown.
     */
    enum Page {
        HUB("navHub"), TABLES("navTables"), FIXTURES("navFixtures"), CUP("navCup"),
        BOARD("navBoard"), JOBS("navJobs"), HONOURS("navHonours"), CLUBS("navClubs"), REVIEW("navReview"),
        SQUAD("navSquad"), MARKET("navMarket"), FINANCES("navFinances");

        private final String flag;

        Page(String flag) {
            this.flag = flag;
        }
    }

    private CareerPages() {
    }

    /**
     * A page for the career's own pages: the client, their career and the model's menu.
     *
     * @param career empty if the client has none, in which case the page redirects to {@link #START}
     */
    record Visit(UUID clientId, Optional<Career> career) {
    }

    static Visit visit(ClientSession session, CareerService careers, HttpServletRequest request,
                       HttpServletResponse response) {
        UUID clientId = session.clientId(request, response);
        return new Visit(clientId, careers.career(clientId));
    }

    static void menu(Map<String, Object> model, Page page, Career career) {
        model.put(page.flag, true);
        model.put("season", career.season());
        model.put("week", career.week());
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

    static ModelAndView page(String template, Map<String, Object> model) {
        return new ModelAndView(template, model);
    }

    static String pounds(long amount) {
        return (amount < 0 ? "-" : "") + "£" + String.format(java.util.Locale.UK, "%,d", Math.abs(amount));
    }
}
