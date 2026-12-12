package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.CareerService;
import org.merrihurst.subtletungsten.league.career.ClubService;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.SquadDesk;
import org.merrihurst.subtletungsten.league.career.UserMarket;
import org.merrihurst.subtletungsten.league.market.PersonalTerms;
import org.merrihurst.subtletungsten.league.market.PlayerLoan;
import org.merrihurst.subtletungsten.league.squad.CareerLine;
import org.merrihurst.subtletungsten.league.squad.CareerRecord;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The user's squad: who they have and how they're doing, each player's contract and career figures, and what the user
 * can do about them: renew, release, lend and recall.
 */
@Controller
public class SquadController {

    /** The longest notice a page will show from its address, which anyone can write. */
    static final int LONGEST_NOTICE = 300;

    private final ClientSession clientSession;
    private final CareerService careers;
    private final ClubService club;
    private final SquadDesk squad;
    private final UserMarket market;
    private final ClubRepository clubs;

    public SquadController(ClientSession clientSession, CareerService careers, ClubService club, SquadDesk squad,
                           UserMarket market, ClubRepository clubs) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.club = club;
        this.squad = squad;
        this.market = market;
        this.clubs = clubs;
    }

    /**
     * A player of the squad, as a row.
     */
    public record PlayerRow(int id, String name, String role, int age, String nationality, boolean overseas, int ability,
                            String contract, boolean fullTime, boolean expiring, boolean borrowed, boolean lentOut,
                            String form, String tiredness, String risk, String status, boolean unavailable,
                            String matches, String runs, String wickets) {
    }

    /**
     * A line of a player's career figures.
     */
    public record Figures(String label, int matches, int innings, int runs, int highScore, String average,
                          String strikeRate, int wickets, String bowlingAverage, int bestWickets, String economy,
                          int catches, int stumpings) {
    }

    /**
     * A club a player can be lent to.
     */
    public record ClubChoice(int id, String label) {
    }

    @GetMapping("/career/squad")
    public ModelAndView squad(HttpServletRequest request, HttpServletResponse response, Map<String, Object> model) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        Optional<ModelAndView> elsewhere = CareerPages.withClub(visit);
        if (elsewhere.isPresent()) {
            return elsewhere.get();
        }
        Career career = visit.career().orElseThrow();
        SquadDesk.SquadView view = squad.squad(career);
        Clubs names = new Clubs(clubs, career);
        CareerPages.menu(model, CareerPages.Page.SQUAD, career);
        model.put("club", names.club(view.clubId()).name());
        model.put("players", view.rows().stream().map(r -> row(career, r, false))
                .sorted(Comparator.comparingInt(PlayerRow::ability).reversed()).toList());
        model.put("lentOut", view.lentOut().stream().map(r -> row(career, r, true)).toList());
        model.put("anyLentOut", !view.lentOut().isEmpty());
        model.put("wageBill", CareerPages.pounds(view.wageBill()));
        model.put("wageBudget", CareerPages.pounds(view.wageBudget()));
        model.put("overBudget", view.wageBill() > view.wageBudget());
        model.put("size", view.rows().size());
        model.put("fullTime", view.fullTime());
        view.next().ifPresent(f -> {
            model.put("nextFixture", names.describe(f));
            model.put("nextFixtureId", f.id());
            model.put("nextWeek", f.week());
        });
        return CareerPages.page("careerSquad", model);
    }

    private static PlayerRow row(Career career, SquadDesk.Row r, boolean lentOut) {
        LeaguePlayer p = r.player();
        CareerLine total = career.squads().records().getOrDefault(p.id(), CareerRecord.NONE).total();
        String status = !r.fit() ? "Injured, " + r.weeksOut() + (r.weeksOut() == 1 ? " week" : " weeks")
                : !r.available() ? "At work" : "Fit";
        String contract = (r.contract().fullTime() ? "Full-time" : "Part-time") + " to " + r.contract().expirySeason()
                + ", " + CareerPages.pounds(r.contract().annualWage()) + " a year";
        return new PlayerRow(p.id(), p.player().name(), role(r), p.age(), p.nationality(), p.overseas(), r.ability(),
                contract, r.contract().fullTime(), r.expiring(), r.borrowed(), lentOut,
                String.format("%+d", r.form()), r.tiredness(), r.risk().label(), status, !r.pickable(),
                String.valueOf(total.matches()), String.valueOf(total.runs()),
                String.valueOf(total.wickets()));
    }

    private static String role(SquadDesk.Row r) {
        return switch (r.role()) {
            case KEEPER -> "Keeper";
            case BATTER -> "Batter";
            case PACE -> "Pace bowler";
            case SPIN -> "Spin bowler";
        };
    }

    // One player

    @GetMapping("/career/squad/player")
    public ModelAndView player(@RequestParam("id") int id,
                               @RequestParam(name = "notice", required = false) String notice,
                               HttpServletRequest request, HttpServletResponse response, Map<String, Object> model) {
        return playerPage(id, notice == null ? null : notice.substring(0, Math.min(notice.length(), LONGEST_NOTICE)),
                request, response, model);
    }

    private ModelAndView playerPage(int id, String message, HttpServletRequest request, HttpServletResponse response,
                                    Map<String, Object> model) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        Optional<ModelAndView> elsewhere = CareerPages.withClub(visit);
        if (elsewhere.isPresent()) {
            return elsewhere.get();
        }
        Career career = visit.career().orElseThrow();
        int me = career.userClub().orElseThrow();
        SquadDesk.SquadView view = squad.squad(career);
        SquadDesk.Row found = java.util.stream.Stream.concat(view.rows().stream(), view.lentOut().stream())
                .filter(r -> r.player().id() == id).findFirst().orElseThrow(
                        () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No such player in your squad"));
        CareerPages.menu(model, CareerPages.Page.SQUAD, career);
        model.putAll(PlayerPages.profile(found.player(), found.ability()));
        model.put("player", row(career, found, found.contract().clubId() == me
                && view.lentOut().stream().anyMatch(r -> r.player().id() == id)));
        model.put("figures", figures(career.squads().records().getOrDefault(id, CareerRecord.NONE)));
        if (message != null) {
            model.put("message", message);
        }
        boolean mine = found.contract().clubId() == me;
        model.put("mine", mine);
        if (mine) {
            PersonalTerms asked = market.demand(career, id);
            model.put("askedWage", asked.annualWage());
            model.put("askedSeasons", asked.seasons());
            model.put("askedFullTime", asked.fullTime());
            Optional<PlayerLoan> loan = market.loans(career).stream().filter(l -> l.playerId() == id).findFirst();
            model.put("onLoan", loan.isPresent());
            loan.ifPresent(l -> {
                model.put("loanClub", clubs.club(l.borrowingClubId()).name());
                model.put("loanUntil", l.untilWeek());
                model.put("recallable", l.recallable());
            });
            model.put("lendable", loan.isEmpty());
            // Shown by the button, so the user knows the cost before they let him go
            long severance = market.severance(career, id);
            model.put("severance", CareerPages.pounds(severance));
            model.put("cannotAfford", severance > career.money().finances().get(me).balance());
            model.put("lendTo", lendTo(career, me));
            model.put("untilWeeks", PlayerPages.weeks(career));
        }
        return CareerPages.page("careerPlayer", model);
    }

    private List<ClubChoice> lendTo(Career career, int me) {
        List<ClubChoice> choices = new ArrayList<>();
        career.competition().divisions().entrySet().stream().filter(e -> e.getKey() != me)
                .sorted(Comparator.comparing((Map.Entry<Integer, Division> e) -> e.getValue())
                        .thenComparing(e -> clubs.club(e.getKey()).name()))
                .forEach(e -> choices.add(new ClubChoice(e.getKey(),
                        clubs.club(e.getKey()).name() + " (" + e.getValue().label() + ")")));
        return choices;
    }

    static List<Figures> figures(CareerRecord record) {
        List<Figures> lines = new ArrayList<>();
        for (CareerRecord.Entry entry : record.entries()) {
            String label = (entry.division() == null ? "Challenge Cup" : entry.division().label()) + ", "
                    + format(entry.format());
            lines.add(figures(label, entry.line()));
        }
        if (lines.size() > 1) {
            lines.add(figures("Career", record.total()));
        }
        return lines;
    }

    private static String format(CompetitionFormat format) {
        return format.name().replace('_', ' ').toLowerCase();
    }

    private static Figures figures(String label, CareerLine l) {
        return new Figures(label, l.matches(), l.innings(), l.runs(), l.highScore(), number(l.battingAverage()),
                number(l.strikeRate()), l.wickets(), number(l.bowlingAverage()), l.bestWickets(),
                number(l.economy()), l.catches(), l.stumpings());
    }

    private static String number(Double value) {
        return value == null ? "-" : String.format("%.2f", value);
    }

    // What the user does about a player

    @PostMapping("/career/squad/renew")
    public ModelAndView renew(@RequestParam("id") int id, @RequestParam("wage") long wage,
                              @RequestParam("seasons") int seasons,
                              @RequestParam(name = "fullTime", defaultValue = "false") boolean fullTime,
                              HttpServletRequest request, HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        return outcome(id, call(() -> club.renew(clientId, id, new PersonalTerms(wage, seasons, fullTime))));
    }

    @PostMapping("/career/squad/release")
    public ModelAndView release(@RequestParam("id") int id, HttpServletRequest request,
                                HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        return outcome(id, call(() -> club.release(clientId, id)));
    }

    @PostMapping("/career/squad/lend")
    public ModelAndView lend(@RequestParam("id") int id, @RequestParam("club") int borrower,
                             @RequestParam("wageShare") int wageShare, @RequestParam("until") int until,
                             @RequestParam(name = "recallable", defaultValue = "false") boolean recallable,
                             HttpServletRequest request, HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        return outcome(id, call(() -> club.lendOut(clientId, id, borrower, wageShare, 0, until, recallable)));
    }

    @PostMapping("/career/squad/recall")
    public ModelAndView recall(@RequestParam("id") int id, HttpServletRequest request, HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        return outcome(id, call(() -> club.recall(clientId, id)));
    }

    /**
     * Both outcomes redirect, so that a refresh asks for the page again rather than to send the form again: a
     * refusal goes back to the player with what to tell the user.
     */
    private ModelAndView outcome(int id, UserMarket.Outcome outcome) {
        if (outcome.done()) {
            return new ModelAndView("redirect:/career/squad");
        }
        return new ModelAndView("redirect:/career/squad/player?id=" + id + "&notice="
                + java.net.URLEncoder.encode(outcome.message(), java.nio.charset.StandardCharsets.UTF_8));
    }

    /**
     * Makes the call, turning what the rules refuse into a page's error.
     */
    static UserMarket.Outcome call(java.util.function.Supplier<UserMarket.Outcome> call) {
        try {
            return call.get();
        } catch (IllegalStateException | IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, String.valueOf(e.getMessage()));
        }
    }

    /**
     * @return the fixture a page is about, which must be one of the user's still to play
     */
    static Fixture upcoming(SquadDesk squad, Career career, Long fixtureId) {
        try {
            return fixtureId == null ? squad.nextFixture(career).orElseThrow(
                    () -> new IllegalArgumentException("Your club has no fixture to pick a side for"))
                    : squad.upcoming(career, fixtureId);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage());
        }
    }
}
