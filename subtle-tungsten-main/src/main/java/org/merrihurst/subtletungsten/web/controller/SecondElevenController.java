package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.career.Career;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.competition.LeagueTable;
import org.merrihurst.career.competition.Standing;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.sport.StatBook;
import org.merrihurst.career.squad.CareerRecord;
import org.merrihurst.career.squad.CareerLine;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.subtletungsten.league.cricket.CricketLine;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.league.cricket.Role;
import org.merrihurst.subtletungsten.league.cricket.seconds.SecondElevens;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.merrihurst.subtletungsten.service.CareerService;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.servlet.ModelAndView;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The user's second eleven: its division's table, its fixtures and results, and how each of the club's players has
 * done for it this season beside their first-team appearances, so that the user can see who's pressing for a place.
 * It's cricket's own page, as the second elevens are cricket's extension.
 */
@Controller
public class SecondElevenController {

    private final ClientSession clientSession;
    private final CareerService careers;
    private final ClubRepository clubs;

    public SecondElevenController(ClientSession clientSession, CareerService careers, ClubRepository clubs) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.clubs = clubs;
    }

    /**
     * A row of the second elevens' table.
     */
    record Row(int position, String club, int played, int won, int lost, int tied, int noResult, int points,
               boolean mine) {
    }

    /**
     * One of the second eleven's fixtures.
     *
     * @param result what came of it, or what's to come
     */
    record Match(int week, String opponent, boolean home, String result) {
    }

    /**
     * One of the club's players who has played for the second eleven this season.
     *
     * @param link       their page, if they're in the squad; a youngster in the academy has none
     * @param academy    whether they're in the academy rather than the squad
     * @param firstTeam  their first-team appearances this season
     */
    record Player(String name, String link, String role, int age, boolean academy, int firstTeam, int matches,
                  List<StatBook.Cell> cells) {
    }

    /**
     * The page.
     *
     * @param division      the first team's division, whose clubs' second elevens are those played; {@code null} if
     *                      the user's side has no second eleven, as a women's side hasn't
     * @param inDivision    the division as a sentence names it
     * @param figureColumns the sport's columns of a line of figures
     */
    record SecondElevenPage(CareerPages.Menu menu, String club, String division, String inDivision,
                            List<Row> table, List<Match> matches,
                            List<StatBook.Column> figureColumns, List<Player> players) {
    }

    @GetMapping("/career/seconds")
    public ModelAndView seconds(HttpServletRequest request, HttpServletResponse response) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        Optional<ModelAndView> elsewhere = CareerPages.withClub(visit);
        if (elsewhere.isPresent()) {
            return elsewhere.get();
        }
        Career career = visit.career().orElseThrow();
        return PageModel.view("careerSeconds", page(career, new Clubs(clubs, career)));
    }

    static SecondElevenPage page(Career career, Clubs names) {
        int me = career.userClub().orElseThrow();
        CareerPages.Menu menu = CareerPages.menu(CareerPages.Page.SECOND_XI, career);
        StatBook book = career.sport().statBook();
        Division division = career.competition().divisions().get(me);
        if (division == null) {
            return new SecondElevenPage(menu, names.club(me).name(), null, null, List.of(), List.of(), List.of(),
                    List.of());
        }
        LeagueTable table = SecondElevens.table(career, division);
        List<Row> rows = table.standings().stream().map(s -> row(s, names, me)).toList();

        Map<Long, FixtureResult> results = SecondElevens.results(career);
        List<Match> matches = SecondElevens.fixtures(career).stream().filter(f -> f.involves(me))
                .map(f -> match(career, f, results.get(f.id()), names, me)).toList();

        // Its table orders the clubs by the sport's tie-breaks, but the columns of them are the first team's, such as
        // its four-day wins, which mean nothing to a 2nd XI that plays only one-day matches, so they're left out
        return new SecondElevenPage(menu, names.club(me).name(), division.label(), division.inSentence(), rows,
                matches, book.figureColumns(),
                players(career, me, book));
    }

    private static Row row(Standing s, Clubs names, int me) {
        return new Row(s.position(), names.club(s.clubId()).name(), s.played(), s.won(), s.lost(), s.tied(),
                s.noResult(), s.points(), s.clubId() == me);
    }

    private static Match match(Career career, Fixture fixture, FixtureResult result, Clubs names, int me) {
        String outcome;
        if (result != null) {
            outcome = result.summary();
        } else if (fixture.week() < career.week()) {
            outcome = "Not played";
        } else {
            outcome = "To be played";
        }
        return new Match(fixture.week(), names.club(Sides.opponent(fixture, me)).name(), Sides.home(fixture) == me,
                outcome);
    }

    /**
     * Everyone now at the club, in its squad or its academy, who has played for its second eleven this season, most
     * appearances first.
     */
    private static List<Player> players(Career career, int me, StatBook book) {
        SecondElevens seconds = SecondElevens.of(career);
        Set<Integer> academy = new HashSet<>();
        List<LeaguePlayer> club = new ArrayList<>();
        career.squads().academy().of(me).forEach(p -> {
            academy.add(p.id());
            club.add(p);
        });
        Set<Integer> squad = new HashSet<>();
        career.market().contracts().stream().filter(c -> c.clubId() == me).forEach(c -> squad.add(c.playerId()));
        career.market().players().stream().filter(p -> squad.contains(p.id())).forEach(club::add);
        List<Player> players = new ArrayList<>();
        for (LeaguePlayer player : club) {
            CareerLine line = sum(seconds.figuresOf(player.id()), career.season());
            CricketLine figures = CricketLine.of(line);
            if (figures.matches() == 0) {
                continue;
            }
            int firstTeam = CricketLine.of(sum(career.squads().records().getOrDefault(player.id(), CareerRecord.NONE),
                    career.season())).matches();
            boolean young = academy.contains(player.id());
            players.add(new Player(player.name(), young ? null : "/career/squad/player?id=" + player.id(),
                    Role.of(Cricketer.player(player)).label(), player.age(), young, firstTeam, figures.matches(),
                    book.figures(line)));
        }
        players.sort(Comparator.comparingInt(Player::matches).reversed().thenComparing(Player::name));
        return players;
    }

    private static CareerLine sum(CareerRecord record, int season) {
        return record.of(season).stream().map(CareerRecord.Entry::line).reduce(CareerLine.NONE, CareerLine::plus);
    }
}
