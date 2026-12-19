package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.service.CareerService;
import org.merrihurst.subtletungsten.service.ClubService;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.UserMarket;
import org.merrihurst.subtletungsten.league.career.WomensSeason;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.league.cricket.Role;
import org.merrihurst.subtletungsten.league.market.MarketRules;
import org.merrihurst.subtletungsten.league.market.PlayerValuation;
import org.merrihurst.subtletungsten.league.sport.StatBook;
import org.merrihurst.subtletungsten.league.squad.Academy;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The user's academy: the youngsters they're bringing through, and promoting them to the squad or letting them go.
 */
@Controller
public class AcademyController {

    private final ClientSession clientSession;
    private final CareerService careers;
    private final ClubService club;
    private final ClubRepository clubs;

    public AcademyController(ClientSession clientSession, CareerService careers, ClubService club,
                             ClubRepository clubs) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.club = club;
        this.clubs = clubs;
    }

    /**
     * A youngster in the academy, as a row.
     *
     * @param leaving whether they're in their last year, so leave in the winter unless they're promoted
     */
    record Youngster(int id, String name, String role, int age, int ability, int potential,
                     List<StatBook.Rated> ratings, boolean leaving) {
    }

    /**
     * The academy page.
     *
     * @param ratingColumns the sport's ratings, a column of the table each
     * @param founded       whether the club has an academy yet, which a career saved before there were any doesn't
     *                      until its winter
     * @param room          how many more players the squad can take
     * @param wage          what a youngster is paid once promoted
     * @param message       what became of the user's last request, if it was refused
     */
    record AcademyPage(CareerPages.Menu menu, String club, List<Youngster> players,
                       List<StatBook.Rating> ratingColumns, boolean founded, int size,
                       int most, int squad, int room, String wage, int seasons, boolean fullTime, String youth,
                       String message) {
    }

    @GetMapping("/career/academy")
    public ModelAndView academy(@RequestParam(name = "notice", required = false) String notice,
                                HttpServletRequest request, HttpServletResponse response) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        Optional<ModelAndView> elsewhere = CareerPages.withClub(visit);
        if (elsewhere.isPresent()) {
            return elsewhere.get();
        }
        Career career = WomensSeason.forUser(visit.career().orElseThrow());
        int me = career.userClub().orElseThrow();
        Academy academy = career.squads().academy();
        Division division = career.competition().divisions().get(me);
        // As the market counts a roster: those lent out, who come back, and those borrowed
        long contracted = career.market().contracts().stream().filter(c -> c.clubId() == me).count()
                + career.market().loans().stream()
                .filter(l -> l.borrowingClubId() == me && l.untilWeek() >= career.week()).count();
        List<Youngster> players = academy.of(me).stream().map(p -> row(career.sport().statBook(), p))
                .sorted(Comparator.comparingInt(Youngster::potential).reversed()
                        .thenComparing(Comparator.comparingInt(Youngster::ability).reversed()))
                .toList();
        String message = notice == null ? null
                : notice.substring(0, Math.min(notice.length(), SquadController.LONGEST_NOTICE));
        long wage = PlayerValuation.youthWage(division);
        return PageModel.view("careerAcademy", new AcademyPage(CareerPages.menu(CareerPages.Page.ACADEMY, career),
                new Clubs(clubs, career).club(me).name(), players, career.sport().statBook().ratings(),
                academy.founded(me), players.size(), Academy.MOST,
                (int) contracted, (int) Math.max(0, MarketRules.MAX_ROSTER - contracted), CareerPages.pounds(wage),
                MarketRules.YOUTH_CONTRACT_SEASONS, division.professional(),
                CareerPages.pounds(career.money().staff().get(ClubIds.clubOf(me)).youth()), message));
    }

    private static Youngster row(StatBook book, LeaguePlayer player) {
        return new Youngster(player.id(), player.name(), MarketController.roleLabel(Role.of(Cricketer.player(player))),
                player.age(), PlayerValuation.ability(player), player.potential(), book.rate(player),
                player.age() + 1 >= Academy.LEAVING_AGE);
    }

    @PostMapping("/career/academy/promote")
    public ModelAndView promote(@RequestParam("id") int id, HttpServletRequest request,
                                HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        return outcome(SquadController.call(() -> club.promote(clientId, id)),
                CareerNotices.Done.PROMOTED.redirect("/career/academy", id));
    }

    @PostMapping("/career/academy/release")
    public ModelAndView release(@RequestParam("id") int id, HttpServletRequest request,
                                HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        return outcome(SquadController.call(() -> club.letGo(clientId, id)),
                CareerNotices.Done.LET_GO.redirect("/career/academy", id));
    }

    /**
     * Both outcomes redirect back to the academy, so that a refresh asks for the page rather than sending the form
     * again; a refusal says why.
     */
    private static ModelAndView outcome(UserMarket.Outcome outcome, String done) {
        if (outcome.done()) {
            return new ModelAndView(done);
        }
        return new ModelAndView("redirect:/career/academy?notice="
                + URLEncoder.encode(outcome.message(), StandardCharsets.UTF_8));
    }
}
