package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.IncomeSource;
import org.merrihurst.subtletungsten.league.career.NewsItem;
import org.merrihurst.subtletungsten.league.career.Purpose;
import org.merrihurst.subtletungsten.league.career.Streams;
import org.merrihurst.subtletungsten.league.career.Takings;
import org.merrihurst.subtletungsten.league.career.WomensSeason;
import org.merrihurst.subtletungsten.league.commerce.Commerce;
import org.merrihurst.subtletungsten.league.competition.SeasonCalendar;
import org.merrihurst.subtletungsten.league.finance.Attendance;
import org.merrihurst.subtletungsten.league.finance.AttendanceModel;
import org.merrihurst.subtletungsten.league.finance.Cash;
import org.merrihurst.subtletungsten.league.finance.HostedDay;
import org.merrihurst.subtletungsten.league.finance.LedgerCategory;
import org.merrihurst.subtletungsten.league.finance.MatchDay;
import org.merrihurst.subtletungsten.league.finance.PrizeMoney;
import org.merrihurst.subtletungsten.league.finance.TicketPrices;
import org.merrihurst.subtletungsten.league.squad.SeasonDays;
import org.merrihurst.subtletungsten.league.versus.CupRound;
import org.merrihurst.subtletungsten.league.versus.SharedGrounds;
import org.merrihurst.subtletungsten.league.versus.Sides;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

/**
 * Cricket's match-day money: each fixture's crowds at its home ground, day by day and in the weather it was played in,
 * the cup's shared gates and prizes, and the away side's travel. A club's two sides' T20s on one evening at its ground
 * are one crowd.
 */
@Component
public final class MatchDayTakings implements IncomeSource {

    /**
     * How many of its latest crowds a club remembers.
     */
    private static final int FILLS_KEPT = 8;
    /** The women's generator's second argument after the season, for the women's crowds; the week comes after. */
    private static final int WOMENS_CROWDS = 11;
    /** How much bigger a double-header's crowd is than the bigger of its two matches' would be. */
    static final double DOUBLE_HEADER_CROWD = 1.1;

    private final ClubRepository repository;
    private final FixtureSimulator simulator;

    @Autowired
    public MatchDayTakings(ClubRepository repository, FixtureSimulator simulator) {
        this.repository = repository;
        this.simulator = simulator;
    }

    @Override
    public Map<Integer, Takings> takings(Career career, Clubs clubs, List<Fixture> fixtures,
                                         Map<Long, FixtureResult> results, Map<Integer, List<Double>> fills,
                                         List<NewsItem> news) {
        RandomGenerator crowds = Streams.of(career.seed(), Purpose.CROWDS, career.season(), career.week());
        Map<Integer, Takings> takings = new HashMap<>();
        for (Fixture fixture : fixtures) {
            gate(career, clubs, fixture, results.get(fixture.id()), crowds, takings, fills);
            if (fixture.isCup()) {
                cupPrizeNews(career, clubs, fixture, results.get(fixture.id()), news);
            }
        }
        return takings;
    }

    @Override
    public Map<Integer, Takings> womensTakings(Career career, Map<Integer, Takings> takings, List<Fixture> mens) {
        Career women = WomensSeason.view(career);
        Clubs clubs = new Clubs(repository, women);
        RandomGenerator crowds = Streams.of(career.seed(), Purpose.WOMEN, career.season(), WOMENS_CROWDS,
                career.week());
        Map<Long, FixtureResult> results = new HashMap<>();
        women.competition().results().forEach(r -> results.put(r.fixtureId(), r));
        Map<Integer, Takings> sides = new HashMap<>();
        women.competition().fixtures().stream().filter(f -> f.week() == career.week() && results.containsKey(f.id()))
                .sorted(Comparator.comparingLong(Fixture::id))
                // A women's crowd isn't one of the fills a club's prices are judged by
                .forEach(f -> gate(women, clubs, f, results.get(f.id()), crowds, sides, new HashMap<>()));
        doubleHeaders(women, takings, sides, mens);
        return sides;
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
                .forEach(f -> evenings.put(List.of(Sides.home(f), SeasonDays.start(f)), f));
        women.competition().fixtures().stream()
                .filter(f -> f.week() == women.week() && SharedGrounds.doubleHeader(f))
                .forEach(f -> {
                    Fixture men = evenings.get(List.of(ClubIds.clubOf(Sides.home(f)), SeasonDays.start(f)));
                    Takings side = sides.get(Sides.home(f));
                    Takings club = men == null ? null : takings.get(Sides.home(men));
                    if (side == null || club == null || !side.evenings().containsKey(f.id())
                            || !club.evenings().containsKey(men.id())) {
                        return;
                    }
                    int w = side.evenings().get(f.id());
                    int m = club.evenings().get(men.id());
                    int[] shared = sharedCrowd(club.hostedDays().get(m).crowd(), side.hostedDays().get(w).crowd());
                    club.hostedDays().set(m, club.hostedDays().get(m).withCrowd(shared[0]));
                    side.hostedDays().set(w, side.hostedDays().get(w).withCrowd(shared[1]));
                });
    }

    /**
     * @return a double-header's crowd, split between its two matches: the men's first, then the women's
     */
    public static int[] sharedCrowd(int men, int women) {
        int total = (int) Math.min(men + (long) women, Math.round(Math.max(men, women) * DOUBLE_HEADER_CROWD));
        if (total == 0) {
            return new int[]{0, 0};
        }
        int first = (int) Math.round((double) total * men / (men + women));
        return new int[]{first, total - first};
    }

    /**
     * @return the share of the day's play the rain in the forecast takes, from 0 to 1, counting a limited-overs match's
     * day as its two innings
     */
    public static double rainShare(MatchWeather forecast, MatchType type, int day) {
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
    public static long ticketPrice(Career career, Clubs clubs, Fixture fixture) {
        int home = Sides.home(fixture);
        CompetitionFormat format = fixture.format();
        return fixture.neutralVenue() ? TicketPrices.usual(CountyPyramid.ONE).price(format)
                : clubs.amateur(home) ? TicketPrices.usual(CountyPyramid.NATIONAL_NORTH).price(format) / 2
                : career.money().ticketPrices(home, career.competition().divisions().get(home)).price(format);
    }

    /**
     * @return how many can get in to watch the fixture
     */
    public static int capacity(Clubs clubs, Fixture fixture) {
        return fixture.neutralVenue() ? clubs.ground(0).capacity() : clubs.capacity(Sides.home(fixture));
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
    public static MatchDay matchDay(Career career, Clubs clubs, Fixture fixture, MatchWeather forecast, int d,
                             boolean washedOut) {
        int home = Sides.home(fixture);
        int away = Sides.away(fixture);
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
        // A cup tie always has a winner, as a tie the match didn't settle is settled by a super over or a bowl-out
        return result.classification().winner().orElseThrow();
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
        int home = Sides.home(fixture);
        int away = Sides.away(fixture);
        boolean neutral = fixture.neutralVenue();
        long price = ticketPrice(career, clubs, fixture);
        boolean fourDay = CricketFormats.FOUR_DAY.equals(fixture.format());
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
                matchDay = matchDay.asLastDay(result.classification().decided());
            }
            Attendance attendance = AttendanceModel.attendance(matchDay, random);
            fillTotal += attendance.fill();
            crowdTotal += attendance.crowd();
            dayCrowds.add(attendance.crowd());
            gate += attendance.crowd() * price;
            if (!neutral) {
                Takings into = takings.computeIfAbsent(home, _ -> new Takings());
                if (SharedGrounds.doubleHeader(fixture)) {
                    into.evenings().put(fixture.id(), into.hostedDays().size());
                }
                into.hostedDays()
                        .add(new HostedDay(attendance.crowd(), price, fixture.isCup(), fixture.format(),
                                matchDay.forecast()));
            }
        }
        // Only the user's own crowds are read, so only they are kept
        if (!washedOut && career.userBusiness().isPresent() && fixture.involves(career.userBusiness().getAsInt())) {
            takings.computeIfAbsent(home, _ -> new Takings()).crowds().put(fixture.id(), new Commerce.Crowd(
                    (int) Math.round((double) crowdTotal / daysHeld), capacity,
                    dayCrowds.size() > 1 ? dayCrowds : List.of()));
        }
        int travel = fourDay ? daysHeld : 1;
        takings.computeIfAbsent(away, _ -> new Takings()).addTravel(travel);
        if (neutral) {
            takings.computeIfAbsent(home, _ -> new Takings()).addTravel(travel);
        }
        if (fixture.isCup()) {
            CupRound round = CupRound.of(fixture.cupRound());
            CupRound.GateShares shares = CupRound.splitGate(gate);
            takings.computeIfAbsent(home, _ -> new Takings()).other()
                    .add(new Cash(LedgerCategory.CUP_GATE, shares.home(), "Cup gate"));
            takings.computeIfAbsent(away, _ -> new Takings()).other()
                    .add(new Cash(LedgerCategory.CUP_GATE, shares.away(), "Cup gate"));
            int winner = winner(fixture, result);
            int loser = winner == home ? away : home;
            takings.computeIfAbsent(winner, _ -> new Takings()).other()
                    .add(new Cash(LedgerCategory.CUP_PRIZE, round.winnerPrize(), round.label()));
            if (round.loserPrize() > 0) {
                takings.computeIfAbsent(loser, _ -> new Takings()).other()
                        .add(new Cash(LedgerCategory.CUP_PRIZE, round.loserPrize(), round.label()));
            }
        } else if (!neutral && !washedOut) {
            List<Double> recent = new ArrayList<>(fills.getOrDefault(home, List.of()));
            recent.add(fillTotal / daysHeld);
            fills.put(home, recent.subList(Math.max(0, recent.size() - FILLS_KEPT), recent.size()));
        }
    }
}
