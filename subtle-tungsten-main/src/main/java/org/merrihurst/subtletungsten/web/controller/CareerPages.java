package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.CareerEngine;
import org.merrihurst.subtletungsten.league.career.CareerService;
import org.merrihurst.subtletungsten.league.competition.TableRules;
import org.merrihurst.subtletungsten.league.cricket.CricketGlossary;
import org.merrihurst.subtletungsten.league.cricket.CricketStatBook;
import org.merrihurst.subtletungsten.league.cricket.CricketTable;
import org.merrihurst.subtletungsten.league.sport.Glossary;
import org.merrihurst.subtletungsten.league.sport.StatBook;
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
        ACADEMY(Group.CLUB, "/career/academy", "Academy"),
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
     * @param careerNav  the pages of the group shown
     * @param careerTabs whether there's a second row to show, which a group of one page doesn't need
     * @param glossary   the sport's words, for a page that isn't the sport's own to say its things with
     */
    record Menu(List<Link> careerGroups, List<Link> careerNav, boolean careerTabs, int season, Glossary glossary)
            implements PageModel.Part {
    }

    /**
     * The sport's words for the career's pages. There's one sport, so it's cricket's; once a career is founded with a
     * sport (docs/sports-framework.md), it's that sport's.
     */
    static final Glossary GLOSSARY = CricketGlossary.GLOSSARY;

    /**
     * The sport's ratings for the career's pages, cricket's for now as the {@link #GLOSSARY} is.
     */
    static final StatBook STAT_BOOK = CricketStatBook.INSTANCE;

    /**
     * The sport's rules for a division's table, which say what its own columns are and how it breaks ties, cricket's
     * for now as the {@link #GLOSSARY} is.
     */
    static final TableRules TABLE_RULES = CricketTable.RULES;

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
        List<Link> tabs = links(shown);
        return new Menu(groups(shown), tabs, tabs.size() > 1, career.season(), career.sport().glossary());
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
