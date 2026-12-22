package org.merrihurst.career;

import org.merrihurst.career.competition.LeagueTable;
import org.merrihurst.career.competition.Standing;
import org.merrihurst.career.finance.Cash;
import org.merrihurst.career.finance.ClubFinances;
import org.merrihurst.career.finance.FinanceDecision;
import org.merrihurst.career.finance.FinanceEngine;
import org.merrihurst.career.finance.Popularity;
import org.merrihurst.career.finance.PrizeMoney;
import org.merrihurst.career.finance.Settlement;
import org.merrihurst.career.finance.SponsorSeasonEnd;
import org.merrihurst.career.finance.Sponsorship;
import org.merrihurst.career.finance.SponsorshipMarket;
import org.merrihurst.career.finance.WeekAccounts;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Contract;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.world.ClubDirectory;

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

/**
 * The money of a season's end: prizes and sponsors' bonuses, the winter's wages and bills,
 * what becomes of the sponsors' deals and the lift that winning gives a club's following.
 */
final class RolloverMoney {

    private final ClubDirectory repository;
    private final Weekly weekly;

    RolloverMoney(ClubDirectory repository, Weekly weekly) {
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
                        .withGroundsperson(CareerHooks.annualWages(career, clubId))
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
     * Prize money for where each club finished and for going up, and sponsors' bonuses.
     *
     * @param next the division each club plays in next season
     */
    Career season(Career career, Clubs clubs, Map<Division, LeagueTable> tables,
                               Map<Integer, Division> next, Set<Integer> promoted, int cupWinner,
                               List<NewsItem> news) {
        int season = career.season();
        Money money = career.money();
        Map<Division, Map<CompetitionFormat, Integer>> formatWinners = Tables.formatWinners(career, tables.keySet());
        for (LeagueTable table : tables.values()) {
            for (Standing standing : table.standings()) {
                int club = standing.clubId();
                List<CompetitionFormat> topped = topped(formatWinners, table.division(), club);
                List<Cash> prizes = new ArrayList<>(PrizeMoney.season(table.division(), standing.position(),
                        table.standings().size(), promoted.contains(club)));
                prizes.addAll(PrizeMoney.formats(table.division(), topped));
                money = Treasury.post(money, club, season, Weekly.SEASON_WEEKS, prizes);
                long won = prizes.stream().mapToLong(Cash::amount).sum();
                if (won > 0 && career.userBusiness().equals(OptionalInt.of(club))) {
                    news.add(new NewsItem(season, Weekly.SEASON_WEEKS, clubs.club(club).name() + " receive "
                            + PrizeMoney.pounds(won) + " in League prize money"));
                    formatNews(topped, clubs.club(club).name(), table.division())
                            .ifPresent(line -> news.add(new NewsItem(season, Weekly.SEASON_WEEKS, line)));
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
     * @return the formats whose tables the club topped in its division, in their order
     */
    static List<CompetitionFormat> topped(Map<Division, Map<CompetitionFormat, Integer>> winners, Division division,
                                          int club) {
        return winners.getOrDefault(division, Map.of()).entrySet().stream()
                .filter(e -> e.getValue() == club)
                .map(Map.Entry::getKey)
                .toList();
    }

    /**
     * @param who the side as the news names it
     * @return the news of the format tables the side topped, which starts with the formats' names since a sport's
     * labels are written to start a sentence, or none if it topped none
     */
    static Optional<String> formatNews(List<CompetitionFormat> topped, String who, Division division) {
        if (topped.isEmpty()) {
            return Optional.empty();
        }
        List<String> labels = topped.stream().map(f -> f.traits().label()).toList();
        String named = labels.size() == 1 ? labels.getFirst()
                : String.join(", ", labels.subList(0, labels.size() - 1)) + " and " + labels.getLast();
        return Optional.of(named + (labels.size() == 1 ? " table: " : " tables: ") + who + " finish top in "
                + division.inSentence() + " and win "
                + PrizeMoney.pounds(PrizeMoney.formatWinner(division) * labels.size()));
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
