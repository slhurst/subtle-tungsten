package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.CareerService;
import org.merrihurst.subtletungsten.league.career.ClubService;
import org.merrihurst.subtletungsten.league.career.UserMarket;
import org.merrihurst.subtletungsten.league.market.PersonalTerms;
import org.merrihurst.subtletungsten.league.market.Role;
import org.merrihurst.subtletungsten.league.market.Verdict;
import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The transfer market: players to look for, offers for them, free agents, loans, and the bids other clubs make for the
 * user's players.
 */
@Controller
public class MarketController {

    private final ClientSession clientSession;
    private final CareerService careers;
    private final ClubService club;
    private final UserMarket market;
    private final ClubRepository clubs;

    public MarketController(ClientSession clientSession, CareerService careers, ClubService club, UserMarket market,
                            ClubRepository clubs) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.club = club;
        this.market = market;
        this.clubs = clubs;
    }

    /**
     * A player in a search's results.
     */
    public record Found(int id, String name, String role, int age, String nationality, boolean overseas, int ability,
                        String club, boolean freeAgent, String contract, String value, String asking, String wage,
                        boolean bars, String barred) {
    }

    /**
     * A bid for one of the user's players.
     */
    public record Approach(int playerId, String player, String club, String fee, String value, long feeAmount,
                           long counterAmount) {
    }

    /**
     * A loan the user's club is part of.
     */
    public record LoanLine(int playerId, String player, String direction, String club, int untilWeek, int wageShare,
                           boolean recallable, boolean canRecall) {
    }

    /**
     * A choice of role in the search.
     */
    public record RoleChoice(String name, String label, boolean selected) {
    }

    @GetMapping("/career/market")
    public ModelAndView market(@RequestParam(name = "q", required = false) String name,
                               @RequestParam(name = "role", required = false) String role,
                               @RequestParam(name = "maxAge", defaultValue = "0") int maxAge,
                               @RequestParam(name = "free", defaultValue = "false") boolean free,
                               @RequestParam(name = "search", required = false) String searched,
                               HttpServletRequest request, HttpServletResponse response, Map<String, Object> model) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        Optional<ModelAndView> elsewhere = CareerPages.withClub(visit);
        if (elsewhere.isPresent()) {
            return elsewhere.get();
        }
        Career career = visit.career().orElseThrow();
        Role wanted = role(role);
        CareerPages.menu(model, CareerPages.Page.MARKET, career);
        model.put("window", windowText(career));
        model.put("windowOpen", UserMarket.window(career).isPresent());
        model.put("q", name == null ? "" : name);
        model.put("maxAge", maxAge > 0 ? String.valueOf(maxAge) : "");
        model.put("free", free);
        model.put("roles", Arrays.stream(Role.values())
                .map(r -> new RoleChoice(r.name(), roleLabel(r), r == wanted)).toList());
        UserMarket.Means means = market.means(career);
        model.put("cash", CareerPages.pounds(means.cash()));
        model.put("wageRoomText", wageRoomText(means.wageRoom()));
        model.put("approaches", approaches(career));
        model.put("anyApproaches", !career.squads().desk().approaches().isEmpty());
        model.put("loans", loans(career));
        model.put("anyLoans", !market.loans(career).isEmpty());
        // Without a search the market's best free agents are the place to start
        boolean showing = searched != null || name != null || wanted != null || maxAge > 0 || free;
        List<UserMarket.Listing> found = market.search(career, new UserMarket.Search(name, wanted, maxAge,
                free || !showing));
        model.put("results", found.stream().map(this::found).toList());
        model.put("anyResults", !found.isEmpty());
        model.put("resultsTitle", showing ? "Players found" : "Free agents");
        return CareerPages.page("careerMarket", model);
    }

    private static Role role(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        try {
            return Role.valueOf(name);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No role " + name);
        }
    }

    static String roleLabel(Role role) {
        return switch (role) {
            case KEEPER -> "Keeper";
            case BATTER -> "Batter";
            case PACE -> "Pace bowler";
            case SPIN -> "Spin bowler";
        };
    }

    static String windowText(Career career) {
        return UserMarket.window(career).map(w -> switch (w) {
            case PRE_SEASON -> "The pre-season window is open. It shuts when the first week is played";
            case MID_SEASON -> career.week() >= 13 ? "The mid-season window is in its last week"
                    : "The mid-season window is open. It shuts after week 13";
        }).orElse("The transfer window is shut: it reopens in week 12. Free agents can be signed at any time");
    }

    private Found found(UserMarket.Listing l) {
        Contract c = l.contract();
        String contract = c == null ? "Free agent" : (c.fullTime() ? "Full-time" : "Part-time") + " to "
                + c.expirySeason() + ", " + CareerPages.pounds(c.annualWage());
        return new Found(l.player().id(), l.player().player().name(), roleLabel(l.role()), l.player().age(),
                l.player().nationality(), l.player().overseas(), l.ability(), l.club() == null ? "" : l.club(),
                c == null, contract, c == null ? "" : CareerPages.pounds(l.value()),
                c == null ? "" : CareerPages.pounds(l.asking()), CareerPages.pounds(l.wage()),
                l.barred().isPresent(), l.barred().orElse(""));
    }

    private List<Approach> approaches(Career career) {
        return market.bids(career).stream().map(b -> new Approach(b.bid().playerId(), b.player(),
                clubs.club(b.bid().buyerClubId()).name(), CareerPages.pounds(b.bid().fee()),
                CareerPages.pounds(b.value()), b.bid().fee(), Math.round(b.bid().fee() * UserMarket.SUGGESTED_COUNTER / 100) * 100)).toList();
    }

    private List<LoanLine> loans(Career career) {
        int me = career.userClub().orElseThrow();
        Map<Integer, String> names = career.market().names();
        return market.loans(career).stream().map(l -> {
            boolean lent = l.parentClubId() == me;
            String player = names.getOrDefault(l.playerId(), "A player");
            return new LoanLine(l.playerId(), player, lent ? "Lent to" : "Borrowed from",
                    clubs.club(lent ? l.borrowingClubId() : l.parentClubId()).name(), l.untilWeek(), l.wageShare(),
                    l.recallable(), lent && l.recallable() && career.week() > l.fromWeek());
        }).toList();
    }

    // Bids for the user's players

    @PostMapping("/career/market/approach")
    public ModelAndView answer(@RequestParam("id") int id, @RequestParam("action") String action,
                               @RequestParam(name = "fee", defaultValue = "0") long fee,
                               HttpServletRequest request, HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        UserMarket.Outcome outcome = SquadController.call(() -> switch (action) {
            case "accept" -> club.accept(clientId, id);
            case "decline" -> club.decline(clientId, id);
            case "counter" -> club.counter(clientId, id, fee);
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No such action " + action);
        });
        return new ModelAndView("redirect:/career/market" + (outcome.done() ? "" : "?search=1"));
    }

    // One player

    @GetMapping("/career/market/player")
    public ModelAndView player(@RequestParam("id") int id,
                               @RequestParam(name = "notice", required = false) String notice,
                               @RequestParam(name = "countered", defaultValue = "false") boolean countered,
                               @RequestParam(name = "fee", required = false) Long fee,
                               @RequestParam(name = "wage", required = false) Long wage,
                               @RequestParam(name = "seasons", required = false) Integer seasons,
                               @RequestParam(name = "fullTime", defaultValue = "false") boolean fullTime,
                               HttpServletRequest request, HttpServletResponse response, Map<String, Object> model) {
        Offer offered = wage == null || seasons == null ? null : new Offer(fee == null ? 0 : fee, wage, seasons,
                fullTime);
        String shown = notice == null ? null
                : notice.substring(0, Math.min(notice.length(), SquadController.LONGEST_NOTICE));
        return playerPage(id, shown, countered, offered, request, response, model);
    }

    /**
     * @param offered what the user last offered, or the counter-offer to put in its place, which the page starts from
     */
    private ModelAndView playerPage(int id, String message, boolean countered, Offer offered,
                                    HttpServletRequest request, HttpServletResponse response,
                                    Map<String, Object> model) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        Optional<ModelAndView> elsewhere = CareerPages.withClub(visit);
        if (elsewhere.isPresent()) {
            return elsewhere.get();
        }
        Career career = visit.career().orElseThrow();
        UserMarket.Listing listing;
        try {
            listing = market.listing(career, id);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage());
        }
        int me = career.userClub().orElseThrow();
        if (listing.contract() != null && listing.contract().clubId() == me) {
            return new ModelAndView("redirect:/career/squad/player?id=" + id);
        }
        CareerPages.menu(model, CareerPages.Page.MARKET, career);
        model.putAll(PlayerPages.profile(listing.player(), listing.ability()));
        model.put("id", id);
        model.put("found", found(listing));
        model.put("free", listing.contract() == null);
        model.put("window", windowText(career));
        PersonalTerms asked = market.demand(career, id);
        Offer start = offered != null ? offered : new Offer(listing.asking(), asked.annualWage(), asked.seasons(),
                asked.fullTime());
        model.put("fee", start.fee());
        model.put("wage", start.wage());
        model.put("seasons", start.seasons());
        model.put("fullTime", start.fullTime());
        model.put("askedFullTime", asked.fullTime());
        model.put("untilWeeks", PlayerPages.weeks(career));
        if (message != null) {
            model.put("message", message);
            model.put("countered", countered);
        }
        return CareerPages.page("careerMarketPlayer", model);
    }

    private record Offer(long fee, long wage, int seasons, boolean fullTime) {
    }

    @PostMapping("/career/market/offer")
    public ModelAndView offer(@RequestParam("id") int id, @RequestParam(name = "fee", defaultValue = "0") long fee,
                              @RequestParam("wage") long wage, @RequestParam("seasons") int seasons,
                              @RequestParam(name = "fullTime", defaultValue = "false") boolean fullTime,
                              HttpServletRequest request, HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        PersonalTerms terms = new PersonalTerms(wage, seasons, fullTime);
        UserMarket.Outcome outcome = SquadController.call(() -> club.offer(clientId, id, fee, terms));
        if (outcome.done()) {
            return new ModelAndView("redirect:/career/squad");
        }
        // A counter-offer goes into the form, so that accepting it is one click
        Offer next = new Offer(outcome.counterFee() != null ? outcome.counterFee() : fee,
                outcome.counterTerms() != null ? outcome.counterTerms().annualWage() : wage, seasons, fullTime);
        return new ModelAndView("redirect:/career/market/player?id=" + id + "&notice=" + encoded(outcome.message())
                + "&countered=" + (outcome.verdict() == Verdict.COUNTER) + "&fee=" + next.fee() + "&wage="
                + next.wage() + "&seasons=" + next.seasons() + "&fullTime=" + next.fullTime());
    }

    @PostMapping("/career/market/borrow")
    public ModelAndView borrow(@RequestParam("id") int id, @RequestParam("wageShare") int wageShare,
                               @RequestParam(name = "fee", defaultValue = "0") long fee,
                               @RequestParam("until") int until,
                               @RequestParam(name = "recallable", defaultValue = "false") boolean recallable,
                               HttpServletRequest request, HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        UserMarket.Outcome outcome = SquadController.call(() -> club.borrow(clientId, id, wageShare, fee, until,
                recallable));
        if (outcome.done()) {
            return new ModelAndView("redirect:/career/squad");
        }
        return new ModelAndView("redirect:/career/market/player?id=" + id + "&notice=" + encoded(outcome.message()));
    }

    private static String encoded(String text) {
        return java.net.URLEncoder.encode(text, java.nio.charset.StandardCharsets.UTF_8);
    }

    /**
     * What the board's wage budget leaves a club, said so that being over it doesn't read as a negative amount to add.
     */
    static String wageRoomText(long wageRoom) {
        return wageRoom >= 0 ? "add " + CareerPages.pounds(wageRoom) + " to your wage bill"
                : "add nothing to your wage bill, which is " + CareerPages.pounds(-wageRoom)
                + " over the board's budget";
    }
}
