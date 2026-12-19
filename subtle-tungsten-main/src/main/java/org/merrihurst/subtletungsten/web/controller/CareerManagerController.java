package org.merrihurst.subtletungsten.web.controller;

import java.util.Arrays;
import org.merrihurst.subtletungsten.model.Difficulty;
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
import org.merrihurst.subtletungsten.league.career.ClubService;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.NewsItem;
import org.merrihurst.subtletungsten.league.career.WomensSeason;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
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

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.TreeMap;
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
    private final ClubService clubService;

    public CareerManagerController(ClientSession clientSession, CareerService careers, ClubRepository clubs,
                                   ClubService clubService) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.clubs = clubs;
        this.clubService = clubService;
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
     * The user's reputation, and the jobs it opens to them.
     */
    record ManagerReputation(int reputation, String reputationName, String jobsOpenTo, String manager)
            implements PageModel.Part {
    }

    /**
     * The club the user manages, for a user with one.
     */
    record Club(String club, String division) implements PageModel.Part {
    }

    public record DifficultyOption(String name, String label, boolean selected) {
    }

    /**
     * What the board makes of the user's work this season.
     */
    record Report(boolean hasReport, int confidence, String mood, String targetFinish, String wageBudget,
                  String wageBill, String cupTarget, List<FactorView> factors) implements PageModel.Part {
    }

    /**
     * The board page.
     *
     * @param club   the user's club, if they have one
     * @param report the board's report, if the user has a club and the board has reported
     * @param notice what became of the user's last request, if they made one
     */
    record BoardPage(CareerPages.Menu menu, ManagerReputation reputation, boolean employed, Club club, Report report,
                     String notice, List<DifficultyOption> difficulties) {
    }

    @GetMapping("/career/board")
    public ModelAndView board(@RequestParam(name = "notice", required = false) String notice,
                              HttpServletRequest request, HttpServletResponse response) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        if (visit.career().isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        Career career = visit.career().get();
        Clubs names = new Clubs(clubs, career);
        OptionalInt club = career.userClub();
        return PageModel.view("careerBoard", new BoardPage(CareerPages.menu(CareerPages.Page.BOARD, career),
                reputation(career.management()), club.isPresent(), club(career, names),
                club.isPresent() ? BoardReport.of(career, club.getAsInt()).map(CareerManagerController::report)
                        .orElse(null) : null,
                notice == null ? null
                        : notice.substring(0, Math.min(notice.length(), SquadController.LONGEST_NOTICE)),
                Arrays.stream(Difficulty.values())
                        .map(d -> new DifficultyOption(d.name(), d.label(), d == career.difficulty())).toList()));
    }

    @PostMapping("/career/difficulty")
    public ModelAndView difficulty(@RequestParam("difficulty") Difficulty difficulty, HttpServletRequest request,
                                   HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        if (careers.career(clientId).isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        careers.setDifficulty(clientId, difficulty);
        return new ModelAndView("redirect:/career/board?notice="
                + URLEncoder.encode("Difficulty set to " + difficulty.label() + ".", StandardCharsets.UTF_8));
    }

    /**
     * Asks the board for a bigger wage budget, and shows its answer.
     */
    @PostMapping("/career/board/wages")
    public ModelAndView askForWages(HttpServletRequest request, HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        String answer = SquadController.call(() -> clubService.askForWages(clientId)).message();
        return new ModelAndView("redirect:/career/board?notice="
                + URLEncoder.encode(answer, StandardCharsets.UTF_8));
    }

    private static Club club(Career career, Clubs names) {
        OptionalInt club = career.userClub();
        return club.isPresent() ? new Club(names.club(club.getAsInt()).name(),
                WomensSeason.everySide(career).get(club.getAsInt()).label()) : null;
    }

    private static Report report(BoardReport r) {
        return new Report(true, r.confidence(),
                org.merrihurst.subtletungsten.league.board.Board.mood(r.confidence()),
                BoardReport.ordinal(r.targets().targetFinish()), CareerPages.pounds(r.targets().wageBudget()),
                CareerPages.pounds(r.wageBill()), org.merrihurst.subtletungsten.league.versus.CupRound
                .of(Math.clamp(r.targets().cupRound(), 1,
                        org.merrihurst.subtletungsten.league.versus.CupRound.values().length)).label()
                .toLowerCase(java.util.Locale.UK),
                r.factors().stream().map(f -> new FactorView(f.name(), f.detail(), f.mood() > 0, f.mood() < 0))
                        .toList());
    }

    private static ManagerReputation reputation(ManagementState management) {
        int reputation = management.user().reputation();
        List<String> open = new ArrayList<>();
        for (Division division : List.of(CountyPyramid.ONE, CountyPyramid.TWO, CountyPyramid.THREE, CountyPyramid.FOUR)) {
            if (reputation >= Reputation.wantedBy(division)) {
                open.add(division.label());
            }
        }
        return new ManagerReputation(reputation, Reputation.label(reputation),
                open.isEmpty() ? "National League clubs only" : "National League and up to " + open.getFirst(),
                management.user().name());
    }

    /**
     * The page shown when the user has lost a job.
     *
     * @param targetFinish the board's target that season, if it had set one
     */
    record SackedPage(CareerPages.Menu menu, String club, String when, String held, String targetFinish,
                      int reputation, String reputationName) {
    }

    @GetMapping("/career/sacked")
    public ModelAndView sacked(@RequestParam(name = "clubId", defaultValue = "0") int clubId,
                               HttpServletRequest request, HttpServletResponse response) {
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
        UserJob job = lost.get();
        int reputation = career.management().user().reputation();
        return PageModel.view("careerSacked", new SackedPage(CareerPages.menu(CareerPages.Page.JOBS, career),
                names.club(clubId).name(), when(job.toSeason(), job.toWeek()), when(job.fromSeason(), job.fromWeek()),
                career.management().targetsFor(clubId).map(t -> BoardReport.ordinal(t.targetFinish())).orElse(null),
                reputation, Reputation.label(reputation)));
    }

    /**
     * The jobs page: the user's reputation and job, the jobs open to them, the news, every club's manager, and the
     * user's CV.
     *
     * @param club the user's club, if they have one
     */
    record JobsPage(CareerPages.Menu menu, ManagerReputation reputation, boolean employed, Club club, List<JobView> offers,
                    boolean anyOffers, List<JobView> vacancies, boolean anyVacancies, List<NewsText> news,
                    List<DivisionView> divisions, List<StintView> stints) {
    }

    /**
     * An item of news, in pieces so that the names in it can be linked.
     */
    record NewsText(List<NameLinks.Segment> segments) {
    }

    @GetMapping("/career/jobs")
    public ModelAndView jobs(HttpServletRequest request, HttpServletResponse response) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        if (visit.career().isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        Career career = visit.career().get();
        ManagementState management = career.management();
        Clubs names = new Clubs(clubs, career);
        NameLinks links = NameLinks.of(WomensSeason.forUser(career), names, "jobs");
        List<JobView> offers = management.offers().stream()
                .map(o -> job(career, names, o.clubId(), false)).toList();
        List<JobView> vacancies = management.vacancies().stream()
                .filter(v -> career.userClub().isEmpty() || career.userClub().getAsInt() != v.clubId())
                .sorted(Comparator.comparingInt((Vacancy v) -> WomensSeason.everySide(career).get(v.clubId()).tier())
                        .thenComparingInt(Vacancy::clubId))
                .map(v -> job(career, names, v.clubId(), v.userApplied())).toList();
        return PageModel.view("careerJobs", new JobsPage(CareerPages.menu(CareerPages.Page.JOBS, career),
                reputation(management), career.userClub().isPresent(), club(career, names), offers,
                !offers.isEmpty(), vacancies, !vacancies.isEmpty(),
                career.news().stream().limit(NEWS_SHOWN).map(item -> new NewsText(links.split(describe(item)))).toList(),
                managers(career, names), stints(career, names)));
    }

    private static String describe(NewsItem item) {
        return (item.week() == 0 ? "Pre-season " : "Week " + item.week() + " ") + item.season() + ": " + item.text();
    }

    private static JobView job(Career career, Clubs names, int clubId, boolean applied) {
        Division division = WomensSeason.everySide(career).get(clubId);
        String chance = Reputation.chance(career.management().user().reputation(), division);
        return new JobView(clubId, names.club(clubId).name(), division.label(), chance, applied);
    }

    private static List<DivisionView> managers(Career career, Clubs names) {
        Map<Division, List<ManagerView>> by = new TreeMap<>();
        career.management().appointments().stream().sorted(Comparator.comparingInt(a -> a.clubId())).forEach(a -> {
            var manager = career.management().manager(a.managerId());
            by.computeIfAbsent(WomensSeason.everySide(career).get(a.clubId()), _ -> new ArrayList<>())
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
            List<SeasonView> seasons = management.seasonsIn(job).stream()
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
                .append(s.division().inSentence());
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
        // Resigning leaves no club to name, so it's read first
        int left = careers.career(clientId).map(c -> c.userClub().orElse(0)).orElse(0);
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
        String done = switch (action) {
            case "apply" -> CareerNotices.Done.APPLIED.redirectForClub("/career/jobs", clubId);
            case "accept" -> CareerNotices.Done.ACCEPTED.redirectForClub("/career/jobs", clubId);
            default -> CareerNotices.Done.RESIGNED.redirectForClub("/career/jobs", left);
        };
        return new ModelAndView(done);
    }
}
