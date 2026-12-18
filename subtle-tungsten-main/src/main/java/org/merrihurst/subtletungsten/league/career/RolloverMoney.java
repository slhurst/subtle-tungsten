package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.competition.LeagueTable;
import org.merrihurst.subtletungsten.league.competition.Standing;
import org.merrihurst.subtletungsten.league.finance.Cash;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.finance.ComputerClubPolicy;
import org.merrihurst.subtletungsten.league.finance.FinanceDecision;
import org.merrihurst.subtletungsten.league.finance.FinanceEngine;
import org.merrihurst.subtletungsten.league.finance.Ledger;
import org.merrihurst.subtletungsten.league.finance.Popularity;
import org.merrihurst.subtletungsten.league.finance.PrizeMoney;
import org.merrihurst.subtletungsten.league.finance.Settlement;
import org.merrihurst.subtletungsten.league.finance.SponsorSeasonEnd;
import org.merrihurst.subtletungsten.league.finance.Sponsorship;
import org.merrihurst.subtletungsten.league.finance.SponsorshipMarket;
import org.merrihurst.subtletungsten.league.finance.WeekAccounts;
import org.merrihurst.subtletungsten.league.groundspeople.Groundstaff;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.repository.ClubRepository;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The money of a season's end: prizes and sponsors' bonuses, the winter's wages and bills, the computer clubs'
 * dividends, what becomes of the sponsors' deals and the lift that winning gives a club's following.
 */
final class RolloverMoney {

    private final ClubRepository repository;
    private final Weekly weekly;

    RolloverMoney(ClubRepository repository, Weekly weekly) {
        this.repository = repository;
        this.weekly = weekly;
    }

    /**
     * The rest of the money year, from the end of the season: wages and the like still go out, and the weeks' income is
     * the club's central money and its sponsors', so a club's cash goes on moving through the winter.
     */
    Career offSeason(Career start, List<NewsItem> news) {
        Career career = start;
        Clubs clubs = new Clubs(repository, career);
        Map<Integer, List<Contract>> contracts = career.market().contracts().stream()
                .collect(Collectors.groupingBy(Contract::clubId));
        Map<Integer, ClubFinances> finances = new HashMap<>(career.money().finances());
        Administrations administrations = new Administrations(career);
        List<FinanceDecision.ForcedSale> sales = new ArrayList<>();
        // The women's sides' wages and central money go on through the winter too, and a town club is settled by its
        // side's division, as it is in the season
        Map<Integer, Integer> towns = WomensMoney.townSides(career);
        List<Integer> settled = new ArrayList<>(career.competition().divisions().keySet());
        settled.addAll(towns.keySet());
        Map<Integer, Map<Integer, List<Cash>>> womensWeeks = new HashMap<>();
        for (int week = Weekly.SEASON_WEEKS + 1; week <= Weekly.SEASON_WEEKS + Rollover.WINTER_WEEKS; week++) {
            womensWeeks.put(week, WomensMoney.week(career, week));
        }
        for (int clubId : settled.stream().sorted().toList()) {
            Integer town = towns.get(clubId);
            if (!finances.containsKey(clubId)) {
                continue;
            }
            for (int week = Weekly.SEASON_WEEKS + 1; week <= Weekly.SEASON_WEEKS + Rollover.WINTER_WEEKS; week++) {
                WeekAccounts accounts = WeekAccounts.of(career.season(), week, town == null
                                ? career.competition().divisions().get(clubId) : career.women().divisions().get(town),
                                clubs.ground(clubId))
                        .withContracts(contracts.getOrDefault(clubId, List.of()))
                        .withStaff(town == null ? career.money().staff().get(clubId) : WeeklyMoney.NO_STAFF)
                        .withGroundsperson(career.extension(Groundstaff.EXTENSION).annualWage(clubId))
                        .withSponsorships(career.money().sponsorships().getOrDefault(clubId, List.of()))
                        .withOther(womensWeeks.get(week).getOrDefault(clubId, List.of()));
                Settlement settlement = FinanceEngine.settle(finances.get(clubId), accounts);
                finances.put(clubId, settlement.finances());
                for (FinanceDecision decision : settlement.decisions()) {
                    switch (decision) {
                        // A town club's players are the women's market's, which isn't made to sell
                        case FinanceDecision.ForcedSale _ when town != null -> {
                        }
                        case FinanceDecision.PointsDeduction d -> {
                            String who = administrations.deduct(d, town);
                            news.add(new NewsItem(career.season(), 24, clubs.club(clubId).name()
                                    + " have gone into administration over the winter"
                                    + InsolvencyNews.reason(settlement.finances().administration())
                                    + " and" + who + " start next season on minus " + d.points()));
                        }
                        case FinanceDecision.ForcedSale d -> sales.add(d);
                        case FinanceDecision.EmbargoLifted _, FinanceDecision.TransferEmbargo _ -> {
                        }
                    }
                }
            }
        }
        career = administrations.applied(career.withMoney(career.money().withFinances(finances)));
        for (FinanceDecision.ForcedSale sale : sales) {
            career = weekly.forcedSale(career, sale.clubId(), sale.playerIds().size(), news);
        }
        return career;
    }

    /**
     * The owners of the computer's professional clubs take a dividend from the year's spare cash, once its last week's
     * money is in. The user's club keeps its money, as what it does with it is the user's to decide. An amateur club
     * pays none, as its players' wages are too small a reserve to judge by.
     */
    static Career dividends(Career career) {
        Set<Integer> userClubs = CoachingStaff.businesses(career);
        Map<Integer, Long> wageBills = Stream.concat(career.market().contracts().stream(),
                        career.women().market().contracts().stream())
                .collect(Collectors.groupingBy(c -> ClubIds.clubOf(c.clubId()),
                        Collectors.summingLong(Contract::annualWage)));
        Money money = career.money();
        for (var entry : career.competition().divisions().entrySet().stream()
                .sorted(Map.Entry.comparingByKey()).toList()) {
            int club = entry.getKey();
            ClubFinances finances = money.finances().get(club);
            if (userClubs.contains(club) || !entry.getValue().professional() || finances == null) {
                continue;
            }
            Optional<Cash> dividend = ComputerClubPolicy.dividend(finances, wageBills.getOrDefault(club, 0L));
            if (dividend.isPresent()) {
                money = Treasury.post(money, club, career.season(), Ledger.WEEKS, List.of(dividend.get()));
            }
        }
        return career.withMoney(money);
    }

    /**
     * Prize money for where each club finished and for going up, and sponsors' bonuses.
     *
     * @param next the division each club plays in next season
     */
    Career season(Career career, Clubs clubs, Map<Division, LeagueTable> tables,
                               Map<Integer, Division> next, Set<Integer> promoted, int cupWinner,
                               List<NewsItem> news) {
        int season = career.season();
        Money money = career.money();
        for (LeagueTable table : tables.values()) {
            for (Standing standing : table.standings()) {
                int club = standing.clubId();
                List<Cash> prizes = PrizeMoney.season(table.division(), standing.position(),
                        table.standings().size(), promoted.contains(club));
                money = Treasury.post(money, club, season, Weekly.SEASON_WEEKS, prizes);
                long won = prizes.stream().mapToLong(Cash::amount).sum();
                if (won > 0 && career.userBusiness().equals(OptionalInt.of(club))) {
                    news.add(new NewsItem(season, Weekly.SEASON_WEEKS, clubs.club(club).name() + " receive "
                            + PrizeMoney.pounds(won) + " in League prize money"));
                }
                boolean trophy = standing.position() == 1 || club == cupWinner;
                SponsorSeasonEnd end = SponsorshipMarket.seasonEnd(money.sponsorships().getOrDefault(club, List.of()),
                        season, table.division(), next.get(club), trophy);
                money = Treasury.post(money, club, season, Weekly.SEASON_WEEKS, end.bonuses());
            }
        }
        return career.withMoney(money);
    }

    /**
     * Sponsors cut their deals with a club below the division they signed it in or walk away, and deals that have run
     * out end.
     */
    Career sponsorDeals(Career career, Map<Division, LeagueTable> tables, Map<Integer, Division> next,
                               int cupWinner) {
        Money money = career.money();
        Map<Integer, List<Sponsorship>> sponsorships = new HashMap<>(money.sponsorships());
        for (LeagueTable table : tables.values()) {
            for (Standing standing : table.standings()) {
                int club = standing.clubId();
                boolean trophy = standing.position() == 1 || club == cupWinner;
                sponsorships.put(club, SponsorshipMarket.seasonEnd(sponsorships.getOrDefault(club, List.of()),
                        career.season(), table.division(), next.get(club), trophy).deals());
            }
        }
        return career.withMoney(money.withSponsorships(sponsorships));
    }

    /**
     * Lifts the following of each division's champions and the cup's winner, beyond what their results did.
     *
     * @param cupWinner the cup's winner, or 0 if it has none
     */
    static Career honoured(Career career, Collection<Integer> champions, int cupWinner) {
        Map<Integer, Popularity> popularity = new HashMap<>(career.money().popularity());
        Set<Integer> winners = new TreeSet<>(champions);
        if (cupWinner != 0) {
            winners.add(cupWinner);
        }
        winners.forEach(club -> popularity.put(club,
                popularity.getOrDefault(club, Popularity.ORDINARY).honoured()));
        return career.withMoney(career.money().withPopularity(popularity));
    }
}
