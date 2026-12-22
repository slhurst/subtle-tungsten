package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.career.Career;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.Tables;
import org.merrihurst.career.WomensSeason;
import org.merrihurst.career.competition.LeagueTable;
import org.merrihurst.career.competition.Standing;
import org.merrihurst.career.finance.Cash;
import org.merrihurst.career.finance.PrizeMoney;
import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.sport.StatBook;
import org.merrihurst.career.versus.Outcome;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.career.world.ClubIds;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.PointsSystem;
import org.merrihurst.subtletungsten.league.cricket.rules.RuleChange;
import org.merrihurst.subtletungsten.league.cricket.rules.Rulebook;
import org.merrihurst.subtletungsten.league.cricket.rules.SeasonRules;
import org.merrihurst.subtletungsten.league.cricket.PromotionRelegation;
import org.merrihurst.subtletungsten.league.cricket.SeasonDays;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.merrihurst.subtletungsten.service.CareerService;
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
     * @param cells     the club's entries in the sport's own columns ({@link TablesPage#columns()})
     */
    public record Row(int position, int clubId, String club, boolean mine, int played, int won, int lost, int tied,
                      int drawn, int noResult, List<StatBook.Cell> cells, int points, boolean deduction, int deducted,
                      String zone, List<FormView> form, String link) {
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
     * A table to choose of the division's: the whole one, or one format's.
     *
     * @param link the page with it
     */
    public record FormatChoice(String label, String link, boolean selected) {
    }

    /**
     * What a finishing position is paid at the season's end.
     */
    public record Prize(int position, String amount) {
    }

    /**
     * A division's table.
     *
     * @param categories a tab for each game, men's and women's, or none while there's only the one
     * @param tabbed     whether there are tabs
     * @param paid       whether the division's clubs are paid prize money, which the women's aren't yet
     * @param chart      the user's club's place week by week, on its own division's table once it has played
     * @param promotionPrize what going up is worth on top, or null for the top division
     * @param columns    the sport's own columns, between the results every sport has and the points
     * @param tieBreaks  how clubs level on points are separated, a sentence
     * @param formats    a choice of the whole table or one format's, or none in a division played in one format
     * @param byFormat   whether there's that choice
     * @param format     the label of the format whose table is shown, or null for the whole table
     * @param formatQuery what keeps the format when another division is chosen, or blank for the whole table
     * @param formatPrize what topping a format's table is worth, or null where nobody is paid for it
     * @param rules      the League's rules for the season, in sentences
     * @param ruleChanges the changes the League has made to them, the latest first
     */
    record TablesPage(CareerPages.Menu menu, String title, List<Row> rows, List<StatBook.Column> columns,
                      String tieBreaks, List<Choice> categories,
                      List<Choice> divisions, List<Scoring> scoring, List<Prize> prizes, String promotionPrize,
                      boolean tabbed, boolean paid, PositionChart chart, List<FormatChoice> formats, boolean byFormat,
                      String format, String formatQuery, String formatPrize, List<String> rules,
                      List<RuleChangeView> ruleChanges) {
    }

    /**
     * A change the League made to its rules, as the tables page lists it.
     *
     * @param current whether it came in this season
     */
    public record RuleChangeView(int season, String change, boolean current) {
    }

    @GetMapping("/career/tables")
    public ModelAndView tables(@RequestParam(name = "division", required = false) String division,
                               @RequestParam(name = "format", required = false) String formatName,
                               HttpServletRequest request, HttpServletResponse response) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        if (visit.career().isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        Career whole = visit.career().get();
        OptionalInt mine = whole.userClub();
        Division shown = division(whole, division);
        boolean women = shown.category() == Category.WOMEN;
        if (women && !whole.women().founded()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "The career has no women's sides yet");
        }
        // The women's tables are their game's, seen as a career of its own
        Career career = women ? WomensSeason.view(whole) : whole;
        Clubs names = new Clubs(clubs, career);
        List<CompetitionFormat> played = Tables.formats(career, shown);
        CompetitionFormat format = format(formatName, career.sport().formats(), played);
        LeagueTable table = format == null ? Tables.of(career, shown) : Tables.of(career, shown, format);
        Map<Integer, List<FormView>> form = form(career, shown, format);
        int clubs = table.standings().size();
        // A format's table moves nobody, so it marks no places
        List<Row> rows = table.standings().stream().map(s -> row(s, names, mine,
                format == null ? zone(s.position(), clubs, shown) : null, form.getOrDefault(s.clubId(), List.of())))
                .toList();
        // Only the user's own division has their line, and only on its whole table
        PositionChart chart = null;
        if (format == null && mine.isPresent() && career.competition().divisions().get(mine.getAsInt()) == shown) {
            List<Tables.WeekPosition> places = Tables.byWeek(career, shown, mine.getAsInt());
            if (!places.isEmpty()) {
                chart = PositionChart.of(names.club(mine.getAsInt()).name(), places, clubs);
            }
        }
        // A tab for each game, once there's more than one; each opens on its top division
        List<Choice> categories = !whole.women().founded() ? List.of() : Arrays.stream(Category.values())
                .map(c -> CountyPyramid.PYRAMID.of(c).getFirst())
                .map(d -> new Choice(d.name(), d.category() == Category.MEN ? "Men's" : "Women's",
                        d.category() == shown.category())).toList();
        SeasonRules rules = SeasonRules.of(career);
        // The women's sides aren't paid prize money until the women's money is kept
        return PageModel.view("careerTables", new TablesPage(CareerPages.menu(CareerPages.Page.TABLES, whole),
                shown.label(), rows, career.sport().table().columns(), career.sport().table().tieBreaks(),
                categories, CountyPyramid.PYRAMID.of(shown.category()).stream()
                .map(d -> new Choice(d.name(), d.label(), d == shown)).toList(), scoring(rules.points(PointsSystem.STANDARD)),
                women ? List.of() : prizes(shown, rows.size()),
                women || PrizeMoney.promotion(shown) == 0 ? null : PrizeMoney.pounds(PrizeMoney.promotion(shown)),
                !categories.isEmpty(), !women, chart, formatChoices(shown, played, format), !played.isEmpty(),
                format == null ? null : format.traits().label(), format == null ? "" : "&format=" + format.name(),
                played.isEmpty() ? null : PrizeMoney.pounds(PrizeMoney.formatWinner(shown)),
                rules.describe(), ruleChanges(career)));
    }

    static List<RuleChangeView> ruleChanges(Career career) {
        return career.extension(Rulebook.EXTENSION).madeBy(career.season()).stream()
                .map(c -> new RuleChangeView(c.season(), sentence(c), c.season() == career.season())).toList();
    }

    private static String sentence(RuleChange change) {
        return SeasonRules.capitalised(change.describe()) + ".";
    }

    /**
     * @param played the formats with a table of their own in the division shown
     * @return the format asked for, or null for the whole table, which is also what a division without that format's
     * table shows, since the format is kept when another division is chosen
     */
    static CompetitionFormat format(String asked, List<CompetitionFormat> sports, List<CompetitionFormat> played) {
        if (asked == null) {
            return null;
        }
        CompetitionFormat format = sports.stream().filter(f -> f.name().equals(asked)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "No format " + asked));
        return played.contains(format) ? format : null;
    }

    static List<FormatChoice> formatChoices(Division division, List<CompetitionFormat> played,
                                            CompetitionFormat shown) {
        if (played.isEmpty()) {
            return List.of();
        }
        String base = "/career/tables?division=" + division.name();
        List<FormatChoice> choices = new ArrayList<>();
        choices.add(new FormatChoice("All formats", base, shown == null));
        played.forEach(f -> choices.add(new FormatChoice(f.traits().label(), base + "&format=" + f.name(),
                f.equals(shown))));
        return choices;
    }

    static List<Prize> prizes(Division division, int clubs) {
        return IntStream.rangeClosed(1, clubs).mapToObj(position -> new Prize(position, PrizeMoney.pounds(
                PrizeMoney.season(division, position, clubs, false).stream().mapToLong(Cash::amount).sum())))
                .toList();
    }

    static List<Scoring> scoring(PointsSystem points) {
        return CricketFormats.ALL.stream().map(format -> {
            PointsSystem.FormatPoints worth = points.of(format);
            return new Scoring(SquadController.format(format), worth.win(), worth.tie(),
                    format.canBeDrawn(), worth.draw(), worth.washedOut());
        }).toList();
    }

    private static Division division(Career career, String asked) {
        if (asked == null) {
            OptionalInt mine = career.userClub();
            // The user's own division, in their side's game
            return mine.isPresent() ? WomensSeason.forUser(career).competition().divisions().get(mine.getAsInt())
                    : CountyPyramid.ONE;
        }
        try {
            return CountyPyramid.PYRAMID.named(asked);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No division " + asked);
        }
    }

    static Row row(Standing s, Clubs names, OptionalInt mine, String zone, List<FormView> form) {
        return new Row(s.position(), s.clubId(), names.club(s.clubId()).name(),
                mine.isPresent() && mine.getAsInt() == s.clubId(), s.played(), s.won(), s.lost(), s.tied(), s.drawn(),
                s.noResult(), s.detail().cells(), s.points(), s.deducted() != 0, s.deducted(), zone, form,
                link(s.clubId()));
    }

    /**
     * @return the page of the side's club, or {@code null} for a town club's women's side, as the clubs pages are of
     * the men's pyramid's clubs
     */
    static String link(int sideId) {
        int club = ClubIds.clubOf(sideId);
        return club > ClubIds.LAST_CITY && club < ClubIds.FIRST_AMATEUR ? null : "/career/clubs/" + club;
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
        return form(career, division, null);
    }

    /**
     * @param format the format whose results alone count, or null for all of them
     */
    static Map<Integer, List<FormView>> form(Career career, Division division, CompetitionFormat format) {
        Map<Long, FixtureResult> results = new HashMap<>();
        career.competition().results().forEach(r -> results.put(r.fixtureId(), r));
        Map<Integer, List<FormView>> form = new HashMap<>();
        career.competition().fixtures().stream()
                .filter(f -> !f.isCup() && f.division() == division && results.containsKey(f.id()))
                .filter(f -> format == null || format.equals(f.format()))
                .sorted(Comparator.comparingInt(SeasonDays::start).thenComparingLong(Fixture::id))
                .forEach(f -> {
                    FixtureResult result = results.get(f.id());
                    Outcome outcome = Outcome.of(f, result);
                    form.computeIfAbsent(Sides.home(f), _ -> new ArrayList<>()).add(form(outcome, true));
                    form.computeIfAbsent(Sides.away(f), _ -> new ArrayList<>()).add(form(outcome, false));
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
