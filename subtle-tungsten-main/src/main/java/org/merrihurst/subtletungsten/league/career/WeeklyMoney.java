package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.commerce.Commerce;
import org.merrihurst.subtletungsten.league.finance.Cash;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.finance.FinanceDecision;
import org.merrihurst.subtletungsten.league.finance.FinanceEngine;
import org.merrihurst.subtletungsten.league.finance.LedgerCategory;
import org.merrihurst.subtletungsten.league.finance.Popularity;
import org.merrihurst.subtletungsten.league.finance.Settlement;
import org.merrihurst.subtletungsten.league.finance.StaffBudget;
import org.merrihurst.subtletungsten.league.finance.TierEconomics;
import org.merrihurst.subtletungsten.league.finance.WeekAccounts;
import org.merrihurst.subtletungsten.league.groundspeople.Groundstaff;
import org.merrihurst.subtletungsten.league.market.ComputerMarket;
import org.merrihurst.subtletungsten.league.market.Deal;
import org.merrihurst.subtletungsten.league.market.MarketAccounts;
import org.merrihurst.subtletungsten.league.market.MarketBook;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.repository.ClubRepository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The week's money: what the week's events earned each club, from the sport's {@link IncomeSource}, then every
 * club's accounts settled, with whatever their finances force on them.
 */
final class WeeklyMoney implements WeeklyStep {

    /** A town club's staff, which it has none of. */
    static final StaffBudget NO_STAFF = new StaffBudget(0, 0, 0, 0);

    /**
     * How many of its latest crowds a club remembers.
     */
    static final int FILLS_KEPT = 8;

    private final ClubRepository repository;
    private final IncomeSource income;
    private final MoneyObserver observer;

    WeeklyMoney(ClubRepository repository, IncomeSource income, MoneyObserver observer) {
        this.repository = repository;
        this.income = income;
        this.observer = observer;
    }

    @Override
    public Career apply(Career career, Week week) {
        return money(career, week.clubs(), week.book(), week.fixtures(), week.results(), week.news());
    }

    private Career money(Career career, Clubs clubs, MarketBook book, List<Fixture> fixtures,
                         Map<Long, FixtureResult> results, List<NewsItem> news) {
        int season = career.season();
        int week = career.week();
        Map<Integer, Takings> takings = new HashMap<>(income.takings(career, clubs, fixtures, results, news));
        Map<Integer, List<Double>> fills = new HashMap<>(career.money().fills());
        takings.forEach((clubId, club) -> {
            if (!club.fills().isEmpty()) {
                List<Double> recent = new ArrayList<>(fills.getOrDefault(clubId, List.of()));
                recent.addAll(club.fills());
                fills.put(clubId, recent.subList(Math.max(0, recent.size() - FILLS_KEPT), recent.size()));
            }
        });
        career = WomensMoney.opened(career);
        Map<Integer, Integer> towns = womensTakings(career, takings, fixtures);
        Map<Integer, ClubFinances> finances = new HashMap<>(career.money().finances());
        Administrations administrations = new Administrations(career);
        List<Integer> forcedSales = new ArrayList<>();
        List<Integer> forcedCounts = new ArrayList<>();
        List<Integer> settled = new ArrayList<>(career.competition().divisions().keySet());
        settled.addAll(towns.keySet());
        for (int clubId : settled.stream().sorted().toList()) {
            Takings club = takings.getOrDefault(clubId, new Takings());
            ClubFinances before = finances.get(clubId);
            // A town club has only its women's side, and no staff of its own
            Integer town = towns.get(clubId);
            WeekAccounts accounts = WeekAccounts.of(season, week, town == null
                            ? career.competition().divisions().get(clubId) : career.women().divisions().get(town),
                            clubs.ground(clubId))
                    .withStaff(town == null ? career.money().staff().get(clubId) : NO_STAFF)
                    .withGroundsperson(career.extension(Groundstaff.EXTENSION).annualWage(clubId))
                    .withSponsorships(career.money().sponsorships().getOrDefault(clubId, List.of()))
                    .withPopularity(career.money().popularity().getOrDefault(clubId, Popularity.ORDINARY))
                    .withCricket(club.hostedDays(), club.travelDays())
                    .withOther(club.other());
            accounts = MarketAccounts.apply(accounts, book, clubId, List.of());
            Settlement settlement = FinanceEngine.settle(before, accounts);
            finances.put(clubId, settlement.finances());
            for (FinanceDecision decision : settlement.decisions()) {
                String name = clubs.club(decision.clubId()).name();
                switch (decision) {
                    case FinanceDecision.PointsDeduction d -> {
                        String who = administrations.deduct(d, town);
                        news.add(new NewsItem(season, week, name + " have gone into administration"
                                + InsolvencyNews.reason(settlement.finances().administration()) + " and" + who
                                + " lose " + d.points() + " points"));
                    }
                    // A town club's players are the women's market's, which isn't made to sell
                    case FinanceDecision.ForcedSale _ when town != null -> {
                    }
                    case FinanceDecision.ForcedSale d -> {
                        forcedSales.add(d.clubId());
                        forcedCounts.add(d.playerIds().size());
                    }
                    case FinanceDecision.EmbargoLifted _ ->
                            news.add(new NewsItem(season, week, name + " are out of administration"));
                    case FinanceDecision.TransferEmbargo _ -> {
                    }
                }
            }
        }
        Map<Long, Commerce.Crowd> crowdsHeld = new HashMap<>();
        takings.values().forEach(t -> crowdsHeld.putAll(t.crowds()));
        Career updated = career.withMoney(career.money().withFinances(finances).withFills(fills)
                        .withCommerce(career.money().commerce().withCrowdsAdded(crowdsHeld)));
        updated = administrations.applied(updated);
        for (int i = 0; i < forcedSales.size(); i++) {
            updated = forcedSale(updated, forcedSales.get(i), forcedCounts.get(i), news);
        }
        observer.weekSettled(season, week, updated.money());
        return updated.withMoney(Treasury.trim(updated.money(), season, updated.userBusiness()));
    }

    /**
     * Adds the women's week to the clubs' takings: their sides' crowds, cup money and travel, wages and central money.
     *
     * @return the town clubs, which are settled by their women's side's division, with their sides, by club id
     */
    private Map<Integer, Integer> womensTakings(Career career, Map<Integer, Takings> takings, List<Fixture> mens) {
        if (!career.women().founded() || career.women().divisions().isEmpty()) {
            return Map.of();
        }
        Map<Integer, Takings> sides = income.womensTakings(career, takings, mens);
        Map<Integer, Integer> towns = WomensMoney.townSides(career);
        sides.forEach((side, money) -> {
            int club = ClubIds.clubOf(side);
            if (club >= ClubIds.FIRST_AMATEUR) {
                return;
            }
            Takings into = takings.computeIfAbsent(club, _ -> new Takings());
            money.hostedDays().forEach(day -> into.hostedDays().add(day.forSide(Category.WOMEN)));
            money.other().forEach(cash -> into.other().add(cash.forSide(Category.WOMEN)));
            // Travel is paid at the rate of the division the club is settled by, as the men's is, but posted as the
            // women's own so that the two sides' money can be told apart. A club settled by no division isn't settled
            // at all this week, so its travel would have gone nowhere as part of its takings either
            Division settledBy = towns.containsKey(club) ? career.women().divisions().get(side)
                    : career.competition().divisions().get(club);
            if (settledBy != null) {
                into.other().add(new Cash(LedgerCategory.TRAVEL,
                        money.travelDays() * TierEconomics.of(settledBy).trip(), "Women's travel", Category.WOMEN));
            }
        });
        WomensMoney.week(career, career.week()).forEach((club, cash) ->
                takings.computeIfAbsent(club, _ -> new Takings()).other().addAll(cash));
        return towns;
    }

    Career forcedSale(Career career, int clubId, int count, List<NewsItem> news) {
        MarketBook book = MarketBook.open(Treasury.sync(career), career.week());
        ComputerMarket.forcedSale(book, clubId, count, career.userClubs());
        List<Deal> deals = book.deals();
        news.add(new NewsItem(career.season(), career.week(), "To pay its debts "
                + repository.club(clubId).name() + " have sold " + deals.size() + " players"));
        return career.withMarket(book.state())
                .withMoney(Treasury.postDeals(career.money(), deals, career.season(), career.week()));
    }

}
