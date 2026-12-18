package org.merrihurst.subtletungsten.league.market;

import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Who is who in a {@link MarketBook}: its players and clubs, who is contracted or lent to whom, and what follows from
 * that for a roster. It records what it is told and applies no rule about whether business may be done.
 */
final class Registrations {
    private final Map<Integer, LeaguePlayer> players = new LinkedHashMap<>();
    private final Map<Integer, MarketClub> clubs = new LinkedHashMap<>();
    private final Map<Integer, Contract> contracts = new LinkedHashMap<>();
    private final Map<Integer, PlayerLoan> loans = new LinkedHashMap<>();
    private final Map<Integer, Map<Integer, Contract>> byClub = new LinkedHashMap<>();
    /**
     * Each club's own players and the loans it has taken, as last worked out. A computer club's shopping asks for them
     * of every club for every player it considers, between deals that change them only now and then, so they are kept
     * until a contract or a loan changes.
     */
    private final Map<Integer, List<LeaguePlayer>> ownPlayers = new HashMap<>();
    private final Map<Integer, List<PlayerLoan>> loansIn = new HashMap<>();

    Registrations(MarketState state, int week) {
        state.players().forEach(p -> players.put(p.id(), p));
        state.clubs().forEach(c -> clubs.put(c.clubId(), c));
        state.contracts().forEach(this::put);
        // Those whose loans ran out before this week have gone home
        state.loans().stream().filter(l -> l.untilWeek() >= week).forEach(l -> loans.put(l.playerId(), l));
    }

    MarketState state(int season) {
        return new MarketState(season, List.copyOf(players.values()), List.copyOf(clubs.values()),
                List.copyOf(contracts.values()), List.copyOf(loans.values()));
    }

    MarketClub club(int clubId) {
        MarketClub club = clubs.get(clubId);
        if (club == null) {
            throw new IllegalArgumentException("No club " + clubId);
        }
        return club;
    }

    List<MarketClub> clubs() {
        return List.copyOf(clubs.values());
    }

    Collection<LeaguePlayer> players() {
        return players.values();
    }

    boolean knows(int playerId) {
        return players.containsKey(playerId);
    }

    LeaguePlayer player(int playerId) {
        LeaguePlayer player = players.get(playerId);
        if (player == null) {
            throw new IllegalArgumentException("No player " + playerId);
        }
        return player;
    }

    void add(LeaguePlayer player) {
        players.put(player.id(), player);
    }

    Collection<Contract> contracts() {
        return contracts.values();
    }

    /** @return the player's contract, or null for a free agent */
    Contract contractOf(int playerId) {
        return contracts.get(playerId);
    }

    /** @return the loan the player is out on, or null if he isn't */
    PlayerLoan loanFor(int playerId) {
        return loans.get(playerId);
    }

    List<LeaguePlayer> roster(int clubId) {
        List<LeaguePlayer> roster = new ArrayList<>(ownPlayers(clubId));
        loansIn(clubId).forEach(l -> roster.add(player(l.playerId())));
        return roster;
    }

    List<LeaguePlayer> ownPlayers(int clubId) {
        return ownPlayers.computeIfAbsent(clubId, _ -> byClub.getOrDefault(clubId, Map.of()).keySet().stream()
                .filter(id -> !loans.containsKey(id)).map(this::player).toList());
    }

    List<LeaguePlayer> eligible(int clubId, int opponentClubId) {
        return roster(clubId).stream().filter(p -> {
            PlayerLoan loan = loans.get(p.id());
            return loan == null || loan.parentClubId() != opponentClubId;
        }).toList();
    }

    List<LeaguePlayer> freeAgents() {
        return players.values().stream().filter(p -> !contracts.containsKey(p.id())).toList();
    }

    List<PlayerLoan> loansIn(int clubId) {
        return loansIn.computeIfAbsent(clubId, _ -> loans.values().stream()
                .filter(l -> l.borrowingClubId() == clubId).sorted(Comparator.comparingInt(PlayerLoan::playerId))
                .toList());
    }

    long wageBill(int clubId) {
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

    static long share(Contract contract, int percent) {
        return contract.annualWage() * percent / 100;
    }

    long fullTimers(int clubId) {
        return byClub.getOrDefault(clubId, Map.of()).values().stream().filter(Contract::fullTime).count();
    }

    boolean canSpare(int clubId, int playerId) {
        int left = 0;
        int keepers = 0;
        int home = 0;
        for (LeaguePlayer player : ownPlayers(clubId)) {
            if (player.id() != playerId) {
                left++;
                keepers += Cricketer.player(player).wicketkeeper() ? 1 : 0;
                home += player.overseas() ? 0 : 1;
            }
        }
        LeaguePlayer leaving = player(playerId);
        return left >= MarketRules.MIN_ROSTER
                && (!Cricketer.player(leaving).wicketkeeper() || keepers > 0)
                && (leaving.overseas() || home >= MarketRules.MIN_HOME_PLAYERS);
    }

    boolean hasRoom(int clubId) {
        return byClub.getOrDefault(clubId, Map.of()).size() + loansIn(clubId).size() < MarketRules.MAX_ROSTER;
    }

    /** Puts a contract in place of any the player already has. */
    void put(Contract contract) {
        remove(contract.playerId());
        contracts.put(contract.playerId(), contract);
        byClub.computeIfAbsent(contract.clubId(), _ -> new LinkedHashMap<>()).put(contract.playerId(), contract);
        rostersChanged();
    }

    void remove(int playerId) {
        Contract old = contracts.remove(playerId);
        if (old != null) {
            byClub.get(old.clubId()).remove(playerId);
            rostersChanged();
        }
    }

    void lend(PlayerLoan loan) {
        loans.put(loan.playerId(), loan);
        rostersChanged();
    }

    void endLoan(int playerId) {
        loans.remove(playerId);
        rostersChanged();
    }

    void endLoans() {
        loans.clear();
        rostersChanged();
    }

    void spend(int clubId, long amount) {
        clubs.put(clubId, club(clubId).spend(amount));
    }

    void pay(int payerId, int payeeId, long amount) {
        spend(payerId, amount);
        spend(payeeId, -amount);
    }

    /** Forgets what was worked out from the contracts and loans. Every change to either must call it. */
    private void rostersChanged() {
        ownPlayers.clear();
        loansIn.clear();
    }
}
