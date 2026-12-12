package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.FixtureSetup;
import org.merrihurst.subtletungsten.league.FixtureSimulator;
import org.merrihurst.subtletungsten.league.PlayedFixture;
import org.merrihurst.subtletungsten.league.board.ClubProgress;
import org.merrihurst.subtletungsten.league.board.JobEvent;
import org.merrihurst.subtletungsten.league.board.JobMarket;
import org.merrihurst.subtletungsten.league.board.JobUpdate;
import org.merrihurst.subtletungsten.league.board.ManagementState;
import org.merrihurst.subtletungsten.league.competition.CupDraw;
import org.merrihurst.subtletungsten.league.competition.CupRound;
import org.merrihurst.subtletungsten.league.competition.CupRoundDraw;
import org.merrihurst.subtletungsten.league.competition.LeagueTable;
import org.merrihurst.subtletungsten.league.competition.PointsDeduction;
import org.merrihurst.subtletungsten.league.competition.SeasonCalendar;
import org.merrihurst.subtletungsten.league.competition.Standing;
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
import org.merrihurst.subtletungsten.league.finance.Settlement;
import org.merrihurst.subtletungsten.league.finance.SquadAsset;
import org.merrihurst.subtletungsten.league.finance.Stadium;
import org.merrihurst.subtletungsten.league.finance.StaffBudget;
import org.merrihurst.subtletungsten.league.finance.TierEconomics;
import org.merrihurst.subtletungsten.league.finance.WeekAccounts;
import org.merrihurst.subtletungsten.league.market.Bid;
import org.merrihurst.subtletungsten.league.market.ComputerMarket;
import org.merrihurst.subtletungsten.league.market.Deal;
import org.merrihurst.subtletungsten.league.market.MarketAccounts;
import org.merrihurst.subtletungsten.league.market.MarketBook;
import org.merrihurst.subtletungsten.league.market.PlayerValuation;
import org.merrihurst.subtletungsten.league.market.MarketRound;
import org.merrihurst.subtletungsten.league.market.MarketState;
import org.merrihurst.subtletungsten.league.market.PlayerLoan;
import org.merrihurst.subtletungsten.league.squad.AfterFixture;
import org.merrihurst.subtletungsten.league.squad.CareerRecord;
import org.merrihurst.subtletungsten.league.squad.Injuries;
import org.merrihurst.subtletungsten.league.squad.PlayerCondition;
import org.merrihurst.subtletungsten.league.squad.SeasonDays;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.league.Outcome;
import org.merrihurst.subtletungsten.model.league.PlayerPerformance;
import org.merrihurst.subtletungsten.repository.ClubRepository;

import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeMap;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

/**
 * Plays one week of a season: the transfer windows, the week's fixtures, and everything they move: conditions, careers'
 * statistics, crowds and money, the cup, popularity and the boards.
 * <p>
 * The fixtures are played a day's worth at a time, in parallel, and merged in fixture order, so the outcome doesn't
 * depend on which thread finished first. The money, the cup and the boards are worked out afterwards, in order, from
 * generators of their own.
 */
final class Weekly {

    /**
     * How many of its latest crowds a club remembers.
     */
    static final int FILLS_KEPT = 8;

    static final int SEASON_WEEKS = SeasonCalendar.WEEKS;

    /**
     * How many of a club's latest matches its popularity follows.
     */
    private static final int RECENT_MATCHES = 6;

    /**
     * What a week did.
     *
     * @param career   the career a week on, still in the same season even after the last week, which
     *                 {@link Rollover} ends
     * @param played   the fixtures with every player's figures, for the store
     * @param arrivals what the user has come to
     */
    record Played(Career career, List<FixtureResult> played, List<Decision> arrivals) {
    }

    private final ClubRepository repository;
    private final FixtureSimulator simulator;
    private final CupDraw cupDraw = new CupDraw();
    private final Matchmaking.ClubChoicesFor choices;
    private final MoneyObserver observer;

    Weekly(ClubRepository repository, FixtureSimulator simulator, Matchmaking.ClubChoicesFor choices,
           MoneyObserver observer) {
        this.repository = repository;
        this.simulator = simulator;
        this.choices = choices;
        this.observer = observer;
    }

    /**
     * Plays the career's week, which must be in the season.
     */
    Played play(Career start) {
        int season = start.season();
        int week = start.week();
        List<NewsItem> news = new ArrayList<>();
        List<Decision> arrivals = new ArrayList<>();
        Career career = business(start, week, news);
        career.squads().desk().approaches().stream().findFirst().ifPresent(bid -> arrivals.add(
                new Decision.BidReceived(bid.playerId(), bid.buyerClubId(), bid.fee())));
        Clubs clubs = new Clubs(repository, career);
        MarketBook book = MarketBook.open(career.market(), week);

        List<Fixture> fixtures = career.competition().fixtures().stream()
                .filter(f -> f.week() == week).sorted(Comparator.comparingLong(Fixture::id)).toList();
        Map<Long, FixtureResult> prepared = new HashMap<>();
        Map<Long, Set<Integer>> preparedHurt = new HashMap<>();
        career.own().stream().filter(o -> o.result() != null).forEach(o -> {
            prepared.put(o.fixtureId(), o.result());
            preparedHurt.put(o.fixtureId(), o.injured());
        });

        Map<Integer, LeaguePlayer> everyone = new HashMap<>();
        career.market().players().forEach(p -> everyone.put(p.id(), p));
        career.world().amateurRosters().forEach(r -> r.players().forEach(p -> everyone.put(p.id(), p)));
        Map<Integer, Long> medical = new HashMap<>();
        career.money().staff().forEach((club, staff) -> medical.put(club, staff.medical()));

        Map<Integer, PlayerCondition> conditions = new HashMap<>(career.squads().conditions());
        Map<Integer, CareerRecord> records = new HashMap<>(career.squads().records());
        Matchmaking matchmaking = new Matchmaking(career, clubs, book, choices::of);
        Map<Long, FixtureResult> full = new TreeMap<>();

        Map<Integer, List<Fixture>> days = new TreeMap<>(fixtures.stream()
                .collect(Collectors.groupingBy(SeasonDays::start)));
        for (Map.Entry<Integer, List<Fixture>> day : days.entrySet()) {
            List<Fixture> todo = day.getValue().stream().filter(f -> !prepared.containsKey(f.id())).toList();
            List<FixtureSetup> setups = todo.stream().map(f -> matchmaking.setup(f, conditions)).toList();
            List<PlayedFixture> played = simulator.playAll(setups);
            Map<Long, PlayedFixture> byId = new HashMap<>();
            for (int i = 0; i < todo.size(); i++) {
                byId.put(todo.get(i).id(), played.get(i));
            }
            RandomGenerator injuries = Streams.of(career.seed(), Purpose.INJURIES, season, week, day.getKey());
            for (Fixture fixture : day.getValue()) {
                PlayedFixture playedFixture = byId.get(fixture.id());
                FixtureResult result = playedFixture == null ? prepared.get(fixture.id()) : playedFixture.result();
                Set<Integer> hurt = playedFixture == null ? preparedHurt.getOrDefault(fixture.id(), Set.of())
                        : playedFixture.injured();
                full.put(fixture.id(), result);
                Map<Integer, PlayerCondition> after = AfterFixture.conditions(conditions, everyone, fixture, result);
                conditions.clear();
                conditions.putAll(after);
                injure(conditions, everyone, result, hurt, medical, injuries);
                records = new HashMap<>(CareerRecord.after(records, fixture, result));
            }
        }

        List<FixtureResult> slim = new ArrayList<>(career.competition().results());
        full.values().forEach(r -> slim.add(new FixtureResult(r.fixtureId(), r.outcome(), r.home(), r.away(), List.of(),
                r.summary(), r.daysPlayed())));
        Competition competition = career.competition().withResults(slim);
        career = career.withSquads(career.squads().withConditions(conditions).withRecords(records)
                        .withDesk(career.squads().desk().afterPlaying(fixtures)))
                .withCompetition(competition)
                .withOwn(career.own().stream().filter(o -> fixtures.stream().noneMatch(f -> f.id() == o.fixtureId()))
                        .toList());

        career = userNews(career, clubs, fixtures, full, news);
        career = money(career, clubs, book, fixtures, full, news);
        career = cup(career, clubs, fixtures, news);
        career = people(career, clubs, book, week, news, arrivals);
        career = stadiums(career, week);
        return new Played(career.at(season, week + 1).withNews(news), List.copyOf(full.values()), arrivals);
    }

    // The market

    /**
     * The week's business before play: the mid-season window's rounds, and signing for any club that can't field a side.
     */
    private Career business(Career career, int week, List<NewsItem> news) {
        MarketState state = Treasury.sync(career);
        List<Deal> deals = new ArrayList<>();
        // The user does their own club's business; the computer only bids for their players
        Set<Integer> userClubs = career.userClubs();
        List<Bid> approaches = List.of();
        if (week == 12 || week == 13) {
            MarketRound round = ComputerMarket.trade(state, week, userClubs,
                    Streams.of(career.seed(), Purpose.MARKET, career.season(), week));
            state = round.state();
            deals.addAll(round.deals());
            approaches = round.approaches();
        }
        MarketBook book = MarketBook.open(state, week);
        for (var club : state.clubs()) {
            ComputerMarket.fillRoster(book, club.clubId());
        }
        deals.addAll(book.deals());
        Career moved = career.withMarket(book.state()).withMoney(Treasury.postDeals(career.money(), deals,
                career.season(), week));
        news.addAll(Transfers.news(moved, deals, week));
        news.addAll(Transfers.approachNews(moved, approaches, week));
        return moved.withSquads(moved.squads().withDesk(moved.squads().desk().withApproaches(Desk.best(approaches))));
    }

    // Injuries

    private static void injure(Map<Integer, PlayerCondition> conditions, Map<Integer, LeaguePlayer> everyone,
                               FixtureResult result, Set<Integer> hurt, Map<Integer, Long> medical,
                               RandomGenerator random) {
        Map<Integer, PlayerCondition> after = Injuries.ON.afterFixture(conditions, everyone, result, hurt, medical, random);
        conditions.clear();
        conditions.putAll(after);
    }

    // News

    private Career userNews(Career career, Clubs clubs, List<Fixture> fixtures, Map<Long, FixtureResult> results,
                            List<NewsItem> news) {
        OptionalInt user = career.userClub();
        if (user.isEmpty()) {
            return career;
        }
        for (Fixture fixture : fixtures) {
            if (fixture.involves(user.getAsInt())) {
                FixtureResult result = results.get(fixture.id());
                news.add(new NewsItem(career.season(), career.week(), clubs.describe(fixture) + ": "
                        + result.summary()));
            }
        }
        return career;
    }

    // Money

    private static final class Takings {
        private final List<HomeDay> homeDays = new ArrayList<>();
        private final List<Cash> other = new ArrayList<>();
        private int travelDays;
        private final Map<Long, Commerce.Crowd> crowds = new HashMap<>();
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
        }
        Map<Integer, ClubFinances> finances = new HashMap<>(career.money().finances());
        List<SeasonDeduction> deductions = new ArrayList<>(career.competition().deductions());
        List<Integer> forcedSales = new ArrayList<>();
        List<Integer> forcedCounts = new ArrayList<>();
        for (int clubId : career.competition().divisions().keySet().stream().sorted().toList()) {
            Takings club = takings.getOrDefault(clubId, new Takings());
            ClubFinances before = finances.get(clubId);
            WeekAccounts accounts = WeekAccounts.of(season, week, career.competition().divisions().get(clubId),
                            clubs.ground(clubId))
                    .withStaff(career.money().staff().get(clubId))
                    .withSponsorships(career.money().sponsorships().getOrDefault(clubId, List.of()))
                    .withCricket(club.homeDays, club.travelDays)
                    .withOther(club.other);
            accounts = MarketAccounts.apply(accounts, book, clubId, List.of());
            Settlement settlement = FinanceEngine.settle(before, accounts);
            finances.put(clubId, settlement.finances());
            for (FinanceDecision decision : settlement.decisions()) {
                String name = clubs.club(decision.clubId()).name();
                switch (decision) {
                    case FinanceDecision.PointsDeduction d -> {
                        deductions.add(new SeasonDeduction(d.season(), PointsDeduction.administration(d.clubId())));
                        news.add(new NewsItem(season, week, name + " have gone into administration and lose "
                                + d.points() + " points"));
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
        for (int i = 0; i < forcedSales.size(); i++) {
            updated = forcedSale(updated, forcedSales.get(i), forcedCounts.get(i), news);
        }
        observer.weekSettled(season, week, updated.money());
        return updated.withMoney(Treasury.trim(updated.money(), season, updated.userClub()));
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
                .filter(s -> s.cause() == Stoppage.Cause.RAIN && s.from() >= from && s.from() < from + length)
                .mapToInt(Stoppage::overs).sum();
        return Math.min(1, (double) lost / length);
    }

    /**
     * Works out a fixture's crowds, its cup money and its travel, and adds them to the clubs' takings.
     */
    private void gate(Career career, Clubs clubs, Fixture fixture, FixtureResult result, RandomGenerator random,
                      Map<Integer, Takings> takings, Map<Integer, List<Double>> fills) {
        int home = fixture.homeClubId();
        int away = fixture.awayClubId();
        boolean neutral = fixture.neutralVenue();
        int owner = neutral ? 0 : home;
        boolean amateurHome = clubs.amateur(home);
        long price = neutral ? TierEconomics.of(Division.ONE).ticketPrice()
                : amateurHome ? TierEconomics.of(Division.NATIONAL_NORTH).ticketPrice() / 2
                : career.money().ticketPrices().getOrDefault(home, TierEconomics.of(
                        career.competition().divisions().get(home)).ticketPrice());
        boolean fourDay = fixture.format() == CompetitionFormat.FOUR_DAY;
        int daysHeld = fourDay ? Math.max(1, result.daysPlayed()) : 1;
        boolean washedOut = result.daysPlayed() == 0;
        boolean professional = !fixture.isCup() && fixture.division().professional();
        var matchDays = SeasonCalendar.matchDays(fixture, professional);
        int capacity = neutral ? clubs.ground(0).capacity() : clubs.capacity(home);
        boolean lit = clubs.ground(owner).floodlights();
        // The weather the fixture is played in, which the forecast the public went on
        MatchType type = FixtureSetup.matchType(fixture.format());
        MatchWeather forecast = simulator.weatherOf(type, FixtureSimulator.seedFor(career.seed(), fixture.id()));
        long gate = 0;
        double fillTotal = 0;
        long crowdTotal = 0;
        for (int d = 0; d < daysHeld; d++) {
            DayOfWeek day = matchDays.first().plus(d);
            boolean holiday = SeasonCalendar.holidayWeeks().contains(fixture.week())
                    && day.getValue() >= DayOfWeek.SATURDAY.getValue();
            MatchDay matchDay = MatchDay.of(fixture.format(), clubs.support(home), clubs.support(away), price, capacity)
                    .withRivalry(repository.rivalry(home, away).map(r -> r.strength()).orElse(0))
                    .withDay(day, holiday)
                    .withFloodlights(lit && matchDays.evening())
                    .withWeather(forecast.skyOn(d + 1), washedOut ? 0.9 : rainShare(forecast, type, d), washedOut);
            if (fixture.isCup()) {
                matchDay = matchDay.asCupTie(neutral);
            }
            if (fourDay && d == daysHeld - 1) {
                matchDay = matchDay.asLastDay(result.outcome() == Outcome.HOME_WIN
                        || result.outcome() == Outcome.AWAY_WIN);
            }
            Attendance attendance = AttendanceModel.attendance(matchDay, random);
            fillTotal += attendance.fill();
            crowdTotal += attendance.crowd();
            gate += attendance.crowd() * price;
            if (!neutral) {
                takings.computeIfAbsent(home, _ -> new Takings()).homeDays
                        .add(new HomeDay(attendance.crowd(), price, fixture.isCup()));
            }
        }
        // Only the user's own crowds are read, so only they are kept
        if (!washedOut && career.userClub().isPresent() && fixture.involves(career.userClub().getAsInt())) {
            takings.computeIfAbsent(home, _ -> new Takings()).crowds.put(fixture.id(), new Commerce.Crowd(
                    (int) Math.round((double) crowdTotal / daysHeld), capacity));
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
            boolean homeWon = result.outcome() == Outcome.HOME_WIN;
            int winner = homeWon ? home : away;
            int loser = homeWon ? away : home;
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

    // The cup

    private Career cup(Career career, Clubs clubs, List<Fixture> fixtures, List<NewsItem> news) {
        CupState cup = career.competition().cup();
        CupRoundDraw drawn = cup.drawn();
        if (drawn == null || drawn.ties().stream().noneMatch(t -> fixtures.contains(t))) {
            return career;
        }
        CupRound round = drawn.round();
        List<FixtureResult> results = career.competition().results().stream()
                .filter(r -> drawn.ties().stream().anyMatch(t -> t.id() == r.fixtureId())).toList();
        List<Integer> through = drawn.winners(results);
        Map<Integer, Integer> reached = new HashMap<>(cup.reached());
        ManagementState management = career.management();
        Set<Integer> winners = new HashSet<>(through);
        for (Fixture tie : drawn.ties()) {
            for (int club : List.of(tie.homeClubId(), tie.awayClubId())) {
                reached.merge(club, round.number(), Math::max);
                if (!winners.contains(club) && !clubs.amateur(club)) {
                    management = JobMarket.cupRun(management, club, round.number(), false);
                }
            }
        }
        drawn.byes().forEach(club -> reached.merge(club, round.number(), Math::max));
        int winner = 0;
        if (round == CupRound.FINAL) {
            winner = through.getFirst();
            management = JobMarket.cupRun(management, winner, round.number(), true);
            news.add(new NewsItem(career.season(), career.week(), clubs.club(winner).name() + " have won the Challenge Cup"));
        }
        OptionalInt user = career.userClub();
        if (user.isPresent() && drawn.ties().stream().anyMatch(t -> t.involves(user.getAsInt()))
                && !winners.contains(user.getAsInt()) && round != CupRound.FINAL) {
            news.add(new NewsItem(career.season(), career.week(), "Your club is out of the cup, beaten in the "
                    + round.label().toLowerCase()));
        }
        CupState next = new CupState(round.number() + 1, through, null, reached, winner);
        return career.withManagement(management).withCompetition(career.competition().withCup(next));
    }

    /**
     * Draws the round that's played in the week the career has come to, if there is one. The draw is part of arriving
     * at a week, not of playing it, so that the user can see their tie before they decide how to play it.
     */
    Career drawCup(Career career) {
        CupState cup = career.competition().cup();
        if (cup.drawn() != null || cup.over()) {
            return career;
        }
        CupRound round = CupRound.of(cup.nextRound());
        if (SeasonCalendar.cupWeek(round) != career.week()) {
            return career;
        }
        List<Integer> amateurs = career.world().amateurClubs().stream().map(c -> c.id()).toList();
        List<Integer> entrants = cupDraw.entrants(round, cup.through(), career.competition().members(), amateurs);
        CupRoundDraw draw = cupDraw.draw(round, career.season(), entrants, career.competition().nextFixtureId(),
                Streams.of(career.seed(), Purpose.CUP_DRAW, career.season(), career.week()));
        List<Fixture> fixtures = new ArrayList<>(career.competition().fixtures());
        fixtures.addAll(draw.ties());
        Competition competition = career.competition().withFixtures(fixtures)
                .withNextFixtureId(career.competition().nextFixtureId() + draw.ties().size())
                .withCup(new CupState(cup.nextRound(), cup.through(), draw, cup.reached(), 0));
        return career.withCompetition(competition);
    }

    // Popularity and the boards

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
                .filter(p -> PlayerValuation.ability(p.player()) - typical > STAR_MARGIN).count();
    }

    private Career people(Career career, Clubs clubs, MarketBook book, int week, List<NewsItem> news,
                          List<Decision> arrivals) {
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
                    career.money().finances().get(clubId).balance(), book.wageBill(clubId), crowdRatio));
        }
        progress.sort(Comparator.comparingInt(ClubProgress::clubId));
        JobUpdate update = JobMarket.week(career.management(), week, career.competition().divisions(), progress,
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

    // The grounds

    private Career stadiums(Career career, int week) {
        Map<Integer, Stadium> stadiums = new HashMap<>();
        career.money().stadiums().forEach((club, stadium) -> stadiums.put(club, stadium.weekPasses()));
        return career.withMoney(career.money().withStadiums(stadiums));
    }
}
