package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.service.CareerService;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.SquadDesk;
import org.merrihurst.subtletungsten.league.career.WomensSeason;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.SeasonStats;
import org.merrihurst.subtletungsten.league.cricket.CricketLine;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * This season's batting and bowling figures: the user's squad's, and who leads a division or the cup.
 */
@Controller
public class CareerStatsController {

    static final int LEADERS = 5;
    private static final String CUP = "CUP";
    private static final String CUP_LABEL = "Challenge Cup";
    private static final String WOMENS_CUP_LABEL = "Women's Cup";

    private final ClientSession clientSession;
    private final CareerService careers;
    private final ClubRepository clubs;
    private final SquadDesk squadDesk;

    public CareerStatsController(ClientSession clientSession, CareerService careers, ClubRepository clubs,
                                 SquadDesk squadDesk) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.clubs = clubs;
        this.squadDesk = squadDesk;
    }

    /**
     * A choice of competition or format.
     */
    public record Choice(String href, String label, boolean selected) {
    }

    /**
     * A player of the user's squad with the bat.
     *
     * @param linked whether he has a page to link to, which only those still on the books do
     */
    public record Batter(int id, String name, boolean linked, int matches, int innings, int notOuts, int runs,
                         int highScore, String average, String strikeRate, int catches, int stumpings) {
    }

    /**
     * A player of the user's squad with the ball.
     */
    public record Bowler(int id, String name, boolean linked, int matches, String overs, int runs, int wickets,
                         String average, String economy, String best) {
    }

    /**
     * A place on a board of leaders.
     *
     * @param href     the player's page, or {@code null} if they have none
     * @param clubHref the club's page, or {@code null} if it has none
     * @param mine     whether he played for the user's club
     */
    public record Leader(String name, String href, String club, String clubHref, boolean mine, int matches,
                         String value) {
    }

    public record LeaderBoard(String title, List<Leader> leaders, boolean empty) {
    }

    /**
     * The user's squad's figures.
     */
    record SquadFigures(String clubName, List<Batter> batters, List<Bowler> bowlers, boolean anyBatters,
                        boolean anyBowlers) implements PageModel.Part {
    }

    /**
     * The stats page.
     *
     * @param squad         absent if the user has no club
     * @param inningsNeeded what a player needs to be ranked by batting average, and the three after it by strike rate,
     *                      bowling average and economy
     */
    record StatsPage(CareerPages.Menu menu, List<Choice> formats, List<Choice> competitions, SquadFigures squad,
                     String competition, List<LeaderBoard> boards, int inningsNeeded, int ballsFacedNeeded,
                     int wicketsNeeded, int ballsBowledNeeded) {
    }

    @GetMapping("/career/stats")
    public ModelAndView stats(@RequestParam(name = "competition", required = false) String competition,
                              @RequestParam(name = "format", required = false) String format,
                              HttpServletRequest request, HttpServletResponse response) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        if (visit.career().isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        return PageModel.view("careerStats", page(WomensSeason.forUser(visit.career().get()), clubs, squadDesk, competition,
                format));
    }

    static StatsPage page(Career career, ClubRepository clubs, SquadDesk squadDesk, String competition,
                          String format) {
        OptionalInt mine = career.userClub();
        CompetitionFormat only = format(format);
        // The cup is no division, so it's null here, as in the records
        Division division = division(career, competition);
        Clubs names = new Clubs(clubs, career);
        Map<Integer, String> players = names(career);

        List<SeasonStats.Player> pool = SeasonStats.of(career, career.userCategory(),
                e -> e.division() == division && (only == null || e.format() == only));
        int qualification = SeasonStats.qualification(pool);
        // What the pages the leaders link to lead back to
        String from = "stats-" + (division == null ? CUP : division.name());
        PlayerPages.Links pages = PlayerPages.links(career, from);
        List<LeaderBoard> boards = new ArrayList<>();
        for (SeasonStats.Board board : SeasonStats.Board.values()) {
            List<Leader> leaders = board.leaders(pool, qualification, LEADERS).stream()
                    .map(p -> new Leader(players.getOrDefault(p.playerId(), "A former player"),
                            pages.href(p.playerId()), names.club(p.clubId()).name(),
                            ClubPages.href(names, p.clubId(), from), mine.isPresent() && mine.getAsInt() == p.clubId(),
                            p.line().matches(), value(board, p.line())))
                    .toList();
            boards.add(new LeaderBoard(board.label(), leaders, leaders.isEmpty()));
        }

        String shown = division == null ? CUP : division.name();
        String chosen = only == null ? "" : only.name();
        List<Choice> formats = Stream.concat(Stream.of((CompetitionFormat) null),
                        CricketFormats.ALL.stream())
                .map(f -> new Choice(href(shown, f == null ? "" : f.name()),
                        f == null ? "All formats" : SquadController.format(f), f == only))
                .toList();
        // The user's own game's competitions, as the figures are
        String cup = career.userCategory() == Category.WOMEN ? WOMENS_CUP_LABEL : CUP_LABEL;
        List<Choice> competitions = new ArrayList<>();
        for (Division d : CountyPyramid.PYRAMID.of(career.userCategory())) {
            competitions.add(new Choice(href(d.name(), chosen), d.label(), d == division));
        }
        competitions.add(new Choice(href(CUP, chosen), cup, division == null));

        return new StatsPage(CareerPages.menu(CareerPages.Page.STATS, career), formats, competitions,
                mine.isPresent() ? squad(career, names, players, squadDesk.squad(career), only) : null,
                division == null ? cup : division.label(), boards, qualification,
                qualification * SeasonStats.BALLS_FACED_PER_STEP,
                qualification * SeasonStats.WICKETS_PER_STEP, qualification * SeasonStats.BALLS_BOWLED_PER_STEP);
    }

    private static SquadFigures squad(Career career, Clubs names, Map<Integer, String> players,
                                      SquadDesk.SquadView view, CompetitionFormat only) {
        int club = view.clubId();
        // One who has since left has no page in the squad to link to
        Set<Integer> onTheBooks = Stream.concat(view.rows().stream(), view.lentOut().stream())
                .map(r -> r.player().id()).collect(Collectors.toSet());
        List<SeasonStats.Player> squad = SeasonStats.of(career, career.userCategory(),
                e -> e.clubId() == club && (only == null || e.format() == only));
        List<Batter> batters = squad.stream()
                .sorted(Comparator.comparingInt((SeasonStats.Player p) -> p.line().runs()).reversed())
                .map(p -> {
                    CricketLine l = p.line();
                    return new Batter(p.playerId(), players.getOrDefault(p.playerId(), "A former player"),
                            onTheBooks.contains(p.playerId()), l.matches(), l.innings(), l.innings() - l.dismissals(),
                            l.runs(), l.highScore(), SquadController.number(l.battingAverage()),
                            SquadController.number(l.strikeRate()), l.catches(), l.stumpings());
                })
                .toList();
        List<Bowler> bowlers = squad.stream().filter(p -> p.line().ballsBowled() > 0)
                .sorted(Comparator.comparingInt((SeasonStats.Player p) -> p.line().wickets()).reversed()
                        .thenComparingInt(p -> p.line().runsConceded()))
                .map(p -> {
                    CricketLine l = p.line();
                    return new Bowler(p.playerId(), players.getOrDefault(p.playerId(), "A former player"),
                            onTheBooks.contains(p.playerId()), l.matches(), overs(l.ballsBowled()), l.runsConceded(),
                            l.wickets(), SquadController.number(l.bowlingAverage()),
                            SquadController.number(l.economy()), l.bestFigures());
                })
                .toList();
        return new SquadFigures(names.club(club).name(), batters, bowlers, !batters.isEmpty(), !bowlers.isEmpty());
    }

    private static String value(SeasonStats.Board board, CricketLine l) {
        return switch (board) {
            case RUNS -> String.valueOf(l.runs());
            case BATTING_AVERAGE -> SquadController.number(l.battingAverage());
            case STRIKE_RATE -> SquadController.number(l.strikeRate());
            case HIGH_SCORE -> String.valueOf(l.highScore());
            case WICKETS -> String.valueOf(l.wickets());
            case BOWLING_AVERAGE -> SquadController.number(l.bowlingAverage());
            case ECONOMY -> SquadController.number(l.economy());
            case BEST_FIGURES -> l.bestFigures();
            case DISMISSALS -> String.valueOf(l.catches() + l.stumpings());
        };
    }

    static String overs(int balls) {
        return balls / 6 + "." + balls % 6;
    }

    private static Map<Integer, String> names(Career career) {
        Map<Integer, String> names = new HashMap<>();
        career.market().players().forEach(p -> names.put(p.id(), p.name()));
        career.world().amateurRosters().forEach(r -> r.players().forEach(p -> names.put(p.id(), p.name())));
        return names;
    }

    private static String href(String competition, String format) {
        return "/career/stats?competition=" + competition + (format.isEmpty() ? "" : "&format=" + format);
    }

    private static CompetitionFormat format(String asked) {
        if (asked == null || asked.isEmpty()) {
            return null;
        }
        try {
            return CricketFormats.named(asked);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No format " + asked);
        }
    }

    private static Division division(Career career, String asked) {
        if (CUP.equals(asked)) {
            return null;
        }
        if (asked == null) {
            OptionalInt mine = career.userClub();
            return mine.isPresent() ? career.competition().divisions().get(mine.getAsInt())
                    : CountyPyramid.PYRAMID.of(career.userCategory()).getFirst();
        }
        try {
            return CountyPyramid.PYRAMID.named(asked);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No competition " + asked);
        }
    }
}
