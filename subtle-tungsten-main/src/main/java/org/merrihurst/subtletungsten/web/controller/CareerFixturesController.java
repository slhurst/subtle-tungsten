package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.career.Career;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.WomensSeason;
import org.merrihurst.career.commerce.Commerce;
import org.merrihurst.career.competition.Rivalries;
import org.merrihurst.career.competition.SeasonCalendar;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.subtletungsten.engine.TimeOfYear;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.DayNightRounds;
import org.merrihurst.subtletungsten.league.cricket.groundspeople.Groundstaff;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.merrihurst.subtletungsten.service.CareerService;
import org.merrihurst.subtletungsten.service.GroundstaffService;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Fixtures and results: every fixture of a week, and the user's club's for the season.
 */
@Controller
public class CareerFixturesController {

    private final ClientSession clientSession;
    private final CareerService careers;
    private final ClubRepository clubs;
    private final GroundstaffService groundstaff;

    public CareerFixturesController(ClientSession clientSession, CareerService careers, ClubRepository clubs,
                                    GroundstaffService groundstaff) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.clubs = clubs;
        this.groundstaff = groundstaff;
    }

    /**
     * One of the user's fixtures, with the pitch they could ask for if it's at their ground and still to be prepared.
     *
     * @param month when it's played, which decides how easily each pitch is prepared
     */
    public record OwnLine(Line line, String month, boolean askable, List<CareerStadiumController.ChoiceView> choices) {
    }

    /**
     * A fixture, and its result if it has one.
     *
     * @param id    the fixture's, which leads to its scorecard once it's played
     * @param derby the clubs' rivalry in words if the fixture is a derby, otherwise {@code null}
     * @param homeHref the home club's page, or {@code null} for an amateur club, which has none
     * @param awayHref the away club's page, likewise
     * @param dayNight the badge of a day-night match, or {@code null} for any other
     */
    public record Line(long id, int week, String competition, String format, String home, String away, boolean mine,
                       boolean played, String result, String derby, String homeHref, String awayHref,
                       String dayNight) {

        /**
         * A fixture that isn't a derby, between clubs without pages.
         */
        public Line(long id, int week, String competition, String format, String home, String away, boolean mine,
                    boolean played, String result) {
            this(id, week, competition, format, home, away, mine, played, result, null, null, null, null);
        }
    }

    /**
     * A competition's fixtures in the week shown.
     *
     * @param open whether it's shown open, as the user's division and the cup are, rather than a click away
     */
    public record Group(String competition, List<Line> lines, boolean open) {
    }

    /**
     * A week's fixtures, with the way to the weeks either side.
     *
     * @param hasClub whether the user has a club, whose season is then a link away
     */
    record FixturesPage(CareerPages.Menu menu, int shownWeek, int previousWeek, int nextWeek, boolean hasPrevious,
                boolean hasNext, List<Line> weekLines, List<Line> mineThisWeek, List<Group> groups,
                boolean hasClub) {
    }

    /**
     * The user's club's fixtures and results for the season, league and cup, in the order they're played.
     */
    record SeasonPage(CareerPages.Menu menu, String clubName, List<OwnLine> ownLines, boolean noFixtures) {
    }

    @GetMapping("/career/fixtures")
    public ModelAndView fixtures(@RequestParam(name = "week", required = false) Integer week,
                                 @RequestParam(name = "club", required = false) String club,
                                 HttpServletRequest request, HttpServletResponse response) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        if (visit.career().isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        Career career = WomensSeason.forUser(visit.career().get());
        Clubs names = new Clubs(clubs, career);
        OptionalInt mine = career.userClub();
        Map<Long, FixtureResult> results = new HashMap<>();
        career.competition().results().forEach(r -> results.put(r.fixtureId(), r));
        List<Fixture> all = career.competition().fixtures().stream()
                .sorted(Comparator.comparingInt(Fixture::week).thenComparingLong(Fixture::id)).toList();
        Map<Long, Commerce.Crowd> crowds = career.money().commerce().crowds();
        CareerPages.Menu menu = CareerPages.menu(CareerPages.Page.FIXTURES, career);
        // Without a club there's no season of its own to show, so the week is shown instead
        if ("mine".equals(club) && mine.isPresent()) {
            List<OwnLine> own = all.stream().filter(f -> f.involves(mine.getAsInt()))
                    .map(f -> own(career, f, crowded(line(f, names, results, mine), crowds.get(f.id())))).toList();
            return PageModel.view("careerSeason", new SeasonPage(menu, names.club(mine.getAsInt()).name(), own,
                    own.isEmpty()));
        }
        int shown = Math.clamp(week != null ? week : Math.max(1, career.week()), 1, SeasonCalendar.WEEKS);
        List<Line> weekLines = all.stream().filter(f -> f.week() == shown)
                .map(f -> crowded(line(f, names, results, mine), crowds.get(f.id()))).toList();
        Division division = mine.isPresent() ? career.competition().divisions().get(mine.getAsInt()) : null;
        return PageModel.view("careerFixtures", new FixturesPage(menu, shown, shown - 1, shown + 1, shown > 1,
                shown < SeasonCalendar.WEEKS, weekLines, weekLines.stream().filter(Line::mine).toList(),
                groups(weekLines, division), mine.isPresent()));
    }

    /**
     * @return the week's fixtures other than the user's club's, by competition: the user's division first and open,
     * then the cup's round, open too, then the other divisions in order, each a click away
     */
    static List<Group> groups(List<Line> week, Division own) {
        Map<String, List<Line>> by = new LinkedHashMap<>();
        String ownLabel = own == null ? null : own.label();
        if (ownLabel != null) {
            by.put(ownLabel, new ArrayList<>());
        }
        week.stream().filter(l -> !l.mine()).forEach(l -> by.computeIfAbsent(l.competition(), _ -> new ArrayList<>()).add(l));
        List<String> divisions = CountyPyramid.PYRAMID.divisions().stream().map(Division::label).toList();
        return by.entrySet().stream().filter(e -> !e.getValue().isEmpty())
                .sorted(Comparator.comparingInt((Map.Entry<String, List<Line>> e) -> e.getKey().equals(ownLabel) ? 0
                        : divisions.contains(e.getKey()) ? 2 : 1)
                        .thenComparingInt(e -> divisions.indexOf(e.getKey())))
                .map(e -> new Group(e.getKey(), List.copyOf(e.getValue()),
                        e.getKey().equals(ownLabel) || !divisions.contains(e.getKey())))
                .toList();
    }

    private static OwnLine own(Career career, Fixture fixture, Line line) {
        int club = career.userClub().orElseThrow();
        boolean askable = career.sport().structure().hosts(fixture, club) && !line.played()
                && fixture.week() >= career.week() && career.own().stream().noneMatch(o -> o.fixtureId() == fixture.id());
        TimeOfYear time = TimeOfYear.ofWeek(fixture.week());
        if (!askable) {
            return new OwnLine(line, time.label(), false, List.of());
        }
        PitchType standing = career.extension(Groundstaff.EXTENSION).requests().standing(club, fixture.format());
        PitchType single = career.extension(Groundstaff.EXTENSION).requests().single().get(fixture.id());
        String none = standing == null ? "As it comes" : "As you usually ask (" + CareerStadiumController.pitch(standing)
                .toLowerCase(Locale.UK) + ")";
        return new OwnLine(line, time.label(), true, CareerStadiumController.choices(single, none, time));
    }

    @PostMapping("/career/fixtures/pitch")
    public ModelAndView askFor(@RequestParam("fixtureId") long fixtureId, @RequestParam("type") String type,
                               HttpServletRequest request, HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        PitchType asked = CareerStadiumController.pitchType(type);
        CareerMoney.change(() -> groundstaff.askFor(clientId, fixtureId, asked));
        return new ModelAndView(CareerNotices.Done.PITCH_ASKED.redirect("/career/fixtures?club=mine"));
    }

    static Line line(Fixture fixture, Clubs names, Map<Long, FixtureResult> results, OptionalInt mine) {
        FixtureResult result = results.get(fixture.id());
        String competition = fixture.isCup()
                ? org.merrihurst.subtletungsten.league.cricket.CupRound.of(fixture.cupRound()).label()
                : fixture.division().label();
        return new Line(fixture.id(), fixture.week(), competition, fixture.format().name().replace('_', ' ').toLowerCase(),
                names.club(Sides.home(fixture)).name(), names.club(Sides.away(fixture)).name(),
                mine.isPresent() && fixture.involves(mine.getAsInt()), result != null,
                result == null ? "" : FixtureScores.of(fixture, result) + ". " + result.summary(),
                derby(names.rivalry(Sides.home(fixture), Sides.away(fixture))),
                ClubPages.href(names, Sides.home(fixture)), ClubPages.href(names, Sides.away(fixture)),
                DayNightRounds.badge(names.career(), fixture));
    }

    /**
     * @return the rivalry in words if a fixture between clubs this strongly rivals is a derby, otherwise {@code null}
     */
    static String derby(int rivalry) {
        return Rivalries.derby(rivalry) ? "Derby: " + Rivalries.describe(rivalry).toLowerCase(Locale.UK) : null;
    }

    /**
     * The line with the crowd at the ground added to its result, if the fixture has one, and each day's of a
     * multi-day match.
     */
    static Line crowded(Line line, Commerce.Crowd crowd) {
        if (crowd == null || !line.played()) {
            return line;
        }
        String said = crowd.days().isEmpty()
                ? " Crowd " + count(crowd.crowd()) + " (" + crowd.percentFull() + "% full)."
                : " Crowds " + crowd.days().stream().map(CareerFixturesController::count)
                        .collect(Collectors.joining(", ")) + " (" + crowd.percentFull() + "% full on average).";
        return new Line(line.id(), line.week(), line.competition(), line.format(), line.home(), line.away(),
                line.mine(), true, line.result() + said, line.derby(), line.homeHref(), line.awayHref(),
                line.dayNight());
    }

    private static String count(int crowd) {
        return String.format(Locale.UK, "%,d", crowd);
    }
}
