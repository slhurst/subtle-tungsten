package org.merrihurst.subtletungsten.league.market;

import org.merrihurst.subtletungsten.league.finance.Ledger;
import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * The market as it stands in one week, and the rules for doing business in it. Open one from a {@link MarketState},
 * trade, and take the state back with {@link #state()}.
 *
 * <p>Two limits keep every roster legal whatever loans end or are recalled. A club's own players, less those it has lent
 * out, never drop below the minimum through business, and its own players plus those it has borrowed never exceed the
 * maximum.
 *
 * <p>A book belongs to whoever opened it: it changes as deals are made and remembers what it is asked, so it mustn't be
 * shared between threads, even to read.
 */
public final class MarketBook {
    private static final double[] DEFAULT_TYPICAL = {75, 68, 62, 57, 45};

    /**
     * The {@linkplain #willingness willingness} of anyone to join the top division, which nobody turns down.
     */
    public static final double ANY_WILLINGNESS = 100;

    /** The answer to an offer too low to talk about, which callers tell from the other refusals. */
    public static final String WAGE_TOO_LOW = "The wage is far too low";

    /** Below this share of what they ask, players don't answer with a figure of their own. */
    private static final double WORTH_ANSWERING = 0.75;
    /** The least of what they ask that the hardest and the easiest players to deal with will take. */
    private static final double EASIEST_FLOOR = 0.88;
    private static final double HARDEST_FLOOR = 0.98;
    /** However long or short a contract makes it, nobody takes less than this. */
    private static final double LOWEST_FLOOR = 0.85;
    /** What a player who won't take an offer says they'd talk about, as a share of what they ask. */
    private static final double COUNTER_SHARE = 0.95;
    private static final long HAGGLING_SALT = 0xC2B2AE3D27D4EB4FL;

    private final int season;
    private final int week;
    private final Map<Integer, LeaguePlayer> players = new LinkedHashMap<>();
    private final Map<Integer, MarketClub> clubs = new LinkedHashMap<>();
    private final Map<Integer, Contract> contracts = new LinkedHashMap<>();
    private final Map<Integer, PlayerLoan> loans = new LinkedHashMap<>();
    private final Map<Integer, Map<Integer, Contract>> byClub = new LinkedHashMap<>();
    private final Map<Integer, Double> typical = new LinkedHashMap<>();
    private final List<Deal> deals = new ArrayList<>();
    /**
     * Each club's own players and the loans it has taken, as last worked out. A computer club's shopping asks for them
     * of every club for every player it considers, between deals that change them only now and then, so they are kept
     * until a contract or a loan changes.
     */
    private final Map<Integer, List<LeaguePlayer>> ownPlayers = new HashMap<>();
    private final Map<Integer, List<PlayerLoan>> loansIn = new HashMap<>();

    private MarketBook(MarketState state, int week) {
        this.season = state.season();
        this.week = week;
        state.players().forEach(p -> players.put(p.id(), p));
        state.clubs().forEach(c -> clubs.put(c.clubId(), c));
        state.contracts().forEach(this::put);
        // Those whose loans ran out before this week have gone home
        state.loans().stream().filter(l -> l.untilWeek() >= week).forEach(l -> loans.put(l.playerId(), l));
        Map<Division, List<Integer>> abilities = new EnumMap<>(Division.class);
        for (Contract contract : state.contracts()) {
            abilities.computeIfAbsent(club(contract.clubId()).division(), _ -> new ArrayList<>())
                    .add(PlayerValuation.ability(player(contract.playerId()).player()));
        }
        for (int tier = 1; tier <= DEFAULT_TYPICAL.length; tier++) {
            int t = tier;
            typical.put(t, abilities.entrySet().stream().filter(e -> e.getKey().tier() == t)
                    .flatMap(e -> e.getValue().stream()).mapToInt(Integer::intValue).average()
                    .orElse(DEFAULT_TYPICAL[t - 1]));
        }
    }

    /**
     * @param week the week of the season, 0 for the off-season
     */
    public static MarketBook open(MarketState state, int week) {
        return new MarketBook(state, week);
    }

    public MarketState state() {
        return new MarketState(season, List.copyOf(players.values()), List.copyOf(clubs.values()),
                List.copyOf(contracts.values()), List.copyOf(loans.values()));
    }

    /**
     * @return the business done since the book was opened, in order
     */
    public List<Deal> deals() {
        return List.copyOf(deals);
    }

    public int season() {
        return season;
    }

    public int week() {
        return week;
    }

    public MarketClub club(int clubId) {
        MarketClub club = clubs.get(clubId);
        if (club == null) {
            throw new IllegalArgumentException("No club " + clubId);
        }
        return club;
    }

    public List<MarketClub> clubs() {
        return List.copyOf(clubs.values());
    }

    Collection<LeaguePlayer> players() {
        return players.values();
    }

    public LeaguePlayer player(int playerId) {
        LeaguePlayer player = players.get(playerId);
        if (player == null) {
            throw new IllegalArgumentException("No player " + playerId);
        }
        return player;
    }

    public Optional<Contract> contract(int playerId) {
        return Optional.ofNullable(contracts.get(playerId));
    }

    public Optional<PlayerLoan> loanOf(int playerId) {
        return Optional.ofNullable(loans.get(playerId));
    }

    /**
     * @return the typical ability of a division's players, as the book was opened
     */
    public double typicalAbility(Division division) {
        return typical.get(division.tier());
    }

    /**
     * @return the players registered with a club: its own, less those lent out, plus those borrowed
     */
    public List<LeaguePlayer> roster(int clubId) {
        List<LeaguePlayer> roster = new ArrayList<>(ownPlayers(clubId));
        loansIn(clubId).forEach(l -> roster.add(player(l.playerId())));
        return roster;
    }

    /**
     * @return the club's contracted players who aren't out on loan
     */
    public List<LeaguePlayer> ownPlayers(int clubId) {
        return ownPlayers.computeIfAbsent(clubId, _ -> byClub.getOrDefault(clubId, Map.of()).keySet().stream()
                .filter(id -> !loans.containsKey(id)).map(this::player).toList());
    }

    /**
     * @return the registered players who may play against the opponent, which borrowed ones may not against their parent
     */
    public List<LeaguePlayer> eligible(int clubId, int opponentClubId) {
        return roster(clubId).stream().filter(p -> {
            PlayerLoan loan = loans.get(p.id());
            return loan == null || loan.parentClubId() != opponentClubId;
        }).toList();
    }

    public List<LeaguePlayer> freeAgents() {
        return players.values().stream().filter(p -> !contracts.containsKey(p.id())).toList();
    }

    /**
     * @return the club's wages a year, with loaned players' wages split between the two clubs
     */
    public long wageBill(int clubId) {
        long bill = 0;
        for (Contract contract : byClub.getOrDefault(clubId, Map.of()).values()) {
            PlayerLoan loan = loans.get(contract.playerId());
            bill += contract.annualWage() - (loan == null ? 0 : share(contract, loan.wageShare()));
        }
        for (PlayerLoan loan : loansIn(clubId)) {
            bill += share(contracts.get(loan.playerId()), loan.wageShare());
        }
        return bill;
    }

    /**
     * @return what a player under contract is worth, or 0 for a free agent
     */
    public long value(int playerId) {
        Contract contract = contracts.get(playerId);
        if (contract == null) {
            return 0;
        }
        Division division = club(contract.clubId()).division();
        return PlayerValuation.value(player(playerId), division, typicalAbility(division),
                contract.expirySeason() - season);
    }

    /**
     * @return how many full-time contracts a club in the League is short of the minimum
     */
    public int fullTimeShortfall(int clubId) {
        if (!club(clubId).division().professional()) {
            return 0;
        }
        return (int) Math.max(0, MarketRules.FULL_TIME_MINIMUM - fullTimers(clubId));
    }

    long fullTimers(int clubId) {
        return byClub.getOrDefault(clubId, Map.of()).values().stream().filter(Contract::fullTime).count();
    }

    /**
     * @return whether the club can lose one of its own players and still keep a legal roster that can field a side
     */
    public boolean canSpare(int clubId, int playerId) {
        int left = 0;
        int keepers = 0;
        int home = 0;
        for (LeaguePlayer player : ownPlayers(clubId)) {
            if (player.id() != playerId) {
                left++;
                keepers += player.player().wicketkeeper() ? 1 : 0;
                home += player.overseas() ? 0 : 1;
            }
        }
        LeaguePlayer leaving = player(playerId);
        return left >= MarketRules.MIN_ROSTER
                && (!leaving.player().wicketkeeper() || keepers > 0)
                && (leaving.overseas() || home >= MarketRules.MIN_HOME_PLAYERS);
    }

    public boolean hasRoom(int clubId) {
        return byClub.getOrDefault(clubId, Map.of()).size() + loansIn(clubId).size() < MarketRules.MAX_ROSTER;
    }

    // Transfers

    /**
     * The first stage of a transfer, as a computer seller answers it. A user selling accepts what they like instead.
     */
    public BidResponse respondToBid(Bid bid) {
        Optional<String> refusal = transferBlock(bid);
        if (refusal.isPresent()) {
            return new BidResponse(Verdict.REJECT, 0, refusal.get());
        }
        long asking = askingPrice(bid.playerId());
        if (bid.fee() >= asking) {
            return new BidResponse(Verdict.ACCEPT, bid.fee(), "The fee is agreed");
        }
        if (bid.fee() >= asking * 0.75) {
            return new BidResponse(Verdict.COUNTER, asking, "They want more");
        }
        return new BidResponse(Verdict.REJECT, 0, "The bid is far too low");
    }

    /**
     * @return what a computer club wants for its player: more for one of its best, less for one it hardly uses
     */
    public long askingPrice(int playerId) {
        Contract contract = contracts.get(playerId);
        if (contract == null) {
            return 0;
        }
        int ability = PlayerValuation.ability(player(playerId).player());
        int better = 0;
        for (LeaguePlayer player : ownPlayers(contract.clubId())) {
            better += PlayerValuation.ability(player.player()) > ability ? 1 : 0;
        }
        double premium = better < 5 ? 1.5 : better < 14 ? 1.15 : 0.85;
        return PlayerValuation.roundToHundred(value(playerId) * premium);
    }

    /**
     * @return why the transfer can't happen whatever the two clubs think, if it can't
     */
    public Optional<String> transferBlock(Bid bid) {
        return TransferWindow.at(week).isEmpty() ? Optional.of("The transfer window is shut") : saleBlock(bid);
    }

    /** What stands in a sale's way even when an administrator is making it, who needn't wait for a window. */
    Optional<String> saleBlock(Bid bid) {
        Contract contract = contracts.get(bid.playerId());
        if (contract == null) {
            return Optional.of("They're a free agent");
        }
        if (contract.clubId() == bid.buyerClubId()) {
            return Optional.of("They already play for you");
        }
        if (loans.containsKey(bid.playerId())) {
            return Optional.of("They're out on loan");
        }
        if (!canSpare(contract.clubId(), bid.playerId())) {
            return Optional.of("Their club can't spare them");
        }
        MarketClub buyer = club(bid.buyerClubId());
        if (bid.fee() < 0 || bid.fee() > buyer.cash()) {
            return Optional.of("The club can't afford the fee");
        }
        return arrivalBlock(buyer);
    }

    /**
     * @return what the player asks of a club, which is at least what he's paid now if he'd stay in his division or go up
     */
    public PersonalTerms demand(int playerId, int clubId) {
        PersonalTerms going = goingRate(playerId, clubId);
        Contract contract = contracts.get(playerId);
        if (contract == null || contract.clubId() == clubId
                || club(clubId).division().tier() > club(contract.clubId()).division().tier()) {
            return going;
        }
        // Nobody moves within a division, or up, for less than he's paid: a club that pays above the going rate
        // keeps its players from those that don't
        return new PersonalTerms(Math.max(going.annualWage(), contract.annualWage()), going.seasons(), going.fullTime());
    }

    /**
     * @return what the player would ask of a club if he weren't paid more where he is
     */
    PersonalTerms goingRate(int playerId, int clubId) {
        LeaguePlayer player = player(playerId);
        Division destination = club(clubId).division();
        long wage = PlayerValuation.wage(player, destination, typicalAbility(destination));
        // A player good enough for a higher division asks no more than it would pay him. A wage rises steeply for the
        // best, measured against a division's typical player, so a lower division's best would otherwise ask more of
        // his club than a division where he's only ordinary pays
        int ability = PlayerValuation.ability(player.player());
        for (Division above = above(destination); above != null && ability >= typicalAbility(above);
             above = above(above)) {
            wage = Math.min(wage, PlayerValuation.wage(player, above, typicalAbility(above)));
        }
        Contract contract = contracts.get(playerId);
        if (contract != null && destination.tier() > club(contract.clubId()).division().tier()) {
            wage = PlayerValuation.roundToHundred(wage * 1.15);
        }
        int seasons = player.age() >= 33 ? 1 : player.age() >= 30 ? 2 : 3;
        return new PersonalTerms(wage, seasons, destination.professional());
    }

    /**
     * @return a division of the next tier up, of the same category, or null for the top
     */
    private static Division above(Division division) {
        for (Division other : Division.of(division.category())) {
            if (other.tier() == division.tier() - 1) {
                return other;
            }
        }
        return null;
    }

    /**
     * The least a player will sign for, which they don't say. Some are harder to deal with than others. The older
     * ones give up wages for a longer contract and want more for a shorter one, and the young want more to be tied
     * down longer than they'd like.
     *
     * @param seasons the length of the contract offered
     * @return the wage a year, which is never more than they ask
     */
    public long leastWage(int playerId, int clubId, int seasons) {
        LeaguePlayer player = player(playerId);
        PersonalTerms asked = demand(playerId, clubId);
        int extra = seasons - asked.seasons();
        double length = player.age() >= 30 ? -0.03 * extra
                : player.age() <= 23 ? 0.02 * Math.max(0, extra) : -0.01 * extra;
        double share = EASIEST_FLOOR
                + (HARDEST_FLOOR - EASIEST_FLOOR) * PlayerValuation.temperament(player, HAGGLING_SALT) + length;
        return Math.min(asked.annualWage(),
                PlayerValuation.roundToHundred(asked.annualWage() * Math.max(LOWEST_FLOOR, share)));
    }

    /**
     * The second stage of a transfer, and the way to sign a free agent or renew: the player's answer to an offer. They
     * may take less than they ask, and one who won't take what's offered comes a little of the way.
     */
    public TermsResponse respondToTerms(int playerId, int clubId, PersonalTerms offer) {
        Division destination = club(clubId).division();
        Optional<String> refusal = unwilling(playerId, clubId);
        if (refusal.isEmpty() && (offer.seasons() < 1 || offer.seasons() > MarketRules.MAX_CONTRACT_SEASONS)) {
            refusal = Optional.of("A contract runs for 1 to " + MarketRules.MAX_CONTRACT_SEASONS + " seasons");
        }
        if (refusal.isEmpty() && destination.professional() && !offer.fullTime()) {
            refusal = Optional.of("Clubs in the League give full-time contracts");
        }
        if (refusal.isPresent()) {
            return new TermsResponse(Verdict.REJECT, null, refusal.get());
        }
        PersonalTerms asked = demand(playerId, clubId);
        long least = leastWage(playerId, clubId, offer.seasons());
        if (offer.annualWage() >= least) {
            return new TermsResponse(Verdict.ACCEPT, offer, "Terms are agreed");
        }
        if (offer.annualWage() >= asked.annualWage() * WORTH_ANSWERING) {
            // Worked from what they ask alone, so that the answer doesn't give away how low they'd go, unless that's
            // hardly lower at all
            long counter = PlayerValuation.roundToHundred(asked.annualWage() * COUNTER_SHARE);
            return new TermsResponse(Verdict.COUNTER,
                    new PersonalTerms(Math.max(least, counter), offer.seasons(), offer.fullTime()), "They want more");
        }
        return new TermsResponse(Verdict.REJECT, null, WAGE_TOO_LOW);
    }

    /**
     * Why a player won't sign for a club at any wage: they're too good to drop a division, to go part-time, or to stay
     * where they are. It depends only on the facts, so asking again gets the same answer.
     */
    public Optional<String> unwilling(int playerId, int clubId) {
        if (willingness(playerId, clubId) >= 0) {
            return Optional.empty();
        }
        Contract contract = contracts.get(playerId);
        Division current = contract == null ? null : club(contract.clubId()).division();
        if (!dropping(current, club(clubId).division())) {
            return Optional.of("They want to play at a higher level");
        }
        return Optional.of(current.professional() && !club(clubId).division().professional()
                ? "They won't go part-time" : "They won't drop a division");
    }

    /**
     * How far a player is from refusing a club: how much better than its division's typical player he could be and
     * still join, less how much better he is. He'll join at 0 or more, and the further from 0 the surer his answer,
     * which is what a scout's impression of him can be wrong about.
     */
    public double willingness(int playerId, int clubId) {
        Division destination = club(clubId).division();
        if (destination.tier() == 1) {
            return ANY_WILLINGNESS;
        }
        LeaguePlayer player = player(playerId);
        Contract contract = contracts.get(playerId);
        Division current = contract == null ? null : club(contract.clubId()).division();
        // Older players settle for less, and those without a club, or staying put, are easier to please
        int margin = player.age() >= 33 ? 16 : player.age() >= 30 ? 12 : 8;
        if (!dropping(current, destination)) {
            margin += 6;
        }
        return margin - (PlayerValuation.ability(player.player()) - typicalAbility(destination));
    }

    private static boolean dropping(Division current, Division destination) {
        return current != null && destination.tier() > current.tier();
    }

    /**
     * Completes a transfer whose fee the clubs have agreed.
     *
     * @throws IllegalStateException if the rules forbid it or the player doesn't accept the terms
     */
    public Deal transfer(Bid agreed, PersonalTerms terms) {
        transferBlock(agreed).ifPresent(MarketBook::refuse);
        return complete(agreed, terms);
    }

    Deal complete(Bid agreed, PersonalTerms terms) {
        saleBlock(agreed).ifPresent(MarketBook::refuse);
        requireAcceptable(agreed.playerId(), agreed.buyerClubId(), terms, 0, terms.annualWage());
        int seller = contracts.get(agreed.playerId()).clubId();
        pay(agreed.buyerClubId(), seller, agreed.fee());
        sign(agreed.playerId(), agreed.buyerClubId(), terms);
        return record(new Deal(DealType.TRANSFER, agreed.playerId(), seller, agreed.buyerClubId(), agreed.fee(),
                terms.annualWage()));
    }

    // Free agents and renewals

    /**
     * Signs a free agent, which can be done in any week.
     */
    public Deal signFreeAgent(int playerId, int clubId, PersonalTerms terms) {
        if (contracts.containsKey(playerId)) {
            refuse("They're under contract");
        }
        arrivalBlock(club(clubId)).ifPresent(MarketBook::refuse);
        requireAcceptable(playerId, clubId, terms, 0, terms.annualWage());
        sign(playerId, clubId, terms);
        return record(new Deal(DealType.FREE_SIGNING, playerId, 0, clubId, 0, terms.annualWage()));
    }

    /**
     * Gives a player new terms at their own club, in any week.
     */
    public Deal renew(int playerId, PersonalTerms terms) {
        Contract contract = requireContract(playerId);
        PlayerLoan loan = loans.get(playerId);
        // A borrower goes on paying its share of a loaned player's new wage
        int parentShare = loan == null ? 100 : 100 - loan.wageShare();
        requireAcceptable(playerId, contract.clubId(), terms, share(contract, parentShare),
                terms.annualWage() * parentShare / 100);
        return extend(contract, terms);
    }

    /** Renews without asking the budget, for the contracts a promoted club is obliged to hold. */
    Deal extend(Contract contract, PersonalTerms terms) {
        int playerId = contract.playerId();
        // At the season's end the new contract starts with the next season
        int first = week >= MarketRules.SEASON_WEEKS ? season + 1 : season;
        put(new Contract(playerId, contract.clubId(), terms.annualWage(), first + terms.seasons() - 1,
                terms.fullTime()));
        return record(new Deal(DealType.RENEWAL, playerId, contract.clubId(), contract.clubId(), 0,
                terms.annualWage()));
    }

    /**
     * What a club would pay a player to release him this week: {@link MarketRules#SEVERANCE_SHARE} percent of the
     * wages still to come under his contract. Those are the rest of this money year's (a week's business comes before
     * its wages, and the off-season's week 0 before any of the year's) and every later season's up to the one it runs
     * to, so it shrinks week by week as the contract runs down.
     */
    public long severance(int playerId) {
        Contract contract = requireContract(playerId);
        long annual = contract.annualWage();
        long paid = annual * Math.max(0, week - 1) / Ledger.WEEKS;
        long owed = annual - paid + annual * Math.max(0, contract.expirySeason() - season);
        return owed * MarketRules.SEVERANCE_SHARE / 100;
    }

    /**
     * Ends a player's contract, leaving them a free agent, and pays them their {@linkplain #severance severance}.
     */
    public Deal release(int playerId) {
        Contract contract = requireReleasable(playerId);
        long severance = severance(playerId);
        if (severance > club(contract.clubId()).cash()) {
            refuse("The club can't afford their severance of £" + String.format(Locale.UK, "%,d", severance));
        }
        return letGo(contract, severance);
    }

    /**
     * Releases a player of a club in administration with no severance: the club has nothing to pay it with, and what
     * he's owed joins its other debts, which aren't modelled.
     */
    Deal releaseUnpaid(int playerId) {
        return letGo(requireReleasable(playerId), 0);
    }

    private Contract requireReleasable(int playerId) {
        Contract contract = requireContract(playerId);
        if (loans.containsKey(playerId)) {
            refuse("They're out on loan");
        }
        if (!canSpare(contract.clubId(), playerId)) {
            refuse("The club can't spare them: it needs at least " + MarketRules.MIN_ROSTER
                    + " players, a wicketkeeper and " + MarketRules.MIN_HOME_PLAYERS + " home players");
        }
        return contract;
    }

    private Deal letGo(Contract contract, long severance) {
        remove(contract.playerId());
        clubs.put(contract.clubId(), club(contract.clubId()).spend(severance));
        return record(new Deal(DealType.RELEASE, contract.playerId(), contract.clubId(), 0, severance, 0));
    }

    /**
     * Signs a free agent for a club that can't otherwise put a side out, whatever the budget, the embargo or the
     * player's wishes, for the rest of this season.
     */
    Deal signInEmergency(int playerId, int clubId) {
        PersonalTerms terms = demand(playerId, clubId);
        sign(playerId, clubId, new PersonalTerms(terms.annualWage(), 1, terms.fullTime()));
        return record(new Deal(DealType.FREE_SIGNING, playerId, 0, clubId, 0, terms.annualWage()));
    }

    /**
     * Brings a youngster up from the club's academy, new to the market, onto a youth contract: a share of the division's
     * average wage for {@value MarketRules#YOUTH_CONTRACT_SEASONS} seasons, full-time in the League. Neither the
     * budget nor an embargo stops it, as the club already has him; only a full roster does.
     */
    public Deal promote(LeaguePlayer player, int clubId) {
        if (players.containsKey(player.id())) {
            throw new IllegalArgumentException("Player " + player.id() + " is already in the market");
        }
        if (!hasRoom(clubId)) {
            refuse("The roster is full");
        }
        Division division = club(clubId).division();
        long wage = PlayerValuation.youthWage(division);
        players.put(player.id(), player);
        sign(player.id(), clubId, new PersonalTerms(wage, MarketRules.YOUTH_CONTRACT_SEASONS,
                division.professional()));
        return record(new Deal(DealType.PROMOTION, player.id(), 0, clubId, 0, wage));
    }

    /**
     * Brings a player new to the market into it and signs him in an emergency, as {@link #signInEmergency}.
     */
    Deal signStopgap(LeaguePlayer player, int clubId) {
        if (players.containsKey(player.id())) {
            throw new IllegalArgumentException("Player " + player.id() + " is already in the market");
        }
        players.put(player.id(), player);
        return signInEmergency(player.id(), clubId);
    }

    // Loans

    /**
     * @return why the loan can't happen, if it can't
     */
    public Optional<String> loanBlock(PlayerLoan loan) {
        Contract contract = contracts.get(loan.playerId());
        if (contract == null || contract.clubId() != loan.parentClubId()) {
            return Optional.of("They aren't that club's player");
        }
        if (TransferWindow.at(week).isEmpty()) {
            return Optional.of("The transfer window is shut");
        }
        if (loan.fromWeek() != Math.max(0, week)) {
            return Optional.of("A loan starts when it's made");
        }
        if (loans.containsKey(loan.playerId())) {
            return Optional.of("They're already on loan");
        }
        if (!canSpare(loan.parentClubId(), loan.playerId())) {
            return Optional.of("Their club can't spare them");
        }
        MarketClub borrower = club(loan.borrowingClubId());
        if (loansIn(loan.borrowingClubId()).size() >= MarketRules.MAX_LOANS_IN) {
            return Optional.of("The club has all the loan players it's allowed");
        }
        if (loan.fee() > borrower.cash()) {
            return Optional.of("The club can't afford the fee");
        }
        Optional<String> arrival = arrivalBlock(borrower);
        if (arrival.isPresent()) {
            return arrival;
        }
        if (wageBill(borrower.clubId()) + share(contract, loan.wageShare()) > borrower.wageBudget()) {
            return Optional.of("It would break the wage budget");
        }
        // The young go where they're sent to get a game; established players choose
        if (player(loan.playerId()).age() > 23) {
            return unwilling(loan.playerId(), loan.borrowingClubId());
        }
        return Optional.empty();
    }

    /**
     * A computer parent club's answer to a request to borrow: it lends those who wouldn't get into its side.
     */
    public BidResponse respondToLoan(PlayerLoan request) {
        Optional<String> refusal = loanBlock(request);
        if (refusal.isPresent()) {
            return new BidResponse(Verdict.REJECT, 0, refusal.get());
        }
        int ability = PlayerValuation.ability(player(request.playerId()).player());
        long better = ownPlayers(request.parentClubId()).stream()
                .filter(p -> PlayerValuation.ability(p.player()) > ability).count();
        return better < 13 ? new BidResponse(Verdict.REJECT, 0, "They're needed in the first team")
                : new BidResponse(Verdict.ACCEPT, request.fee(), "The loan is agreed");
    }

    /**
     * Makes a loan the two clubs have agreed.
     */
    public Deal loan(PlayerLoan loan) {
        loanBlock(loan).ifPresent(MarketBook::refuse);
        pay(loan.borrowingClubId(), loan.parentClubId(), loan.fee());
        loans.put(loan.playerId(), loan);
        rostersChanged();
        return record(new Deal(DealType.LOAN, loan.playerId(), loan.parentClubId(), loan.borrowingClubId(), loan.fee(),
                contracts.get(loan.playerId()).annualWage()));
    }

    /**
     * Brings a loaned player back early, which the loan must allow, from the week after it was made.
     */
    public Deal recall(int playerId) {
        PlayerLoan loan = loans.get(playerId);
        if (loan == null || !loan.recallable() || week <= loan.fromWeek()) {
            refuse("They can't be recalled");
        }
        loans.remove(playerId);
        rostersChanged();
        return record(new Deal(DealType.RECALL, playerId, loan.borrowingClubId(), loan.parentClubId(), 0,
                contracts.get(playerId).annualWage()));
    }

    // The season's end

    void endLoans() {
        loans.clear();
        rostersChanged();
    }

    /**
     * Ends the contracts that run out with this season, and every loan. The state's season doesn't move on until
     * {@link #nextSeason()}.
     */
    public List<Deal> expireContracts() {
        loans.clear();
        rostersChanged();
        List<Deal> expired = contracts.values().stream().filter(c -> c.expirySeason() <= season)
                .map(c -> new Deal(DealType.EXPIRY, c.playerId(), c.clubId(), 0, 0, 0)).toList();
        expired.forEach(d -> {
            remove(d.playerId());
            record(d);
        });
        return expired;
    }

    /**
     * @return the state, in the following season
     */
    public MarketState nextSeason() {
        MarketState state = state();
        return new MarketState(season + 1, state.players(), state.clubs(), state.contracts(), state.loans());
    }

    // Workings

    private Optional<String> arrivalBlock(MarketClub club) {
        if (club.embargoed()) {
            return Optional.of("The club is under a transfer embargo");
        }
        return hasRoom(club.clubId()) ? Optional.empty() : Optional.of("The roster is full");
    }

    /**
     * @param replacing what comes off the wage bill if the terms are signed
     * @param adding    what goes on it
     */
    private void requireAcceptable(int playerId, int clubId, PersonalTerms terms, long replacing, long adding) {
        TermsResponse response = respondToTerms(playerId, clubId, terms);
        if (response.verdict() != Verdict.ACCEPT) {
            refuse(response.reason());
        }
        if (wageBill(clubId) - replacing + adding > club(clubId).wageBudget()) {
            refuse("It would break the wage budget");
        }
    }

    private Contract requireContract(int playerId) {
        Contract contract = contracts.get(playerId);
        if (contract == null) {
            refuse("They aren't under contract");
        }
        return contract;
    }

    private static void refuse(String reason) {
        throw new IllegalStateException(reason);
    }

    private void sign(int playerId, int clubId, PersonalTerms terms) {
        put(new Contract(playerId, clubId, terms.annualWage(), season + terms.seasons() - 1, terms.fullTime()));
    }

    private void put(Contract contract) {
        remove(contract.playerId());
        contracts.put(contract.playerId(), contract);
        byClub.computeIfAbsent(contract.clubId(), _ -> new LinkedHashMap<>()).put(contract.playerId(), contract);
        rostersChanged();
    }

    private void remove(int playerId) {
        Contract old = contracts.remove(playerId);
        if (old != null) {
            byClub.get(old.clubId()).remove(playerId);
            rostersChanged();
        }
    }

    /** Forgets what was worked out from the contracts and loans. Every change to either must call it. */
    private void rostersChanged() {
        ownPlayers.clear();
        loansIn.clear();
    }

    private void pay(int payerId, int payeeId, long amount) {
        clubs.put(payerId, club(payerId).spend(amount));
        clubs.put(payeeId, club(payeeId).spend(-amount));
    }

    private List<PlayerLoan> loansIn(int clubId) {
        return loansIn.computeIfAbsent(clubId, _ -> loans.values().stream()
                .filter(l -> l.borrowingClubId() == clubId).sorted(Comparator.comparingInt(PlayerLoan::playerId))
                .toList());
    }

    private Deal record(Deal deal) {
        deals.add(deal);
        return deal;
    }

    private static long share(Contract contract, int percent) {
        return contract.annualWage() * percent / 100;
    }
}
