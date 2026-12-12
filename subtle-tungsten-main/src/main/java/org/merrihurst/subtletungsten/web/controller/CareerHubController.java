package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.league.board.SeasonTargets;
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

    /**
     * Where the user's club stands, for a user with a club.
     *
     * @param confidence   the board's, if the user has an appointment
     * @param targetFinish the board's target, if it has set targets
     * @param wageBudget   the board's, if it has set targets
     */
    record ClubStanding(String club, String division, int position, int points, int played, String balance,
                    boolean embargoed, Integer confidence, Integer targetFinish, String wageBudget)
            implements PageModel.Part {
    }

    /**
     * The jobs open to a user without a club.
     */
    record Jobs(List<JobView> vacancies, List<JobView> offers, boolean anyOffers, boolean anyVacancies)
            implements PageModel.Part {
    }

    /**
     * A match the user has started for one of their fixtures, which the world waits on until it's finished.
     */
    record Awaiting(boolean awaiting, long awaitingMatchId, String awaitingDescription, long awaitingFixtureId)
            implements PageModel.Part {
    }

    /**
     * The hub.
     *
     * @param standing   the user's club, if they have one
     * @param business   what the user's club has waiting on it, if they have one
     * @param jobs       the jobs open to the user, if they have no club
     * @param ownFixture the user's fixture that needs a decision, if one does
     * @param awaiting   the match the world is waiting on, if it is
     */
    record HubPage(CareerPages.Menu menu, String manager, String when, List<String> news, boolean unsaved,
                boolean employed, ClubStanding standing, ClubPages.Business business, Jobs jobs,
                OwnFixtureView ownFixture, Awaiting awaiting, MoneyAlerts.Section moneyAlerts) {
    }

    @GetMapping("/career")
    public ModelAndView hub(HttpServletRequest request, HttpServletResponse response) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        if (visit.career().isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        Career career = visit.career().get();
        Clubs names = new Clubs(clubs, career);
        OptionalInt club = career.userClub();
        Optional<Decision> pending = careers.pending(visit.clientId());
        return PageModel.view("careerHub", new HubPage(CareerPages.menu(CareerPages.Page.HUB, career),
                career.userName(),
                career.week() == 0 ? "Pre-season " + career.season()
                        : "Season " + career.season() + ", week " + career.week(),
                career.news().stream().limit(NEWS_SHOWN).map(this::describe).toList(),
                careers.unsaved(visit.clientId()), club.isPresent(),
                club.isPresent() ? standing(career, names, club.getAsInt()) : null,
                club.isPresent() ? ClubPages.business(career, names) : null,
                club.isPresent() ? null : jobs(career, names),
                pending.map(decision -> ownFixture(decision, names)).orElse(null),
                pending.map(decision -> awaiting(decision, names)).orElse(null),
                MoneyAlerts.section(career)));
    }

    private String describe(NewsItem item) {
        return (item.week() == 0 ? "Pre-season" : "Week " + item.week()) + ": " + item.text();
    }

    private static ClubStanding standing(Career career, Clubs names, int id) {
        Division division = career.competition().divisions().get(id);
        Standing standing = Tables.of(career, division).standingOf(id);
        ClubFinances finances = career.money().finances().get(id);
        Optional<SeasonTargets> targets = career.management().targetsFor(id);
        return new ClubStanding(names.club(id).name(), division.label(), standing.position(), standing.points(),
                standing.played(), CareerPages.pounds(finances.balance()), finances.embargoed(),
                career.management().userAppointment().map(a -> a.confidence()).orElse(null),
                targets.map(SeasonTargets::targetFinish).orElse(null),
                targets.map(t -> CareerPages.pounds(t.wageBudget())).orElse(null));
    }

    private static Jobs jobs(Career career, Clubs names) {
        List<JobView> vacancies = career.management().vacancies().stream()
                .map(v -> job(career, names, v)).toList();
        List<JobView> offers = career.management().offers().stream()
                .map(o -> new JobView(o.clubId(), names.club(o.clubId()).name(),
                        career.competition().divisions().get(o.clubId()).label(), false)).toList();
        return new Jobs(vacancies, offers, !offers.isEmpty(), !vacancies.isEmpty());
    }

    private static JobView job(Career career, Clubs names, Vacancy vacancy) {
        return new JobView(vacancy.clubId(), names.club(vacancy.clubId()).name(),
                career.competition().divisions().get(vacancy.clubId()).label(), vacancy.userApplied());
    }

    private static OwnFixtureView ownFixture(Decision decision, Clubs names) {
        if (decision instanceof Decision.OwnFixture own) {
            Fixture fixture = own.fixture();
            return new OwnFixtureView(fixture.id(), names.describe(fixture),
                    fixture.format().name().replace('_', ' ').toLowerCase());
        }
        return null;
    }

    private static Awaiting awaiting(Decision decision, Clubs names) {
        if (decision instanceof Decision.AwaitingMatch awaiting) {
            return new Awaiting(true, awaiting.matchId(), names.describe(awaiting.fixture()),
                    awaiting.fixture().id());
        }
        return null;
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
