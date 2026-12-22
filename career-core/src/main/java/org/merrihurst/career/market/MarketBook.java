package org.merrihurst.career.market;

import org.merrihurst.career.finance.Ledger;
import org.merrihurst.career.model.Contract;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.LeaguePlayer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The market as it stands in one week, and the rules for doing business in it. Open one from a {@link MarketState},
 * trade, and take the state back with {@link #state()}.
 *
 * <p>Two limits keep every roster legal whatever loans end or are recalled. A club's own players, less those it has lent
 * out, never drop below the minimum through business, and its own players plus those it has borrowed never exceed the
 * maximum.
 *
 * <p>The book is the way in and makes the deals. {@code Registrations} holds who is contracted and lent to whom, and
 * {@code Negotiations} works out what players and computer sellers want.
 *
 * <p>A book belongs to whoever opened it: it changes as deals are made and remembers what it is asked, so it mustn't be
 * shared between threads, even to read.
 */
public final class MarketBook {
    /**
     * The {@linkplain #willingness willingness} of anyone to join the top division, which nobody turns down.
     */
    public static final double ANY_WILLINGNESS = 100;

    /** The answer to an offer too low to talk about, which callers tell from the other refusals. */
    public static final String WAGE_TOO_LOW = "The wage is far too low";

    private final int season;
    private final int week;
    private final SquadSizes squads;
    private final Registrations register;
    private final Negotiations negotiations;
    private final List<Deal> deals = new ArrayList<>();

    private MarketBook(MarketState state, SquadSizes squads, int week) {
        this.season = state.season();
        this.week = week;
        this.squads = squads;
        this.register = new Registrations(state, squads, week);
        this.negotiations = new Negotiations(register, state.contracts(), season, squads.target());
    }

    /**
     * @param squads how big the sport's squads are, which the limits on a roster go by
     * @param week   the week of the season, 0 for the off-season
     */
    public static MarketBook open(MarketState state, SquadSizes squads, int week) {
        return new MarketBook(state, squads, week);
    }

    public MarketState state() {
        return register.state(season);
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

    /**
     * @return how big the sport's squads are, which the book's limits go by
     */
    public SquadSizes squads() {
        return squads;
    }

    public int week() {
        return week;
    }

    public MarketClub club(int clubId) {
        return register.club(clubId);
    }

    public List<MarketClub> clubs() {
        return register.clubs();
    }

    Collection<LeaguePlayer> players() {
        return register.players();
    }

    public LeaguePlayer player(int playerId) {
        return register.player(playerId);
    }

    public Optional<Contract> contract(int playerId) {
        return Optional.ofNullable(register.contractOf(playerId));
    }

    public Optional<PlayerLoan> loanOf(int playerId) {
        return Optional.ofNullable(register.loanFor(playerId));
    }

    /**
     * @return the typical ability of a division's players, as the book was opened
     */
    public double typicalAbility(Division division) {
        return negotiations.typicalAbility(division);
    }

    /**
     * @return the players registered with a club: its own, less those lent out, plus those borrowed
     */
    public List<LeaguePlayer> roster(int clubId) {
        return register.roster(clubId);
    }

    /**
     * @return the club's contracted players who aren't out on loan
     */
    public List<LeaguePlayer> ownPlayers(int clubId) {
        return register.ownPlayers(clubId);
    }

    /**
     * @return the registered players who may play against the opponent, which borrowed ones may not against their parent
     */
    public List<LeaguePlayer> eligible(int clubId, int opponentClubId) {
        return register.eligible(clubId, opponentClubId);
    }

    public List<LeaguePlayer> freeAgents() {
        return register.freeAgents();
    }

    /**
     * @return the club's wages a year, with loaned players' wages split between the two clubs
     */
    public long wageBill(int clubId) {
        return register.wageBill(clubId);
    }

    /**
     * @return what a player under contract is worth, or 0 for a free agent
     */
    public long value(int playerId) {
        return negotiations.value(playerId);
    }

    /**
     * @return how many full-time contracts a club in the League is short of the minimum
     */
    public int fullTimeShortfall(int clubId) {
        if (!club(clubId).division().professional()) {
            return 0;
        }
        return (int) Math.max(0, squads.fullTimeMinimum() - fullTimers(clubId));
    }

    long fullTimers(int clubId) {
        return register.fullTimers(clubId);
    }

    /**
     * @return whether the club can lose one of its own players and still keep a legal roster that can field a side
     */
    public boolean canSpare(int clubId, int playerId) {
        return register.canSpare(clubId, playerId);
    }

    public boolean hasRoom(int clubId) {
        return register.hasRoom(clubId);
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
        long asking = askingPrice(bid.playerId(), bid.buyerClubId());
        if (bid.fee() >= asking) {
            return new BidResponse(Verdict.ACCEPT, bid.fee(), "The fee is agreed");
        }
        if (bid.fee() >= asking * 0.75) {
            return new BidResponse(Verdict.COUNTER, asking, "They want more");
        }
        return new BidResponse(Verdict.REJECT, 0, "The bid is far too low");
    }

    /**
     * @return what a computer club wants for its player from a buyer: more for one of its best, less for one it hardly
     * uses, and more from a rich buyer ({@link Wealth})
     */
    public long askingPrice(int playerId, int buyerId) {
        return negotiations.askingPrice(playerId, buyerId);
    }

    /**
     * @return what a computer club wants for its player from a buyer no richer than it needs to be. Outside the market,
     * ask with the buyer ({@link #askingPrice(int, int)}), so that a rich one isn't quoted too little
     */
    long baseAskingPrice(int playerId) {
        return negotiations.askingPrice(playerId);
    }

    /**
     * @return how much more than the going rate players and sellers ask of the club, for how rich it is
     */
    public double wealth(int clubId) {
        return negotiations.wealth(clubId);
    }

    /**
     * @return why the transfer can't happen whatever the two clubs think, if it can't
     */
    public Optional<String> transferBlock(Bid bid) {
        return TransferWindow.at(week).isEmpty() ? Optional.of("The transfer window is shut") : saleBlock(bid);
    }

    /** What stands in a sale's way even when an administrator is making it, who needn't wait for a window. */
    Optional<String> saleBlock(Bid bid) {
        Contract contract = register.contractOf(bid.playerId());
        if (contract == null) {
            return Optional.of("They're a free agent");
        }
        if (contract.clubId() == bid.buyerClubId()) {
            return Optional.of("They already play for you");
        }
        if (register.loanFor(bid.playerId()) != null) {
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
        return negotiations.demand(playerId, clubId);
    }

    /**
     * @return what the player would ask of a club if he weren't paid more where he is
     */
    PersonalTerms goingRate(int playerId, int clubId) {
        return negotiations.goingRate(playerId, clubId);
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
        return negotiations.leastWage(playerId, clubId, seasons);
    }

    /**
     * The second stage of a transfer, and the way to sign a free agent or renew: the player's answer to an offer. They
     * may take less than they ask, and one who won't take what's offered comes a little of the way.
     */
    public TermsResponse respondToTerms(int playerId, int clubId, PersonalTerms offer) {
        return negotiations.respondToTerms(playerId, clubId, offer);
    }

    /**
     * Why a player won't sign for a club at any wage: they're too good to drop a division, to go part-time, or to stay
     * where they are. It depends only on the facts, so asking again gets the same answer.
     */
    public Optional<String> unwilling(int playerId, int clubId) {
        return negotiations.unwilling(playerId, clubId);
    }

    /**
     * How far a player is from refusing a club: how much better than its division's typical player he could be and
     * still join, less how much better he is. He'll join at 0 or more, and the further from 0 the surer his answer,
     * which is what a scout's impression of him can be wrong about.
     */
    public double willingness(int playerId, int clubId) {
        return negotiations.willingness(playerId, clubId);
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
        int seller = register.contractOf(agreed.playerId()).clubId();
        register.pay(agreed.buyerClubId(), seller, agreed.fee());
        sign(agreed.playerId(), agreed.buyerClubId(), terms);
        return record(new Deal(DealType.TRANSFER, agreed.playerId(), seller, agreed.buyerClubId(), agreed.fee(),
                terms.annualWage()));
    }

    // Free agents and renewals

    /**
     * Signs a free agent, which can be done in any week.
     */
    public Deal signFreeAgent(int playerId, int clubId, PersonalTerms terms) {
        if (register.contractOf(playerId) != null) {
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
        PlayerLoan loan = register.loanFor(playerId);
        // A borrower goes on paying its share of a loaned player's new wage
        int parentShare = loan == null ? 100 : 100 - loan.wageShare();
        requireAcceptable(playerId, contract.clubId(), terms, Registrations.share(contract, parentShare),
                terms.annualWage() * parentShare / 100);
        return extend(contract, terms);
    }

    /** Renews without asking the budget, for the contracts a promoted club is obliged to hold. */
    Deal extend(Contract contract, PersonalTerms terms) {
        int playerId = contract.playerId();
        // At the season's end the new contract starts with the next season
        int first = week >= MarketRules.SEASON_WEEKS ? season + 1 : season;
        register.put(new Contract(playerId, contract.clubId(), terms.annualWage(), first + terms.seasons() - 1,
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
        if (register.loanFor(playerId) != null) {
            refuse("They're out on loan");
        }
        if (!canSpare(contract.clubId(), playerId)) {
            refuse("The club can't spare them: it needs at least " + squads.minimum() + " players, "
                    + (squads.homeMinimum() > 0 ? squads.homeMinimum() + " of them home players, " : "")
                    + "and any specialist its side can't do without");
        }
        return contract;
    }

    private Deal letGo(Contract contract, long severance) {
        register.remove(contract.playerId());
        register.spend(contract.clubId(), severance);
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
        if (register.knows(player.id())) {
            throw new IllegalArgumentException("Player " + player.id() + " is already in the market");
        }
        if (!hasRoom(clubId)) {
            refuse("The roster is full");
        }
        Division division = club(clubId).division();
        long wage = PlayerValuation.youthWage(division);
        register.add(player);
        sign(player.id(), clubId, new PersonalTerms(wage, MarketRules.YOUTH_CONTRACT_SEASONS,
                division.professional()));
        return record(new Deal(DealType.PROMOTION, player.id(), 0, clubId, 0, wage));
    }

    /**
     * Brings a player new to the market into it and signs him in an emergency, as {@link #signInEmergency}.
     */
    Deal signStopgap(LeaguePlayer player, int clubId) {
        if (register.knows(player.id())) {
            throw new IllegalArgumentException("Player " + player.id() + " is already in the market");
        }
        register.add(player);
        return signInEmergency(player.id(), clubId);
    }

    // Loans

    /**
     * @return why the loan can't happen, if it can't
     */
    public Optional<String> loanBlock(PlayerLoan loan) {
        Contract contract = register.contractOf(loan.playerId());
        if (contract == null || contract.clubId() != loan.parentClubId()) {
            return Optional.of("They aren't that club's player");
        }
        if (TransferWindow.at(week).isEmpty()) {
            return Optional.of("The transfer window is shut");
        }
        if (loan.fromWeek() != Math.max(0, week)) {
            return Optional.of("A loan starts when it's made");
        }
        if (register.loanFor(loan.playerId()) != null) {
            return Optional.of("They're already on loan");
        }
        if (!canSpare(loan.parentClubId(), loan.playerId())) {
            return Optional.of("Their club can't spare them");
        }
        MarketClub borrower = club(loan.borrowingClubId());
        if (register.loansIn(loan.borrowingClubId()).size() >= MarketRules.MAX_LOANS_IN) {
            return Optional.of("The club has all the loan players it's allowed");
        }
        if (loan.fee() > borrower.cash()) {
            return Optional.of("The club can't afford the fee");
        }
        Optional<String> arrival = arrivalBlock(borrower);
        if (arrival.isPresent()) {
            return arrival;
        }
        if (wageBill(borrower.clubId()) + Registrations.share(contract, loan.wageShare()) > borrower.wageBudget()) {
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
        int ability = PlayerValuation.ability(player(request.playerId()));
        long better = ownPlayers(request.parentClubId()).stream()
                .filter(p -> PlayerValuation.ability(p) > ability).count();
        return better < 13 ? new BidResponse(Verdict.REJECT, 0, "They're needed in the first team")
                : new BidResponse(Verdict.ACCEPT, request.fee(), "The loan is agreed");
    }

    /**
     * Makes a loan the two clubs have agreed.
     */
    public Deal loan(PlayerLoan loan) {
        loanBlock(loan).ifPresent(MarketBook::refuse);
        register.pay(loan.borrowingClubId(), loan.parentClubId(), loan.fee());
        register.lend(loan);
        return record(new Deal(DealType.LOAN, loan.playerId(), loan.parentClubId(), loan.borrowingClubId(), loan.fee(),
                register.contractOf(loan.playerId()).annualWage()));
    }

    /**
     * Brings a loaned player back early, which the loan must allow, from the week after it was made.
     */
    public Deal recall(int playerId) {
        PlayerLoan loan = register.loanFor(playerId);
        if (loan == null || !loan.recallable() || week <= loan.fromWeek()) {
            refuse("They can't be recalled");
        }
        register.endLoan(playerId);
        return record(new Deal(DealType.RECALL, playerId, loan.borrowingClubId(), loan.parentClubId(), 0,
                register.contractOf(playerId).annualWage()));
    }

    // The season's end

    void endLoans() {
        register.endLoans();
    }

    /**
     * Ends the contracts that run out with this season, and every loan. The state's season doesn't move on until
     * {@link #nextSeason()}.
     */
    public List<Deal> expireContracts() {
        register.endLoans();
        List<Deal> expired = register.contracts().stream().filter(c -> c.expirySeason() <= season)
                .map(c -> new Deal(DealType.EXPIRY, c.playerId(), c.clubId(), 0, 0, 0)).toList();
        expired.forEach(d -> {
            register.remove(d.playerId());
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
        // A club already over its budget may still agree terms that don't add to the bill
        if (adding > replacing && wageBill(clubId) - replacing + adding > club(clubId).wageBudget()) {
            refuse("It would break the wage budget");
        }
    }

    private Contract requireContract(int playerId) {
        Contract contract = register.contractOf(playerId);
        if (contract == null) {
            refuse("They aren't under contract");
        }
        return contract;
    }

    private static void refuse(String reason) {
        throw new IllegalStateException(reason);
    }

    private void sign(int playerId, int clubId, PersonalTerms terms) {
        register.put(new Contract(playerId, clubId, terms.annualWage(), season + terms.seasons() - 1, terms.fullTime()));
    }

    private Deal record(Deal deal) {
        deals.add(deal);
        return deal;
    }
}
