package org.merrihurst.career.market;

import org.merrihurst.career.model.Contract;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.LeaguePlayer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * What players and computer sellers want in a {@link MarketBook}: what a player is worth, what they ask of a club and
 * whether they'll join it at all. It only reads the registrations and never changes them.
 */
final class Negotiations {
    private static final double[] DEFAULT_TYPICAL = {75, 68, 62, 57, 45};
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

    private final Registrations register;
    private final int season;
    private final int squad;
    private final Map<Integer, Double> typical = new LinkedHashMap<>();

    /**
     * @param asOpened the contracts the book was opened with, which fix each division's typical player
     * @param squad    the players in a typical squad, which measures how rich a club is ({@link Wealth})
     */
    Negotiations(Registrations register, Collection<Contract> asOpened, int season, int squad) {
        this.register = register;
        this.season = season;
        this.squad = squad;
        Map<Division, List<Integer>> abilities = new TreeMap<>();
        for (Contract contract : asOpened) {
            abilities.computeIfAbsent(register.club(contract.clubId()).division(), _ -> new ArrayList<>())
                    .add(PlayerValuation.ability(register.player(contract.playerId())));
        }
        for (int tier = 1; tier <= DEFAULT_TYPICAL.length; tier++) {
            int t = tier;
            typical.put(t, abilities.entrySet().stream().filter(e -> e.getKey().tier() == t)
                    .flatMap(e -> e.getValue().stream()).mapToInt(Integer::intValue).average()
                    .orElse(DEFAULT_TYPICAL[t - 1]));
        }
    }

    double typicalAbility(Division division) {
        return typical.get(division.tier());
    }

    long value(int playerId) {
        Contract contract = register.contractOf(playerId);
        if (contract == null) {
            return 0;
        }
        Division division = register.club(contract.clubId()).division();
        return PlayerValuation.value(register.player(playerId), division, typicalAbility(division),
                contract.expirySeason() - season);
    }

    /**
     * @return how much more than the going rate a club is asked, for how rich it is
     */
    double wealth(int clubId) {
        MarketClub club = register.club(clubId);
        return Wealth.premium(club.cash(), club.division(), squad);
    }

    long askingPrice(int playerId, int buyerId) {
        return PlayerValuation.roundToHundred(askingPrice(playerId) * wealth(buyerId));
    }

    long askingPrice(int playerId) {
        Contract contract = register.contractOf(playerId);
        if (contract == null) {
            return 0;
        }
        int ability = PlayerValuation.ability(register.player(playerId));
        int better = 0;
        for (LeaguePlayer player : register.ownPlayers(contract.clubId())) {
            better += PlayerValuation.ability(player) > ability ? 1 : 0;
        }
        double premium = better < 5 ? 1.5 : better < 14 ? 1.15 : 0.85;
        return PlayerValuation.roundToHundred(value(playerId) * premium);
    }

    PersonalTerms demand(int playerId, int clubId) {
        PersonalTerms going = goingRate(playerId, clubId);
        Contract contract = register.contractOf(playerId);
        if (contract == null || contract.clubId() == clubId
                || register.club(clubId).division().tier() > register.club(contract.clubId()).division().tier()) {
            return going;
        }
        // Nobody moves within a division, or up, for less than he's paid: a club that pays above the going rate
        // keeps its players from those that don't
        return new PersonalTerms(Math.max(going.annualWage(), contract.annualWage()), going.seasons(), going.fullTime());
    }

    PersonalTerms goingRate(int playerId, int clubId) {
        LeaguePlayer player = register.player(playerId);
        Division destination = register.club(clubId).division();
        long wage = PlayerValuation.wage(player, destination, typicalAbility(destination));
        // A player good enough for a higher division asks no more than it would pay him. A wage rises steeply for the
        // best, measured against a division's typical player, so a lower division's best would otherwise ask more of
        // his club than a division where he's only ordinary pays
        int ability = PlayerValuation.ability(player);
        for (Division above = destination.above(); above != null && ability >= typicalAbility(above);
             above = above.above()) {
            wage = Math.min(wage, PlayerValuation.wage(player, above, typicalAbility(above)));
        }
        Contract contract = register.contractOf(playerId);
        double asked = wealth(clubId);
        if (contract != null && destination.tier() > register.club(contract.clubId()).division().tier()) {
            asked *= 1.15;
        }
        if (asked != 1) {
            wage = PlayerValuation.roundToHundred(wage * asked);
        }
        int seasons = player.age() >= 33 ? 1 : player.age() >= 30 ? 2 : 3;
        return new PersonalTerms(wage, seasons, destination.professional());
    }


    long leastWage(int playerId, int clubId, int seasons) {
        LeaguePlayer player = register.player(playerId);
        PersonalTerms asked = demand(playerId, clubId);
        int extra = seasons - asked.seasons();
        double length = player.age() >= 30 ? -0.03 * extra
                : player.age() <= 23 ? 0.02 * Math.max(0, extra) : -0.01 * extra;
        double share = EASIEST_FLOOR
                + (HARDEST_FLOOR - EASIEST_FLOOR) * PlayerValuation.temperament(player, HAGGLING_SALT) + length;
        return Math.min(asked.annualWage(),
                PlayerValuation.roundToHundred(asked.annualWage() * Math.max(LOWEST_FLOOR, share)));
    }

    TermsResponse respondToTerms(int playerId, int clubId, PersonalTerms offer) {
        Division destination = register.club(clubId).division();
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
        return new TermsResponse(Verdict.REJECT, null, MarketBook.WAGE_TOO_LOW);
    }

    Optional<String> unwilling(int playerId, int clubId) {
        if (willingness(playerId, clubId) >= 0) {
            return Optional.empty();
        }
        Contract contract = register.contractOf(playerId);
        Division current = contract == null ? null : register.club(contract.clubId()).division();
        if (!dropping(current, register.club(clubId).division())) {
            return Optional.of("They want to play at a higher level");
        }
        return Optional.of(current.professional() && !register.club(clubId).division().professional()
                ? "They won't go part-time" : "They won't drop a division");
    }

    double willingness(int playerId, int clubId) {
        Division destination = register.club(clubId).division();
        if (destination.tier() == 1) {
            return MarketBook.ANY_WILLINGNESS;
        }
        LeaguePlayer player = register.player(playerId);
        Contract contract = register.contractOf(playerId);
        Division current = contract == null ? null : register.club(contract.clubId()).division();
        // Older players settle for less, and those without a club, or staying put, are easier to please
        int margin = player.age() >= 33 ? 16 : player.age() >= 30 ? 12 : 8;
        if (!dropping(current, destination)) {
            margin += 6;
        }
        return margin - (PlayerValuation.ability(player) - typicalAbility(destination));
    }

    private static boolean dropping(Division current, Division destination) {
        return current != null && destination.tier() > current.tier();
    }
}
