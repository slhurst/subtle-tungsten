package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.CareerService;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.commerce.Commerce;
import org.merrihurst.subtletungsten.league.competition.SeasonCalendar;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;

/**
 * Fixtures and results: the user's own for the season, and every fixture of a week.
 */
@Controller
public class CareerFixturesController {

    private final ClientSession clientSession;
    private final CareerService careers;
    private final ClubRepository clubs;

    public CareerFixturesController(ClientSession clientSession, CareerService careers, ClubRepository clubs) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.clubs = clubs;
    }

    /**
     * A fixture, and its result if it has one.
     */
    public record Line(int week, String competition, String format, String home, String away, boolean mine,
                       boolean played, String result) {
    }

    /**
     * A week's fixtures, with the way to the weeks either side, and the user's own for the season.
     */
    record FixturesPage(CareerPages.Menu menu, int shownWeek, int previousWeek, int nextWeek, boolean hasPrevious,
                boolean hasNext, List<Line> weekLines, List<Line> ownLines, boolean anyOwn) {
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
        List<Line> own = mine.isEmpty() ? List.of() : all.stream().filter(f -> f.involves(mine.getAsInt()))
                .map(f -> crowded(line(f, names, results, mine), crowds.get(f.id()))).toList();
        return PageModel.view("careerFixtures", new FixturesPage(CareerPages.menu(CareerPages.Page.FIXTURES, career), shown,
                shown - 1, shown + 1, shown > 1, shown < SeasonCalendar.WEEKS, weekLines, own, !own.isEmpty()));
    }

    static Line line(Fixture fixture, Clubs names, Map<Long, FixtureResult> results, OptionalInt mine) {
        FixtureResult result = results.get(fixture.id());
        String competition = fixture.isCup()
                ? org.merrihurst.subtletungsten.league.competition.CupRound.of(fixture.cupRound()).label()
                : fixture.division().label();
        return new Line(fixture.week(), competition, fixture.format().name().replace('_', ' ').toLowerCase(),
                names.club(fixture.homeClubId()).name(), names.club(fixture.awayClubId()).name(),
                mine.isPresent() && fixture.involves(mine.getAsInt()), result != null,
                result == null ? "" : score(result));
    }

    /**
     * The line with the crowd at the ground added to its result, if the fixture has one.
     */
    static Line crowded(Line line, Commerce.Crowd crowd) {
        if (crowd == null || !line.played()) {
            return line;
        }
        return new Line(line.week(), line.competition(), line.format(), line.home(), line.away(), line.mine(), true,
                line.result() + " Crowd " + String.format(Locale.UK, "%,d", crowd.crowd()) + " ("
                        + crowd.percentFull() + "% full).");
    }

    private static String score(FixtureResult result) {
        return result.home().runs() + "/" + result.home().wickets() + " v " + result.away().runs() + "/"
                + result.away().wickets() + ". " + result.summary();
    }
}
