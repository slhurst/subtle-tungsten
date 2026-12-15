package org.merrihurst.subtletungsten.league.market;

import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * How computer clubs trade. They work through the same {@link MarketBook} rules as the user, and never touch the
 * user's players except by bidding for them.
 */
public final class ComputerMarket {
    private static final int SIGNINGS_PER_ROUND = 2;
    private static final int CANDIDATES_TRIED = 8;
    private static final int TARGET_ROSTER = 22;
    /**
     * How far below its division's typical player a club in need will go for a free agent before it takes a stopgap.
     * It's as far as a club will go to fill a gap in the market ({@link #shop}).
     */
    static final int STOPGAP_MARGIN = 8;
    /**
     * A computer club releases a player only if his severance is at most its cash divided by this. Each release spends
     * cash, so the bar rises with every one, and a run of them can never take more than the club had.
     */
    private static final long SEVERANCE_CASH_DIVISOR = 2;
    private static final Comparator<LeaguePlayer> BEST_FIRST = Comparator
            .<LeaguePlayer>comparingInt(p -> PlayerValuation.ability(p.player())).reversed()
            .thenComparingInt(LeaguePlayer::id);

    private ComputerMarket() {
    }

    /**
     * One round of business in an open window. The pre-season window is long enough for several.
     *
     * @param week      the week, 0 in the off-season
     * @param userClubs the clubs the computer doesn't run
     */
    public static MarketRound trade(MarketState state, int week, Set<Integer> userClubs, RandomGenerator random) {
        return trade(state, week, userClubs, random, Stopgaps.NONE);
    }

    /**
     * Like {@link #trade(MarketState, int, Set, RandomGenerator)}, with players made for clubs that can't find good
     * enough free agents to make up their numbers.
     */
    public static MarketRound trade(MarketState state, int week, Set<Integer> userClubs, RandomGenerator random,
                                    Stopgaps stopgaps) {
        MarketBook book = MarketBook.open(state, week);
        if (TransferWindow.at(week).isEmpty()) {
            return new MarketRound(book.state(), List.of(), List.of());
        }
        List<Integer> computers = computerClubs(book, userClubs);
        Collections.shuffle(computers, random);
        for (int clubId : computers) {
            professionalise(book, clubId);
            trim(book, clubId, computers);
            shop(book, clubId, userClubs, week);
        }
        for (int clubId : computers) {
            lendYoungsters(book, clubId, computers, random);
        }
        computers.forEach(clubId -> fill(book, clubId, stopgaps));
        // Bids made in a window's last week would come too late to answer, so they aren't made
        List<Bid> bids = TransferWindow.closing(week) ? List.of() : approaches(book, computers, userClubs, random);
        return new MarketRound(book.state(), book.deals(), bids);
    }

    /**
     * Ends a season: computer clubs renew those they want, contracts run out, and any computer club left without a legal
     * roster signs free agents. The user renews their own beforehand, through {@link MarketBook#renew}, and calls
     * {@link #fillRoster} if they're still short when the next season starts.
     */
    public static SeasonEnd endSeason(MarketState state, Set<Integer> userClubs) {
        return endSeason(state, userClubs, Stopgaps.NONE);
    }

    /**
     * Like {@link #endSeason(MarketState, Set)}, with players made for clubs that can't find good enough free agents.
     */
    public static SeasonEnd endSeason(MarketState state, Set<Integer> userClubs, Stopgaps stopgaps) {
        MarketBook book = MarketBook.open(state, MarketRules.SEASON_WEEKS);
        List<Integer> computers = computerClubs(book, userClubs);
        // Loans end with the season, so they mustn't hide a player from their parent's renewals
        book.endLoans();
        computers.forEach(clubId -> renewSquad(book, clubId));
        book.expireContracts();
        MarketBook next = MarketBook.open(book.nextSeason(), 0);
        List<Integer> shortClubs = computers.stream().filter(clubId -> !fill(next, clubId, stopgaps)).toList();
        List<Deal> deals = new ArrayList<>(book.deals());
        deals.addAll(next.deals());
        return new SeasonEnd(next.state(), deals, shortClubs);
    }

    /**
     * Signs free agents until a club has a legal roster that can field a side, whatever its budget.
     *
     * @return whether it now has one; if not, there was nobody left to sign
     */
    public static boolean fillRoster(MarketBook book, int clubId) {
        return fill(book, clubId, Stopgaps.NONE);
    }

    /**
     * Like {@link #fillRoster(MarketBook, int)}, but a club takes one of the stopgaps rather than a free agent below
     * its level.
     */
    public static boolean fillRoster(MarketBook book, int clubId, Stopgaps stopgaps) {
        return fill(book, clubId, stopgaps);
    }

    /**
     * Sells a club in administration's most valuable players, cheaply, to whoever can take them, releasing any nobody
     * can, with no severance. It doesn't wait for a window.
     *
     * @param count     how many must go, if the club can spare them
     * @param userClubs the clubs the computer doesn't run, which aren't made to buy anyone
     */
    public static void forcedSale(MarketBook book, int clubId, int count, Set<Integer> userClubs) {
        List<Integer> buyers = book.clubs().stream()
                .filter(c -> c.clubId() != clubId && !userClubs.contains(c.clubId()))
                .sorted(Comparator.comparingLong(MarketClub::cash).reversed().thenComparingInt(MarketClub::clubId))
                .map(MarketClub::clubId)
                .toList();
        List<LeaguePlayer> dearest = book.ownPlayers(clubId).stream()
                .sorted(Comparator.<LeaguePlayer>comparingLong(p -> book.value(p.id())).reversed()
                        .thenComparingInt(LeaguePlayer::id))
                .toList();
        int sold = 0;
        for (LeaguePlayer player : dearest) {
            if (sold == count) {
                return;
            }
            if (!book.canSpare(clubId, player.id())) {
                continue;
            }
            if (!sell(book, player, buyers, book.value(player.id()) * 7 / 10)) {
                book.releaseUnpaid(player.id());
            }
            sold++;
        }
    }

    private static List<Integer> computerClubs(MarketBook book, Set<Integer> userClubs) {
        return new ArrayList<>(book.clubs().stream().map(MarketClub::clubId).filter(id -> !userClubs.contains(id))
                .sorted().toList());
    }

    /**
     * Renews expiring players, best first, until enough are staying on.
     */
    private static void renewSquad(MarketBook book, int clubId) {
        List<LeaguePlayer> own = book.ownPlayers(clubId).stream().sorted(BEST_FIRST).toList();
        int staying = (int) own.stream()
                .filter(p -> book.contract(p.id()).orElseThrow().expirySeason() > book.season()).count();
        boolean keeper = own.stream().anyMatch(p -> p.player().wicketkeeper()
                && book.contract(p.id()).orElseThrow().expirySeason() > book.season());
        for (LeaguePlayer player : own) {
            if (book.contract(player.id()).orElseThrow().expirySeason() > book.season()) {
                continue;
            }
            boolean wanted = staying < TARGET_ROSTER || !keeper && player.player().wicketkeeper();
            if (wanted && tryRenew(book, player.id())) {
                staying++;
                keeper |= player.player().wicketkeeper();
            }
        }
    }

    /**
     * Puts a promoted club's best part-timers on full-time contracts until it has the minimum, even over budget, since
     * it's obliged to. {@link #trade} does it for computer clubs; it's open to the caller for a user who hasn't.
     */
    public static void professionalise(MarketBook book, int clubId) {
        for (LeaguePlayer player : book.ownPlayers(clubId).stream().sorted(BEST_FIRST).toList()) {
            if (book.fullTimeShortfall(clubId) == 0) {
                return;
            }
            Contract contract = book.contract(player.id()).orElseThrow();
            if (!contract.fullTime() && book.unwilling(player.id(), clubId).isEmpty()) {
                book.extend(contract, book.demand(player.id(), clubId));
            }
        }
    }

    private static boolean tryRenew(MarketBook book, int playerId) {
        Contract contract = book.contract(playerId).orElseThrow();
        PersonalTerms terms = book.demand(playerId, contract.clubId());
        long bill = book.wageBill(contract.clubId()) - contract.annualWage() + terms.annualWage();
        if (book.unwilling(playerId, contract.clubId()).isPresent()
                || bill > book.club(contract.clubId()).wageBudget()) {
            return false;
        }
        book.renew(playerId, terms);
        return true;
    }

    /**
     * Gets a club back within its wage budget, selling those it uses least, or releasing them if nobody will buy and it
     * can afford their severance.
     */
    private static void trim(MarketBook book, int clubId, List<Integer> buyers) {
        // Only trade() calls this, so a window is open and selling like this is within the rules
        List<LeaguePlayer> fringe = new ArrayList<>(book.ownPlayers(clubId).stream().sorted(BEST_FIRST).toList());
        Collections.reverse(fringe);
        for (LeaguePlayer player : fringe) {
            if (book.wageBill(clubId) <= book.club(clubId).wageBudget()) {
                return;
            }
            boolean needed = book.club(clubId).division().professional()
                    && book.contract(player.id()).orElseThrow().fullTime()
                    && book.fullTimers(clubId) <= MarketRules.FULL_TIME_MINIMUM;
            if (!needed && book.canSpare(clubId, player.id())
                    && !sell(book, player, buyers, book.value(player.id()) * 9 / 10)
                    && book.severance(player.id()) <= book.club(clubId).cash() / SEVERANCE_CASH_DIVISOR) {
                book.release(player.id());
            }
        }
    }

    private static boolean sell(MarketBook book, LeaguePlayer player, List<Integer> buyers, long fee) {
        int seller = book.contract(player.id()).orElseThrow().clubId();
        for (int buyer : buyers) {
            Bid bid = new Bid(buyer, player.id(), fee);
            if (buyer != seller && book.saleBlock(bid).isEmpty() && affordsTerms(book, player.id(), buyer)) {
                book.complete(bid, book.demand(player.id(), buyer));
                return true;
            }
        }
        return false;
    }

    private static boolean affordsTerms(MarketBook book, int playerId, int clubId) {
        return book.unwilling(playerId, clubId).isEmpty()
                && book.wageBill(clubId) + book.demand(playerId, clubId).annualWage() <= book.club(clubId).wageBudget();
    }

    /**
     * Signs for need: the role the club is shortest of, or failing that someone clearly better than its weakest starter.
     * Free agents are held to a stricter standard (see {@link #wantsFreeAgent}), and each club signs at most one a round.
     */
    private static void shop(MarketBook book, int clubId, Set<Integer> userClubs, int week) {
        boolean freeAgentSigned = false;
        for (int signed = 0; signed < SIGNINGS_PER_ROUND; signed++) {
            List<LeaguePlayer> own = book.ownPlayers(clubId);
            Optional<SquadNeed> need = need(own);
            boolean shortHanded = own.size() < TARGET_ROSTER;
            int regular = starterStandard(own);
            double floor = need.isPresent() || shortHanded
                    ? book.typicalAbility(book.club(clubId).division()) - STOPGAP_MARGIN
                    : regular + 6;
            boolean mayTakeFreeAgent = !freeAgentSigned;
            // Lazily, so that only the best candidates are looked into
            Optional<DealType> signing = book.players().stream()
                    .filter(p -> PlayerValuation.ability(p.player()) >= floor)
                    // Anyone under contract, or a free agent the club wants if it hasn't signed one this round
                    .filter(p -> book.contract(p.id()).isPresent()
                            || (mayTakeFreeAgent && wantsFreeAgent(p, need.isPresent(), shortHanded, regular, week)))
                    .filter(p -> need.map(role -> SquadNeed.of(p.player()) == role).orElse(true))
                    .sorted(BEST_FIRST)
                    .filter(p -> available(book, p, clubId, userClubs))
                    .limit(CANDIDATES_TRIED)
                    .map(p -> acquire(book, p.id(), clubId))
                    .flatMap(Optional::stream)
                    .findFirst();
            if (signing.isEmpty()) {
                return;
            }
            freeAgentSigned |= signing.get() == DealType.FREE_SIGNING;
        }
    }

    /**
     * Whether a computer club goes for a free agent, which it does only to fill a gap in its roster or, once the user has
     * had a window to look at them, to make up its numbers or take someone better than its weakest regular. The
     * pre-season window opens with every player whose contract has just run out, and the computer's business is done
     * before the user sees it, so there a club signs a free agent only for a role it's short of. Otherwise the clubs
     * with room in their budgets would take the best of them before the user had a look, however much the boards let
     * them spend.
     *
     * @param needed      whether the player is of a role the club is short of
     * @param shortHanded whether the club has fewer players than it would like
     * @param regular     the ability of the club's weakest regular
     */
    static boolean wantsFreeAgent(LeaguePlayer player, boolean needed, boolean shortHanded, int regular, int week) {
        boolean midSeason = TransferWindow.at(week).filter(w -> w == TransferWindow.MID_SEASON).isPresent();
        return needed || (midSeason && (shortHanded || PlayerValuation.ability(player.player()) > regular));
    }

    private static Optional<SquadNeed> need(List<LeaguePlayer> own) {
        SquadNeed worst = null;
        double shortest = 0;
        for (SquadNeed role : SquadNeed.values()) {
            long have = own.stream().filter(p -> SquadNeed.of(p.player()) == role).count();
            double shortfall = (role.wanted() - have) / (double) role.wanted();
            if (shortfall > shortest) {
                worst = role;
                shortest = shortfall;
            }
        }
        return Optional.ofNullable(worst);
    }

    private static int starterStandard(List<LeaguePlayer> own) {
        return own.stream().sorted(BEST_FIRST).skip(10).findFirst()
                .map(p -> PlayerValuation.ability(p.player())).orElse(0);
    }

    private static boolean available(MarketBook book, LeaguePlayer player, int clubId, Set<Integer> userClubs) {
        Optional<Contract> contract = book.contract(player.id());
        if (contract.isPresent()) {
            Bid bid = new Bid(clubId, player.id(), book.askingPrice(player.id()));
            if (userClubs.contains(contract.get().clubId()) || book.transferBlock(bid).isPresent()) {
                return false;
            }
        }
        return !book.club(clubId).embargoed() && book.hasRoom(clubId) && affordsTerms(book, player.id(), clubId);
    }

    /**
     * A club pays at most this fraction of its wage bill, a year's, in one fee.
     */
    private static final long FEE_SHARE_OF_WAGES = 8;

    /**
     * @return the kind of deal that brought the player in, or empty if none could
     */
    private static Optional<DealType> acquire(MarketBook book, int playerId, int clubId) {
        // An earlier candidate's refusal changes nothing, but check again in case the budget has
        if (!affordsTerms(book, playerId, clubId)) {
            return Optional.empty();
        }
        PersonalTerms terms = book.demand(playerId, clubId);
        if (book.contract(playerId).isEmpty()) {
            return Optional.of(book.signFreeAgent(playerId, clubId, terms).type());
        }
        // Open at the player's value and meet the counter, leaving something in the bank
        BidResponse response = book.respondToBid(new Bid(clubId, playerId, book.value(playerId)));
        long fee = response.fee();
        if (response.verdict() == Verdict.REJECT) {
            fee = book.askingPrice(playerId);
        }
        // Rich clubs mustn't bid ever higher as their cash piles up, or fees would inflate: a fee is also held to a share
        // of what the club pays its players in a year
        long means = Math.min(book.club(clubId).cash() * 3 / 4, book.wageBill(clubId) / FEE_SHARE_OF_WAGES);
        if (fee > means) {
            return Optional.empty();
        }
        return Optional.of(book.transfer(new Bid(clubId, playerId, fee), terms).type());
    }

    /**
     * Sends surplus youngsters down to the National League to get a game.
     */
    private static void lendYoungsters(MarketBook book, int clubId, List<Integer> computers, RandomGenerator random) {
        if (!book.club(clubId).division().professional()) {
            return;
        }
        List<Integer> borrowers = new ArrayList<>(computers.stream()
                .filter(id -> !book.club(id).division().professional()).toList());
        Collections.shuffle(borrowers, random);
        List<LeaguePlayer> surplus = book.ownPlayers(clubId).stream().sorted(BEST_FIRST).skip(13)
                .filter(p -> p.age() <= 22).toList();
        for (LeaguePlayer player : surplus) {
            if (book.ownPlayers(clubId).size() <= MarketRules.MIN_ROSTER + 1) {
                return;
            }
            borrowers.stream()
                    .map(borrower -> new PlayerLoan(player.id(), clubId, borrower, Math.max(0, book.week()),
                            MarketRules.SEASON_WEEKS, 10, 0, true))
                    .filter(loan -> book.loanBlock(loan).isEmpty())
                    .findFirst()
                    .ifPresent(book::loan);
        }
    }

    /**
     * Signs players until the club has a legal roster: a youngster from its academy, or the best free agent at its level,
     * or failing that a stopgap if the free agents left are below it, or failing that the least good of the free agents
     * above it.
     */
    private static boolean fill(MarketBook book, int clubId, Stopgaps stopgaps) {
        while (true) {
            List<LeaguePlayer> own = book.ownPlayers(clubId);
            boolean keeperless = own.stream().noneMatch(p -> p.player().wicketkeeper());
            boolean foreign = own.stream().filter(p -> !p.overseas()).count() < MarketRules.MIN_HOME_PLAYERS;
            if (own.size() >= MarketRules.MIN_ROSTER && !keeperless && !foreign || !book.hasRoom(clubId)) {
                return !keeperless && !foreign && own.size() >= MarketRules.MIN_ROSTER;
            }
            Optional<LeaguePlayer> youngster = stopgaps.academy(clubId, keeperless);
            if (youngster.isPresent()) {
                book.promote(youngster.get(), clubId);
                continue;
            }
            double typical = book.typicalAbility(book.club(clubId).division());
            double ceiling = typical + 8;
            double floor = typical - STOPGAP_MARGIN;
            // The best of those at the club's level, or failing that the least good of the rest
            List<LeaguePlayer> candidates = book.freeAgents().stream()
                    .filter(p -> !keeperless || p.player().wicketkeeper())
                    .filter(p -> !foreign || !p.overseas())
                    .sorted(BEST_FIRST)
                    .toList();
            Optional<LeaguePlayer> signing = candidates.stream()
                    .filter(p -> PlayerValuation.ability(p.player()) <= ceiling).findFirst()
                    .or(() -> candidates.stream().reduce((_, worse) -> worse));
            if (signing.isEmpty() || PlayerValuation.ability(signing.get().player()) < floor) {
                Optional<LeaguePlayer> stopgap = stopgaps.find(clubId, keeperless, floor)
                        // Luck can leave a stopgap below the floor, and one no better than who's free is no use
                        .filter(made -> signing.isEmpty() || PlayerValuation.ability(made.player())
                                > PlayerValuation.ability(signing.get().player()));
                if (stopgap.isPresent()) {
                    book.signStopgap(stopgap.get(), clubId);
                    continue;
                }
            }
            if (signing.isEmpty()) {
                return false;
            }
            book.signInEmergency(signing.get().id(), clubId);
        }
    }

    /**
     * Bids from computer clubs for the user's players, each from a club the player would better and which can pay.
     */
    private static List<Bid> approaches(MarketBook book, List<Integer> computers, Set<Integer> userClubs,
                                        RandomGenerator random) {
        List<Bid> approaches = new ArrayList<>();
        for (int userClub : userClubs.stream().sorted().toList()) {
            for (LeaguePlayer player : book.ownPlayers(userClub).stream().sorted(BEST_FIRST).limit(5).toList()) {
                if (computers.isEmpty() || random.nextDouble() >= 0.2) {
                    continue;
                }
                int buyer = computers.get(random.nextInt(computers.size()));
                long fee = PlayerValuation.roundToHundred(book.value(player.id()) * (1 + random.nextDouble() / 2));
                Bid bid = new Bid(buyer, player.id(), fee);
                boolean wants = PlayerValuation.ability(player.player())
                        > starterStandard(book.ownPlayers(buyer));
                if (wants && book.transferBlock(bid).isEmpty() && affordsTerms(book, player.id(), buyer)) {
                    approaches.add(bid);
                }
            }
        }
        return approaches;
    }
}
