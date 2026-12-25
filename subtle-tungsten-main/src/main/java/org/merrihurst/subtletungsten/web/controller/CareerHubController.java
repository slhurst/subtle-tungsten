package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.league.cricket.DayNightRounds;
import org.merrihurst.subtletungsten.league.cricket.Press;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript;
import org.merrihurst.subtletungsten.engine.moment.SeasonScene;
import org.merrihurst.career.board.SeasonTargets;
import org.merrihurst.career.board.Vacancy;
import org.merrihurst.career.Career;
import org.merrihurst.subtletungsten.service.CareerService;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.Decision;
import org.merrihurst.subtletungsten.league.cricket.SeasonMoments;
import org.merrihurst.subtletungsten.league.cricket.records.BrokenRecords;
import org.merrihurst.career.SquadDesk;
import org.merrihurst.career.Tables;
import org.merrihurst.career.WomensSeason;
import org.merrihurst.career.competition.Standing;
import org.merrihurst.career.finance.ClubFinances;
import org.merrihurst.career.finance.SlotType;
import org.merrihurst.subtletungsten.league.cricket.SeasonDays;
import org.merrihurst.career.versus.Outcome;
import org.merrihurst.career.world.ClubIds;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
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
import java.util.function.LongPredicate;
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
     * @param picked whether the user has confirmed a side for it, without which it can't be played or simulated
     * @param dayNight what the user should know of a day-night match, or {@code null} for any other
     */
    public record OwnFixtureView(long id, String description, String format, boolean reserveDay, int week,
                                 HubDashboard.FixtureDetail detail, boolean picked,
                                 String dayNight) {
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
    record Awaiting(boolean awaiting, long awaitingMatchId, String awaitingDescription, long awaitingFixtureId,
                    boolean superOver)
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
     * A record broken, for the hub's dialog.
     *
     * @param stamp when it was broken ({@link BrokenRecords.Broken#stamp}), by which the page remembers having shown it
     */
    record RecordView(String text, int stamp, int season, int week) {
    }

    /**
     * The records of the user's club and its competitions broken lately, which {@code recordsBroken.js} shows in a
     * dialog once each.
     *
     * @param recordsKey what the page remembers the latest it has shown by, which no other career shares
     */
    record RecordsBroken(List<RecordView> brokenRecords, String recordsKey, boolean anyRecords) implements PageModel.Part {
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
     * or played isn't passed over without the user being told. Straight after Continue it shows every result of the
     * weeks Continue played through, since it may have played several.
     *
     * @param latestResults those of the weeks shown, never empty
     * @param latestWeek    the latest week the club played in
     * @param latestWeeks   the weeks shown, in words
     * @param latestHeading what the section is called, as there may be one result or more
     * @param anyResults    always true, for the template to show the section by. The list can't be the section, as the
     *                      heading and week would then be repeated for each result
     */
    record LatestResults(List<ResultView> latestResults, int latestWeek, String latestWeeks, String latestHeading,
                         boolean anyResults) implements PageModel.Part {
    }

    /**
     * Where the career was when Continue was pressed, which the hub is told so that it can show all that Continue
     * played since.
     */
    record Since(int season, int week) {

        /**
         * @param from {@code season-week}, as Continue adds it to the hub's address, or {@code null}
         * @return where it was, or {@code null} if it isn't one
         */
        static Since parse(String from) {
            if (from == null || !from.matches("\\d{1,4}-\\d{1,2}")) {
                return null;
            }
            String[] at = from.split("-");
            return new Since(Integer.parseInt(at[0]), Integer.parseInt(at[1]));
        }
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
                Celebrations celebrate, LatestResults latest, HubDashboard.Glance glance,
                String playedOn, boolean firstSteps, Press.Preview preview, RecordsBroken broken) {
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
        // Asking what's pending may have sent a washed-out cup tie to its reserve day
        Career whole = careers.career(visit.clientId()).orElse(visited);
        // The user's side's cricket is seen as its game has it; the club's money is the whole career's
        Career career = WomensSeason.forUser(whole);
        Clubs names = new Clubs(clubs, career);
        OptionalInt club = career.userClub();
        Since since = Since.parse(from);
        return PageModel.view("careerHub", new HubPage(CareerPages.menu(CareerPages.Page.HUB, career),
                career.userName(),
                CareerPages.when(career),
                HubDashboard.news(career.news().stream().limit(newsShown(career, since)).toList(),
                        club.isPresent() ? names.club(club.getAsInt()).name() : null,
                        NameLinks.of(career, names, "hub")),
                careers.unsaved(visit.clientId()) ? UNSAVED : null, club.isPresent(),
                club.isPresent() ? standing(career, names, club.getAsInt()) : null,
                club.isPresent() ? ClubPages.business(career, names) : null,
                club.isPresent() ? null : jobs(career, names),
                pending.map(decision -> ownFixture(decision, names, career, squad)).orElse(null),
                pending.map(decision -> awaiting(decision, names, id -> careers.superOverAwaited(visit.clientId(), id))).orElse(null),
                MoneyAlerts.section(whole), celebrations(whole),
                club.isPresent() ? latest(career, names, club.getAsInt(), since) : null,
                club.isPresent() ? HubDashboard.glance(career, names, club.getAsInt(), squad.squad(career)) : null,
                club.isPresent() && since != null
                        ? HubDashboard.playedOn(career, club.getAsInt(), since.season(), since.week()) : null,
                club.isPresent() && firstSteps(career),
                club.isPresent() ? Press.preview(career, names, club.getAsInt()).orElse(null) : null,
                broken(career, names)));
    }

    /**
     * @return the records broken lately, or {@code null} if there are none
     */
    static RecordsBroken broken(Career career, Clubs names) {
        List<RecordView> views = BrokenRecords.of(career, names).stream()
                .map(b -> new RecordView(b.text(), b.stamp(), b.season(), b.week())).toList();
        return views.isEmpty() ? null : new RecordsBroken(views, "recordsSeen:" + career.id(), true);
    }

    /**
     * @return whether it's the pre-season of the user's first season, when the hub explains what to do first
     */
    static boolean firstSteps(Career career) {
        return career.week() == 0 && career.management().seasons().isEmpty();
    }

    /**
     * @return how many of the latest news items to show: the usual few, or all that Continue brought if it played
     * through more weeks than they cover
     */
    static long newsShown(Career career, Since since) {
        if (since == null) {
            return NEWS_SHOWN;
        }
        long brought = career.news().stream().takeWhile(n -> n.season() > since.season()
                || n.season() == since.season() && n.week() >= since.week()).count();
        return Math.max(NEWS_SHOWN, brought);
    }

    /**
     * @return the club's results in the latest week it has any, or {@code null} if it has none this season
     */
    static LatestResults latest(Career career, Clubs names, int club) {
        return latest(career, names, club, null);
    }

    /**
     * @param since where Continue was pressed, or {@code null}
     * @return the club's results in the weeks Continue played this season, or else in the latest week it has any, or
     * {@code null} if it has none this season
     */
    static LatestResults latest(Career career, Clubs names, int club, Since since) {
        Map<Long, Fixture> fixtures = career.competition().fixtures().stream()
                .filter(f -> f.involves(club)).collect(Collectors.toMap(Fixture::id, f -> f, (a, _) -> a));
        List<Map.Entry<Fixture, FixtureResult>> played = career.competition().results().stream()
                .filter(r -> fixtures.containsKey(r.fixtureId()))
                .map(r -> Map.entry(fixtures.get(r.fixtureId()), r)).toList();
        OptionalInt week = played.stream().mapToInt(p -> p.getKey().week()).max();
        if (week.isEmpty()) {
            return null;
        }
        int last = week.getAsInt();
        int first = since != null && since.season() == career.season() ? Math.clamp(since.week(), 1, last) : last;
        List<ResultView> results = played.stream()
                .filter(p -> p.getKey().week() >= first && p.getKey().week() <= last)
                .sorted(Comparator.comparingInt((Map.Entry<Fixture, FixtureResult> p) -> p.getKey().week())
                        .thenComparingInt(p -> SeasonDays.start(p.getKey())).thenComparingLong(p -> p.getKey().id()))
                .map(p -> result(p.getKey(), p.getValue(), names, club)).toList();
        return new LatestResults(results, last, first == last ? "week " + last : "weeks " + first + " to " + last,
                results.size() == 1 ? "Your latest result" : "Your latest results", true);
    }

    private static ResultView result(Fixture fixture, FixtureResult result, Clubs names, int club) {
        boolean won = result.classification().won(club);
        String verdict = switch (Outcome.of(fixture, result)) {
            case HOME_WIN, AWAY_WIN -> won ? "Won" : "Lost";
            case TIE -> "Tied";
            case DRAW -> "Drawn";
            case NO_RESULT -> "No result";
            case ABANDONED -> "Abandoned";
        };
        return new ResultView(fixture.id(), names.describe(fixture), FixtureScores.of(fixture, result),
                result.summary(), verdict, won ? "text-bg-success"
                : result.classification().lost(club) ? "text-bg-danger" : "text-bg-secondary");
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
                        .map(s -> CareerSponsorsController.SponsorView.of(s, career.sport().glossary().sponsorLines()))
                        .orElse(null),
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

    private static OwnFixtureView ownFixture(Decision decision, Clubs names, Career career, SquadDesk squad) {
        if (decision instanceof Decision.OwnFixture own) {
            Fixture fixture = own.fixture();
            // One already decided on is only asked about again for its reserve day
            boolean reserveDay = career.own().stream().anyMatch(o -> o.fixtureId() == fixture.id());
            return new OwnFixtureView(fixture.id(), names.describe(fixture),
                    fixture.format().name().replace('_', ' ').toLowerCase(), reserveDay, fixture.week(),
                    career.userClub().isPresent() && fixture.involves(career.userClub().getAsInt())
                            ? HubDashboard.detail(career, names, fixture, career.userClub().getAsInt()) : null,
                    !needsSide(career, squad, fixture.id()), DayNightRounds.note(career, fixture));
        }
        return null;
    }

    /**
     * @param superOver tells whether a match is tied and only its super over is awaited
     */
    private static Awaiting awaiting(Decision decision, Clubs names, LongPredicate superOver) {
        if (decision instanceof Decision.AwaitingMatch awaiting) {
            return new Awaiting(true, awaiting.matchId(), names.describe(awaiting.fixture()),
                    awaiting.fixture().id(), superOver.test(awaiting.matchId()));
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
            throw Refusals.conflict(e);
        }
    }

    /**
     * @return the destination, telling the hub where the career was, if it's where the browser is going
     */
    static String since(String destination, String from) {
        return destination.equals("redirect:/career") && from != null ? destination + "?from=" + from : destination;
    }

    /**
     * Starts the match for one of the user's fixtures, and takes the browser to it.
     */
    @PostMapping("/career/play")
    public ModelAndView play(@RequestParam("fixtureId") long fixtureId, HttpServletRequest request,
                             HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        if (needsSide(clientId, fixtureId)) {
            return new ModelAndView(teamSheet(fixtureId));
        }
        try {
            if (careers.conceded(clientId, fixtureId)) {
                return new ModelAndView(teamSheet(fixtureId));
            }
            long matchId = careers.playOwn(clientId, fixtureId);
            return new ModelAndView("redirect:/match?matchId=" + matchId);
        } catch (IllegalStateException | IllegalArgumentException e) {
            throw Refusals.conflict(e);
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
        if (needsSide(clientId, fixtureId)) {
            return new ModelAndView(teamSheet(fixtureId));
        }
        String from = careers.career(clientId).map(c -> c.season() + "-" + c.week()).orElse(null);
        try {
            // The week is played at once, so the browser goes where Continue would, where the hub has the result
            return new ModelAndView(since(CareerArrivals.destination(careers.simulateOwn(clientId, fixtureId)), from));
        } catch (IllegalStateException | IllegalArgumentException e) {
            throw Refusals.conflict(e);
        }
    }

    /**
     * @return where the browser goes to pick the side for a fixture
     */
    static String teamSheet(long fixtureId) {
        return "redirect:/career/squad/pick?fixtureId=" + fixtureId;
    }

    private boolean needsSide(UUID clientId, long fixtureId) {
        return careers.career(clientId).map(WomensSeason::forUser).map(c -> needsSide(c, squad, fixtureId))
                .orElse(false);
    }

    /**
     * Every match of the user's is played with a side they have confirmed on its team sheet. One already started,
     * simulated or waiting for its reserve day has had its side, and anything that isn't the user's fixture is left
     * for playing or simulating it to refuse.
     *
     * @return whether the user must confirm a side for the fixture before it's played or simulated
     */
    static boolean needsSide(Career career, SquadDesk squad, long fixtureId) {
        if (career.userClub().isEmpty() || career.own().stream().anyMatch(o -> o.fixtureId() == fixtureId)) {
            return false;
        }
        try {
            return squad.picked(career, squad.upcoming(career, fixtureId)).isEmpty();
        } catch (IllegalArgumentException e) {
            return false;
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
            throw Refusals.conflict(e);
        }
        String done = switch (action) {
            case "apply" -> CareerNotices.Done.APPLIED.redirectForClub("/career", clubId);
            case "accept" -> CareerNotices.Done.ACCEPTED.redirectForClub("/career", clubId);
            default -> CareerNotices.Done.RESIGNED.redirectForClub("/career", left);
        };
        return new ModelAndView(done);
    }
}
