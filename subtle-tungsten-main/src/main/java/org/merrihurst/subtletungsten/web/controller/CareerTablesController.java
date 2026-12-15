package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.CareerService;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.Tables;
import org.merrihurst.subtletungsten.league.competition.LeagueTable;
import org.merrihurst.subtletungsten.league.competition.PointsSystem;
import org.merrihurst.subtletungsten.league.competition.PromotionRelegation;
import org.merrihurst.subtletungsten.league.competition.Standing;
import org.merrihurst.subtletungsten.league.finance.Cash;
import org.merrihurst.subtletungsten.league.finance.PrizeMoney;
import org.merrihurst.subtletungsten.league.squad.SeasonDays;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.Outcome;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.stream.IntStream;

/**
 * The season's tables, a division at a time.
 */
@Controller
public class CareerTablesController {

    private final ClientSession clientSession;
    private final CareerService careers;
    private final ClubRepository clubs;

    /**
     * How many of a club's latest results its form shows.
     */
    static final int FORM = 5;

    public CareerTablesController(ClientSession clientSession, CareerService careers, ClubRepository clubs) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.clubs = clubs;
    }

    /**
     * A row of a table.
     *
     * @param deduction whether any points were taken off, since Mustache shows a section for an int even when it's 0
     * @param zone      the row's class if it's in a promotion or relegation place, or {@code null}
     * @param form      the club's last five league results, oldest first, each in a letter or two
     */
    public record Row(int position, int clubId, String club, boolean mine, int played, int won, int lost, int tied,
                      int drawn, int noResult, int fourDayWins, int points, boolean deduction, int deducted,
                      String netRunRate, String zone, List<FormView> form) {
    }

    /**
     * One result in a club's form.
     *
     * @param letter W, L, T, D or NR
     * @param style  its badge's colour: a win's, a defeat's or another's
     * @param title  what the letter stands for, for a screen reader and a hover
     */
    public record FormView(String letter, String style, String title) {
    }

    /**
     * A division to choose.
     */
    public record Choice(String name, String label, boolean selected) {
    }

    /**
     * What each result is worth in a format, from the points the tables are worked out with.
     *
     * @param draw only shown where the format can be drawn
     */
    public record Scoring(String format, int win, int tie, boolean drawable, int draw, int washedOut) {
    }

    /**
     * What a finishing position is paid at the season's end.
     */
    public record Prize(int position, String amount) {
    }

    /**
     * A division's table.
     *
     * @param promotionPrize what going up is worth on top, or null for the top division
     */
    record TablesPage(CareerPages.Menu menu, String title, List<Row> rows, List<Choice> divisions,
                      List<Scoring> scoring, List<Prize> prizes, String promotionPrize, boolean othersPending) {
    }

    @GetMapping("/career/tables")
    public ModelAndView tables(@RequestParam(name = "division", required = false) String division,
                               HttpServletRequest request, HttpServletResponse response) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        if (visit.career().isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        Career career = visit.career().get();
        OptionalInt mine = career.userClub();
        Division shown = division(career, division);
        Clubs names = new Clubs(clubs, career);
        LeagueTable table = Tables.of(career, shown);
        Map<Integer, List<FormView>> form = form(career, shown);
        int clubs = table.standings().size();
        List<Row> rows = table.standings().stream().map(s -> row(s, names, mine,
                zone(s.position(), clubs, shown), form.getOrDefault(s.clubId(), List.of()))).toList();
        return PageModel.view("careerTables", new TablesPage(CareerPages.menu(CareerPages.Page.TABLES, career),
                shown.label(), rows, Division.of(Category.MEN).stream()
                .map(d -> new Choice(d.name(), d.label(), d == shown)).toList(), scoring(Tables.POINTS),
                prizes(shown, rows.size()), PrizeMoney.promotion(shown) == 0 ? null
                : PrizeMoney.pounds(PrizeMoney.promotion(shown)), visit.othersPending()));
    }

    static List<Prize> prizes(Division division, int clubs) {
        return IntStream.rangeClosed(1, clubs).mapToObj(position -> new Prize(position, PrizeMoney.pounds(
                PrizeMoney.season(division, position, clubs, false).stream().mapToLong(Cash::amount).sum())))
                .toList();
    }

    static List<Scoring> scoring(PointsSystem points) {
        return Arrays.stream(CompetitionFormat.values()).map(format -> {
            PointsSystem.FormatPoints worth = points.of(format);
            return new Scoring(SquadController.format(format), worth.win(), worth.tie(),
                    LeagueTable.canBeDrawn(format), worth.draw(), worth.washedOut());
        }).toList();
    }

    private static Division division(Career career, String asked) {
        if (asked == null) {
            OptionalInt mine = career.userClub();
            return mine.isPresent() ? career.competition().divisions().get(mine.getAsInt()) : Division.ONE;
        }
        try {
            return Division.valueOf(asked);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No division " + asked);
        }
    }

    static Row row(Standing s, Clubs names, OptionalInt mine, String zone, List<FormView> form) {
        return new Row(s.position(), s.clubId(), names.club(s.clubId()).name(),
                mine.isPresent() && mine.getAsInt() == s.clubId(), s.played(), s.won(), s.lost(), s.tied(), s.drawn(),
                s.noResult(), s.fourDayWins(), s.points(), s.deducted() != 0, s.deducted(),
                s.netRunRate() == null ? "" : String.format("%+.2f", s.netRunRate()), zone, form);
    }

    /**
     * @return the class of a row in a promotion or relegation place, were the season to end now, or {@code null}
     */
    static String zone(int position, int clubs, Division division) {
        if (position <= PromotionRelegation.promotionPlaces(division)) {
            return "st-up";
        }
        return position > clubs - PromotionRelegation.relegationPlaces(division) ? "st-down" : null;
    }

    /**
     * @return each club's last {@value #FORM} league results in the division this season, oldest first
     */
    static Map<Integer, List<FormView>> form(Career career, Division division) {
        Map<Long, FixtureResult> results = new HashMap<>();
        career.competition().results().forEach(r -> results.put(r.fixtureId(), r));
        Map<Integer, List<FormView>> form = new HashMap<>();
        career.competition().fixtures().stream()
                .filter(f -> !f.isCup() && f.division() == division && results.containsKey(f.id()))
                .sorted(Comparator.comparingInt(SeasonDays::start).thenComparingLong(Fixture::id))
                .forEach(f -> {
                    FixtureResult result = results.get(f.id());
                    form.computeIfAbsent(f.homeClubId(), _ -> new ArrayList<>()).add(form(result.outcome(), true));
                    form.computeIfAbsent(f.awayClubId(), _ -> new ArrayList<>()).add(form(result.outcome(), false));
                });
        form.replaceAll((_, all) -> List.copyOf(all.subList(Math.max(0, all.size() - FORM), all.size())));
        return form;
    }

    private static FormView form(Outcome outcome, boolean home) {
        return switch (outcome) {
            case HOME_WIN, AWAY_WIN -> (outcome == Outcome.HOME_WIN) == home
                    ? new FormView("W", "text-bg-success", "Won") : new FormView("L", "text-bg-danger", "Lost");
            case TIE -> new FormView("T", "text-bg-secondary", "Tied");
            case DRAW -> new FormView("D", "text-bg-secondary", "Drawn");
            case NO_RESULT, ABANDONED -> new FormView("NR", "text-bg-light", "No result");
        };
    }
}
