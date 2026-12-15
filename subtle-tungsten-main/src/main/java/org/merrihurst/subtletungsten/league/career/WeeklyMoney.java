package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.league.finance.StaffBudget;
import org.merrihurst.subtletungsten.league.FixtureSetup;
import org.merrihurst.subtletungsten.league.FixtureSimulator;
import org.merrihurst.subtletungsten.league.competition.CupRound;
import org.merrihurst.subtletungsten.league.competition.PointsDeduction;
import org.merrihurst.subtletungsten.league.competition.SeasonCalendar;
import org.merrihurst.subtletungsten.league.competition.SharedGrounds;
import org.merrihurst.subtletungsten.league.squad.SeasonDays;
import org.merrihurst.subtletungsten.league.commerce.Commerce;
import org.merrihurst.subtletungsten.league.finance.AttendanceModel;
import org.merrihurst.subtletungsten.league.finance.Attendance;
import org.merrihurst.subtletungsten.league.finance.Cash;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.finance.FinanceDecision;
import org.merrihurst.subtletungsten.league.finance.FinanceEngine;
import org.merrihurst.subtletungsten.league.finance.HomeDay;
import org.merrihurst.subtletungsten.league.finance.LedgerCategory;
import org.merrihurst.subtletungsten.league.finance.MatchDay;
import org.merrihurst.subtletungsten.league.finance.Popularity;
import org.merrihurst.subtletungsten.league.finance.PrizeMoney;
import org.merrihurst.subtletungsten.league.finance.Settlement;
import org.merrihurst.subtletungsten.league.finance.TicketPrices;
import org.merrihurst.subtletungsten.league.finance.WeekAccounts;
import org.merrihurst.subtletungsten.league.market.ComputerMarket;
import org.merrihurst.subtletungsten.league.market.Deal;
import org.merrihurst.subtletungsten.league.market.MarketAccounts;
import org.merrihurst.subtletungsten.league.market.MarketBook;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.Outcome;
import org.merrihurst.subtletungsten.repository.ClubRepository;

import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

/**
 * The week's money: every fixture's crowds, cup gates, prizes and travel, then every club's accounts settled, with
 * whatever their finances force on them.
 */
final class WeeklyMoney implements WeeklyStep {

    /**
     * How many of its latest crowds a club remembers.
     */
    static final int FILLS_KEPT = 8;
    /** The women's generator's second argument after the season, for the women's crowds; the week comes after. */
    private static final int WOMENS_CROWDS = 11;
    /** How much bigger a double-header's crowd is than the bigger of its two matches' would be. */
    static final double DOUBLE_HEADER_CROWD = 1.1;
    /** A town club's staff, which it has none of. */
    static final StaffBudget NO_STAFF = new StaffBudget(0, 0, 0, 0);

    private final ClubRepository repository;
    private final FixtureSimulator simulator;
    private final MoneyObserver observer;

    WeeklyMoney(ClubRepository repository, FixtureSimulator simulator, MoneyObserver observer) {
        this.repository = repository;
        this.simulator = simulator;
        this.observer = observer;
    }

    private static final class Takings {
        private final List<HomeDay> homeDays = new ArrayList<>();
        private final List<Cash> other = new ArrayList<>();
        private int travelDays;
        private final Map<Long, Commerce.Crowd> crowds = new HashMap<>();
        /** Where in the home days each of the club's league T20s is, which may be one half of a double-header. */
        private final Map<Long, Integer> evenings = new HashMap<>();
    }

    @Override
    public Career apply(Career career, Week week) {
        return money(career, week.clubs(), week.book(), week.fixtures(), week.results(), week.news());
    }

    private Career money(Career career, Clubs clubs, MarketBook book, List<Fixture> fixtures,
                         Map<Long, FixtureResult> results, List<NewsItem> news) {
        int season = career.season();
        int week = career.week();
        RandomGenerator crowds = Streams.of(career.seed(), Purpose.CROWDS, season, week);
        Map<Integer, Takings> takings = new HashMap<>();
        Map<Integer, List<Double>> fills = new HashMap<>(career.money().fills());
        for (Fixture fixture : fixtures) {
            gate(career, clubs, fixture, results.get(fixture.id()), crowds, takings, fills);
            if (fixture.isCup()) {
                cupPrizeNews(career, clubs, fixture, results.get(fixture.id()), news);
            }
        }
        career = WomensMoney.opened(career);
        Map<Integer, Integer> towns = womensTakings(career, takings, fixtures);
        Map<Integer, ClubFinances> finances = new HashMap<>(career.money().finances());
        List<SeasonDeduction> deductions = new ArrayList<>(career.competition().deductions());
        List<SeasonDeduction> womensDeductions = new ArrayList<>(career.women().competition().deductions());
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
                    .withGroundsperson(career.groundstaff().annualWage(clubId))
                    .withSponsorships(career.money().sponsorships().getOrDefault(clubId, List.of()))
                    .withPopularity(career.money().popularity().getOrDefault(clubId, Popularity.ORDINARY))
                    .withCricket(club.homeDays, club.travelDays)
                    .withOther(club.other);
            accounts = MarketAccounts.apply(accounts, book, clubId, List.of());
            Settlement settlement = FinanceEngine.settle(before, accounts);
            finances.put(clubId, settlement.finances());
            for (FinanceDecision decision : settlement.decisions()) {
                String name = clubs.club(decision.clubId()).name();
                switch (decision) {
                    case FinanceDecision.PointsDeduction d when town != null -> {
                        womensDeductions.add(new SeasonDeduction(d.season(), PointsDeduction.administration(town)));
                        news.add(new NewsItem(season, week, name + " have gone into administration"
                                + InsolvencyNews.reason(settlement.finances().administration()) + " and their side lose "
                                + d.points() + " points"));
                    }
                    case FinanceDecision.PointsDeduction d -> {
                        deductions.add(new SeasonDeduction(d.season(), PointsDeduction.administration(d.clubId())));
                        news.add(new NewsItem(season, week, name + " have gone into administration"
                                + InsolvencyNews.reason(settlement.finances().administration()) + " and lose "
                                + d.points() + " points"));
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
        takings.values().forEach(t -> crowdsHeld.putAll(t.crowds));
        Career updated = career.withMoney(career.money().withFinances(finances).withFills(fills)
                        .withCommerce(career.money().commerce().withCrowdsAdded(crowdsHeld)))
                .withCompetition(career.competition().withDeductions(deductions));
        if (!womensDeductions.equals(career.women().competition().deductions())) {
            Women women = updated.women();
            updated = updated.withWomen(new Women(women.competition().withDeductions(womensDeductions),
                    women.market(), women.outside()));
        }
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
        Career women = WomensSeason.view(career);
        Clubs clubs = new Clubs(repository, women);
        RandomGenerator crowds = Streams.of(career.seed(), Purpose.WOMEN, career.season(), WOMENS_CROWDS,
                career.week());
        Map<Long, FixtureResult> results = new HashMap<>();
        women.competition().results().forEach(r -> results.put(r.fixtureId(), r));
        Map<Integer, Takings> sides = new HashMap<>();
        women.competition().fixtures().stream().filter(f -> f.week() == career.week() && results.containsKey(f.id()))
                .sorted(java.util.Comparator.comparingLong(Fixture::id))
                // A women's crowd isn't one of the fills a club's prices are judged by
                .forEach(f -> gate(women, clubs, f, results.get(f.id()), crowds, sides, new HashMap<>()));
        doubleHeaders(women, takings, sides, mens);
        sides.forEach((side, money) -> {
            int club = ClubIds.clubOf(side);
            if (club >= ClubIds.FIRST_AMATEUR) {
                return;
            }
            Takings into = takings.computeIfAbsent(club, _ -> new Takings());
            into.homeDays.addAll(money.homeDays);
            into.other.addAll(money.other);
            into.travelDays += money.travelDays;
        });
        WomensMoney.week(career, career.week()).forEach((club, cash) ->
                takings.computeIfAbsent(club, _ -> new Takings()).other.addAll(cash));
        return WomensMoney.townSides(career);
    }

    /**
     * Makes each double-header one crowd: a club's two sides' T20s on the same evening at its ground are watched by the
     * bigger of their crowds and a tenth more, as people come early or stay on, though never more than the two would
     * have been apart. Each side's takings have the share of it that their own crowd was of the two.
     */
    private static void doubleHeaders(Career women, Map<Integer, Takings> takings, Map<Integer, Takings> sides,
                                      List<Fixture> mens) {
        Map<List<Integer>, Fixture> evenings = new HashMap<>();
        mens.stream().filter(SharedGrounds::doubleHeader).filter(f -> !f.neutralVenue())
                .forEach(f -> evenings.put(List.of(f.homeClubId(), SeasonDays.start(f)), f));
        women.competition().fixtures().stream()
                .filter(f -> f.week() == women.week() && SharedGrounds.doubleHeader(f))
                .forEach(f -> {
                    Fixture men = evenings.get(List.of(ClubIds.clubOf(f.homeClubId()), SeasonDays.start(f)));
                    Takings side = sides.get(f.homeClubId());
                    Takings club = men == null ? null : takings.get(men.homeClubId());
                    if (side == null || club == null || !side.evenings.containsKey(f.id())
                            || !club.evenings.containsKey(men.id())) {
                        return;
                    }
                    int w = side.evenings.get(f.id());
                    int m = club.evenings.get(men.id());
                    int[] shared = sharedCrowd(club.homeDays.get(m).crowd(), side.homeDays.get(w).crowd());
                    club.homeDays.set(m, withCrowd(club.homeDays.get(m), shared[0]));
                    side.homeDays.set(w, withCrowd(side.homeDays.get(w), shared[1]));
                });
    }

    /**
     * @return a double-header's crowd, split between its two matches: the men's first, then the women's
     */
    static int[] sharedCrowd(int men, int women) {
        int total = (int) Math.min(men + (long) women, Math.round(Math.max(men, women) * DOUBLE_HEADER_CROWD));
        if (total == 0) {
            return new int[]{0, 0};
        }
        int first = (int) Math.round((double) total * men / (men + women));
        return new int[]{first, total - first};
    }

    private static HomeDay withCrowd(HomeDay day, int crowd) {
        return new HomeDay(crowd, day.ticketPrice(), day.cup(), day.format(), day.sky());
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

    /**
     * @return the share of the day's play the rain in the forecast takes, from 0 to 1, counting a limited-overs match's
     * day as its two innings
     */
    static double rainShare(MatchWeather forecast, MatchType type, int day) {
        int from = type.isMultiDay() ? day * type.getOversPerDay() : 0;
        int length = type.isMultiDay() ? type.getOversPerDay() : type.getMaxOvers();
        int lost = forecast.stoppages().stream()
                // The public can't know of rain that comes once a limited-overs match is under way
                .filter(s -> s.cause() == Stoppage.Cause.RAIN && s.from() >= from
                        && s.from() < from + (type.isMultiDay() ? length : 1))
                .mapToInt(Stoppage::overs).sum();
        return Math.min(1, (double) lost / length);
    }

    /**
     * @return what a ticket for the fixture costs, in pounds: the home club's price for its format, or a set one where
     * nobody is at home or the home club is an amateur one
     */
    static long ticketPrice(Career career, Clubs clubs, Fixture fixture) {
        int home = fixture.homeClubId();
        CompetitionFormat format = fixture.format();
        return fixture.neutralVenue() ? TicketPrices.usual(Division.ONE).price(format)
                : clubs.amateur(home) ? TicketPrices.usual(Division.NATIONAL_NORTH).price(format) / 2
                : career.money().ticketPrices(home, career.competition().divisions().get(home)).price(format);
    }

    /**
     * @return how many can get in to watch the fixture
     */
    static int capacity(Clubs clubs, Fixture fixture) {
        return fixture.neutralVenue() ? clubs.ground(0).capacity() : clubs.capacity(fixture.homeClubId());
    }

    /**
     * One day of a fixture, as the public sees it coming, which is what decides its crowd. It's the same whether the
     * fixture is simulated or the user plays it, so the crowd in the stands of a match being played
     * ({@link CareerOccasions}) is the one its gate will be worked out from.
     *
     * @param forecast  the weather the fixture is played in
     * @param d         which day of the fixture, from 0
     * @param washedOut whether rain stops any play at all
     */
    static MatchDay matchDay(Career career, Clubs clubs, Fixture fixture, MatchWeather forecast, int d,
                             boolean washedOut) {
        int home = fixture.homeClubId();
        int away = fixture.awayClubId();
        boolean neutral = fixture.neutralVenue();
        boolean professional = !fixture.isCup() && fixture.division().professional();
        var matchDays = SeasonCalendar.matchDays(fixture, professional);
        boolean lit = clubs.ground(neutral ? 0 : home).floodlights();
        MatchType type = FixtureSetup.matchType(fixture.format());
        DayOfWeek day = matchDays.first().plus(d);
        boolean holiday = SeasonCalendar.holidayWeeks().contains(fixture.week())
                && day.getValue() >= DayOfWeek.SATURDAY.getValue();
        MatchDay matchDay = MatchDay.of(fixture.format(), clubs.support(home), clubs.support(away),
                        ticketPrice(career, clubs, fixture), capacity(clubs, fixture))
                .withRivalry(clubs.rivalry(home, away))
                .withDay(day, holiday)
                .withDayOfMatch(d)
                .withFloodlights(lit && matchDays.evening())
                .withWeather(forecast.skyOn(d + 1), washedOut ? 0.9 : rainShare(forecast, type, d), washedOut);
        return fixture.isCup() ? matchDay.asCupTie(neutral) : matchDay;
    }

    private static int winner(Fixture fixture, FixtureResult result) {
        return result.outcome() == Outcome.HOME_WIN ? fixture.homeClubId() : fixture.awayClubId();
    }

    private static void cupPrizeNews(Career career, Clubs clubs, Fixture fixture, FixtureResult result,
                                     List<NewsItem> news) {
        int club = career.userBusiness().orElse(-1);
        if (!fixture.involves(club)) {
            return;
        }
        CupRound round = CupRound.of(fixture.cupRound());
        long prize = club == winner(fixture, result) ? round.winnerPrize() : round.loserPrize();
        if (prize > 0) {
            news.add(new NewsItem(career.season(), career.week(), clubs.club(club).name() + " receive "
                    + PrizeMoney.pounds(prize) + " in cup prize money (" + round.label() + ")"));
        }
    }

    /**
     * Works out a fixture's crowds, its cup money and its travel, and adds them to the clubs' takings.
     */
    private void gate(Career career, Clubs clubs, Fixture fixture, FixtureResult result, RandomGenerator random,
                      Map<Integer, Takings> takings, Map<Integer, List<Double>> fills) {
        int home = fixture.homeClubId();
        int away = fixture.awayClubId();
        boolean neutral = fixture.neutralVenue();
        long price = ticketPrice(career, clubs, fixture);
        boolean fourDay = fixture.format() == CompetitionFormat.FOUR_DAY;
        int daysHeld = fourDay ? Math.max(1, result.daysPlayed()) : 1;
        boolean washedOut = result.daysPlayed() == 0;
        int capacity = capacity(clubs, fixture);
        // The weather the fixture is played in, which the forecast the public went on
        MatchType type = FixtureSetup.matchType(fixture.format());
        MatchWeather forecast = simulator.weatherOf(type, FixtureSimulator.seedFor(career.seed(), fixture.id()));
        long gate = 0;
        double fillTotal = 0;
        long crowdTotal = 0;
        List<Integer> dayCrowds = new ArrayList<>();
        for (int d = 0; d < daysHeld; d++) {
            MatchDay matchDay = matchDay(career, clubs, fixture, forecast, d, washedOut);
            if (fourDay && d == daysHeld - 1) {
                matchDay = matchDay.asLastDay(result.outcome() == Outcome.HOME_WIN
                        || result.outcome() == Outcome.AWAY_WIN);
            }
            Attendance attendance = AttendanceModel.attendance(matchDay, random);
            fillTotal += attendance.fill();
            crowdTotal += attendance.crowd();
            dayCrowds.add(attendance.crowd());
            gate += attendance.crowd() * price;
            if (!neutral) {
                Takings into = takings.computeIfAbsent(home, _ -> new Takings());
                if (SharedGrounds.doubleHeader(fixture)) {
                    into.evenings.put(fixture.id(), into.homeDays.size());
                }
                into.homeDays
                        .add(new HomeDay(attendance.crowd(), price, fixture.isCup(), fixture.format(),
                                matchDay.forecast()));
            }
        }
        // Only the user's own crowds are read, so only they are kept
        if (!washedOut && career.userBusiness().isPresent() && fixture.involves(career.userBusiness().getAsInt())) {
            takings.computeIfAbsent(home, _ -> new Takings()).crowds.put(fixture.id(), new Commerce.Crowd(
                    (int) Math.round((double) crowdTotal / daysHeld), capacity,
                    dayCrowds.size() > 1 ? dayCrowds : List.of()));
        }
        int travel = fourDay ? daysHeld : 1;
        takings.computeIfAbsent(away, _ -> new Takings()).travelDays += travel;
        if (neutral) {
            takings.computeIfAbsent(home, _ -> new Takings()).travelDays += travel;
        }
        if (fixture.isCup()) {
            CupRound round = CupRound.of(fixture.cupRound());
            CupRound.GateShares shares = CupRound.splitGate(gate);
            takings.computeIfAbsent(home, _ -> new Takings()).other
                    .add(new Cash(LedgerCategory.CUP_GATE, shares.home(), "Cup gate"));
            takings.computeIfAbsent(away, _ -> new Takings()).other
                    .add(new Cash(LedgerCategory.CUP_GATE, shares.away(), "Cup gate"));
            int winner = winner(fixture, result);
            int loser = winner == home ? away : home;
            takings.computeIfAbsent(winner, _ -> new Takings()).other
                    .add(new Cash(LedgerCategory.CUP_PRIZE, round.winnerPrize(), round.label()));
            if (round.loserPrize() > 0) {
                takings.computeIfAbsent(loser, _ -> new Takings()).other
                        .add(new Cash(LedgerCategory.CUP_PRIZE, round.loserPrize(), round.label()));
            }
        } else if (!neutral && !washedOut) {
            List<Double> recent = new ArrayList<>(fills.getOrDefault(home, List.of()));
            recent.add(fillTotal / daysHeld);
            fills.put(home, recent.subList(Math.max(0, recent.size() - FILLS_KEPT), recent.size()));
        }
    }
}
