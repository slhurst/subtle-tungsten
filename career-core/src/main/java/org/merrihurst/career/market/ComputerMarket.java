package org.merrihurst.career.market;

import org.merrihurst.career.model.Contract;
import org.merrihurst.career.model.Difficulty;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.model.SquadPlace;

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
    /**
     * The share of its wage budget a computer club means to spend. It pays above what players ask until its squad, at
     * the wages it offers, would cost this much of it, short of all of it so that a leaner season's budget isn't
     * broken at once.
     */
    static final double SPENDING_SHARE = 0.8;
    /**
     * The most over what a player asks that a club pays, however rich. It's high enough for a rich club's wage bill to
     * reach its board's budget, which counts a share of its bank balance, so that a surplus goes on its players rather
     * than piling up in the bank (see {@code docs/league.md}, "Spending a surplus").
     */
    static final double MOST_PREMIUM = 2.5;
    /**
     * The premium at which a club signs for its smallest upgrade. A premium above it only pays the same players more,
     * so a club's money keeps its side together without buying it ever more of the best.
     */
    static final double UPGRADE_PREMIUM = 1.5;
    /** How much better than its weakest regular a club paying the going rate wants a signing to be. */
    static final int PLAIN_UPGRADE = 6;
    /** How much better a club with the most to spend wants a signing to be. */
    static final int RICHEST_UPGRADE = 3;
    private static final Comparator<LeaguePlayer> BEST_FIRST = Comparator
            .<LeaguePlayer>comparingInt(PlayerValuation::ability).reversed()
            .thenComparingInt(LeaguePlayer::id);

    private ComputerMarket() {
    }

    /**
     * One round of business in an open window. The pre-season window is long enough for several.
     *
     * @param week      the week, 0 in the off-season
     * @param userClubs the clubs the computer doesn't run
     */
    public static MarketRound trade(MarketState state, SquadSizes squads, int week, Set<Integer> userClubs,
                                    RandomGenerator random) {
        return trade(state, squads, week, userClubs, random, Stopgaps.NONE);
    }

    /**
     * Like {@link #trade(MarketState, SquadSizes, int, Set, RandomGenerator)}, with players made for clubs that can't
     * find good enough free agents to make up their numbers.
     */
    public static MarketRound trade(MarketState state, SquadSizes squads, int week, Set<Integer> userClubs,
                                    RandomGenerator random, Stopgaps stopgaps) {
        return trade(state, squads, week, userClubs, random, stopgaps, Difficulty.NORMAL);
    }

    /**
     * Like {@link #trade(MarketState, SquadSizes, int, Set, RandomGenerator, Stopgaps)}, with clubs that judge players
     * as well as the difficulty says (see {@link MarketJudgement}).
     */
    public static MarketRound trade(MarketState state, SquadSizes squads, int week, Set<Integer> userClubs,
                                    RandomGenerator random, Stopgaps stopgaps, Difficulty difficulty) {
        MarketBook book = MarketBook.open(state, squads, week);
        if (TransferWindow.at(week).isEmpty()) {
            return new MarketRound(book.state(), List.of(), List.of());
        }
        List<Integer> computers = computerClubs(book, userClubs);
        Collections.shuffle(computers, random);
        for (int clubId : computers) {
            professionalise(book, clubId);
            // One order for the club's whole turn, so that each player's worth is judged once
            Comparator<LeaguePlayer> judged = MarketJudgement.bestFirst(clubId, difficulty);
            trim(book, clubId, computers, judged);
            shop(book, clubId, userClubs, week, judged);
            seekCaptain(book, clubId, userClubs, week, difficulty, judged);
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
    public static SeasonEnd endSeason(MarketState state, SquadSizes squads, Set<Integer> userClubs) {
        return endSeason(state, squads, userClubs, Stopgaps.NONE);
    }

    /**
     * Like {@link #endSeason(MarketState, SquadSizes, Set)}, with players made for clubs that can't find good enough
     * free agents.
     */
    public static SeasonEnd endSeason(MarketState state, SquadSizes squads, Set<Integer> userClubs, Stopgaps stopgaps) {
        return endSeason(state, squads, userClubs, stopgaps, Difficulty.NORMAL);
    }

    /**
     * Like {@link #endSeason(MarketState, SquadSizes, Set, Stopgaps)}, with clubs that judge whom to renew as well as the
     * difficulty says.
     */
    public static SeasonEnd endSeason(MarketState state, SquadSizes squads, Set<Integer> userClubs, Stopgaps stopgaps,
                                      Difficulty difficulty) {
        MarketBook book = MarketBook.open(state, squads, MarketRules.SEASON_WEEKS);
        List<Integer> computers = computerClubs(book, userClubs);
        // Loans end with the season, so they mustn't hide a player from their parent's renewals
        book.endLoans();
        computers.forEach(clubId -> renewSquad(book, clubId, MarketJudgement.bestFirst(clubId, difficulty)));
        book.expireContracts();
        MarketBook next = MarketBook.open(book.nextSeason(), squads, 0);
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
    private static void renewSquad(MarketBook book, int clubId, Comparator<LeaguePlayer> judged) {
        List<LeaguePlayer> own = book.ownPlayers(clubId).stream().sorted(judged).toList();
        int staying = (int) own.stream()
                .filter(p -> book.contract(p.id()).orElseThrow().expirySeason() > book.season()).count();
        boolean keeper = own.stream().anyMatch(p -> p.athlete().essential()
                && book.contract(p.id()).orElseThrow().expirySeason() > book.season());
        double premium = premium(book, clubId);
        for (LeaguePlayer player : own) {
            if (book.contract(player.id()).orElseThrow().expirySeason() > book.season()) {
                continue;
            }
            boolean wanted = staying < book.squads().target() || !keeper && player.athlete().essential();
            if (wanted && tryRenew(book, player.id(), premium)) {
                staying++;
                keeper |= player.athlete().essential();
            }
        }
    }

    /**
     * Puts a promoted club's best part-timers on full-time contracts until it has the minimum, even over budget, since
     * it's obliged to. {@link #trade} does it for computer clubs; it's open to the caller for a user who hasn't.
     */
    public static void professionalise(MarketBook book, int clubId) {
        // A going rate depends on the division, not the contract, so extending one doesn't change the premium
        double premium = premium(book, clubId);
        for (LeaguePlayer player : book.ownPlayers(clubId).stream().sorted(BEST_FIRST).toList()) {
            if (book.fullTimeShortfall(clubId) == 0) {
                return;
            }
            Contract contract = book.contract(player.id()).orElseThrow();
            if (!contract.fullTime() && book.unwilling(player.id(), clubId).isEmpty()) {
                book.extend(contract, offer(book, player.id(), clubId, premium));
            }
        }
    }

    private static boolean tryRenew(MarketBook book, int playerId, double premium) {
        Contract contract = book.contract(playerId).orElseThrow();
        PersonalTerms terms = offer(book, playerId, contract.clubId(), premium);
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
    private static void trim(MarketBook book, int clubId, List<Integer> buyers, Comparator<LeaguePlayer> judged) {
        // Only trade() calls this, so a window is open and selling like this is within the rules
        List<LeaguePlayer> fringe = new ArrayList<>(book.ownPlayers(clubId).stream().sorted(judged).toList());
        Collections.reverse(fringe);
        for (LeaguePlayer player : fringe) {
            if (book.wageBill(clubId) <= book.club(clubId).wageBudget()) {
                return;
            }
            boolean needed = book.club(clubId).division().professional()
                    && book.contract(player.id()).orElseThrow().fullTime()
                    && book.fullTimers(clubId) <= book.squads().fullTimeMinimum();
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
            PersonalTerms terms = book.demand(player.id(), buyer);
            if (buyer != seller && book.saleBlock(bid).isEmpty() && affordsTerms(book, player.id(), buyer, terms)) {
                book.complete(bid, terms);
                return true;
            }
        }
        return false;
    }

    private static boolean affordsTerms(MarketBook book, int playerId, int clubId, PersonalTerms terms) {
        return book.unwilling(playerId, clubId).isEmpty()
                && book.wageBill(clubId) + terms.annualWage() <= book.club(clubId).wageBudget();
    }

    /**
     * How far over what players ask a computer club pays: as far as it takes for its squad, at those wages, to cost
     * {@link #SPENDING_SHARE} of its budget, and no further than {@link #MOST_PREMIUM}. A rich club so spends its money
     * on its players, which a player asking the same of every club in a division would otherwise leave in the bank, and
     * a player it has paid above the going rate asks as much again of whoever would take him from it
     * ({@link MarketBook#demand}), so the better offer keeps him.
     */
    static double premium(MarketBook book, int clubId) {
        long going = 0;
        for (LeaguePlayer player : book.ownPlayers(clubId)) {
            going += book.goingRate(player.id(), clubId).annualWage();
        }
        return going <= 0 ? 1 : Math.clamp(SPENDING_SHARE * book.club(clubId).wageBudget() / going, 1, MOST_PREMIUM);
    }

    /**
     * How much better than its weakest regular a player must be for a club to sign him when it isn't short: a clear
     * upgrade for a club paying the going rate, and less of one the more money it has to spend, down to
     * {@link #RICHEST_UPGRADE} for a club whose premium is {@link #UPGRADE_PREMIUM} or more, so that a rich club spends
     * its budget on better players rather than only on paying the same ones more. It moves in whole points, as abilities do.
     */
    static int upgradeMargin(double premium) {
        double room = Math.min(1, (premium - 1) / (UPGRADE_PREMIUM - 1));
        return (int) Math.round(PLAIN_UPGRADE - (PLAIN_UPGRADE - RICHEST_UPGRADE) * room);
    }

    /**
     * @return the going rate for the player raised by the club's premium, or what he asks if that's more. The premium is
     * on the going rate, not on what he's paid now, or a player passed between rich clubs would cost more each time
     */
    static PersonalTerms offer(MarketBook book, int playerId, int clubId, double premium) {
        PersonalTerms asked = book.demand(playerId, clubId);
        long raised = PlayerValuation.roundToHundred(book.goingRate(playerId, clubId).annualWage() * premium);
        return new PersonalTerms(Math.max(asked.annualWage(), raised), asked.seasons(), asked.fullTime());
    }

    /**
     * Signs for need: the role the club is shortest of, or failing that someone clearly better than its weakest starter.
     * Free agents are held to a stricter standard (see {@link #wantsFreeAgent}), and each club signs at most one a round.
     */
    private static void shop(MarketBook book, int clubId, Set<Integer> userClubs, int week,
                             Comparator<LeaguePlayer> judged) {
        boolean freeAgentSigned = false;
        for (int signed = 0; signed < SIGNINGS_PER_ROUND; signed++) {
            List<LeaguePlayer> own = book.ownPlayers(clubId);
            Optional<SquadPlace> need = need(book, own);
            boolean shortHanded = own.size() < book.squads().target();
            int regular = starterStandard(book, own);
            double premium = premium(book, clubId);
            double floor = need.isPresent() || shortHanded
                    ? book.typicalAbility(book.club(clubId).division()) - STOPGAP_MARGIN
                    : regular + upgradeMargin(premium);
            boolean mayTakeFreeAgent = !freeAgentSigned;
            // Lazily, so that only the best candidates are looked into
            Optional<DealType> signing = book.players().stream()
                    .filter(p -> PlayerValuation.ability(p) >= floor)
                    // Anyone under contract, or a free agent the club wants if it hasn't signed one this round
                    .filter(p -> book.contract(p.id()).isPresent()
                            || (mayTakeFreeAgent && wantsFreeAgent(p, need.isPresent(), shortHanded, regular, week)))
                    .filter(p -> need.map(place -> p.athlete().place() == place).orElse(true))
                    .sorted(judged)
                    .filter(p -> available(book, p, clubId, userClubs, premium))
                    .limit(CANDIDATES_TRIED)
                    .map(p -> acquire(book, p.id(), clubId, premium))
                    .flatMap(Optional::stream)
                    .findFirst();
            if (signing.isEmpty()) {
                return;
            }
            freeAgentSigned |= signing.get() == DealType.FREE_SIGNING;
        }
    }

    /**
     * Signs a captain for a club whose side has no good one (see {@link org.merrihurst.career.model.Athlete#goodCaptain}), as it judges captaincy: the
     * best of those it judges a good captain and good enough to play in its side, since a captain must, if it can
     * afford them. It tries once a round, after its other business, and needs no chance to decide it, so a club that
     * has a good captain, or none of whose players anybody has rated as one, trades exactly as it would without it.
     * A free agent is wanted only as {@link #wantsFreeAgent} would take one for a place in the side, so the user sees
     * those out of contract first.
     */
    static void seekCaptain(MarketBook book, int clubId, Set<Integer> userClubs, int week, Difficulty difficulty,
                            Comparator<LeaguePlayer> judged) {
        if (book.club(clubId).embargoed() || !book.hasRoom(clubId)) {
            return;
        }
        List<LeaguePlayer> own = book.ownPlayers(clubId);
        List<LeaguePlayer> side = own.stream().sorted(BEST_FIRST).limit(book.squads().side()).toList();
        if (side.stream().noneMatch(p -> p.athlete().captaincyRated()) || side.stream()
                .anyMatch(p -> MarketJudgement.thinksGoodCaptain(p, clubId, difficulty))) {
            return;
        }
        int regular = side.size() < book.squads().side() ? 0 : PlayerValuation.ability(side.getLast());
        boolean shortHanded = own.size() < book.squads().target();
        double premium = premium(book, clubId);
        // The cheap tests first, so that only the few good captains who could play are put in order and priced
        book.players().stream()
                .filter(p -> PlayerValuation.ability(p) >= regular)
                .filter(p -> book.contract(p.id())
                        .map(c -> c.clubId() != clubId && !userClubs.contains(c.clubId()))
                        .orElseGet(() -> wantsFreeAgent(p, false, shortHanded, regular, week)))
                .filter(p -> MarketJudgement.thinksGoodCaptain(p, clubId, difficulty))
                .sorted(judged)
                .filter(p -> available(book, p, clubId, userClubs, premium))
                .limit(CANDIDATES_TRIED)
                .map(p -> acquire(book, p.id(), clubId, premium))
                .flatMap(Optional::stream)
                .findFirst();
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
        return needed || (midSeason && (shortHanded || PlayerValuation.ability(player) > regular));
    }

    /**
     * The sport's places are asked of any player, the club's own if it has one, as every player of a sport has the
     * same places to fill.
     */
    private static Optional<SquadPlace> need(MarketBook book, List<LeaguePlayer> own) {
        LeaguePlayer any = own.isEmpty() ? book.players().iterator().next() : own.getFirst();
        SquadPlace worst = null;
        double shortest = 0;
        for (SquadPlace role : any.athlete().place().places()) {
            long have = own.stream().filter(p -> p.athlete().place() == role).count();
            double shortfall = (role.wanted() - have) / (double) role.wanted();
            if (shortfall > shortest) {
                worst = role;
                shortest = shortfall;
            }
        }
        return Optional.ofNullable(worst);
    }

    private static int starterStandard(MarketBook book, List<LeaguePlayer> own) {
        return own.stream().sorted(BEST_FIRST).skip(book.squads().side() - 1).findFirst()
                .map(PlayerValuation::ability).orElse(0);
    }

    private static boolean available(MarketBook book, LeaguePlayer player, int clubId, Set<Integer> userClubs,
                                     double premium) {
        Optional<Contract> contract = book.contract(player.id());
        if (contract.isPresent()) {
            Bid bid = new Bid(clubId, player.id(), book.askingPrice(player.id(), clubId));
            if (userClubs.contains(contract.get().clubId()) || book.transferBlock(bid).isPresent()) {
                return false;
            }
        }
        return !book.club(clubId).embargoed() && book.hasRoom(clubId)
                && affordsTerms(book, player.id(), clubId, offer(book, player.id(), clubId, premium));
    }

    /**
     * A club pays at most this many quarters of a player's wage, a year's, in one fee: its wage bill shared out as if
     * it had as many players as it would like ({@link SquadSizes#target}, never none), so that a club of a sport with
     * small squads can pay a fee as one with big squads can.
     */
    private static final long FEE_IN_QUARTER_WAGES = 11;

    /**
     * @return the kind of deal that brought the player in, or empty if none could
     */
    private static Optional<DealType> acquire(MarketBook book, int playerId, int clubId, double premium) {
        PersonalTerms terms = offer(book, playerId, clubId, premium);
        // An earlier candidate's refusal changes nothing, but check again in case the budget has
        if (!affordsTerms(book, playerId, clubId, terms)) {
            return Optional.empty();
        }
        if (book.contract(playerId).isEmpty()) {
            return Optional.of(book.signFreeAgent(playerId, clubId, terms).type());
        }
        // Open at the player's value and meet the counter, leaving something in the bank
        BidResponse response = book.respondToBid(new Bid(clubId, playerId, book.value(playerId)));
        long fee = response.fee();
        if (response.verdict() == Verdict.REJECT) {
            fee = book.askingPrice(playerId, clubId);
        }
        // Rich clubs mustn't bid ever higher as their cash piles up, or fees would inflate: a fee is also held to a share
        // of what the club pays its players in a year
        long means = Math.min(book.club(clubId).cash() * 3 / 4,
                book.wageBill(clubId) * FEE_IN_QUARTER_WAGES / (4L * book.squads().target()));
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
        List<LeaguePlayer> surplus = book.ownPlayers(clubId).stream().sorted(BEST_FIRST).skip(book.squads().hopefuls())
                .filter(p -> p.age() <= 22).toList();
        for (LeaguePlayer player : surplus) {
            if (book.ownPlayers(clubId).size() <= book.squads().minimum() + 1) {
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
            boolean keeperless = own.stream().noneMatch(p -> p.athlete().essential());
            boolean foreign = own.stream().filter(p -> !p.overseas()).count() < book.squads().homeMinimum();
            if (own.size() >= book.squads().minimum() && !keeperless && !foreign || !book.hasRoom(clubId)) {
                return !keeperless && !foreign && own.size() >= book.squads().minimum();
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
                    .filter(p -> !keeperless || p.athlete().essential())
                    .filter(p -> !foreign || !p.overseas())
                    .sorted(BEST_FIRST)
                    .toList();
            Optional<LeaguePlayer> signing = candidates.stream()
                    .filter(p -> PlayerValuation.ability(p) <= ceiling).findFirst()
                    .or(() -> candidates.stream().reduce((_, worse) -> worse));
            if (signing.isEmpty() || PlayerValuation.ability(signing.get()) < floor) {
                Optional<LeaguePlayer> stopgap = stopgaps.find(clubId, keeperless, floor)
                        // Luck can leave a stopgap below the floor, and one no better than who's free is no use
                        .filter(made -> signing.isEmpty() || PlayerValuation.ability(made)
                                > PlayerValuation.ability(signing.get()));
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
     * Bids for those of the user's players who want to leave: word gets round, so each has a suitor if any club would
     * have them, at about what they're worth. None in the week a window closes, as with any approach.
     *
     * @param wanted the ids of those who have asked to leave
     */
    public static List<Bid> suitors(MarketState state, SquadSizes squads, int week, Set<Integer> userClubs,
                                    Set<Integer> wanted, RandomGenerator random) {
        if (wanted.isEmpty() || TransferWindow.closing(week)) {
            return List.of();
        }
        MarketBook book = MarketBook.open(state, squads, week);
        List<Integer> computers = computerClubs(book, userClubs);
        List<Bid> bids = new ArrayList<>();
        for (int userClub : userClubs.stream().sorted().toList()) {
            for (LeaguePlayer player : book.ownPlayers(userClub).stream()
                    .filter(p -> wanted.contains(p.id())).sorted(BEST_FIRST).toList()) {
                long fee = PlayerValuation.roundToHundred(book.value(player.id()) * (0.8 + 0.3 * random.nextDouble()));
                List<Bid> suitable = computers.stream().map(buyer -> new Bid(buyer, player.id(), fee))
                        .filter(bid -> PlayerValuation.ability(player)
                                > starterStandard(book, book.ownPlayers(bid.buyerClubId()))
                                && book.transferBlock(bid).isEmpty()
                                && affordsTerms(book, player.id(), bid.buyerClubId(),
                                book.demand(player.id(), bid.buyerClubId())))
                        .toList();
                if (!suitable.isEmpty()) {
                    bids.add(suitable.get(random.nextInt(suitable.size())));
                }
            }
        }
        return bids;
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
                boolean wants = PlayerValuation.ability(player)
                        > starterStandard(book, book.ownPlayers(buyer));
                if (wants && book.transferBlock(bid).isEmpty()
                        && affordsTerms(book, player.id(), buyer, book.demand(player.id(), buyer))) {
                    approaches.add(bid);
                }
            }
        }
        return approaches;
    }
}
