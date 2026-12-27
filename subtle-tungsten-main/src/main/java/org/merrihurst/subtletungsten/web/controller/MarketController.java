package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.career.Career;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.SavedFilter;
import org.merrihurst.career.Scouting;
import org.merrihurst.career.UserMarket;
import org.merrihurst.career.WomensSeason;
import org.merrihurst.career.market.PersonalTerms;
import org.merrihurst.career.market.TransferWindow;
import org.merrihurst.career.market.Verdict;
import org.merrihurst.career.model.Contract;
import org.merrihurst.career.sport.StatBook;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.merrihurst.subtletungsten.service.CareerService;
import org.merrihurst.subtletungsten.service.ClubService;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The transfer market: players to look for, offers for them, free agents, loans, and the bids other clubs make for the
 * user's players.
 */
@Controller
public class MarketController {

    /**
     * The most of a name searched for that's kept, so that the last search fits in a cookie.
     */
    private static final int LONGEST_SEARCHED_NAME = 100;

    /** What the market shows for a player whose captaincy nobody has rated, rather than an average captain's ratings. */
    static final String UNRATED_CAPTAINCY = "\u2013";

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
     * A player in a search's results, with each of his abilities as his own page has them, so that players can be
     * compared without opening each.
     *
     * @param style           how he goes about his game, in brief, or {@code null} if the sport doesn't say
     * @param scouted         his entry in each of the sport's columns of a market's results
     * @param contract        the season his contract ends with and its wage, or that he's a free agent
     * @param partTime        whether his contract is part-time, which the row marks rather than spells out, to keep
     *                        it on one line
     * @param interest        what the user's scouts make of his interest in joining, which may be wrong
     * @param finer           the finer rating the results are in order of, or {@code null} if they're in order of
     *                        something the row already shows
     * @param captaincy       their management and tactics, as the team sheet shows them, since a captain adds to what a
     *                        player is worth, or a dash if nobody has rated their captaincy
     * @param captaincyInFull the same in words, with how they handle pressure
     */
    public record Found(int id, String name, String role, StatBook.Style style, int age, String nationality,
                        boolean overseas, int ability, List<StatBook.Cell> scouted, int potential, String club,
                        boolean freeAgent, String contract, boolean partTime, String value, String asking, String wage,
                        String interest, Integer finer, String captaincy, String captaincyInFull) {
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

    /**
     * A choice of what to put the search's results in order of.
     */
    public record OrderChoice(String name, String label, boolean selected) {
    }

    /**
     * A choice of how interested in joining, as the user's scouts see it, the players searched for must be at least.
     */
    public record InterestChoice(String name, String label, boolean selected) {
    }

    /**
     * One of the sport's traits the search can ask a kind of, such as how a cricketer bowls.
     *
     * @param param the parameter that asks for it, such as {@code bowls}
     * @param label what the form calls it
     * @param kinds the kinds it offers, after any
     */
    public record TraitChoice(String param, String label, List<KindChoice> kinds) {
    }

    /**
     * A kind of a trait the search can ask for.
     */
    public record KindChoice(String key, String label, boolean selected) {
    }

    /**
     * A rating the search asks a lowest figure of.
     *
     * @param param the parameter that asks for it, such as {@code minBatting}
     * @param label what the form calls it
     * @param value the figure asked for, or empty for any
     */
    public record Minimum(String param, String label, String value) {
    }

    /**
     * A hidden field of the form that saves the search shown.
     */
    public record HiddenField(String name, String value) {
    }

    /**
     * A search the user has saved.
     *
     * @param query the search as a query string. The template puts it in unescaped, because Mustache would escape its
     *              {@code =}s, so everything in it is URL-encoded
     */
    public record Saved(String name, String query) {
    }

    /**
     * The market: the window, the search and its results, and the bids and loans in hand.
     *
     * @param headings the results' headings, those that order them linked and the one in use marked
     * @param styleKey what the abbreviations of how a player goes about their game stand for
     * @param showing whether there's a search to save, rather than the free agents shown without one
     * @param fields  the search shown, order included, for the form that saves it
     * @param full    whether a search couldn't be saved because there are too many already
     * @param refined whether the search uses one of the finer filters (an age, a rating, a wage, the scouts' impression),
     *                which the page folds away when none is in use
     * @param sameInterest what the scouts make of every player found, if it's the same for all of them, which the page
     *                     says once rather than in a column that says nothing on each row; or {@code null}
     */
    record MarketPage(CareerPages.Menu menu, String window, boolean windowOpen, String q, String maxAge, boolean free,
                      List<RoleChoice> roles, List<Minimum> minimums, String maxWage,
                      List<OrderChoice> orders, List<InterestChoice> interests, String cash,
                      String wageRoomText, List<Approach> approaches, boolean anyApproaches, List<LoanLine> loans,
                      boolean anyLoans, List<Found> results, boolean anyResults, String resultsTitle, boolean showing,
                      List<HiddenField> fields, List<Saved> saved, boolean anySaved, boolean full,
                      String sameInterest, boolean finerShown, List<TableHeading> headings, List<StatBook.Style> styleKey,
                      String wealthText, boolean refined, List<TraitChoice> traits) {
    }

    /**
     * The search as the page's forms and links send it. Anything left out is null. The lowest figure asked of each of
     * the sport's ratings comes as a parameter of its own ({@link #minimumParam}), as does the kind asked of each of its
     * traits ({@link #traitParam}), read from the whole request.
     */
    record SearchForm(String q, String role, Integer maxAge, Boolean free, Long maxWage, String sort, String interest,
                      String search) {

        /**
         * @return whether anything has been asked for, without which the free agents are shown
         */
        boolean asked(StatBook book, Map<String, Integer> minimums, Map<String, String> traits) {
            return search != null || q != null || MarketController.role(book, role) != null || positive(maxAge)
                    || Boolean.TRUE.equals(free) || !minimums.isEmpty() || !traits.isEmpty()
                    || maxWage != null && maxWage > 0
                    || sort != null || MarketController.interest(interest) != null;
        }

        UserMarket.Search toSearch(StatBook book, Map<String, Integer> minimums, Map<String, String> traits,
                                   String order) {
            String name = q == null ? "" : q.substring(0, Math.min(q.length(), LONGEST_SEARCHED_NAME));
            return new UserMarket.Search(name, MarketController.role(book, role), orNone(maxAge),
                    Boolean.TRUE.equals(free), minimums, order, MarketController.interest(interest),
                    maxWage == null ? 0 : Math.max(0, maxWage), traits);
        }

        private static boolean positive(Integer number) {
            return number != null && number > 0;
        }

        private static int orNone(Integer number) {
            return number == null ? 0 : Math.max(0, number);
        }
    }

    /**
     * @return the parameter that asks for the lowest figure in a rating, {@code minBatting} for batting's
     */
    static String minimumParam(StatBook.Rating rating) {
        String noun = rating.noun().replace(" ", "");
        return "min" + Character.toUpperCase(noun.charAt(0)) + noun.substring(1);
    }

    /**
     * @return the lowest figures the request asks of the sport's ratings, those above 0 only
     */
    static Map<String, Integer> minimums(StatBook book, Map<String, String> params) {
        Map<String, Integer> minimums = new LinkedHashMap<>();
        for (StatBook.Rating rating : book.searched()) {
            String asked = params.get(minimumParam(rating));
            if (asked != null && !asked.isBlank()) {
                int least;
                try {
                    least = Integer.parseInt(asked.strip());
                } catch (NumberFormatException e) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Not a figure: " + asked);
                }
                if (least > 0) {
                    minimums.put(rating.key(), least);
                }
            }
        }
        return minimums;
    }

    /**
     * @return the parameter that asks for a kind of the trait, {@code bowls} for how a cricketer bowls
     */
    static String traitParam(StatBook.Trait trait) {
        return trait.key().toLowerCase(Locale.ROOT);
    }

    /**
     * @return the kind the request asks of each of the sport's traits, those it asks one of only
     */
    static Map<String, String> traits(StatBook book, Map<String, String> params) {
        Map<String, String> traits = new LinkedHashMap<>();
        for (StatBook.Trait trait : book.traits()) {
            String asked = params.get(traitParam(trait));
            if (asked != null && !asked.isBlank()) {
                if (!trait.has(asked)) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No kind " + asked + " of "
                            + trait.label());
                }
                traits.put(trait.key(), asked);
            }
        }
        return traits;
    }

    /**
     * @return the search's order, as the form names it, which may be one of the sport's ratings
     */
    private String order(String name) {
        if (name == null || name.isBlank()) {
            return "ABILITY";
        }
        if (!market.orders(name)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No order " + name);
        }
        return name;
    }

    @GetMapping("/career/market")
    public ModelAndView market(SearchForm form, @RequestParam Map<String, String> sent,
                               @RequestParam(name = "clear", required = false) String clear,
                               @RequestParam(name = "full", defaultValue = "false") boolean full,
                               HttpServletRequest request, HttpServletResponse response) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        Optional<ModelAndView> elsewhere = CareerPages.withClub(visit);
        if (elsewhere.isPresent()) {
            return elsewhere.get();
        }
        Career career = WomensSeason.forUser(visit.career().orElseThrow());
        if (clear != null) {
            // Back to a bare address, so that a refresh doesn't go on forgetting
            LastSearch.forget(request, response);
            return new ModelAndView("redirect:/career/market");
        }
        StatBook book = career.sport().statBook();
        Map<String, Integer> minimums = minimums(book, sent);
        Map<String, String> traits = traits(book, sent);
        boolean showing = form.asked(book, minimums, traits);
        UserMarket.Search asked = form.toSearch(book, minimums, traits, order(form.sort()));
        if (!showing && !full) {
            // Coming back to the market finds it as it was left
            Optional<String> last = LastSearch.recall(career, request);
            if (last.isPresent()) {
                return new ModelAndView("redirect:/career/market?" + last.get() + CareerNotices.carried(request));
            }
        }
        Map<String, String> params = params(book, asked);
        if (showing) {
            LastSearch.remember(career, query(params), request, response);
        }
        // Without a search the market's best free agents are the place to start
        UserMarket.Search search = showing ? asked : new UserMarket.Search("", null, 0, true);
        UserMarket.Means means = market.means(career);
        List<UserMarket.Listing> found = market.search(career, search);
        Map<String, String> unordered = new LinkedHashMap<>(params);
        unordered.remove("sort");
        List<Saved> saved = career.squads().desk().filters().stream()
                .map(f -> new Saved(f.name(), query(params(book, f.search())))).toList();
        List<Found> shownFound = found.stream().map(l -> found(book, l, search.order())).toList();
        String interest = sameInterest(shownFound);
        return PageModel.view("careerMarket", new MarketPage(CareerPages.menu(CareerPages.Page.MARKET, career),
                windowText(career), UserMarket.window(career).isPresent(), search.name(),
                shown(search.maxAge()), showing && search.freeOnly(), book.parts().stream()
                .map(r -> new RoleChoice(r.key(), r.label(), r.key().equals(search.role()))).toList(),
                book.searched().stream().map(r -> new Minimum(minimumParam(r),
                        capitalised(r.noun()) + " at least", shown(search.minimum(r.key())))).toList(),
                shown(search.maxWage()), orders(book).stream()
                .map(o -> new OrderChoice(o, orderLabel(book, o), o.equals(search.order()))).toList(),
                Stream.of(Scouting.Interest.KEEN, Scouting.Interest.MIGHT_LISTEN)
                        .map(i -> new InterestChoice(i.name(), interestLabel(i), i == search.interest()))
                        .toList(),
                CareerPages.pounds(means.cash()), wageRoomText(means.wageRoom()), approaches(career),
                !career.squads().desk().approaches().isEmpty(), loans(career), !market.loans(career).isEmpty(),
                shownFound, !found.isEmpty(),
                showing ? "Players found" : "Free agents", showing,
                params.entrySet().stream().map(e -> new HiddenField(e.getKey(), e.getValue())).toList(), saved,
                !saved.isEmpty(), full, interest,
                market.finer(search.order()), headings(book, "/career/market?" + query(unordered) + "&sort=",
                        search.order(), market.finer(search.order()), interest == null),
                book.styleKey(), wealthText(means.wealth()), refined(search), book.traits().stream()
                .map(t -> new TraitChoice(traitParam(t), t.label(), t.kinds().stream()
                        .map(k -> new KindChoice(k.key(), k.label(), k.key().equals(search.kind(t.key()))))
                        .toList())).toList()));
    }

    /**
     * @param sort     the address that asks for the same search in another order, which each order's key is added to
     * @param order    the key of the order the results are in
     * @param finer    whether that's one of the sport's finer ratings, which then has a column of its own
     * @param interest whether each player's interest has a column
     * @return the results' headings, in the order of their cells, with the one they're sorted by marked
     */
    static List<TableHeading> headings(StatBook book, String sort, String order, boolean finer, boolean interest) {
        List<TableHeading> headings = new ArrayList<>(List.of(TableHeading.words("Player", null),
                TableHeading.words("Role", null), TableHeading.words("Style", null),
                new TableHeading("Age", null, "youngest first", sort + "AGE",
                        "AGE".equals(order) ? TableHeading.ASCENDING : null, true),
                bestFirst("Ability", null, sort, "ABILITY", order)));
        book.scoutColumns().forEach(c -> headings.add(c.sorts()
                ? bestFirst(c.heading(), c.title(), sort, c.key(), order) : TableHeading.of(c)));
        headings.add(bestFirst("Pot", "Potential", sort, "POTENTIAL", order));
        if (finer) {
            headings.add(new TableHeading(orderLabel(book, order), null, null, null, TableHeading.DESCENDING, true));
        }
        headings.addAll(List.of(TableHeading.words("Captain", "Management/tactics"), TableHeading.words("Club", null),
                TableHeading.words("Contract", "The season it ends with, and the wage a year"),
                TableHeading.figures("Asking", null), TableHeading.figures("Their wage", null)));
        if (interest) {
            headings.add(TableHeading.words("Interest", "Your scouts' impression of whether they'd join you"));
        }
        return List.copyOf(headings);
    }

    private static TableHeading bestFirst(String heading, String means, String sort, String key, String order) {
        return new TableHeading(heading, means, "best first", sort + key,
                key.equals(order) ? TableHeading.DESCENDING : null, true);
    }

    /**
     * @return whether the search uses one of the finer filters, which the page folds away when none is in use: an
     * age, a wage, the scouts' impression or the least of a rating
     */
    static boolean refined(UserMarket.Search search) {
        return search.maxAge() > 0 || search.maxWage() > 0 || search.interest() != null
                || search.minimums().values().stream().anyMatch(least -> least > 0);
    }

    /**
     * @return what the club's money costs it in the market, in words, or null when it isn't rich enough to be asked more
     */
    static String wealthText(double wealth) {
        long percent = Math.round((wealth - 1) * 100);
        return percent <= 0 ? null
                : "Everyone knows what you have in the bank: players ask you " + percent
                + "% more in wages than they ask most clubs, your own players included when they renew, and clubs ask "
                + percent + "% more for their players.";
    }

    /**
     * @return the scouts' impression of every player found, if there are a few and it's the same for each, else null
     */
    static String sameInterest(List<Found> found) {
        List<String> interests = found.stream().map(Found::interest).distinct().toList();
        return found.size() > 1 && interests.size() == 1 ? interests.getFirst() : null;
    }

    /**
     * @return the search as the parameters that ask for it
     */
    private static Map<String, String> params(StatBook book, UserMarket.Search search) {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("search", "1");
        params.put("q", search.name() == null ? "" : search.name());
        params.put("role", search.role() == null ? "" : search.role());
        params.put("maxAge", String.valueOf(search.maxAge()));
        if (search.freeOnly()) {
            params.put("free", "true");
        }
        for (StatBook.Rating rating : book.searched()) {
            params.put(minimumParam(rating), String.valueOf(search.minimum(rating.key())));
        }
        for (StatBook.Trait trait : book.traits()) {
            String kind = search.kind(trait.key());
            params.put(traitParam(trait), kind == null ? "" : kind);
        }
        params.put("maxWage", String.valueOf(search.maxWage()));
        params.put("interest", search.interest() == null ? "" : search.interest().name());
        params.put("sort", search.order());
        return params;
    }

    private static String query(Map<String, String> params) {
        return params.entrySet().stream().map(e -> e.getKey() + "=" + encoded(e.getValue()))
                .collect(Collectors.joining("&"));
    }

    // Saved searches

    @PostMapping("/career/market/filters")
    public ModelAndView saveFilter(@RequestParam("filterName") String filterName, SearchForm form,
                                   @RequestParam Map<String, String> sent,
                                   HttpServletRequest request, HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        String name = filterName.strip();
        if (name.isEmpty() || name.length() > SavedFilter.LONGEST_NAME) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A filter's name is 1 to "
                    + SavedFilter.LONGEST_NAME + " characters");
        }
        // There's no career read here, and the market's ratings are the sport's
        StatBook book = market.ratings();
        UserMarket.Search search = form.toSearch(book, minimums(book, sent), traits(book, sent), order(form.sort()));
        try {
            club.saveFilter(clientId, new SavedFilter(name, search));
        } catch (IllegalStateException e) {
            return new ModelAndView("redirect:/career/market?" + query(params(book, search)) + "&full=true");
        }
        return new ModelAndView(CareerNotices.Done.FILTER_SAVED.redirect("/career/market?" + query(params(book, search))));
    }

    @PostMapping("/career/market/filters/delete")
    public ModelAndView deleteFilter(@RequestParam("filterName") String filterName, HttpServletRequest request,
                                     HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        SquadController.call(() -> {
            club.deleteFilter(clientId, filterName);
            return null;
        });
        return new ModelAndView(CareerNotices.Done.FILTER_DELETED.redirect("/career/market"));
    }

    /**
     * @return the key of the sport's part the search asks for, or null for any
     */
    private static String role(StatBook book, String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        return book.part(name).map(StatBook.Part::key)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "No role " + name));
    }

    /**
     * @return a number from the search to put back in its form, where nothing is asked for is left empty
     */
    private static String shown(long number) {
        return number > 0 ? String.valueOf(number) : "";
    }

    private static Scouting.Interest interest(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        try {
            return Scouting.Interest.valueOf(name);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No interest " + name);
        }
    }

    /**
     * @return how the search's choice of the least interest wanted is described, which takes in any keener
     */
    static String interestLabel(Scouting.Interest interest) {
        return switch (interest) {
            case KEEN -> "Keen";
            case MIGHT_LISTEN -> "Might listen, or keen";
            // Unlikely or keener is everyone, which the page offers as its own "Any" rather than as a choice
            case UNLIKELY -> "Any";
        };
    }

    /**
     * @return what the search can be put in order of, as its form offers them: the best overall, the sport's searched
     * ratings, the most promising and the youngest, then the sport's finer ratings
     */
    static List<String> orders(StatBook book) {
        List<String> orders = new ArrayList<>(List.of("ABILITY"));
        book.searched().forEach(r -> orders.add(r.key()));
        orders.addAll(List.of("POTENTIAL", "AGE"));
        book.finer().forEach(r -> orders.add(r.key()));
        return orders;
    }

    static String orderLabel(StatBook book, String order) {
        return switch (order) {
            case "ABILITY" -> "Ability";
            case "POTENTIAL" -> "Potential";
            case "AGE" -> "Youngest";
            default -> capitalised(book.scouting(order).orElseThrow().noun());
        };
    }

    private static String capitalised(String words) {
        return Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    static String windowText(Career career) {
        return windowText(career.week());
    }

    /**
     * @return what the transfer window allows in the week, as the user's market does
     */
    static String windowText(int week) {
        return TransferWindow.at(week).map(w -> switch (w) {
            case PRE_SEASON -> "The pre-season window is open. It shuts when the first week is played";
            case MID_SEASON -> TransferWindow.closing(week) ? "The mid-season window is in its last week"
                    : "The mid-season window is open. It shuts after week 13";
        }).orElse((TransferWindow.latest(week) == TransferWindow.MID_SEASON
                // Past the mid-season window, the next is the coming winter's, not this season's week 12
                ? "The mid-season window shut after week 13. The transfer window reopens in the pre-season"
                : "The transfer window is shut until the mid-season window opens in week "
                        + TransferWindow.MID_SEASON_OPENS)
                + ". Free agents can be signed at any time");
    }

    private Found found(StatBook book, UserMarket.Listing l) {
        return found(book, l, "ABILITY");
    }

    /**
     * @return the listing as a row of the results, with the finer rating they're in order of, if they are
     */
    private Found found(StatBook book, UserMarket.Listing l, String order) {
        Contract c = l.contract();
        String contract = c == null ? "Free agent" : CareerPages.contract(c);
        Player player = Cricketer.player(l.player());
        return new Found(l.player().id(), player.name(), l.role().label(), book.style(l.player()), l.player().age(),
                l.player().nationality(), l.player().overseas(), l.ability(),
                book.scoutCells(l.player()), l.player().potential(),
                l.club() == null ? "" : l.club(),
                c == null, contract, c != null && !c.fullTime(), c == null ? "" : CareerPages.pounds(l.value()),
                c == null ? "" : CareerPages.pounds(l.asking()), CareerPages.pounds(l.wage()),
                l.interest().label(), market.finer(order) ? market.rank(order, l.player()) : null,
                captaincy(player), captaincyInFull(player));
    }

    /**
     * @return the player's management and tactics, as the team sheet shows them, or a dash if nobody has rated their
     * captaincy, whose ratings would only be an average captain's stood in for theirs
     */
    static String captaincy(Player player) {
        return Team.captaincyRated(player)
                ? player.captaincy().management() + "/" + player.captaincy().tactics() : UNRATED_CAPTAINCY;
    }

    /**
     * @return how well the player would captain, in words, as the team sheet has it, or that nobody has rated it
     */
    static String captaincyInFull(Player player) {
        return Team.captaincyRated(player) ? SquadPickController.captaincyInFull(player) : "Not rated";
    }

    private List<Approach> approaches(Career career) {
        Clubs sides = new Clubs(clubs, career);
        return market.bids(career).stream().map(b -> new Approach(b.bid().playerId(), b.player(),
                sides.club(b.bid().buyerClubId()).name(), CareerPages.pounds(b.bid().fee()),
                CareerPages.pounds(b.value()), b.bid().fee(), Math.round(b.bid().fee() * UserMarket.SUGGESTED_COUNTER / 100) * 100)).toList();
    }

    private List<LoanLine> loans(Career career) {
        int me = career.userClub().orElseThrow();
        Map<Integer, String> names = career.market().names();
        Clubs sides = new Clubs(clubs, career);
        return market.loans(career).stream().map(l -> {
            boolean lent = l.parentClubId() == me;
            String player = names.getOrDefault(l.playerId(), "A player");
            return new LoanLine(l.playerId(), player, lent ? "Lent to" : "Borrowed from",
                    sides.club(lent ? l.borrowingClubId() : l.parentClubId()).name(), l.untilWeek(), l.wageShare(),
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
        if (!outcome.done()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, outcome.message());
        }
        // A bid accepted, or countered with what the bidder will pay, sells the player
        CareerNotices.Done done = action.equals("decline") ? CareerNotices.Done.BID_DECLINED
                : outcome.verdict() == Verdict.REJECT ? CareerNotices.Done.WALKED_AWAY : CareerNotices.Done.SOLD;
        return new ModelAndView(done.redirect("/career/market", id));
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
                               @RequestParam(name = "from", required = false) String from,
                               HttpServletRequest request, HttpServletResponse response) {
        Offer offered = wage == null || seasons == null ? null : new Offer(fee == null ? 0 : fee, wage, seasons,
                fullTime);
        String shown = notice == null ? null
                : notice.substring(0, Math.min(notice.length(), SquadController.LONGEST_NOTICE));
        return playerPage(id, shown, countered, offered, from, request, response);
    }

    /**
     * A player the user could sign or borrow, with the offer the form starts from.
     *
     * @param message   what became of the user's last offer, if there was one
     * @param countered whether the player came back with terms of his own, if there was an offer
     */
    record PlayerPage(CareerPages.Menu menu, PlayerPages.Profile profile, int id, Found found, boolean free,
                      String window, long fee, long wage, int seasons, boolean fullTime, boolean askedFullTime,
                      List<PlayerPages.WeekChoice> untilWeeks, String message, Boolean countered, BackLink back,
                      PlayerPages.Rivals rivals, PlayerPages.Awards awards) {
    }

    /**
     * @param offered what the user last offered, or the counter-offer to put in its place, which the page starts from
     */
    private ModelAndView playerPage(int id, String message, boolean countered, Offer offered, String from,
                                    HttpServletRequest request, HttpServletResponse response) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        Optional<ModelAndView> elsewhere = CareerPages.withClub(visit);
        if (elsewhere.isPresent()) {
            return elsewhere.get();
        }
        Career career = WomensSeason.forUser(visit.career().orElseThrow());
        UserMarket.Listing listing;
        try {
            listing = market.listing(career, id);
        } catch (IllegalArgumentException e) {
            throw Refusals.notFound(e);
        }
        int me = career.userClub().orElseThrow();
        if (listing.contract() != null && listing.contract().clubId() == me) {
            return new ModelAndView("redirect:/career/squad/player?id=" + id);
        }
        PersonalTerms asked = market.demand(career, id);
        Offer start = offered != null ? offered : new Offer(listing.asking(), asked.annualWage(), asked.seasons(),
                asked.fullTime());
        return PageModel.view("careerMarketPlayer", new PlayerPage(CareerPages.menu(CareerPages.Page.MARKET, career),
                PlayerPages.profile(career.sport().statBook(), listing.player(), listing.ability()), id, found(career.sport().statBook(), listing),
                listing.contract() == null, windowText(career), start.fee(), start.wage(), start.seasons(),
                start.fullTime(), asked.fullTime(), PlayerPages.weeks(career), message,
                message != null ? countered : null,
                BackLink.of(from, new BackLink("/career/market", "The market")), PlayerPages.rivals(career, id),
                        PlayerPages.awards(career, id)));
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
            return new ModelAndView(CareerNotices.Done.SIGNED.redirect("/career/squad", id, seasons));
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
            return new ModelAndView(CareerNotices.Done.BORROWED.redirect("/career/squad", id));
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
