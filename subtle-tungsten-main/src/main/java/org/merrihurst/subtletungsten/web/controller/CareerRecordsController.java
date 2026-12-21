package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.league.cricket.records.Records;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.career.Career;
import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.service.CareerService;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.WomensSeason;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.records.ClubLeaders;
import org.merrihurst.subtletungsten.league.cricket.records.Bests;
import org.merrihurst.subtletungsten.league.cricket.records.RecordBook;
import org.merrihurst.subtletungsten.league.cricket.records.RecordKind;
import org.merrihurst.subtletungsten.league.cricket.CricketLine;
import org.merrihurst.career.world.ClubIds;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Division;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.function.ToIntFunction;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * The record book: the best anyone has done in the career, each ground's highest chase, and a side's all-time run
 * scorers and wicket takers.
 */
@Controller
public class CareerRecordsController {

    static final int LEADERS = 10;

    private final ClientSession clientSession;
    private final CareerService careers;
    private final ClubRepository clubs;

    public CareerRecordsController(ClientSession clientSession, CareerService careers, ClubRepository clubs) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.clubs = clubs;
    }

    /**
     * @param what    the record's name
     * @param figure  e.g. {@code 7 for 23}, empty if it hasn't been set
     * @param who     who did it, or the side, for a team's record
     * @param details for whom, against whom and when
     */
    public record Row(String what, String figure, String who, String details) {
    }

    /**
     * @param figures how many runs or wickets
     */
    public record Leader(int place, String name, int matches, int figures) {
    }

    /**
     * A side whose leaders can be shown.
     */
    public record Side(int id, String name, boolean selected) {
    }

    /**
     * One of a fixture's records, for each side against the other.
     *
     * @param ours   the chosen side's, e.g. {@code 101* by A Batter, 2031}, or a dash if it has none
     * @param theirs the opponent's
     */
    public record FixtureRow(String what, String ours, String theirs) {
    }

    /**
     * A competition whose records can be shown, by the name the lists keep it under.
     */
    public record Competition(String key, String label, boolean selected) {
    }

    record RecordsPage(CareerPages.Menu menu, List<CareerStatsController.Choice> categories, boolean tabbed,
                       List<CareerStatsController.Choice> formats, String category, String format, List<Row> bests,
                       List<Row> partnerships, List<Row> chases, boolean anyChases, List<Side> sides, String side,
                       int sideId, List<Leader> runs, List<Leader> wickets, boolean anyLeaders,
                       List<BestsViews.Board> seasonBests, List<BestsViews.Board> clubBests, List<Side> opponents,
                       String opponent, List<FixtureRow> fixture, List<Competition> competitions,
                       String competition, String competitionKey, List<BestsViews.Board> competitionBests) {
    }

    /** What a fixture's records are, in the order they're shown. */
    private static final List<Bests.Kind> FIXTURE_KINDS = List.of(Bests.Kind.TOTAL, Bests.Kind.SCORE,
            Bests.Kind.FIGURES);

    @GetMapping("/career/records")
    public ModelAndView records(@RequestParam(name = "category", required = false) String category,
                                @RequestParam(name = "format", required = false) String format,
                                @RequestParam(name = "club", required = false) Integer club,
                                @RequestParam(name = "opponent", required = false) Integer opponent,
                                @RequestParam(name = "competition", required = false) String competition,
                                HttpServletRequest request, HttpServletResponse response) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        if (visit.career().isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        return PageModel.view("careerRecords", page(visit.career().get(), clubs, category, format, club, opponent,
                competition));
    }

    static RecordsPage page(Career career, ClubRepository repository, String asked, String askedFormat, Integer club) {
        return page(career, repository, asked, askedFormat, club, null, null);
    }

    static RecordsPage page(Career career, ClubRepository repository, String asked, String askedFormat, Integer club,
                            Integer askedOpponent, String askedCompetition) {
        Category category = CareerCupController.category(career, asked);
        CompetitionFormat format = format(askedFormat);
        // The women's sides are named and ranked through the women's view
        Clubs names = new Clubs(repository, category == Category.WOMEN ? WomensSeason.view(career) : career);
        RecordBook book = career.extension(RecordBook.EXTENSION);

        List<Row> bests = List.of(
                row("Highest score", book.find(RecordKind.HIGHEST_SCORE, category, format, 0, 0).orElse(null), names),
                row("Best figures", book.find(RecordKind.BEST_FIGURES, category, format, 0, 0).orElse(null), names),
                row("Highest total", book.find(RecordKind.HIGHEST_TOTAL, category, format, 0, 0).orElse(null),
                        names));
        List<Row> partnerships = IntStream.rangeClosed(1, 10)
                .mapToObj(w -> row(Records.ordinal(w) + " wicket",
                        book.find(RecordKind.PARTNERSHIP, category, format, 0, w).orElse(null), names))
                .toList();
        List<Row> chases = book.marks().stream()
                .filter(m -> m.kind() == RecordKind.HIGHEST_CHASE && m.category() == category && m.format() == format)
                .sorted(Comparator.comparingInt(RecordBook.Mark::value).reversed()
                        .thenComparingInt(RecordBook.Mark::ground))
                .map(m -> row(names.ground(m.ground()).name(), m, names))
                .toList();

        Map<Integer, Division> divisions = category == Category.WOMEN ? career.women().divisions()
                : career.competition().divisions();
        int chosen = chosen(career, category, divisions, club);
        List<Side> sides = divisions.keySet().stream()
                .map(id -> new Side(id, names.club(id).name(), id == chosen))
                .sorted(Comparator.comparing(Side::name))
                .toList();
        Map<Integer, String> players = Records.names(career);
        List<Leader> runs = leaders(career, players, chosen, format, CricketLine::runs);
        List<Leader> wickets = leaders(career, players, chosen, format, CricketLine::wickets);

        Bests lists = career.extension(Bests.EXTENSION);
        OptionalInt mine = career.userClub();
        List<BestsViews.Board> season = Stream.of(Bests.Kind.SCORE, Bests.Kind.FIGURES, Bests.Kind.PARTNERSHIP)
                .map(k -> BestsViews.board(k, lists.top(Bests.Key.season(category, format, k)), players, names,
                        mine, false))
                .toList();
        List<BestsViews.Board> clubBests = kinds(format).stream()
                .map(k -> BestsViews.board(k, lists.top(Bests.Key.club(chosen, category, format, k)), players,
                        names, mine, true))
                .toList();

        int against = opponent(sides, chosen, askedOpponent);
        List<Side> opponents = sides.stream().filter(s -> s.id() != chosen)
                .map(s -> new Side(s.id(), s.name(), s.id() == against)).toList();
        List<FixtureRow> fixture = against == 0 ? List.of() : FIXTURE_KINDS.stream()
                .map(k -> fixtureRow(k, lists.top(Bests.Key.fixture(chosen, against, category, format, k)),
                        lists.top(Bests.Key.fixture(against, chosen, category, format, k)), players))
                .toList();

        List<Competition> competitions = competitions(career, category, divisions, chosen, askedCompetition);
        String competition = competitions.stream().filter(Competition::selected).findFirst()
                .orElse(competitions.getFirst()).key();
        List<BestsViews.Board> competitionBests = kinds(format).stream()
                .map(k -> BestsViews.board(k, lists.top(Bests.Key.competition(competition, category, format, k)),
                        players, names, mine, false))
                .toList();

        List<CareerStatsController.Choice> formats = CricketFormats.ALL.stream()
                .map(f -> new CareerStatsController.Choice("/career/records?category=" + category + "&format=" + f
                        + "&club=" + chosen + (against == 0 ? "" : "&opponent=" + against)
                        + "&competition=" + competition, SquadController.format(f), f == format))
                .toList();
        List<CareerStatsController.Choice> tabs = CareerCupController.tabs(career, "/career/records", category);
        return new RecordsPage(CareerPages.menu(CareerPages.Page.RECORDS, career), tabs, !tabs.isEmpty(), formats,
                category.name(), format.name(), bests, partnerships, chases, !chases.isEmpty(), sides,
                names.club(chosen).name(), chosen, runs, wickets, !runs.isEmpty() || !wickets.isEmpty(), season,
                clubBests, opponents, against == 0 ? "" : names.club(against).name(), fixture, competitions,
                competitions.stream().filter(c -> c.key().equals(competition)).findFirst().orElseThrow().label(),
                competition, competitionBests);
    }

    /**
     * @return the kinds of list a side or competition keeps in the format: match figures only where a match has two
     * innings a side
     */
    private static List<Bests.Kind> kinds(CompetitionFormat format) {
        return Stream.of(Bests.Kind.values())
                .filter(k -> k != Bests.Kind.MATCH_FIGURES || format.equals(CricketFormats.FOUR_DAY)).toList();
    }

    /**
     * @return the side asked for to show the chosen side's record against, or else the first other, or 0 if there's
     * no other
     */
    private static int opponent(List<Side> sides, int chosen, Integer asked) {
        if (asked != null && asked != chosen && sides.stream().anyMatch(s -> s.id() == asked)) {
            return asked;
        }
        return sides.stream().mapToInt(Side::id).filter(id -> id != chosen).findFirst().orElse(0);
    }

    private static FixtureRow fixtureRow(Bests.Kind kind, List<Bests.Performance> ours,
                                         List<Bests.Performance> theirs, Map<Integer, String> players) {
        String what = switch (kind) {
            case TOTAL -> "Highest total";
            case SCORE -> "Highest score";
            default -> "Best figures";
        };
        return new FixtureRow(what, shown(kind, ours, players), shown(kind, theirs, players));
    }

    private static String shown(Bests.Kind kind, List<Bests.Performance> top, Map<Integer, String> players) {
        if (top.isEmpty()) {
            return "–";
        }
        Bests.Performance best = top.getFirst();
        String who = String.join(" and ", best.by().stream()
                .map(id -> players.getOrDefault(id, "A former player")).toList());
        return BestsViews.figure(kind, best.value(), best.against()) + (who.isEmpty() ? "" : " by " + who) + ", "
                + best.season();
    }

    /**
     * @return the game's divisions, from the top, then its cup, with the one asked for chosen, or else the chosen
     * side's division
     */
    private static List<Competition> competitions(Career career, Category category, Map<Integer, Division> divisions,
                                                  int side, String asked) {
        List<Division> ranked = divisions.values().stream().distinct().sorted().toList();
        List<String> keys = new ArrayList<>(ranked.stream().map(Division::name).toList());
        keys.add(Bests.CUP);
        String chosen = asked != null && keys.contains(asked) ? asked : divisions.get(side).name();
        List<Competition> competitions = new ArrayList<>();
        ranked.forEach(d -> competitions.add(new Competition(d.name(), d.label(), d.name().equals(chosen))));
        competitions.add(new Competition(Bests.CUP, career.sport().structure().cupName(category),
                Bests.CUP.equals(chosen)));
        return competitions;
    }

    /**
     * @return the side asked for, or else the user's club's side of this game, or else the first
     */
    private static int chosen(Career career, Category category, Map<Integer, Division> divisions, Integer asked) {
        if (asked != null && divisions.containsKey(asked)) {
            return asked;
        }
        OptionalInt business = career.userBusiness();
        if (business.isPresent()) {
            int side = ClubIds.sideOf(business.getAsInt(), category);
            if (divisions.containsKey(side)) {
                return side;
            }
        }
        return divisions.keySet().stream().mapToInt(Integer::intValue).min().orElseThrow();
    }

    private static List<Leader> leaders(Career career, Map<Integer, String> players, int side,
                                        CompetitionFormat format, ToIntFunction<CricketLine> figure) {
        List<ClubLeaders.Leader> found = ClubLeaders.of(career.squads().records(), side, format, figure, LEADERS);
        List<Leader> leaders = new ArrayList<>();
        for (ClubLeaders.Leader l : found) {
            leaders.add(new Leader(leaders.size() + 1, players.getOrDefault(l.playerId(), "A former player"),
                    l.line().matches(), figure.applyAsInt(l.line())));
        }
        return leaders;
    }

    private static Row row(String what, RecordBook.Mark mark, Clubs names) {
        if (mark == null) {
            return new Row(what, "", "", "");
        }
        String figure = switch (mark.kind()) {
            case BEST_FIGURES -> mark.value() + " for " + mark.against();
            case HIGHEST_SCORE, PARTNERSHIP -> mark.value() + (mark.against() == 1 ? "*" : "");
            case HIGHEST_TOTAL, HIGHEST_CHASE -> mark.value() + (mark.against() < 10 ? " for " + mark.against() : "");
        };
        // A record from before the book was started may not say whose it was or against whom
        String side = mark.clubId() == 0 ? "" : names.club(mark.clubId()).name();
        String who = mark.holders().isEmpty() ? side
                : String.join(" and ", mark.holders().stream().map(RecordBook.Holder::name).toList());
        String details = (mark.holders().isEmpty() || side.isEmpty() ? "" : "for " + side + " ")
                + (mark.opponentId() == 0 ? "" : "v " + names.club(mark.opponentId()).name() + ", ")
                + mark.season();
        return new Row(what, figure, who, details);
    }

    private static CompetitionFormat format(String asked) {
        if (asked == null) {
            return CricketFormats.FOUR_DAY;
        }
        try {
            return CricketFormats.named(asked);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No format " + asked);
        }
    }
}
