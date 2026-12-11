package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.league.board.ManagementState;
import org.merrihurst.subtletungsten.league.board.Reputation;
import org.merrihurst.subtletungsten.league.board.UserJob;
import org.merrihurst.subtletungsten.league.board.UserSeason;
import org.merrihurst.subtletungsten.league.board.Vacancy;
import org.merrihurst.subtletungsten.league.career.BoardReport;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.CareerService;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.NewsItem;
import org.merrihurst.subtletungsten.model.league.Division;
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
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The manager's side of a career: the board, losing a job, the jobs on offer and the manager's CV.
 */
@Controller
public class CareerManagerController {

    private static final int NEWS_SHOWN = 6;

    private final ClientSession clientSession;
    private final CareerService careers;
    private final ClubRepository clubs;

    public CareerManagerController(ClientSession clientSession, CareerService careers, ClubRepository clubs) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.clubs = clubs;
    }

    public record FactorView(String name, String detail, boolean good, boolean bad) {
    }

    public record JobView(int clubId, String club, String division, String chance, boolean applied) {
    }

    public record ManagerView(String club, String name, int reputation) {
    }

    public record DivisionView(String division, List<ManagerView> managers) {
    }

    public record SeasonView(int season, String result, String target) {
    }

    public record StintView(String club, int clubId, String from, String to, String ending, List<SeasonView> seasons) {
    }

    /**
     * What a reputation is called.
     */
    static String standing(int reputation) {
        return reputation < 15 ? "Unknown" : reputation < 30 ? "Journeyman" : reputation < 45 ? "Respected"
                : reputation < 60 ? "Well regarded" : reputation < 75 ? "Highly rated" : "Legend";
    }

    @GetMapping("/career/board")
    public ModelAndView board(HttpServletRequest request, HttpServletResponse response, Map<String, Object> model) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        if (visit.career().isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        Career career = visit.career().get();
        Clubs names = new Clubs(clubs, career);
        CareerPages.menu(model, CareerPages.Page.BOARD, career);
        putReputation(model, career.management());
        career.userClub().ifPresentOrElse(club -> {
            model.put("employed", true);
            model.put("club", names.club(club).name());
            model.put("division", career.competition().divisions().get(club).label());
            Optional<BoardReport> report = BoardReport.of(career, club);
            report.ifPresent(r -> {
                model.put("hasReport", true);
                model.put("confidence", r.confidence());
                model.put("mood", r.confidence() >= 60 ? "The board is happy with you."
                        : r.confidence() >= 40 ? "The board is watching."
                        : r.confidence() >= 20 ? "The board is losing patience." : "Your job is on the line.");
                model.put("targetFinish", BoardReport.ordinal(r.targets().targetFinish()));
                model.put("wageBudget", CareerPages.pounds(r.targets().wageBudget()));
                model.put("wageBill", CareerPages.pounds(r.wageBill()));
                model.put("cupTarget", org.merrihurst.subtletungsten.league.competition.CupRound
                        .of(Math.clamp(r.targets().cupRound(), 1,
                                org.merrihurst.subtletungsten.league.competition.CupRound.values().length)).label());
                model.put("factors", r.factors().stream()
                        .map(f -> new FactorView(f.name(), f.detail(), f.mood() > 0, f.mood() < 0)).toList());
            });
        }, () -> model.put("employed", false));
        return CareerPages.page("careerBoard", model);
    }

    private static void putReputation(Map<String, Object> model, ManagementState management) {
        int reputation = management.user().reputation();
        model.put("reputation", reputation);
        model.put("reputationName", standing(reputation));
        List<String> open = new ArrayList<>();
        for (Division division : List.of(Division.ONE, Division.TWO, Division.THREE, Division.FOUR)) {
            if (reputation >= Reputation.wantedBy(division)) {
                open.add(division.label());
            }
        }
        model.put("jobsOpenTo", open.isEmpty() ? "National League clubs only" : "National League and up to "
                + open.getFirst());
        model.put("manager", management.user().name());
    }

    @GetMapping("/career/sacked")
    public ModelAndView sacked(@RequestParam(name = "clubId", defaultValue = "0") int clubId,
                               HttpServletRequest request, HttpServletResponse response, Map<String, Object> model) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        if (visit.career().isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        Career career = visit.career().get();
        Optional<UserJob> lost = career.management().jobs().stream()
                .filter(j -> j.clubId() == clubId && j.ending() == org.merrihurst.subtletungsten.league.board.JobEvent.Type.SACKED)
                .reduce((_, later) -> later);
        if (lost.isEmpty()) {
            return new ModelAndView("redirect:/career/jobs");
        }
        Clubs names = new Clubs(clubs, career);
        CareerPages.menu(model, CareerPages.Page.JOBS, career);
        UserJob job = lost.get();
        model.put("club", names.club(clubId).name());
        model.put("when", when(job.toSeason(), job.toWeek()));
        model.put("held", when(job.fromSeason(), job.fromWeek()));
        career.management().targetsFor(clubId).ifPresent(t -> model.put("targetFinish", BoardReport.ordinal(t.targetFinish())));
        model.put("reputation", career.management().user().reputation());
        model.put("reputationName", standing(career.management().user().reputation()));
        return CareerPages.page("careerSacked", model);
    }

    @GetMapping("/career/jobs")
    public ModelAndView jobs(HttpServletRequest request, HttpServletResponse response, Map<String, Object> model) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        if (visit.career().isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        Career career = visit.career().get();
        ManagementState management = career.management();
        Clubs names = new Clubs(clubs, career);
        CareerPages.menu(model, CareerPages.Page.JOBS, career);
        putReputation(model, management);
        career.userClub().ifPresentOrElse(club -> {
            model.put("employed", true);
            model.put("club", names.club(club).name());
            model.put("division", career.competition().divisions().get(club).label());
        }, () -> model.put("employed", false));
        List<JobView> offers = management.offers().stream()
                .map(o -> job(career, names, o.clubId(), false)).toList();
        List<JobView> vacancies = management.vacancies().stream()
                .filter(v -> career.userClub().isEmpty() || career.userClub().getAsInt() != v.clubId())
                .sorted(Comparator.comparingInt((Vacancy v) -> career.competition().divisions().get(v.clubId()).tier())
                        .thenComparingInt(Vacancy::clubId))
                .map(v -> job(career, names, v.clubId(), v.userApplied())).toList();
        model.put("offers", offers);
        model.put("anyOffers", !offers.isEmpty());
        model.put("vacancies", vacancies);
        model.put("anyVacancies", !vacancies.isEmpty());
        model.put("news", career.news().stream().limit(NEWS_SHOWN).map(CareerManagerController::describe).toList());
        model.put("divisions", managers(career, names));
        model.put("stints", stints(career, names));
        return CareerPages.page("careerJobs", model);
    }

    private static String describe(NewsItem item) {
        return (item.week() == 0 ? "Pre-season " : "Week " + item.week() + " ") + item.season() + ": " + item.text();
    }

    private static JobView job(Career career, Clubs names, int clubId, boolean applied) {
        Division division = career.competition().divisions().get(clubId);
        int margin = career.management().user().reputation() - Reputation.wantedBy(division);
        int percent = Math.clamp((margin + 10) * 5L, 0, 100);
        String chance = percent == 100 ? "Certain" : percent >= 60 ? "Good" : percent >= 25 ? "Slim"
                : percent > 0 ? "Very slim" : "Hopeless";
        return new JobView(clubId, names.club(clubId).name(), division.label(), chance, applied);
    }

    private static List<DivisionView> managers(Career career, Clubs names) {
        Map<Division, List<ManagerView>> by = new EnumMap<>(Division.class);
        career.management().appointments().stream().sorted(Comparator.comparingInt(a -> a.clubId())).forEach(a -> {
            var manager = career.management().manager(a.managerId());
            by.computeIfAbsent(career.competition().divisions().get(a.clubId()), _ -> new ArrayList<>())
                    .add(new ManagerView(names.club(a.clubId()).name(), manager.name(), manager.reputation()));
        });
        return by.entrySet().stream().map(e -> new DivisionView(e.getKey().label(), e.getValue())).toList();
    }

    private static String when(int season, int week) {
        return (week == 0 ? "pre-season " : "week " + week + " of ") + season;
    }

    private List<StintView> stints(Career career, Clubs names) {
        ManagementState management = career.management();
        List<StintView> views = new ArrayList<>();
        for (UserJob job : management.jobs().reversed()) {
            int last = job.open() ? Integer.MAX_VALUE : job.toSeason();
            List<SeasonView> seasons = management.seasons().stream()
                    .filter(s -> s.clubId() == job.clubId() && s.season() >= job.fromSeason() && s.season() <= last)
                    .sorted(Comparator.comparingInt(UserSeason::season).reversed())
                    .map(s -> new SeasonView(s.season(), result(s),
                            s.targetFinish() == 0 ? "" : "target " + BoardReport.ordinal(s.targetFinish()))).toList();
            views.add(new StintView(names.club(job.clubId()).name(), job.clubId(), when(job.fromSeason(), job.fromWeek()),
                    job.open() ? "now" : when(job.toSeason(), job.toWeek()),
                    job.open() ? "Current job" : job.ending() == org.merrihurst.subtletungsten.league.board.JobEvent.Type.SACKED
                            ? "Sacked" : "Resigned", seasons));
        }
        return views;
    }

    private static String result(UserSeason s) {
        StringBuilder text = new StringBuilder(BoardReport.ordinal(s.finalPosition())).append(" in ")
                .append(s.division().label());
        if (s.champions()) {
            text.append(", champions");
        }
        if (s.promoted()) {
            text.append(", promoted");
        }
        if (s.relegated()) {
            text.append(", relegated");
        }
        if (s.cupWinner()) {
            text.append(", won the Challenge Cup");
        }
        return text.toString();
    }

    /**
     * Apply for a job, accept an offer, or resign.
     */
    @PostMapping("/career/jobs")
    public ModelAndView act(@RequestParam("action") String action,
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
        return new ModelAndView("redirect:/career/jobs");
    }
}
