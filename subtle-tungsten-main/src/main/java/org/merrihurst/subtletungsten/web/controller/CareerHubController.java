package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.league.board.Vacancy;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.CareerService;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.Decision;
import org.merrihurst.subtletungsten.league.career.NewsItem;
import org.merrihurst.subtletungsten.league.career.Tables;
import org.merrihurst.subtletungsten.league.competition.Standing;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;

/**
 * The club's hub: where the career stands, the news, and what the world is waiting for the user to decide, with the
 * buttons to carry on.
 */
@Controller
public class CareerHubController {

    static final int NEWS_SHOWN = 15;

    private final ClientSession clientSession;
    private final CareerService careers;
    private final ClubRepository clubs;

    public CareerHubController(ClientSession clientSession, CareerService careers, ClubRepository clubs) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.clubs = clubs;
    }

    /**
     * One of the user's fixtures that needs a decision.
     */
    public record OwnFixtureView(long id, String description, String format) {
    }

    /**
     * A job on offer or open.
     */
    public record JobView(int clubId, String club, String division, boolean applied) {
    }

    @GetMapping("/career")
    public ModelAndView hub(HttpServletRequest request, HttpServletResponse response, Map<String, Object> model) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        if (visit.career().isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        Career career = visit.career().get();
        Clubs names = new Clubs(clubs, career);
        CareerPages.menu(model, CareerPages.Page.HUB, career);
        model.put("manager", career.userName());
        model.put("when", career.week() == 0 ? "Pre-season " + career.season()
                : "Season " + career.season() + ", week " + career.week());
        model.put("news", career.news().stream().limit(NEWS_SHOWN).map(this::describe).toList());
        model.put("unsaved", careers.unsaved(visit.clientId()));
        OptionalInt club = career.userClub();
        model.put("employed", club.isPresent());
        club.ifPresent(id -> putClub(model, career, names, id));
        club.ifPresent(_ -> ClubPages.putBusiness(model, career, names));
        if (club.isEmpty()) {
            putJobs(model, career, names);
        }
        Optional<Decision> pending = careers.pending(visit.clientId());
        pending.ifPresent(decision -> putDecision(model, decision, names));
        MoneyAlerts.put(model, career);
        return CareerPages.page("careerHub", model);
    }

    private String describe(NewsItem item) {
        return (item.week() == 0 ? "Pre-season" : "Week " + item.week()) + ": " + item.text();
    }

    private void putClub(Map<String, Object> model, Career career, Clubs names, int id) {
        Division division = career.competition().divisions().get(id);
        model.put("club", names.club(id).name());
        model.put("division", division.label());
        Standing standing = Tables.of(career, division).standingOf(id);
        model.put("position", standing.position());
        model.put("points", standing.points());
        model.put("played", standing.played());
        ClubFinances finances = career.money().finances().get(id);
        model.put("balance", CareerPages.pounds(finances.balance()));
        model.put("embargoed", finances.embargoed());
        career.management().userAppointment().ifPresent(a -> model.put("confidence", a.confidence()));
        career.management().targetsFor(id).ifPresent(t -> {
            model.put("targetFinish", t.targetFinish());
            model.put("wageBudget", CareerPages.pounds(t.wageBudget()));
        });
    }

    private void putJobs(Map<String, Object> model, Career career, Clubs names) {
        List<JobView> vacancies = career.management().vacancies().stream()
                .map(v -> job(career, names, v)).toList();
        List<JobView> offers = career.management().offers().stream()
                .map(o -> new JobView(o.clubId(), names.club(o.clubId()).name(),
                        career.competition().divisions().get(o.clubId()).label(), false)).toList();
        model.put("vacancies", vacancies);
        model.put("offers", offers);
        model.put("anyOffers", !offers.isEmpty());
        model.put("anyVacancies", !vacancies.isEmpty());
    }

    private static JobView job(Career career, Clubs names, Vacancy vacancy) {
        return new JobView(vacancy.clubId(), names.club(vacancy.clubId()).name(),
                career.competition().divisions().get(vacancy.clubId()).label(), vacancy.userApplied());
    }

    private void putDecision(Map<String, Object> model, Decision decision, Clubs names) {
        switch (decision) {
            case Decision.OwnFixture own -> {
                Fixture fixture = own.fixture();
                model.put("ownFixture", new OwnFixtureView(fixture.id(), names.describe(fixture),
                        fixture.format().name().replace('_', ' ').toLowerCase()));
            }
            case Decision.AwaitingMatch awaiting -> {
                model.put("awaiting", true);
                model.put("awaitingMatchId", awaiting.matchId());
                model.put("awaitingDescription", names.describe(awaiting.fixture()));
                model.put("awaitingFixtureId", awaiting.fixture().id());
            }
            default -> {
            }
        }
    }

    /**
     * Moves the world on to the next thing that needs the user.
     */
    @PostMapping("/career/continue")
    public ModelAndView carryOn(HttpServletRequest request, HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        try {
            return new ModelAndView(CareerArrivals.destination(careers.continueCareer(clientId)));
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage());
        }
    }

    /**
     * Starts the match for one of the user's fixtures, and takes the browser to it.
     */
    @PostMapping("/career/play")
    public ModelAndView play(@RequestParam("fixtureId") long fixtureId, HttpServletRequest request,
                             HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        try {
            long matchId = careers.playOwn(clientId, fixtureId);
            return new ModelAndView("redirect:/match?matchId=" + matchId);
        } catch (IllegalStateException | IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage());
        }
    }

    @PostMapping("/career/simulate")
    public ModelAndView simulate(@RequestParam("fixtureId") long fixtureId, HttpServletRequest request,
                                 HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        try {
            careers.simulateOwn(clientId, fixtureId);
        } catch (IllegalStateException | IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage());
        }
        return new ModelAndView("redirect:/career");
    }

    @PostMapping("/career/job")
    public ModelAndView job(@RequestParam("action") String action,
                            @RequestParam(name = "clubId", defaultValue = "0") int clubId,
                            HttpServletRequest request, HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        try {
            switch (action) {
                case "apply" -> careers.apply(clientId, clubId);
                case "accept" -> careers.accept(clientId, clubId);
                case "resign" -> careers.resign(clientId);
                default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No such action " + action);
            }
        } catch (IllegalStateException | IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, String.valueOf(e.getMessage()));
        }
        return new ModelAndView("redirect:/career");
    }
}
