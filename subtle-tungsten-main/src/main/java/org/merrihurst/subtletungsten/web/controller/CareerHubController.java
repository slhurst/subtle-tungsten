package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript;
import org.merrihurst.subtletungsten.engine.moment.SeasonScene;
import org.merrihurst.subtletungsten.league.board.SeasonTargets;
import org.merrihurst.subtletungsten.league.board.Vacancy;
import org.merrihurst.subtletungsten.league.career.Press;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.CareerService;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.Decision;
import org.merrihurst.subtletungsten.league.career.SeasonMoment;
import org.merrihurst.subtletungsten.league.career.SeasonMoments;
import org.merrihurst.subtletungsten.league.career.SquadDesk;
import org.merrihurst.subtletungsten.league.career.Tables;
import org.merrihurst.subtletungsten.league.career.WomensSeason;
import org.merrihurst.subtletungsten.league.competition.Standing;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.finance.SlotType;
import org.merrihurst.subtletungsten.league.squad.SeasonDays;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.Outcome;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * The club's hub: where the career stands, the news, and what the world is waiting for the user to decide, with the
 * buttons to carry on.
 */
@Controller
public class CareerHubController {

    static final int NEWS_SHOWN = 15;

    /**
     * What the hub warns of when the career isn't being saved, in the match pages' warning.
     */
    static final String UNSAVED = "The career isn't being saved, so recent play will be lost if the app restarts.";

    private final ClientSession clientSession;
    private final CareerService careers;
    private final ClubRepository clubs;
    private final SquadDesk squad;

    public CareerHubController(ClientSession clientSession, CareerService careers, ClubRepository clubs,
                               SquadDesk squad) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.clubs = clubs;
        this.squad = squad;
    }

    /**
     * One of the user's fixtures that needs a decision.
     *
     * @param week   when it's played
     * @param detail where, against whom and how they stand
     */
    public record OwnFixtureView(long id, String description, String format, boolean reserveDay, int week,
                                 HubDashboard.FixtureDetail detail) {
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
     * @param ticketPrices what the club charges in each format, so that it's seen without opening the money pages
     * @param started      whether the club has played a league match, before which its place in the table is only
     *                     the order the table starts in
     */
    record ClubStanding(String club, String division, int position, int points, int played, String balance,
                    boolean embargoed, Integer confidence, Integer targetFinish, String wageBudget,
                    CareerSponsorsController.SponsorView shirtSponsor, String ticketPrices, boolean started)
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
     * Something the club has just done that the hub celebrates: a title, promotion or the cup.
     *
     * @param kind   the {@link SeasonScene.Kind}, which is what the page asks for its picture by
     * @param detail what else to say of it, or {@code null}
     * @param key    what the page remembers having shown it by, which no other career, season or kind shares
     */
    record CelebrationView(String kind, String title, String detail, String key) {
    }

    /**
     * What the club has to celebrate, in the pre-season after it was done.
     */
    record Celebrations(List<CelebrationView> celebrations, boolean celebrating) implements PageModel.Part {
    }

    /**
     * One of the user's club's results.
     *
     * @param verdict how it went for the user's club, in a word
     * @param style   the verdict's badge's colour: a win's, a defeat's or another's
     */
    record ResultView(long id, String fixture, String score, String summary, String verdict, String style) {
    }

    /**
     * How the user's club's latest matches went, which the hub shows until the next is played, so that one simulated
     * or played isn't passed over without the user being told.
     *
     * @param latestResults those of the latest week the club played in, never empty
     * @param latestWeek    that week
     * @param latestHeading what the section is called, as there may be one result or more
     * @param anyResults    always true, for the template to show the section by. The list can't be the section, as the
     *                      heading and week would then be repeated for each result
     */
    record LatestResults(List<ResultView> latestResults, int latestWeek, String latestHeading, boolean anyResults)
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
     * @param latest     the club's latest results this season, if it has played
     * @param saveWarning what to tell the user if the career isn't being saved, if it isn't, in the warning the match
     *                    pages show
     */
    record HubPage(CareerPages.Menu menu, String manager, String when, List<HubDashboard.NewsWeek> newsWeeks,
                String saveWarning, boolean employed, ClubStanding standing, ClubPages.Business business, Jobs jobs,
                OwnFixtureView ownFixture, Awaiting awaiting, MoneyAlerts.Section moneyAlerts,
                Celebrations celebrate, LatestResults latest, boolean othersPending, HubDashboard.Glance glance,
                String playedOn, boolean firstSteps, Press.Preview preview) {
    }

    @GetMapping("/career")
    public ModelAndView hub(@RequestParam(name = "from", required = false) String from,
                            HttpServletRequest request, HttpServletResponse response) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        if (visit.career().isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        Career visited = visit.career().get();
        Optional<Decision> pending = careers.pending(visit.clientId());
        // Asking what's pending may have started playing the other fixtures, or sent a washed-out cup tie to its
        // reserve day
        boolean othersPending = careers.othersPending(visit.clientId());
        Career whole = careers.career(visit.clientId()).orElse(visited);
        // The user's side's cricket is seen as its game has it; the club's money is the whole career's
        Career career = WomensSeason.forUser(whole);
        Clubs names = new Clubs(clubs, career);
        OptionalInt club = career.userClub();
        return PageModel.view("careerHub", new HubPage(CareerPages.menu(CareerPages.Page.HUB, career),
                career.userName(),
                CareerPages.when(career),
                HubDashboard.news(career.news().stream().limit(NEWS_SHOWN).toList(),
                        club.isPresent() ? names.club(club.getAsInt()).name() : null,
                        NameLinks.of(career, names, "hub")),
                careers.unsaved(visit.clientId()) ? UNSAVED : null, club.isPresent(),
                club.isPresent() ? standing(career, names, club.getAsInt()) : null,
                club.isPresent() ? ClubPages.business(career, names) : null,
                club.isPresent() ? null : jobs(career, names),
                pending.map(decision -> ownFixture(decision, names, career)).orElse(null),
                pending.map(decision -> awaiting(decision, names)).orElse(null),
                MoneyAlerts.section(whole), celebrations(whole),
                club.isPresent() ? latest(career, names, club.getAsInt()) : null, othersPending,
                club.isPresent() ? HubDashboard.glance(career, names, club.getAsInt(), squad.squad(career)) : null,
                club.isPresent() ? playedOn(career, club.getAsInt(), from) : null,
                club.isPresent() && firstSteps(career),
                club.isPresent() ? Press.preview(career, names, club.getAsInt()).orElse(null) : null));
    }

    /**
     * @return whether it's the pre-season of the user's first season, when the hub explains what to do first
     */
    static boolean firstSteps(Career career) {
        return career.week() == 0 && career.management().seasons().isEmpty();
    }

    /**
     * @param from where Continue was pressed, as {@code season-week}, which Continue adds to the hub's address
     */
    private static String playedOn(Career career, int club, String from) {
        if (from == null || !from.matches("\\d{1,4}-\\d{1,2}")) {
            return null;
        }
        String[] at = from.split("-");
        return HubDashboard.playedOn(career, club, Integer.parseInt(at[0]), Integer.parseInt(at[1]));
    }

    /**
     * @return the club's results in the latest week it has any, or {@code null} if it has none this season
     */
    static LatestResults latest(Career career, Clubs names, int club) {
        Map<Long, Fixture> fixtures = career.competition().fixtures().stream()
                .filter(f -> f.involves(club)).collect(Collectors.toMap(Fixture::id, f -> f, (a, _) -> a));
        List<Map.Entry<Fixture, FixtureResult>> played = career.competition().results().stream()
                .filter(r -> fixtures.containsKey(r.fixtureId()))
                .map(r -> Map.entry(fixtures.get(r.fixtureId()), r)).toList();
        OptionalInt week = played.stream().mapToInt(p -> p.getKey().week()).max();
        if (week.isEmpty()) {
            return null;
        }
        List<ResultView> results = played.stream().filter(p -> p.getKey().week() == week.getAsInt())
                .sorted(Comparator.comparingInt((Map.Entry<Fixture, FixtureResult> p) -> SeasonDays.start(p.getKey()))
                        .thenComparingLong(p -> p.getKey().id()))
                .map(p -> result(p.getKey(), p.getValue(), names, club)).toList();
        return new LatestResults(results, week.getAsInt(),
                results.size() == 1 ? "Your latest result" : "Your latest results", true);
    }

    private static ResultView result(Fixture fixture, FixtureResult result, Clubs names, int club) {
        boolean home = fixture.homeClubId() == club;
        boolean won = result.outcome() == (home ? Outcome.HOME_WIN : Outcome.AWAY_WIN);
        boolean lost = result.outcome() == (home ? Outcome.AWAY_WIN : Outcome.HOME_WIN);
        String verdict = switch (result.outcome()) {
            case HOME_WIN, AWAY_WIN -> won ? "Won" : "Lost";
            case TIE -> "Tied";
            case DRAW -> "Drawn";
            case NO_RESULT -> "No result";
            case ABANDONED -> "Abandoned";
        };
        return new ResultView(fixture.id(), names.describe(fixture), FixtureScores.of(fixture, result),
                result.summary(), verdict, won ? "text-bg-success" : lost ? "text-bg-danger" : "text-bg-secondary");
    }

    private static Celebrations celebrations(Career career) {
        List<CelebrationView> views = SeasonMoments.current(career).stream().map(moment -> new CelebrationView(
                moment.kind().name(), moment.title(),
                moment.promotedTo() == null ? null : "Promoted to " + moment.promotedTo().inSentence(),
                "seasonMoment:" + career.id() + ":" + moment.season() + ":" + moment.kind())).toList();
        return new Celebrations(views, !views.isEmpty());
    }

    /**
     * The picture of something the club is celebrating ({@code docs/3d-moments.md}, "Season moments"), which the hub
     * asks for only when it's about to play it. Nothing of it is kept: it's scripted from the career as it stands.
     *
     * @param kind a {@link SeasonScene.Kind}'s name
     * @return the script, or 404 if the client's club has nothing of that kind to celebrate now
     */
    @GetMapping("/career/moment")
    public ResponseEntity<MomentScript> moment(@RequestParam("kind") String kind, HttpServletRequest request,
                                               HttpServletResponse response) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        Optional<SeasonScene.Kind> asked = Arrays.stream(SeasonScene.Kind.values())
                .filter(one -> one.name().equals(kind.toUpperCase(Locale.ROOT))).findFirst();
        // The career is immutable, so the script is made from it after its lock has been let go
        Optional<MomentScript> script = visit.career().flatMap(career -> asked
                .flatMap(one -> SeasonMoments.current(career, one))
                .map(moment -> SeasonMoments.script(career, new Clubs(clubs, career), moment)));
        return script.map(made -> ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(made))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private static ClubStanding standing(Career career, Clubs names, int id) {
        Division division = career.competition().divisions().get(id);
        Standing standing = Tables.of(career, division).standingOf(id);
        ClubFinances finances = career.money().finances().get(ClubIds.clubOf(id));
        Optional<SeasonTargets> targets = career.management().targetsFor(id);
        return new ClubStanding(names.club(id).name(), division.label(), standing.position(), standing.points(),
                standing.played(), CareerPages.pounds(finances.balance()), finances.embargoed(),
                career.management().userAppointment().map(a -> a.confidence()).orElse(null),
                targets.map(SeasonTargets::targetFinish).orElse(null),
                targets.map(t -> CareerPages.pounds(t.wageBudget())).orElse(null),
                career.money().sponsor(id, SlotType.SHIRT, career.season())
                        .map(CareerSponsorsController.SponsorView::of).orElse(null),
                CareerMoney.ticketPrices(career, id), standing.played() > 0);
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

    private static OwnFixtureView ownFixture(Decision decision, Clubs names, Career career) {
        if (decision instanceof Decision.OwnFixture own) {
            Fixture fixture = own.fixture();
            // One already decided on is only asked about again for its reserve day
            boolean reserveDay = career.own().stream().anyMatch(o -> o.fixtureId() == fixture.id());
            return new OwnFixtureView(fixture.id(), names.describe(fixture),
                    fixture.format().name().replace('_', ' ').toLowerCase(), reserveDay, fixture.week(),
                    career.userClub().isPresent() && fixture.involves(career.userClub().getAsInt())
                            ? HubDashboard.detail(career, names, fixture, career.userClub().getAsInt()) : null);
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
        // Where the career was, so the hub can say how far Continue took it
        String from = careers.career(clientId).map(c -> c.season() + "-" + c.week()).orElse(null);
        try {
            return new ModelAndView(since(CareerArrivals.destination(careers.continueCareer(clientId)), from));
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage());
        }
    }

    /**
     * @return the destination, telling the hub where the career was, if it's where the browser is going
     */
    private static String since(String destination, String from) {
        return destination.equals("redirect:/career") && from != null ? destination + "?from=" + from : destination;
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

    /**
     * Leaves a finished match for the hub, playing the rest of its week first, as Continue would, so that the hub shows
     * how it went and where the club now stands, before the next match. A match whose week has already been played,
     * e.g. from an end page left open, just goes to the hub, so that it can't move the world on further.
     */
    @PostMapping("/career/afterMatch")
    public ModelAndView afterMatch(@RequestParam("matchId") long matchId, HttpServletRequest request,
                                   HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        if (!careers.playsInCareer(clientId, matchId)) {
            return new ModelAndView("redirect:/career");
        }
        // A match that isn't over still holds the world up, so carrying on then only shows the hub
        return carryOn(request, response);
    }

    @PostMapping("/career/simulate")
    public ModelAndView simulate(@RequestParam("fixtureId") long fixtureId, HttpServletRequest request,
                                 HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        String from = careers.career(clientId).map(c -> c.season() + "-" + c.week()).orElse(null);
        try {
            // The week is played at once, so the browser goes where Continue would, where the hub has the result
            return new ModelAndView(since(CareerArrivals.destination(careers.simulateOwn(clientId, fixtureId)), from));
        } catch (IllegalStateException | IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage());
        }
    }

    @PostMapping("/career/job")
    public ModelAndView job(@RequestParam("action") String action,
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
            case "apply" -> CareerNotices.Done.APPLIED.redirectForClub("/career", clubId);
            case "accept" -> CareerNotices.Done.ACCEPTED.redirectForClub("/career", clubId);
            default -> CareerNotices.Done.RESIGNED.redirectForClub("/career", left);
        };
        return new ModelAndView(done);
    }
}
