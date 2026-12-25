package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.career.BoardReport;
import org.merrihurst.career.Career;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.WomensSeason;
import org.merrihurst.career.board.UserSeason;
import org.merrihurst.career.commerce.Labels;
import org.merrihurst.career.competition.ClubMove;
import org.merrihurst.career.competition.Rivalries;
import org.merrihurst.career.finance.ClubFinances;
import org.merrihurst.career.finance.LedgerCategory;
import org.merrihurst.career.finance.Popularity;
import org.merrihurst.career.finance.PrizeMoney;
import org.merrihurst.career.history.History;
import org.merrihurst.career.honours.Honour;
import org.merrihurst.career.honours.Titles;
import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.Ground;
import org.merrihurst.career.world.ClubIds;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.SeasonReview;
import org.merrihurst.subtletungsten.league.cricket.SeasonWriteUp;
import org.merrihurst.subtletungsten.league.cricket.records.Bests;
import org.merrihurst.subtletungsten.model.ground.CricketGround;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.merrihurst.subtletungsten.service.CareerService;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * The League's history: its honours, a review of each season, and a page for each club.
 */
@Controller
public class CareerHistoryController {

    private final ClientSession clientSession;
    private final CareerService careers;
    private final ClubRepository clubs;

    public CareerHistoryController(ClientSession clientSession, CareerService careers, ClubRepository clubs) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.clubs = clubs;
    }

    public record HonourRow(int season, List<String> champions, String cup, boolean current) {
    }

    public record TableRowView(int position, String club, int clubId, boolean mine, String played, String record,
                               String points) {
    }

    public record TableView(String division, boolean detailed, List<TableRowView> rows) {
    }

    public record AwardView(String title, String player, String club, String figure) {
    }

    /**
     * @param mine whether they played for the user's club
     */
    public record LeaderView(String player, String club, int clubId, boolean mine, int matches, int value,
                             String average) {
    }

    public record LeadersView(String competition, List<BoardView> boards) {
    }

    /**
     * One list of a competition's leaders, under the sport's heading for it.
     */
    public record BoardView(String heading, List<LeaderView> leaders) {
    }

    public record MoveView(String club, int clubId, String from, String to, String reason) {
    }

    public record ClubRow(int id, String name, String reputation, int titles, int cups) {
    }

    public record ClubGroup(String division, List<ClubRow> clubs) {
    }

    public record NamedYear(String text) {
    }

    public record RecordView(String name, String value, int season) {
    }

    public record GreatView(String name, String years, int born) {
    }

    private Optional<Career> career(HttpServletRequest request, HttpServletResponse response) {
        return CareerPages.visit(clientSession, careers, request, response).career();
    }

    // Honours

    /**
     * The honours of one game, latest season first, and the clubs that have won most.
     *
     * @param reviewed whether each season leads to its review
     */
    record HonoursPage(CareerPages.Menu menu, List<CareerStatsController.Choice> categories, boolean tabbed,
                       String cupName, boolean reviewed, List<HonourRow> seasons, boolean any,
                       List<NamedYear> mostTitles, List<NamedYear> mostCups) {
    }

    @GetMapping("/career/honours")
    public ModelAndView honours(@RequestParam(name = "category", required = false) String asked,
                                HttpServletRequest request, HttpServletResponse response) {
        Optional<Career> found = career(request, response);
        if (found.isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        Category category = CareerCupController.category(found.get(), asked);
        Career career = category == Category.WOMEN ? WomensSeason.view(found.get()) : found.get();
        List<CareerStatsController.Choice> tabs = CareerCupController.tabs(found.get(), "/career/honours", category);
        Clubs names = new Clubs(clubs, career);
        int first = career.world().history().map(History::lastSeason).orElse(0);
        List<HonourRow> rows = career.competition().honours().reversed().stream().map(h -> new HonourRow(h.season(),
                h.champions().entrySet().stream().sorted(Map.Entry.comparingByKey())
                        .map(e -> e.getKey().shortLabel() + ": " + names.club(e.getValue()).name()).toList(),
                h.cupWinner() == 0 ? "" : names.club(h.cupWinner()).name(), h.season() > first)).toList();
        // Who has won most, counting the pre-history as a club's page does
        return PageModel.view("careerHonours", new HonoursPage(CareerPages.menu(CareerPages.Page.HONOURS, found.get()),
                // The season reviews are the men's, so the women's seasons don't lead to them
                tabs, !tabs.isEmpty(), category == Category.WOMEN ? "Women's Cup" : "Challenge Cup",
                category == Category.MEN, rows, !rows.isEmpty(), leaders(Titles.leagueTitles(career), names), leaders(Titles.cups(career),
                names)));
    }

    private static List<NamedYear> leaders(Map<Integer, Integer> counts, Clubs names) {
        return counts.entrySet().stream()
                .sorted(Map.Entry.<Integer, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .limit(5).map(e -> new NamedYear(names.club(e.getKey()).name() + " (" + e.getValue() + ")")).toList();
    }

    // The review of a season

    /**
     * The review page before any season has finished.
     */
    record NoReviewPage(CareerPages.Menu menu, boolean none) {
    }

    /**
     * A season's review.
     *
     * @param previous the season before, or 0 if it's the first
     * @param next     the season after, or 0 if it's the latest
     * @param yours    how the user's club did, if the user had one that season
     * @param prizes   the prize money the user's club won that season, or null if none or its books are gone
     */
    record ReviewPage(CareerPages.Menu menu, int year, boolean latest, int previous, int next, String cupWinner,
                      List<TableView> tables, List<MoveView> moves, List<AwardView> awards,
                      List<LeadersView> leaders, List<DivisionAwardsView> divisionAwards,
                      List<RetirementView> retirements, String yours, String prizes, List<String> writeUp,
                      List<BestsViews.Group> seasonBests, List<BestsViews.Group> clubBests) {
    }

    @GetMapping("/career/review")
    public ModelAndView review(@RequestParam(name = "season", required = false) Integer season,
                               HttpServletRequest request, HttpServletResponse response) {
        Optional<Career> found = career(request, response);
        if (found.isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        Career career = found.get();
        CareerPages.Menu menu = CareerPages.menu(CareerPages.Page.REVIEW, career);
        List<Honour> honours = career.competition().honours();
        if (honours.isEmpty()) {
            return PageModel.view("careerReview", new NoReviewPage(menu, true));
        }
        int year = season == null ? honours.getLast().season() : season;
        Honour honour = honours.stream().filter(h -> h.season() == year).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No season " + year));
        Clubs names = new Clubs(clubs, career);
        SeasonReview review = SeasonReview.of(honour);
        OptionalInt mine = review == null ? OptionalInt.empty() : userClub(career, year);
        return PageModel.view("careerReview", new ReviewPage(menu, year, year == honours.getLast().season(),
                honours.stream().map(Honour::season).filter(y -> y < year).max(Integer::compare).orElse(0),
                honours.stream().map(Honour::season).filter(y -> y > year).min(Integer::compare).orElse(0),
                honour.cupWinner() == 0 ? "" : names.club(honour.cupWinner()).name(),
                tables(career, honour, year, names, mine),
                honour.moves().stream().map(m -> move(m, names)).toList(),
                review == null ? List.of() : review.awards().stream()
                        .map(a -> new AwardView(a.title(), a.player(),
                                a.clubId() == 0 ? "" : names.club(a.clubId()).name(), a.figure())).toList(),
                review == null ? List.of() : review.leaders().stream()
                        .map(l -> leaders(l, names, mine)).toList(),
                Stream.concat(Stream.of(honour), career.women().competition().honours().stream()
                                .filter(h -> h.season() == year))
                        .map(SeasonReview::of).filter(Objects::nonNull)
                        .flatMap(r -> r.divisionAwards().stream())
                        .map(a -> divisionAwards(a, names, mine)).toList(),
                review == null ? List.of() : review.retirements().stream()
                        .map(r -> retirement(r, names, mine)).toList(),
                career.management().seasons().stream().filter(s -> s.season() == year).findFirst()
                        .map(s -> yours(s, names)).orElse(null), prizes(career, year),
                SeasonWriteUp.of(honour, career.management().seasons().stream().filter(s -> s.season() == year)
                        .findFirst(), names),
                review == null ? List.of() : seasonBests(review, names, mine),
                review == null ? List.of() : clubBests(review, names, mine)));
    }

    /**
     * @return the men's game's bests of the season, a group for each format that had any
     */
    static List<BestsViews.Group> seasonBests(SeasonReview review, Clubs names, OptionalInt mine) {
        List<BestsViews.Group> groups = new ArrayList<>();
        for (CompetitionFormat format : CricketFormats.ALL) {
            List<BestsViews.Board> boards = boards(review, format, 0, names, mine);
            if (!boards.isEmpty()) {
                groups.add(new BestsViews.Group(SquadController.format(format), boards));
            }
        }
        return groups;
    }

    /**
     * @return the user's side's bests of the season, a group for each format that had any
     */
    static List<BestsViews.Group> clubBests(SeasonReview review, Clubs names, OptionalInt mine) {
        List<BestsViews.Group> groups = new ArrayList<>();
        int club = review.bests().stream().mapToInt(SeasonReview.BestList::clubId).filter(c -> c != 0)
                .findFirst().orElse(0);
        if (club == 0) {
            return groups;
        }
        for (CompetitionFormat format : CricketFormats.ALL) {
            List<BestsViews.Board> boards = boards(review, format, club, names, mine);
            if (!boards.isEmpty()) {
                groups.add(new BestsViews.Group(names.club(club).name() + ", " + SquadController.format(format),
                        boards));
            }
        }
        return groups;
    }

    private static List<BestsViews.Board> boards(SeasonReview review, CompetitionFormat format, int club,
                                                 Clubs names, OptionalInt mine) {
        List<BestsViews.Board> boards = new ArrayList<>();
        for (Bests.Kind kind : SeasonReview.SEASON_BESTS) {
            SeasonReview.BestList list = review.best(kind, format, club);
            if (list == null) {
                continue;
            }
            List<BestsViews.Row> rows = new ArrayList<>();
            for (SeasonReview.Best b : list.top()) {
                rows.add(BestsViews.row(rows.size() + 1, new BestsViews.Shown(kind, b.value(), b.against(),
                        b.wicket(), b.who(), b.clubId(), b.opponentId(), "week " + b.week(), club != 0), names,
                        mine));
            }
            boards.add(new BestsViews.Board(BestsViews.heading(kind), rows));
        }
        return boards;
    }

    record WinnerView(String title, String player, String club, boolean mine, String figure) {
    }

    /**
     * @param open whether it's shown unfolded, as the user's division's is
     */
    record DivisionAwardsView(String division, boolean open, List<WinnerView> winners) {
    }

    private static DivisionAwardsView divisionAwards(SeasonReview.DivisionAwards awards, Clubs names,
                                                     OptionalInt mine) {
        List<WinnerView> winners = new ArrayList<>();
        if (awards.player() != null) {
            winners.add(winner("Player of the Season", awards.player(), names, mine));
        }
        if (awards.young() != null) {
            winners.add(winner("Young Player of the Season", awards.young(), names, mine));
        }
        awards.team().forEach(w -> winners.add(winner("Team of the Season", w, names, mine)));
        return new DivisionAwardsView(awards.division().label(), winners.stream().anyMatch(WinnerView::mine), winners);
    }

    private static WinnerView winner(String title, SeasonReview.Winner winner, Clubs names, OptionalInt mine) {
        return new WinnerView(title, winner.name(), names.club(winner.clubId()).name(),
                mine.isPresent() && mine.getAsInt() == winner.clubId(), winner.figure());
    }

    private static String prizes(Career career, int year) {
        OptionalInt club = userClub(career, year);
        ClubFinances finances = club.isPresent() ? career.money().finances().get(ClubIds.clubOf(club.getAsInt())) : null;
        if (finances == null) {
            return null;
        }
        List<String> parts = Stream.of(LedgerCategory.MERIT, LedgerCategory.PRIZE, LedgerCategory.CUP_PRIZE)
                .filter(c -> finances.ledger().total(year, c) != 0)
                .map(c -> Labels.category(c) + " " + PrizeMoney.pounds(finances.ledger().total(year, c)))
                .toList();
        return parts.isEmpty() ? null : String.join(", ", parts);
    }

    /**
     * @param club    {@code null} for a free agent
     * @param figures what they did in this career, in the sport's words
     */
    record RetirementView(String player, int age, String club, boolean mine, String figures) {
    }

    private static RetirementView retirement(SeasonReview.Retirement r, Clubs names, OptionalInt mine) {
        return new RetirementView(r.player(), r.age(), r.clubId() == 0 ? null : names.club(r.clubId()).name(),
                mine.isPresent() && mine.getAsInt() == r.clubId(), r.figures());
    }

    static LeadersView leaders(SeasonReview.Leaders leaders, Clubs names, OptionalInt mine) {
        Function<List<SeasonReview.Leader>, List<LeaderView>> view = list -> list.stream()
                .map(l -> new LeaderView(l.player(), l.clubId() == 0 ? null : names.club(l.clubId()).name(),
                        l.clubId(), mine.isPresent() && mine.getAsInt() == l.clubId(), l.matches(), l.value(),
                        l.average() == null ? null : SquadController.number(l.average()))).toList();
        return new LeadersView(leaders.division() == null ? "Challenge Cup" : leaders.division().label(),
                leaders.boards().stream().map(b -> new BoardView(b.heading(), view.apply(b.leaders()))).toList());
    }

    private static OptionalInt userClub(Career career, int year) {
        return career.management().seasons().stream().filter(s -> s.season() == year).mapToInt(UserSeason::clubId)
                .findFirst();
    }

    private static String yours(UserSeason s, Clubs names) {
        return names.club(s.clubId()).name() + " finished " + BoardReport.ordinal(s.finalPosition()) + " of "
                + s.clubsInDivision() + " in " + s.division().inSentence()
                + (s.targetFinish() == 0 ? "" : "; the board wanted " + BoardReport.ordinal(s.targetFinish()))
                + (s.champions() ? ". Champions!" : s.promoted() ? ". Promoted." : s.relegated() ? ". Relegated." : ".");
    }

    private List<TableView> tables(Career career, Honour honour, int year, Clubs names, OptionalInt mine) {
        List<TableView> views = new ArrayList<>();
        SeasonReview review = SeasonReview.of(honour);
        if (review != null) {
            review.tables().forEach((division, rows) -> views.add(new TableView(division.label(), true, rows.stream()
                    .map(r -> new TableRowView(r.position(), names.club(r.clubId()).name(), r.clubId(),
                            mine.isPresent() && mine.getAsInt() == r.clubId(), String.valueOf(r.played()),
                            r.won() + "-" + r.lost() + "-" + r.drawn(), String.valueOf(r.points()))).toList())));
            return views;
        }
        career.world().history().flatMap(h -> h.seasons().stream().filter(s -> s.year() == year).findFirst())
                .ifPresent(s -> s.tables().forEach((division, order) -> {
                    List<TableRowView> rows = new ArrayList<>();
                    for (int i = 0; i < order.size(); i++) {
                        rows.add(new TableRowView(i + 1, names.club(order.get(i)).name(), order.get(i), false, "", "", ""));
                    }
                    views.add(new TableView(division.label(), false, rows));
                }));
        return views;
    }

    private static MoveView move(ClubMove move, Clubs names) {
        return new MoveView(names.club(move.clubId()).name(), move.clubId(), move.from().label(), move.to().label(),
                switch (move.reason()) {
                    case PROMOTED -> "promoted";
                    case RELEGATED -> "relegated";
                    case REGION_TRANSFER -> "moved region";
                });
    }

    // Clubs

    /**
     * Every club, by division.
     */
    record ClubsPage(CareerPages.Menu menu, List<ClubGroup> divisions) {
    }

    @GetMapping("/career/clubs")
    public ModelAndView clubList(HttpServletRequest request, HttpServletResponse response) {
        Optional<Career> found = career(request, response);
        if (found.isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        Career career = found.get();
        Clubs names = new Clubs(clubs, career);
        Map<Integer, Integer> titles = Titles.leagueTitles(career);
        Map<Integer, Integer> cups = Titles.cups(career);
        Map<Division, List<ClubRow>> by = new TreeMap<>();
        career.competition().divisions().entrySet().stream().sorted(Map.Entry.comparingByKey())
                .forEach(e -> by.computeIfAbsent(e.getValue(), _ -> new ArrayList<>()).add(row(career, names, e.getKey(), titles, cups)));
        return PageModel.view("careerClubs", new ClubsPage(CareerPages.menu(CareerPages.Page.CLUBS, career),
                by.entrySet().stream().map(e -> new ClubGroup(e.getKey().label(),
                        e.getValue().stream().sorted(Comparator.comparing(ClubRow::name)).toList())).toList()));
    }

    private ClubRow row(Career career, Clubs names, int clubId, Map<Integer, Integer> titles,
                        Map<Integer, Integer> cups) {
        return new ClubRow(clubId, names.club(clubId).name(), reputation(career, clubId),
                titles.getOrDefault(clubId, 0), cups.getOrDefault(clubId, 0));
    }

    private static int titles(Career career, int clubId) {
        return Titles.leagueTitles(career).getOrDefault(clubId, 0);
    }

    private static int cups(Career career, int clubId) {
        return Titles.cups(career).getOrDefault(clubId, 0);
    }

    private static String reputation(Career career, int clubId) {
        // A women's side is as well known as its club, as the women's history keeps no legacies
        return History.Legacy.standing(career.world().history().map(h -> h.clubs().get(ClubIds.clubOf(clubId)))
                .map(History.Legacy::reputation).orElse(0));
    }

    /**
     * A club's ground, record and history.
     *
     * @param yours whether it's the user's club
     */
    record ClubPage(CareerPages.Menu menu, String name, String division, String reputation, long following,
                    int titles, int cups, String manager, boolean yours, List<NamedYear> won, List<NamedYear> cupYears,
                    List<RecordView> records, List<GreatView> greats, String ground, String capacity, int pavilion,
                    boolean floodlights, int boundary, String pitch, List<RivalView> rivals, BackLink back) {
    }

    /**
     * One of a club's rivals, fiercest first.
     *
     * @param how the rivalry in words, e.g. "Fierce rivals"
     */
    record RivalView(int id, String name, String how, int strength) {
    }

    @GetMapping("/career/clubs/{id}")
    public ModelAndView club(@PathVariable("id") int id,
                             @RequestParam(name = "from", required = false) String from,
                             HttpServletRequest request, HttpServletResponse response) {
        Optional<Career> found = career(request, response);
        if (found.isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        // A women's side's page is its game's: its division, honours and manager
        Career career = ClubIds.categoryOf(id) == Category.WOMEN ? WomensSeason.view(found.get()) : found.get();
        if (!career.competition().divisions().containsKey(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No club " + id);
        }
        Clubs names = new Clubs(clubs, career);
        List<NamedYear> won = new ArrayList<>();
        List<NamedYear> cupYears = new ArrayList<>();
        for (Honour honour : career.competition().honours().reversed()) {
            honour.champions().entrySet().stream().filter(e -> e.getValue() == id)
                    .forEach(e -> won.add(new NamedYear(honour.season() + ", " + e.getKey().label())));
            if (honour.cupWinner() == id) {
                cupYears.add(new NamedYear((ClubIds.categoryOf(id) == Category.WOMEN ? "Women's Cup "
                        : "Challenge Cup ") + honour.season()));
            }
        }
        Optional<History> history = career.world().history();
        Ground ground = names.ground(id);
        return PageModel.view("careerClub", new ClubPage(CareerPages.menu(CareerPages.Page.CLUBS, career),
                names.club(id).name(), career.competition().divisions().get(id).label(), reputation(career, id),
                Math.round(career.money().popularity().getOrDefault(ClubIds.clubOf(id), Popularity.ORDINARY).score()),
                titles(career, id), cups(career, id),
                career.management().appointment(id).map(a -> career.management().manager(a.managerId()).name())
                        .orElse("None"),
                career.userClub().isPresent() && career.userClub().getAsInt() == id, won, cupYears,
                history.map(h -> h.records().stream().filter(r -> r.clubId() == id)
                        .map(r -> new RecordView(r.name(), r.value(), r.season())).toList()).orElse(List.of()),
                history.map(h -> h.greats().stream().filter(g -> g.clubId() == id)
                        .map(g -> new GreatView(g.player().name(), g.firstSeason() + " to " + g.lastSeason(),
                                g.born())).toList()).orElse(List.of()),
                ground.name(), String.format(java.util.Locale.UK, "%,d", names.capacity(id)), ground.facilities(),
                ground.floodlights(), CricketGround.of(ground).boundaryMetres(),
                CricketGround.of(ground).pitchLeaning().name().toLowerCase().replace('_', ' '),
                names.rivalsOf(id).stream().map(r -> {
                    int other = r.clubId() == id ? r.otherClubId() : r.clubId();
                    return new RivalView(other, names.club(other).name(), Rivalries.describe(r.strength()),
                            r.strength());
                }).toList(), BackLink.of(from, new BackLink("/career/clubs", "Clubs"))));
    }
}
