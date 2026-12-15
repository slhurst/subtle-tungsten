package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.league.competition.Rivalries;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.CareerService;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.commerce.Commerce;
import org.merrihurst.subtletungsten.league.commerce.GroundstaffService;
import org.merrihurst.subtletungsten.league.competition.SeasonCalendar;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Fixtures and results: the user's own for the season, and every fixture of a week.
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
     */
    public record OwnLine(Line line, boolean askable, List<CareerStadiumController.ChoiceView> choices) {
    }

    /**
     * A fixture, and its result if it has one.
     *
     * @param id    the fixture's, which leads to its scorecard once it's played
     * @param derby the clubs' rivalry in words if the fixture is a derby, otherwise {@code null}
     */
    public record Line(long id, int week, String competition, String format, String home, String away, boolean mine,
                       boolean played, String result, String derby) {

        /**
         * A fixture that isn't a derby.
         */
        public Line(long id, int week, String competition, String format, String home, String away, boolean mine,
                    boolean played, String result) {
            this(id, week, competition, format, home, away, mine, played, result, null);
        }
    }

    /**
     * A week's fixtures, with the way to the weeks either side, and the user's own for the season.
     */
    record FixturesPage(CareerPages.Menu menu, int shownWeek, int previousWeek, int nextWeek, boolean hasPrevious,
                boolean hasNext, List<Line> weekLines, List<OwnLine> ownLines, boolean anyOwn,
                boolean othersPending) {
    }

    @GetMapping("/career/fixtures")
    public ModelAndView fixtures(@RequestParam(name = "week", required = false) Integer week,
                                 HttpServletRequest request, HttpServletResponse response) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        if (visit.career().isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        Career career = visit.career().get();
        Clubs names = new Clubs(clubs, career);
        OptionalInt mine = career.userClub();
        Map<Long, FixtureResult> results = new HashMap<>();
        career.competition().results().forEach(r -> results.put(r.fixtureId(), r));
        int shown = Math.clamp(week != null ? week : Math.max(1, career.week()), 1, SeasonCalendar.WEEKS);
        List<Fixture> all = career.competition().fixtures().stream()
                .sorted(Comparator.comparingInt(Fixture::week).thenComparingLong(Fixture::id)).toList();
        Map<Long, Commerce.Crowd> crowds = career.money().commerce().crowds();
        List<Line> weekLines = all.stream().filter(f -> f.week() == shown)
                .map(f -> crowded(line(f, names, results, mine), crowds.get(f.id()))).toList();
        List<OwnLine> own = mine.isEmpty() ? List.of() : all.stream().filter(f -> f.involves(mine.getAsInt()))
                .map(f -> own(career, f, crowded(line(f, names, results, mine), crowds.get(f.id())))).toList();
        return PageModel.view("careerFixtures", new FixturesPage(CareerPages.menu(CareerPages.Page.FIXTURES, career), shown,
                shown - 1, shown + 1, shown > 1, shown < SeasonCalendar.WEEKS, weekLines, own, !own.isEmpty(),
                visit.othersPending()));
    }

    private static OwnLine own(Career career, Fixture fixture, Line line) {
        int club = career.userClub().orElseThrow();
        boolean askable = fixture.homeClubId() == club && Clubs.groundOwner(fixture) == club && !line.played()
                && fixture.week() >= career.week() && career.own().stream().noneMatch(o -> o.fixtureId() == fixture.id());
        if (!askable) {
            return new OwnLine(line, false, List.of());
        }
        PitchType standing = career.groundstaff().requests().standing(club, fixture.format());
        PitchType single = career.groundstaff().requests().single().get(fixture.id());
        String none = standing == null ? "As it comes" : "As you usually ask (" + CareerStadiumController.pitch(standing)
                .toLowerCase(Locale.UK) + ")";
        return new OwnLine(line, true, CareerStadiumController.choices(single, none));
    }

    @PostMapping("/career/fixtures/pitch")
    public ModelAndView askFor(@RequestParam("fixtureId") long fixtureId, @RequestParam("type") String type,
                               HttpServletRequest request, HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        PitchType asked = CareerStadiumController.pitchType(type);
        CareerMoney.change(() -> groundstaff.askFor(clientId, fixtureId, asked));
        return new ModelAndView("redirect:/career/fixtures");
    }

    static Line line(Fixture fixture, Clubs names, Map<Long, FixtureResult> results, OptionalInt mine) {
        FixtureResult result = results.get(fixture.id());
        String competition = fixture.isCup()
                ? org.merrihurst.subtletungsten.league.competition.CupRound.of(fixture.cupRound()).label()
                : fixture.division().label();
        return new Line(fixture.id(), fixture.week(), competition, fixture.format().name().replace('_', ' ').toLowerCase(),
                names.club(fixture.homeClubId()).name(), names.club(fixture.awayClubId()).name(),
                mine.isPresent() && fixture.involves(mine.getAsInt()), result != null,
                result == null ? "" : FixtureScores.of(fixture, result) + ". " + result.summary(),
                derby(names.rivalry(fixture.homeClubId(), fixture.awayClubId())));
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
                line.mine(), true, line.result() + said, line.derby());
    }

    private static String count(int crowd) {
        return String.format(Locale.UK, "%,d", crowd);
    }
}
