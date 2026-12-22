package org.merrihurst.career;

import org.merrihurst.career.competition.ClubMove;
import org.merrihurst.career.competition.LeagueTable;
import org.merrihurst.career.competition.Standing;
import org.merrihurst.career.finance.Cash;
import org.merrihurst.career.finance.ClubFinances;
import org.merrihurst.career.finance.Ledger;
import org.merrihurst.career.finance.LedgerCategory;
import org.merrihurst.career.finance.PrizeMoney;
import org.merrihurst.career.finance.TierEconomics;
import org.merrihurst.career.market.MarketState;
import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Contract;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.world.ClubDirectory;
import org.merrihurst.career.world.ClubIds;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * The women's game's money ({@code docs/womens-cricket.md}, "Money"), which is the men's equal: a women's side earns
 * and costs what a men's side of its division's standing does ({@link TierEconomics#of} maps one to the other), and its
 * money is its club's, posted to the club's one ledger.
 * <p>
 * A club with both sides is settled as one, with the women's side's crowds, travel, wages and central money added to
 * the men's week ({@link WeeklyMoney}). A town club has only its women's side, so it's settled by that side's division.
 */
final class WomensMoney {

    /**
     * The share of a club's sponsorship that its shirt brings, which a women's side's own shirt is worth as the men's
     * is.
     */
    static final double SHIRT_SHARE = 0.5;

    private WomensMoney() {
    }

    /**
     * The women's sides of the pyramid that belong to a town club, whose club has no men's side to be settled with.
     *
     * @return the town clubs' sides, by club id
     */
    static Map<Integer, Integer> townSides(Career career) {
        Map<Integer, Integer> towns = new TreeMap<>();
        career.women().divisions().keySet().forEach(side -> {
            int club = ClubIds.clubOf(side);
            if (!career.competition().divisions().containsKey(club) && club < ClubIds.FIRST_AMATEUR) {
                towns.put(club, side);
            }
        });
        return towns;
    }

    /**
     * Opens the books of the town clubs that have none yet: a new career's, or one whose women came before their
     * money. A town club starts with half a season of its division's central money in the bank.
     */
    static Career opened(Career career) {
        Map<Integer, Integer> towns = townSides(career);
        if (towns.keySet().stream().allMatch(career.money().finances()::containsKey)) {
            return career;
        }
        Map<Integer, ClubFinances> finances = new HashMap<>(career.money().finances());
        towns.forEach((club, side) -> finances.computeIfAbsent(club, _ -> ClubFinances.opening(club,
                TierEconomics.of(career.women().divisions().get(side)).centralMoney() / 2)));
        return career.withMoney(career.money().withFinances(finances));
    }

    /**
     * What each women's side costs and brings in this week beyond its matches, by club id: its wages and, for a side
     * whose club is settled by its men's division, its own division's central money.
     */
    static Map<Integer, List<Cash>> week(Career career, int week) {
        Map<Integer, Long> wages = career.women().market().contracts().stream()
                .collect(Collectors.groupingBy(Contract::clubId, Collectors.summingLong(Contract::annualWage)));
        Set<Integer> towns = townSides(career).keySet();
        Map<Division, Long> commercial = commercial(career);
        Map<Integer, List<Cash>> cash = new TreeMap<>();
        career.women().divisions().forEach((side, division) -> {
            int club = ClubIds.clubOf(side);
            List<Cash> lines = new ArrayList<>();
            lines.add(new Cash(LedgerCategory.WAGES, Ledger.weeklyShare(wages.getOrDefault(side, 0L), week),
                    "Women's wages", Category.WOMEN));
            lines.add(new Cash(LedgerCategory.SPONSORSHIP,
                    Ledger.weeklyShare(commercial.getOrDefault(division.standing(), 0L), week), "Women's sponsors",
                    Category.WOMEN));
            if (!towns.contains(club)) {
                lines.add(new Cash(LedgerCategory.CENTRAL,
                        Ledger.weeklyShare(TierEconomics.of(division).centralMoney(), week), "Women's central money",
                        Category.WOMEN));
            }
            cash.put(club, lines);
        });
        return cash;
    }

    /**
     * What a women's side's own shirt brings in a year: the shirt's share of what a men's club of its division's
     * standing makes from its sponsors on average, since the two games' money is equal.
     *
     * @return by men's division
     */
    static Map<Division, Long> commercial(Career career) {
        Map<Division, List<Long>> fees = new TreeMap<>();
        career.competition().divisions().forEach((club, division) -> fees.computeIfAbsent(division,
                _ -> new ArrayList<>()).add(career.money().sponsorships().getOrDefault(club, List.of())
                .stream().filter(s -> s.activeIn(career.season())).mapToLong(s -> s.annualFee()).sum()));
        Map<Division, Long> average = new TreeMap<>();
        fees.forEach((division, list) -> average.put(division,
                Math.round(list.stream().mapToLong(Long::longValue).average().orElse(0) * SHIRT_SHARE)));
        return average;
    }

    /**
     * Fits a newly founded women's side's contracts to what its board would allow
     * ({@link PreSeasonTargets#womensTargets}): a
     * side whose wage bill is over its budget has every wage cut in proportion, so that founding doesn't give a club a
     * side it can't pay for. A side's budget is reckoned from what a men's side of its standing would take in, so the
     * two games' money stays equal. No wage is cut below 100, so a side far over its budget may stay a little over.
     */
    static Career fitted(Career career, ClubDirectory repository) {
        Map<Integer, Long> budgets = new HashMap<>();
        PreSeasonTargets.womensTargets(career, repository).forEach(t -> budgets.put(t.clubId(), t.wageBudget()));
        Map<Integer, Long> bills = career.women().market().contracts().stream()
                .collect(Collectors.groupingBy(Contract::clubId, Collectors.summingLong(Contract::annualWage)));
        List<Contract> contracts = career.women().market().contracts().stream().map(c -> {
            long budget = budgets.getOrDefault(c.clubId(), Long.MAX_VALUE);
            long bill = bills.getOrDefault(c.clubId(), 0L);
            if (bill <= budget) {
                return c;
            }
            long wage = Math.max(100, Math.round(c.annualWage() * (double) budget / bill / 100) * 100);
            return new Contract(c.playerId(), c.clubId(), wage, c.expirySeason(), c.fullTime());
        }).toList();
        var market = career.women().market();
        return career.withWomen(career.women().withMarket(new MarketState(
                market.season(), market.players(), market.clubs(), contracts, market.loans())));
    }

    /**
     * Pays the women's sides their League prize money for where they finished and for going up.
     *
     * @return the career with the prizes posted, and news of the user's side's
     */
    static Career prizes(Career career, Map<Division, LeagueTable> tables,
                         Map<Division, Map<CompetitionFormat, Integer>> formatWinners, List<ClubMove> moves) {
        Set<Integer> promoted = moves.stream().filter(m -> m.reason() == ClubMove.Reason.PROMOTED)
                .map(ClubMove::clubId).collect(Collectors.toSet());
        Money money = career.money();
        OptionalInt user = career.userClub();
        List<NewsItem> news = new ArrayList<>();
        for (LeagueTable table : tables.values()) {
            for (Standing standing : table.standings()) {
                int side = standing.clubId();
                List<CompetitionFormat> topped = RolloverMoney.topped(formatWinners, table.division(), side);
                List<Cash> prizes = new ArrayList<>(PrizeMoney.season(table.division(), standing.position(),
                        table.standings().size(), promoted.contains(side)));
                prizes.addAll(PrizeMoney.formats(table.division(), topped));
                money = Treasury.post(money, side, career.season(), Weekly.SEASON_WEEKS, prizes);
                long won = prizes.stream().mapToLong(Cash::amount).sum();
                if (won > 0 && user.equals(OptionalInt.of(side))) {
                    news.add(new NewsItem(career.season(), Weekly.SEASON_WEEKS, "Your side receive "
                            + PrizeMoney.pounds(won) + " in Women's League prize money"));
                    RolloverMoney.formatNews(topped, "your side", table.division()).ifPresent(line ->
                            news.add(new NewsItem(career.season(), Weekly.SEASON_WEEKS, line)));
                }
            }
        }
        return career.withMoney(money).withNews(news);
    }
}
