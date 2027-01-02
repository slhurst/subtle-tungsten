package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.career.Career;
import org.merrihurst.career.CareerEngine;
import org.merrihurst.career.model.Contract;
import org.merrihurst.career.sport.Glossary;
import org.merrihurst.subtletungsten.service.CareerService;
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
     * The groups the career's pages are in, across the top in this order, each leading to its first page. The active
     * group's pages are a second row of tabs, so the top row fits on one line however many pages the career grows.
     */
    enum Group {
        CLUB("Club"), COMPETITION("Competition"), MONEY("Money"), HISTORY("History"), JOBS("Jobs");

        private final String label;

        Group(String label) {
            this.label = label;
        }
    }

    /**
     * The career's pages, in their groups' order and in order within each group.
     */
    enum Page {
        HUB(Group.CLUB, "/career", "Hub"), SQUAD(Group.CLUB, "/career/squad", "Squad"),
        ACADEMY(Group.CLUB, "/career/academy", "Academy"), SECOND_XI(Group.CLUB, "/career/seconds", "2nd XI"),
        MARKET(Group.CLUB, "/career/market", "Market"), BOARD(Group.CLUB, "/career/board", "Board"),
        FIXTURES(Group.COMPETITION, "/career/fixtures", "Fixtures"),
        TABLES(Group.COMPETITION, "/career/tables", "Tables"), CUP(Group.COMPETITION, "/career/cup", "Cup"),
        STATS(Group.COMPETITION, "/career/stats", "Stats"),
        FINANCES(Group.MONEY, "/career/finances", "Finances"), TICKETS(Group.MONEY, "/career/tickets", "Ticket prices"),
        STAFF(Group.MONEY, "/career/staff", "Staff"), SPONSORS(Group.MONEY, "/career/sponsors", "Sponsors"),
        STADIUM(Group.MONEY, "/career/stadium", "Stadium"),
        REVIEW(Group.HISTORY, "/career/review", "Season review"),
        HONOURS(Group.HISTORY, "/career/honours", "Honours"),
        RECORDS(Group.HISTORY, "/career/records", "Records"),
        ACHIEVEMENTS(Group.HISTORY, "/career/achievements", "Achievements"),
        CLUBS(Group.HISTORY, "/career/clubs", "Clubs"),
        JOBS(Group.JOBS, "/career/jobs", "Jobs");

        private final Group group;
        private final String path;
        private final String label;

        Page(Group group, String path, String label) {
            this.group = group;
            this.path = path;
            this.label = label;
        }
    }

    /**
     * An entry in the menu.
     *
     * @param active whether it's the page being shown, or the group it's in
     */
    record Link(String path, String label, boolean active) {
    }

    /**
     * What every career page has at its top: the groups, the pages of the one shown, and the season the career has
     * reached.
     *
     * @param careerId   the career the page is of, which its forms send back (partials/careerField) so that they only
     *                   act on that one ({@code CareerRepository.SHOWN})
     * @param careerNav  the pages of the group shown
     * @param careerTabs whether there's a second row to show, which a group of one page doesn't need
     * @param glossary   the sport's words, for a page that isn't the sport's own to say its things with
     */
    record Menu(UUID careerId, List<Link> careerGroups, List<Link> careerNav, boolean careerTabs, int season, Glossary glossary)
            implements PageModel.Part {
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

    static Menu menu(Page shown, Career career) {
        List<Link> tabs = links(shown);
        return new Menu(career.id(), groups(shown), tabs, tabs.size() > 1, career.season(), career.sport().glossary());
    }

    /**
     * @return the groups, each leading to its first page, with the shown page's marked
     */
    static List<Link> groups(Page shown) {
        return Arrays.stream(Group.values()).map(g -> {
            Page first = Arrays.stream(Page.values()).filter(p -> p.group == g).findFirst().orElseThrow();
            return new Link(first.path, g.label, shown != null && shown.group == g);
        }).toList();
    }

    /**
     * @param shown the page shown, whose group's pages these are, or {@code null} for every page
     * @return the pages of the shown page's group, with it marked
     */
    static List<Link> links(Page shown) {
        return Arrays.stream(Page.values()).filter(p -> shown == null || p.group == shown.group)
                .map(p -> new Link(p.path, p.label, p == shown)).toList();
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
        return career.week() != 0 && CareerEngine.seasonPlayed(career) ? "End of season " + career.season()
                : when(career.season(), career.week());
    }

    /**
     * @return how far a career has got that has only been listed, not read
     */
    static String when(int season, int week) {
        return week == 0 ? "Pre-season " + season : "Season " + season + ", week " + week;
    }

    static String pounds(long amount) {
        return (amount < 0 ? "-" : "") + "£" + String.format(java.util.Locale.UK, "%,d", Math.abs(amount));
    }

    /**
     * @return the season a contract ends with and its wage a year, as a wide table of players shows it; whether it's
     * part-time is a mark beside it, since most are full-time and the words would push the table's last columns off a
     * narrower page
     */
    static String contract(Contract contract) {
        return contract.expirySeason() + ", " + pounds(contract.annualWage());
    }
}
