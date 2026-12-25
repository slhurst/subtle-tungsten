package org.merrihurst.career;

import org.merrihurst.career.board.Appointment;
import org.merrihurst.career.board.JobMarket;
import org.merrihurst.career.board.SeasonTargets;
import org.merrihurst.career.board.WageRequest;
import org.merrihurst.career.finance.ClubFinances;
import org.merrihurst.career.market.Bid;
import org.merrihurst.career.market.BidResponse;
import org.merrihurst.career.market.Deal;
import org.merrihurst.career.market.MarketBook;
import org.merrihurst.career.market.MarketState;
import org.merrihurst.career.market.PersonalTerms;
import org.merrihurst.career.market.PlayerLoan;
import org.merrihurst.career.market.PlayerValuation;
import org.merrihurst.career.market.TermsResponse;
import org.merrihurst.career.market.TransferWindow;
import org.merrihurst.career.market.Verdict;
import org.merrihurst.career.model.Contract;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.sport.Sport;
import org.merrihurst.career.sport.StatBook;
import org.merrihurst.career.world.ClubDirectory;
import org.merrihurst.career.world.ClubIds;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * The user's business in the transfer market: what they can see of it and the offers they make, bids for their players
 * they answer, and renewals, releases and loans. The computer clubs answer by the market's own rules. Like the engine it
 * holds no career: each call is given one and returns the next.
 * <p>
 * An offer that isn't settled says what the other side wants, so that the user can improve it and try again. A player
 * may take less than they ask, but offered too little {@value #PATIENCE} times in a week they stop haggling, which is
 * all that such an offer changes in the career.
 */
public final class UserMarket {

    /**
     * The most a bid for the user's player can be countered to, as a share of what was bid, before the buyer walks away.
     */
    static final double MOST_COUNTERED = 1.25;

    /**
     * How much more than their bid a page suggests asking a bidder for, which they'll pay.
     */
    public static final double SUGGESTED_COUNTER = 1.1;

    /**
     * How many offers a player turns down in a week before they stop haggling and hold out for all they ask.
     */
    public static final int PATIENCE = 3;

    /**
     * How many players a search shows.
     */
    public static final int MOST_LISTED = 40;

    private final ClubDirectory repository;

    /**
     * The sport's ratings, which a search asks for and orders by.
     */
    private final StatBook ratings;

    public UserMarket(ClubDirectory repository, Sport sport) {
        this.repository = repository;
        this.ratings = sport.statBook();
    }

    /**
     * What came of an offer.
     *
     * @param career       the career afterwards: changed if the business is {@code done}, or if a
     *                     player remembers being offered too little
     * @param verdict      the other side's answer
     * @param message      what to tell the user
     * @param counterFee   the fee they'd take, if they've countered on it
     * @param counterTerms the terms the player would sign, if they've countered on them
     */
    public record Outcome(Career career, boolean done, Verdict verdict, String message, Long counterFee,
                          PersonalTerms counterTerms) {

        static Outcome done(Career career, String message) {
            return new Outcome(career, true, Verdict.ACCEPT, message, null, null);
        }

        static Outcome refused(Career career, String message) {
            return new Outcome(career, false, Verdict.REJECT, message, null, null);
        }
    }

    /**
     * A player on the market, with what it would take to have him.
     *
     * @param club   the club that has him, or {@code null} for a free agent
     * @param asking the fee his club wants, or 0 for a free agent
     * @param wage   the wage he asks of the user's club
     * @param barred   why he won't join the user's club, if he won't, which the user isn't told until they ask him
     * @param interest what the user's scouts think of his interest in joining, which is what the user is told
     */
    public record Listing(LeaguePlayer player, StatBook.Part role, int ability, Integer clubId, String club,
                          Contract contract, long value, long asking, long wage, Optional<String> barred,
                          Scouting.Interest interest) {
    }

    /** The orders a search can have whatever the sport, beside its ratings: the best overall, the most promising and
     * the youngest first. */
    public static final List<String> ORDERS = List.of("ABILITY", "POTENTIAL", "AGE");

    /**
     * What a search is for. Everything is optional.
     *
     * @param name     part of the player's name
     * @param maxAge   the oldest wanted, or 0 for any
     * @param role     the key of the {@linkplain StatBook#parts() part} wanted, or {@code null} for any
     * @param freeOnly whether only players without a club are wanted
     * @param minimums the lowest figure wanted in each of the sport's {@linkplain StatBook#searched() searched}
     *                 ratings that has one, by the rating's key. A player for whom a rating means nothing, as keeping
     *                 doesn't for one who doesn't keep wicket, isn't found by a search with a minimum for it
     * @param order    what the results are put in order of, the best at it first: one of {@link #ORDERS} or the key
     *                 of a rating the sport searches by or a {@linkplain StatBook#finer() finer} one
     * @param interest the least interest in joining, as the user's scouts see it, of those wanted, or {@code null}
     *                 for any
     * @param maxWage  the most a year wanted to be paid in wages, by what the player {@linkplain #demand asks} of
     *                 the user's club, or 0 for any
     * @param traits   the kind wanted of each of the sport's {@linkplain StatBook#traits() traits} that has one, by
     *                 the trait's key: how a cricketer bowls, say. A search saved before there were traits has none
     */
    public record Search(String name, String role, int maxAge, boolean freeOnly, Map<String, Integer> minimums,
                         String order, Scouting.Interest interest, long maxWage, Map<String, String> traits) {

        public Search {
            order = order == null ? "ABILITY" : order;
            minimums = minimums == null ? Map.of() : Map.copyOf(minimums);
            traits = traits == null ? Map.of() : Map.copyOf(traits);
        }

        /**
         * A search that asks nothing of the sport's traits.
         */
        public Search(String name, String role, int maxAge, boolean freeOnly, Map<String, Integer> minimums,
                      String order, Scouting.Interest interest, long maxWage) {
            this(name, role, maxAge, freeOnly, minimums, order, interest, maxWage, Map.of());
        }

        /**
         * A search for players at any wage.
         */
        public Search(String name, String role, int maxAge, boolean freeOnly, Map<String, Integer> minimums,
                      String order, Scouting.Interest interest) {
            this(name, role, maxAge, freeOnly, minimums, order, interest, 0);
        }

        /**
         * A search with no minimum ratings or interest, the best players first.
         */
        public Search(String name, String role, int maxAge, boolean freeOnly) {
            this(name, role, maxAge, freeOnly, Map.of(), "ABILITY", null);
        }

        /**
         * @return the lowest figure wanted in the rating, or 0 for any
         */
        public int minimum(String key) {
            return minimums.getOrDefault(key, 0);
        }

        /**
         * @return the kind wanted of the trait, by its key, or {@code null} for any
         */
        public String kind(String trait) {
            return traits.get(trait);
        }

        boolean wants(LeaguePlayer player, StatBook book) {
            for (StatBook.Rating rating : book.searched()) {
                int least = minimum(rating.key());
                if (least <= 0) {
                    continue;
                }
                OptionalInt figure = book.scout(player, rating);
                if (figure.isEmpty() || figure.getAsInt() < least) {
                    return false;
                }
            }
            // A trait the sport no longer has, or a kind it no longer offers, kept in an old saved search, asks
            // nothing, as an old order falls back
            for (StatBook.Trait trait : book.traits()) {
                String kind = kind(trait.key());
                if (kind != null && trait.has(kind) && !book.is(player, trait, kind)) {
                    return false;
                }
            }
            return true;
        }
    }

    /**
     * @return whether the order is by one of the sport's finer ratings, which the search's results don't otherwise
     * show
     */
    public boolean finer(String order) {
        return ratings.finer().stream().anyMatch(r -> r.key().equals(order));
    }

    /**
     * @return the sport's ratings, which a search asks minimums of and may be in order of
     */
    public StatBook ratings() {
        return ratings;
    }

    /**
     * @return whether a search can be put in the order
     */
    public boolean orders(String order) {
        return ORDERS.contains(order) || ratings.scouting(order).isPresent();
    }

    /**
     * @return how far up a search in the order the player goes: the more the higher. A rating that means nothing for
     * them puts them last
     */
    public int rank(String order, LeaguePlayer player) {
        return switch (order) {
            case "ABILITY" -> PlayerValuation.ability(player);
            case "POTENTIAL" -> player.potential();
            case "AGE" -> -player.age();
            default -> ratings.scout(player, ratings.scouting(order).orElseThrow(
                    () -> new IllegalArgumentException("No order " + order))).orElse(-1);
        };
    }

    /**
     * @return how many of the user's players' contracts end with this season
     */
    public static int expiring(Career career) {
        return expiringPlayers(career).size();
    }

    /**
     * @return the ids of the user's players whose contracts end with this season
     */
    public static List<Integer> expiringPlayers(Career career) {
        OptionalInt club = career.userClub();
        if (club.isEmpty()) {
            return List.of();
        }
        return career.market().contracts().stream()
                .filter(c -> c.clubId() == club.getAsInt() && c.expirySeason() <= career.season())
                .map(Contract::playerId).toList();
    }

    /**
     * @return the window the market is in, if it's in one
     */
    public static Optional<TransferWindow> window(Career career) {
        return TransferWindow.at(career.week());
    }

    // Looking

    /**
     * @param cash     what the club can spend on fees
     * @param wageRoom what it can add to its wage bill before it breaks the board's budget
     * @param wealth   how much more than the going rate players and sellers ask of it, for how rich it is
     *                 ({@link org.merrihurst.career.market.Wealth}), from 1
     */
    public record Means(long cash, long wageRoom, double wealth) {
    }

    public Means means(Career career) {
        int me = club(career);
        MarketBook book = open(career);
        return new Means(book.club(me).cash(), book.club(me).wageBudget() - book.wageBill(me), book.wealth(me));
    }

    /**
     * A bid for one of the user's players, and what the player is worth.
     */
    public record Bidding(Bid bid, String player, long value) {
    }

    /**
     * @return the bids waiting for an answer, the highest first
     */
    public List<Bidding> bids(Career career) {
        MarketBook book = open(career);
        return career.squads().desk().approaches().stream()
                .map(b -> new Bidding(b, book.player(b.playerId()).name(), book.value(b.playerId())))
                .toList();
    }

    /**
     * @return the players who match, in the search's order, as the user's club would find them
     */
    public List<Listing> search(Career career, Search search) {
        return search(career, search, MOST_LISTED);
    }

    /**
     * @param limit the most to return
     */
    public List<Listing> search(Career career, Search search, int limit) {
        int me = club(career);
        MarketBook book = open(career);
        String name = search.name() == null ? "" : search.name().trim().toLowerCase();
        record Candidate(LeaguePlayer player, int rank, int ability) {
        }
        List<Candidate> found = new ArrayList<>();
        // A search is checked as it's asked, but one saved for a sport whose ratings have since changed falls back
        String order = orders(search.order()) ? search.order() : "ABILITY";
        for (LeaguePlayer player : book.state().players()) {
            Optional<Contract> contract = book.contract(player.id());
            if (contract.isPresent() && contract.get().clubId() == me
                    || search.freeOnly() && contract.isPresent()
                    || search.maxAge() > 0 && player.age() > search.maxAge()
                    || !name.isEmpty() && !player.name().toLowerCase().contains(name)
                    || search.role() != null && !ratings.part(player).key().equals(search.role())
                    || !search.wants(player, ratings)
                    || search.maxWage() > 0 && book.demand(player.id(), me).annualWage() > search.maxWage()
                    || search.interest() != null && !Scouting.impression(career, book, player.id(), me)
                    .atLeast(search.interest())) {
                continue;
            }
            found.add(new Candidate(player, rank(order, player), PlayerValuation.ability(player)));
        }
        // What a listing costs to work out (values, asking prices, terms) is spent on those shown only
        return found.stream().sorted(Comparator.comparingInt(Candidate::rank).reversed()
                        .thenComparing(Comparator.comparingInt(Candidate::ability).reversed())
                        .thenComparingInt(c -> c.player().id())).limit(limit)
                .map(c -> listing(career, book, c.player(), me)).toList();
    }

    public Listing listing(Career career, int playerId) {
        MarketBook book = open(career);
        return listing(career, book, book.player(playerId), club(career));
    }

    private Listing listing(Career career, MarketBook book, LeaguePlayer player, int me) {
        Optional<Contract> contract = book.contract(player.id());
        Integer club = contract.map(Contract::clubId).orElse(null);
        return new Listing(player, ratings.part(player), PlayerValuation.ability(player), club,
                // A woman's club is a side, which only the career's own view of the clubs can name
                club == null ? null : new Clubs(repository, career).club(club).name(), contract.orElse(null), book.value(player.id()),
                club == null ? 0 : book.askingPrice(player.id(), me), book.demand(player.id(), me).annualWage(),
                book.unwilling(player.id(), me), Scouting.impression(career, book, player.id(), me));
    }

    /**
     * @return what the player asks of the user's club
     */
    public PersonalTerms demand(Career career, int playerId) {
        return open(career).demand(playerId, club(career));
    }

    // The board

    /**
     * Asks the user's board for a bigger wage budget, which it answers by {@link WageRequest}.
     */
    public Outcome askForWages(Career career) {
        int me = club(career);
        Optional<SeasonTargets> targets = career.management().targetsFor(me);
        Optional<Appointment> held = career.management().appointment(me);
        if (targets.isEmpty() || held.isEmpty()) {
            return Outcome.refused(career, "The board hasn't set a budget yet");
        }
        ClubFinances finances = career.money().finances().get(ClubIds.clubOf(me));
        WageRequest.Answer answer = WageRequest.ask(targets.get(), held.get().confidence(), finances.balance(),
                finances.embargoed(), career.week());
        if (!answer.granted()) {
            return Outcome.refused(career, answer.refusal());
        }
        SeasonTargets raised = answer.targets();
        List<SeasonTargets> all = career.management().targets().stream()
                .map(t -> t.clubId() == me ? raised : t).toList();
        String message = "The board has raised your wage budget to " + Transfers.pounds(raised.wageBudget())
                + " a year, and now wants a finish of " + BoardReport.ordinal(raised.targetFinish()) + " or better";
        return Outcome.done(career.withManagement(JobMarket.withTargets(career.management(), all))
                .withNews(List.of(new NewsItem(career.season(), career.week(), message))), message);
    }

    // Buying

    /**
     * An offer for a player: a fee to the club that has him, if any, and the terms he'd sign.
     */
    public Outcome offer(Career career, int playerId, long fee, PersonalTerms terms) {
        if (fee < 0 || terms.annualWage() < 0) {
            return Outcome.refused(career, "A fee or a wage can't be negative");
        }
        int me = club(career);
        MarketBook book = open(career);
        if (book.contract(playerId).isEmpty()) {
            return signFree(career, book, playerId, terms);
        }
        Bid bid = new Bid(me, playerId, fee);
        BidResponse response = book.respondToBid(bid);
        if (response.verdict() == Verdict.REJECT) {
            return Outcome.refused(career, response.reason());
        }
        if (response.verdict() == Verdict.COUNTER) {
            return new Outcome(career, false, Verdict.COUNTER, "Their club wants " + Transfers.pounds(response.fee()),
                    response.fee(), null);
        }
        TermsResponse asked = answer(career, book, playerId, terms);
        if (asked.verdict() != Verdict.ACCEPT) {
            return refusedTerms(career, playerId, asked);
        }
        try {
            return done(career, book, List.of(book.transfer(bid, asked.terms())));
        } catch (IllegalStateException e) {
            return Outcome.refused(career, e.getMessage());
        }
    }

    private Outcome signFree(Career career, MarketBook book, int playerId, PersonalTerms terms) {
        TermsResponse asked = answer(career, book, playerId, terms);
        if (asked.verdict() != Verdict.ACCEPT) {
            return refusedTerms(career, playerId, asked);
        }
        try {
            return done(career, book, List.of(book.signFreeAgent(playerId, club(career), asked.terms())));
        } catch (IllegalStateException e) {
            return Outcome.refused(career, e.getMessage());
        }
    }

    /**
     * The player's answer to the user's terms. One who's been pushed too far this week takes nothing under what they
     * ask.
     */
    private TermsResponse answer(Career career, MarketBook book, int playerId, PersonalTerms terms) {
        int me = club(career);
        TermsResponse response = book.respondToTerms(playerId, me, terms);
        PersonalTerms asked = book.demand(playerId, me);
        boolean haggling = aboutWages(response) && terms.annualWage() < asked.annualWage();
        return haggling && lowOffers(career, playerId) >= PATIENCE
                ? new TermsResponse(Verdict.COUNTER,
                new PersonalTerms(asked.annualWage(), terms.seasons(), terms.fullTime()), "They've stopped haggling")
                : response;
    }

    /** Whether the wage was what the answer turned on, rather than whether they'd join at all. */
    private static boolean aboutWages(TermsResponse response) {
        return response.verdict() != Verdict.REJECT || MarketBook.WAGE_TOO_LOW.equals(response.reason());
    }

    private static int lowOffers(Career career, int playerId) {
        return career.squads().desk().lowOffers(playerId, career.season(), career.week());
    }

    /**
     * Says no, remembering an offer that was too low: the career returned has changed if it was.
     */
    private Outcome refusedTerms(Career career, int playerId, TermsResponse response) {
        if (!aboutWages(response)) {
            return Outcome.refused(career, response.reason());
        }
        // Once they've stopped haggling there's nothing more to remember, so nothing to save
        Career pushed = lowOffers(career, playerId) >= PATIENCE ? career : career.withSquads(career.squads().withDesk(
                career.squads().desk().withLowOffer(playerId, career.season(), career.week())));
        if (lowOffers(pushed, playerId) >= PATIENCE) {
            PersonalTerms asked = demand(pushed, playerId);
            PersonalTerms terms = response.terms() == null ? asked
                    : new PersonalTerms(asked.annualWage(), response.terms().seasons(), response.terms().fullTime());
            return new Outcome(pushed, false, Verdict.COUNTER, "The player has had enough of haggling, and this week"
                    + " will only sign for " + Transfers.pounds(terms.annualWage()) + " a year", null, terms);
        }
        return response.verdict() == Verdict.COUNTER
                ? new Outcome(pushed, false, Verdict.COUNTER,
                "The player wants " + Transfers.pounds(response.terms().annualWage()) + " a year", null,
                response.terms())
                : Outcome.refused(pushed, response.reason());
    }

    // Our own players

    /**
     * Gives one of the user's players new terms.
     */
    public Outcome renew(Career career, int playerId, PersonalTerms terms) {
        int me = club(career);
        MarketBook book = open(career);
        if (book.contract(playerId).filter(c -> c.clubId() == me).isEmpty()) {
            return Outcome.refused(career, "They aren't your player");
        }
        if (career.squads().dressingRoom().wantsAway(playerId)) {
            return Outcome.refused(career, "They want to leave and won't sign a new contract");
        }
        TermsResponse asked = answer(career, book, playerId, terms);
        if (asked.verdict() != Verdict.ACCEPT) {
            return refusedTerms(career, playerId, asked);
        }
        try {
            return done(career, book, List.of(book.renew(playerId, asked.terms())));
        } catch (IllegalStateException e) {
            return Outcome.refused(career, e.getMessage());
        }
    }

    /**
     * What releasing one of the user's players would cost this week, to show before they do it.
     *
     * @throws IllegalArgumentException if he isn't one of theirs
     */
    public long severance(Career career, int playerId) {
        int me = club(career);
        MarketBook book = open(career);
        if (book.contract(playerId).filter(c -> c.clubId() == me).isEmpty()) {
            throw new IllegalArgumentException("They aren't your player");
        }
        return book.severance(playerId);
    }

    /**
     * Lets one of the user's players go, paying him his {@linkplain MarketBook#severance severance}.
     */
    public Outcome release(Career career, int playerId) {
        int me = club(career);
        MarketBook book = open(career);
        if (book.contract(playerId).filter(c -> c.clubId() == me).isEmpty()) {
            return Outcome.refused(career, "They aren't your player");
        }
        try {
            return done(career, book, List.of(book.release(playerId)));
        } catch (IllegalStateException e) {
            return Outcome.refused(career, e.getMessage());
        }
    }

    // The academy

    /**
     * Brings a youngster up from the user's academy onto a youth contract, which needs only room in the roster.
     */
    public Outcome promote(Career career, int playerId) {
        int me = club(career);
        Optional<LeaguePlayer> youngster = career.squads().academy().of(me).stream()
                .filter(p -> p.id() == playerId).findFirst();
        if (youngster.isEmpty()) {
            return Outcome.refused(career, "They aren't in your academy");
        }
        MarketBook book = open(career);
        try {
            Deal deal = book.promote(youngster.get(), me);
            Career out = career.withSquads(career.squads().withAcademy(
                    career.squads().academy().promoted(playerId, me)));
            return done(out, book, List.of(deal));
        } catch (IllegalStateException e) {
            return Outcome.refused(career, e.getMessage());
        }
    }

    /**
     * Lets a youngster go from the user's academy, which costs nothing as they have no contract. They become a
     * free agent.
     */
    public Outcome letGo(Career career, int playerId) {
        int me = club(career);
        Optional<LeaguePlayer> youngster = career.squads().academy().of(me).stream()
                .filter(p -> p.id() == playerId).findFirst();
        if (youngster.isEmpty()) {
            return Outcome.refused(career, "They aren't in your academy");
        }
        MarketState market = career.market();
        List<LeaguePlayer> players = new ArrayList<>(market.players());
        players.add(youngster.get());
        String message = youngster.get().name() + " has left your academy";
        Career out = career.withSquads(career.squads().withAcademy(career.squads().academy().without(playerId)))
                .withMarket(new MarketState(market.season(), players, market.clubs(), market.contracts(),
                        market.loans()))
                .withNews(List.of(new NewsItem(career.season(), career.week(), message)));
        return Outcome.done(out, message);
    }

    // Loans

    /**
     * Asks another club to lend the user a player.
     *
     * @param untilWeek the last week the loan covers
     */
    public Outcome borrow(Career career, int playerId, int wageShare, long fee, int untilWeek, boolean recallable) {
        int me = club(career);
        MarketBook book = open(career);
        Optional<Contract> contract = book.contract(playerId);
        if (contract.isEmpty() || contract.get().clubId() == me) {
            return Outcome.refused(career, "They aren't another club's player");
        }
        PlayerLoan request = new PlayerLoan(playerId, contract.get().clubId(), me, Math.max(0, career.week()),
                untilWeek, wageShare, fee, recallable);
        BidResponse response = book.respondToLoan(request);
        if (response.verdict() != Verdict.ACCEPT) {
            return Outcome.refused(career, response.reason());
        }
        try {
            return done(career, book, List.of(book.loan(request)));
        } catch (IllegalStateException e) {
            return Outcome.refused(career, e.getMessage());
        }
    }

    /**
     * Lends one of the user's players to a club, which takes him if the rules allow.
     */
    public Outcome lendOut(Career career, int playerId, int borrower, int wageShare, long fee, int untilWeek,
                           boolean recallable) {
        int me = club(career);
        MarketBook book = open(career);
        if (book.contract(playerId).filter(c -> c.clubId() == me).isEmpty()) {
            return Outcome.refused(career, "They aren't your player");
        }
        if (!career.competition().divisions().containsKey(borrower) || borrower == me) {
            return Outcome.refused(career, "There's no such club to lend to");
        }
        PlayerLoan loan = new PlayerLoan(playerId, me, borrower, Math.max(0, career.week()), untilWeek, wageShare, fee,
                recallable);
        Optional<String> block = book.loanBlock(loan);
        if (block.isPresent()) {
            return Outcome.refused(career, block.get());
        }
        try {
            return done(career, book, List.of(book.loan(loan)));
        } catch (IllegalStateException e) {
            return Outcome.refused(career, e.getMessage());
        }
    }

    /**
     * Brings one of the user's players back from a loan, if it allows.
     */
    public Outcome recall(Career career, int playerId) {
        int me = club(career);
        MarketBook book = open(career);
        if (book.loanOf(playerId).filter(l -> l.parentClubId() == me).isEmpty()) {
            return Outcome.refused(career, "They aren't on loan from you");
        }
        try {
            return done(career, book, List.of(book.recall(playerId)));
        } catch (IllegalStateException e) {
            return Outcome.refused(career, e.getMessage());
        }
    }

    /**
     * @return the loans the user's club is party to that are still running, lent out and borrowed
     */
    public List<PlayerLoan> loans(Career career) {
        int me = club(career);
        return open(career).state().loans().stream()
                .filter(l -> l.parentClubId() == me || l.borrowingClubId() == me).toList();
    }

    // Bids for the user's players

    /**
     * Accepts a bid for one of the user's players, which the buyer pays and then signs the player on the terms he asks.
     */
    public Outcome accept(Career career, int playerId) {
        Bid bid = approach(career, playerId);
        return sell(career, bid);
    }

    /**
     * Asks the bidder for more. They'll pay up to a quarter over their bid; asking more than that sends them away.
     */
    public Outcome counter(Career career, int playerId, long fee) {
        Bid bid = approach(career, playerId);
        if (fee <= bid.fee()) {
            return sell(career, bid);
        }
        if (fee > bid.fee() * MOST_COUNTERED) {
            Career withdrawn = withdrawn(career, playerId).withNews(List.of(new NewsItem(career.season(),
                    career.week(), new Clubs(repository, career).club(bid.buyerClubId()).name() + " have walked away from the talks for "
                    + name(career, playerId))));
            return new Outcome(withdrawn, true, Verdict.REJECT, "They won't pay that, and have walked away", null,
                    null);
        }
        return sell(career, new Bid(bid.buyerClubId(), playerId, fee));
    }

    /**
     * Turns a bid for one of the user's players down.
     */
    public Outcome decline(Career career, int playerId) {
        Bid bid = approach(career, playerId);
        Career declined = withdrawn(career, playerId).withNews(List.of(new NewsItem(career.season(), career.week(),
                "You turned down " + new Clubs(repository, career).club(bid.buyerClubId()).name() + "'s bid for "
                        + name(career, playerId))));
        return Outcome.done(declined, "You turned the bid down");
    }

    private Outcome sell(Career career, Bid bid) {
        MarketBook book = open(career);
        try {
            Deal deal = book.transfer(bid, book.demand(bid.playerId(), bid.buyerClubId()));
            Outcome done = done(career, book, List.of(deal));
            return new Outcome(withdrawn(done.career(), bid.playerId()), true, Verdict.ACCEPT, done.message(), null,
                    null);
        } catch (IllegalStateException e) {
            return Outcome.refused(career, e.getMessage());
        }
    }

    private static Career withdrawn(Career career, int playerId) {
        Desk desk = career.squads().desk();
        return career.withSquads(career.squads().withDesk(desk.withApproaches(
                desk.approaches().stream().filter(b -> b.playerId() != playerId).toList())));
    }

    private static Bid approach(Career career, int playerId) {
        return career.squads().desk().approaches().stream().filter(b -> b.playerId() == playerId).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Nobody is bidding for that player"));
    }

    // Workings

    private static int club(Career career) {
        return career.userClub().orElseThrow(() -> new IllegalStateException("You have no club"));
    }

    private static MarketBook open(Career career) {
        return MarketBook.open(Treasury.sync(career), career.sport().squads(), career.week());
    }

    private String name(Career career, int playerId) {
        return career.market().names().getOrDefault(playerId, "a player");
    }

    /**
     * Makes the deals the career's: the market as it now is, the fees in the books and the news.
     */
    private Outcome done(Career career, MarketBook book, List<Deal> deals) {
        Career moved = DressingRooms.signed(career, book, deals).withMarket(book.state())
                .withMoney(Treasury.postDeals(career.money(), deals, career.season(), career.week()));
        List<NewsItem> news = Transfers.news(moved, deals, career.week());
        String message = news.isEmpty() ? "Done" : news.getFirst().text();
        return Outcome.done(moved.withNews(news), message);
    }
}
