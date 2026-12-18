package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.league.board.ClubProgress;
import org.merrihurst.subtletungsten.league.board.JobEvent;
import org.merrihurst.subtletungsten.league.board.JobMarket;
import org.merrihurst.subtletungsten.league.board.JobUpdate;
import org.merrihurst.subtletungsten.league.competition.LeagueTable;
import org.merrihurst.subtletungsten.league.competition.Standing;
import org.merrihurst.subtletungsten.league.finance.Cash;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.finance.LedgerCategory;
import org.merrihurst.subtletungsten.league.finance.Popularity;
import org.merrihurst.subtletungsten.league.market.MarketBook;
import org.merrihurst.subtletungsten.league.market.PlayerValuation;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.Outcome;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Moves clubs' popularity on, and lets the boards and the job market act on how their clubs are doing.
 */
final class WeeklyBoards implements WeeklyStep {

    /**
     * How many of a club's latest matches its popularity follows.
     */
    private static final int RECENT_MATCHES = 6;

    /**
     * How far above their division's typical player someone must be to draw a crowd of their own, which is as far above
     * as the market lets a club look for a signing.
     */
    static final int STAR_MARGIN = 8;

    /**
     * @return how many of a club's players stand out in their division
     */
    static int stars(MarketBook book, int clubId, Division division) {
        double typical = book.typicalAbility(division);
        return (int) book.ownPlayers(clubId).stream()
                .filter(p -> PlayerValuation.ability(Cricketer.player(p)) - typical > STAR_MARGIN).count();
    }

    @Override
    public Career apply(Career career, Week thisWeek) {
        Clubs clubs = thisWeek.clubs();
        MarketBook book = thisWeek.book();
        int week = thisWeek.week();
        List<NewsItem> news = thisWeek.news();
        List<Decision> arrivals = thisWeek.arrivals();
        Map<Division, LeagueTable> tables = Tables.all(career);
        Map<Long, FixtureResult> byId = new HashMap<>();
        career.competition().results().forEach(r -> byId.put(r.fixtureId(), r));
        Map<Integer, Popularity> popularity = new HashMap<>(career.money().popularity());
        Set<Integer> professional = book.clubs().stream().map(c -> c.clubId()).collect(Collectors.toSet());
        List<ClubProgress> progress = new ArrayList<>();
        for (Map.Entry<Integer, Division> entry : career.competition().divisions().entrySet()) {
            int clubId = entry.getKey();
            double rate = recentWinRate(career, clubId, byId);
            int cupRounds = Math.max(0, career.competition().cup().reached().getOrDefault(clubId, 1) - 1);
            popularity.put(clubId, popularity.getOrDefault(clubId, Popularity.ORDINARY).weekly(rate, cupRounds,
                    professional.contains(clubId) ? stars(book, clubId, entry.getValue()) : 0));
            LeagueTable table = tables.get(entry.getValue());
            Standing standing = table.standingOf(clubId);
            List<Double> fills = career.money().fills().getOrDefault(clubId, List.of());
            double crowdRatio = fills.isEmpty() ? 1 : fills.stream().mapToDouble(Double::doubleValue).average()
                    .orElse(0.6) / 0.6;
            progress.add(new ClubProgress(clubId, standing.position(), table.standings().size(), standing.played(),
                    career.money().finances().get(ClubIds.clubOf(clubId)).balance(), book.wageBill(clubId), crowdRatio));
        }
        progress.addAll(womensProgress(career, week));
        progress.sort(Comparator.comparingInt(ClubProgress::clubId));
        JobUpdate update = JobMarket.week(career.management(), week, WomensSeason.everySide(career), progress,
                Streams.of(career.seed(), Purpose.BOARD, career.season(), week),
                Streams.of(career.seed(), Purpose.HEADHUNTING, career.season(), week));
        Money money = career.money().withPopularity(popularity);
        for (JobEvent event : update.events()) {
            if (event.type() == JobEvent.Type.HEADHUNTED) {
                money = compensate(money, event, career.season(), week);
            }
        }
        Career updated = career.withMoney(money).withManagement(update.state());
        jobNews(updated, clubs, update.events(), week, news, arrivals);
        return updated;
    }

    /**
     * @return how each women's side stands, for its board: by the women's tables, with its club's money, and crowds as
     * expected, as they aren't counted for a side until the women's money is
     */
    private static List<ClubProgress> womensProgress(Career career, int week) {
        if (career.women().divisions().isEmpty()) {
            return List.of();
        }
        Career view = WomensSeason.view(career);
        Map<Division, LeagueTable> tables = Tables.all(view, Category.WOMEN);
        MarketBook book = MarketBook.open(view.market(), week);
        List<ClubProgress> progress = new ArrayList<>();
        career.women().divisions().forEach((side, division) -> {
            LeagueTable table = tables.get(division);
            Standing standing = table.standingOf(side);
            ClubFinances finances = career.money().finances().get(ClubIds.clubOf(side));
            progress.add(new ClubProgress(side, standing.position(), table.standings().size(), standing.played(),
                    finances == null ? 0 : finances.balance(), book.wageBill(side), 1));
        });
        return progress;
    }

    /**
     * Posts what a club pays for the manager it has taken, to the club that loses them.
     */
    static Money compensate(Money money, JobEvent event, int season, int week) {
        Money paid = Treasury.post(money, event.fromClubId(), season, week, List.of(new Cash(
                LedgerCategory.MANAGER_COMPENSATION_IN, event.compensation(), "Compensation for the manager")));
        return Treasury.post(paid, event.clubId(), season, week, List.of(new Cash(
                LedgerCategory.MANAGER_COMPENSATION_OUT, event.compensation(), "Compensation for the manager")));
    }

    static void jobNews(Career career, Clubs clubs, List<JobEvent> events, int week, List<NewsItem> news,
                        List<Decision> arrivals) {
        int user = career.management().userManagerId();
        for (JobEvent event : events) {
            String club = clubs.club(event.clubId()).name();
            boolean mine = event.managerId() == user;
            switch (event.type()) {
                case SACKED -> {
                    news.add(new NewsItem(career.season(), week, mine ? "You have been sacked by " + club
                            : club + " have sacked their manager"));
                    if (mine) {
                        arrivals.add(new Decision.Sacked(event.clubId()));
                    }
                }
                case RESIGNED -> news.add(new NewsItem(career.season(), week, club + "'s manager has resigned"));
                case RETIRED -> news.add(new NewsItem(career.season(), week, club + "'s manager has retired"));
                case APPOINTED -> news.add(new NewsItem(career.season(), week, mine
                        ? "You have been appointed by " + club : club + " have appointed a new manager"));
                case OFFERED -> {
                    news.add(new NewsItem(career.season(), week, club + " have offered you their job"));
                    arrivals.add(new Decision.JobOffered(event.clubId()));
                }
                case REJECTED -> news.add(new NewsItem(career.season(), week, club + " turned down your application"));
                case HEADHUNTED -> news.add(new NewsItem(career.season(), week, club + " have appointed "
                        + clubs.club(event.fromClubId()).name() + "'s manager, "
                        + career.management().manager(event.managerId()).name() + ", paying £"
                        + String.format(Locale.UK, "%,d", event.compensation()) + " in compensation"));
            }
        }
    }

    private static double recentWinRate(Career career, int clubId, Map<Long, FixtureResult> byId) {
        List<Fixture> mine = career.competition().fixtures().stream()
                .filter(f -> !f.isCup() && f.involves(clubId) && byId.containsKey(f.id()))
                .sorted(Comparator.comparingInt(Fixture::week).thenComparingLong(Fixture::id)).toList();
        List<Fixture> recent = mine.subList(Math.max(0, mine.size() - RECENT_MATCHES), mine.size());
        if (recent.isEmpty()) {
            return 0.5;
        }
        double points = 0;
        for (Fixture fixture : recent) {
            Outcome outcome = byId.get(fixture.id()).outcome();
            boolean home = fixture.homeClubId() == clubId;
            points += outcome == Outcome.HOME_WIN ? (home ? 1 : 0)
                    : outcome == Outcome.AWAY_WIN ? (home ? 0 : 1) : 0.5;
        }
        return points / recent.size();
    }
}
