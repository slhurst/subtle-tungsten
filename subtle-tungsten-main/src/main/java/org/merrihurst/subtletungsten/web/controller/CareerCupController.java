package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.CareerService;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.WomensSeason;
import org.merrihurst.subtletungsten.league.competition.CupRound;
import org.merrihurst.subtletungsten.league.finance.PrizeMoney;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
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

/**
 * The Challenge Cup: each round drawn so far, with its ties and their results, and the past winners.
 */
@Controller
public class CareerCupController {

    private final ClientSession clientSession;
    private final CareerService careers;
    private final ClubRepository clubs;

    public CareerCupController(ClientSession clientSession, CareerService careers, ClubRepository clubs) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.clubs = clubs;
    }

    /**
     * A round of the cup and its ties.
     */
    public record RoundView(String name, int week, List<CareerFixturesController.Line> ties) {
    }

    /**
     * A past winner.
     */
    public record WinnerView(int season, String club) {
    }

    /**
     * What winning a tie in a round pays.
     */
    public record Prize(String round, String winner, String loser) {
    }

    /**
     * The cup's rounds, latest first, its past winners, latest first, and its prize money.
     */
    record CupPage(CareerPages.Menu menu, String title, List<CareerStatsController.Choice> categories,
                   boolean tabbed, List<RoundView> rounds, boolean anyRounds, List<WinnerView> winners,
                   boolean anyWinners, List<Prize> prizes, boolean anyPrizes) {
    }

    @GetMapping("/career/cup")
    public ModelAndView cup(@RequestParam(name = "category", required = false) String asked,
                            HttpServletRequest request, HttpServletResponse response) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        if (visit.career().isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        Career whole = visit.career().get();
        Category category = category(whole, asked);
        // Each game has its cup, and the page opens on the user's
        Career career = category == Category.WOMEN ? WomensSeason.view(whole) : whole;
        Clubs names = new Clubs(clubs, career);
        OptionalInt mine = career.userClub();
        Map<Long, FixtureResult> results = new HashMap<>();
        career.competition().results().forEach(r -> results.put(r.fixtureId(), r));
        Map<Integer, List<Fixture>> byRound = new java.util.TreeMap<>();
        career.competition().fixtures().stream().filter(Fixture::isCup).sorted(Comparator.comparingLong(Fixture::id))
                .forEach(f -> byRound.computeIfAbsent(f.cupRound(), _ -> new ArrayList<>()).add(f));
        List<RoundView> rounds = new ArrayList<>();
        byRound.forEach((number, ties) -> rounds.add(new RoundView(CupRound.of(number).label(), ties.getFirst().week(),
                ties.stream().map(f -> CareerFixturesController.line(f, names, results, mine)).toList())));
        List<WinnerView> winners = career.competition().honours().stream()
                .filter(h -> h.cupWinner() != 0)
                .map(h -> new WinnerView(h.season(), names.club(h.cupWinner()).name())).toList().reversed();
        List<CareerStatsController.Choice> categories = tabs(whole, "/career/cup", category);
        // The women's sides aren't paid prize money until the women's money is kept
        List<Prize> prizes = category == Category.WOMEN ? List.of() : Arrays.stream(CupRound.values())
                .map(r -> new Prize(r.label(), PrizeMoney.pounds(r.winnerPrize()),
                        r.loserPrize() == 0 ? null : PrizeMoney.pounds(r.loserPrize())))
                .toList();
        return PageModel.view("careerCup", new CupPage(CareerPages.menu(CareerPages.Page.CUP, whole),
                title(category), categories, !categories.isEmpty(), rounds.reversed(), !rounds.isEmpty(), winners,
                !winners.isEmpty(), prizes, !prizes.isEmpty()));
    }

    /**
     * @return a tab for each game, once the career has both, leading to the page in that game
     */
    static List<CareerStatsController.Choice> tabs(Career career, String page, Category shown) {
        return !career.women().founded() ? List.of() : Arrays.stream(Category.values())
                .map(c -> new CareerStatsController.Choice(page + "?category=" + c.name(),
                        c == Category.WOMEN ? "Women's" : "Men's", c == shown)).toList();
    }

    private static String title(Category category) {
        return category == Category.WOMEN ? "The Women's Cup" : "The Challenge Cup";
    }

    /**
     * @return the game a page with a Men's/Women's switch shows: the one asked for, or the user's
     */
    static Category category(Career career, String asked) {
        if (asked == null) {
            return career.women().founded() ? career.userCategory() : Category.MEN;
        }
        try {
            Category category = Category.valueOf(asked);
            if (category == Category.WOMEN && !career.women().founded()) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "The career has no women's sides yet");
            }
            return category;
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No category " + asked);
        }
    }
}
