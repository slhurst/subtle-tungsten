package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.sport.Sport;
import org.merrihurst.subtletungsten.league.cricket.Matchmaking;
import org.merrihurst.subtletungsten.league.cricket.Pitches;
import org.merrihurst.subtletungsten.league.records.Records;
import org.merrihurst.subtletungsten.league.competition.SeasonCalendar;
import org.merrihurst.subtletungsten.league.cricket.FixtureSetup;
import org.merrihurst.subtletungsten.league.cricket.FixtureSimulator;
import org.merrihurst.subtletungsten.league.cricket.Injuries;
import org.merrihurst.subtletungsten.league.cricket.MatchDayTakings;
import org.merrihurst.subtletungsten.league.event.EventPlayer;
import org.merrihurst.subtletungsten.league.event.PlayedFixture;
import org.merrihurst.subtletungsten.league.market.MarketBook;
import org.merrihurst.subtletungsten.league.squad.Accolade;
import org.merrihurst.subtletungsten.league.squad.CareerRecord;
import org.merrihurst.subtletungsten.league.squad.Conditioning;
import org.merrihurst.subtletungsten.league.squad.PlayerCondition;
import org.merrihurst.subtletungsten.league.squad.SeasonDays;
import org.merrihurst.subtletungsten.league.world.YoungPlayers;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.repository.ClubRepository;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BooleanSupplier;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

/**
 * Plays one week of a season: the market's business, the week's fixtures and what they do to players' conditions and
 * careers' statistics, and then the {@link WeeklyStep}s, which work out everything else the cricket moves: crowds and
 * money, the cup, popularity and the boards.
 * <p>
 * The fixtures are played a day's worth at a time, in parallel, and merged in fixture order, so the outcome doesn't
 * depend on which thread finished first. The steps run afterwards, in order, from generators of their own.
 */
final class Weekly {

    static final int SEASON_WEEKS = SeasonCalendar.WEEKS;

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
    private final YoungPlayers players;
    // Plays the week's fixtures; the money step still forecasts their weather with the cricket simulator.
    private final EventPlayer events;
    private final Matchmaking.ClubChoicesFor choices;
    // The same money and cup steps that run each week also serve forcedSale and drawCup, so there's one of each.
    private final WeeklyMoney money;
    private final WeeklyCup cup = new WeeklyCup();

    /**
     * What happens after the cricket and the sport's own steps ({@link Sport#weeklySteps}), in the order it happens.
     * A step reads what the ones before it did, and the order is also the order of the week's news.
     */
    private final List<WeeklyStep> steps;

    Weekly(ClubRepository repository, YoungPlayers players, EventPlayer events, FixtureSimulator simulator,
           Matchmaking.ClubChoicesFor choices, MoneyObserver observer) {
        this.repository = repository;
        this.players = players;
        this.events = events;
        this.choices = choices;
        this.money = new WeeklyMoney(repository, new MatchDayTakings(repository, simulator), observer);
        this.steps = List.of(new ResultsNews(), money, cup,
                new WeeklyBoards(), new WeeklyStadiums(),
                new WeeklyDressingRoom());
    }

    /**
     * Plays the career's week, which must be in the season.
     */
    Played play(Career start) {
        int season = start.season();
        int week = start.week();
        List<NewsItem> news = new ArrayList<>();
        List<Decision> arrivals = new ArrayList<>();
        // The market does its business before play, so it isn't one of the steps, which run after.
        Career career = WomensSeason.prepare(WeeklyMarket.business(start, week,
                new Newcomers(start, repository, players), news, arrivals), repository, players);
        // The women's played ahead, and the user's own women's fixtures they've played or had simulated already
        List<DecidedFixture> womensDecided = new ArrayList<>(career.decided().stream()
                .filter(d -> WomensSeason.isWomens(d.result().fixtureId())).toList());
        career.own().stream().filter(o -> o.result() != null && WomensSeason.isWomens(o.fixtureId()))
                .forEach(o -> womensDecided.add(new DecidedFixture(o.result(), o.injured())));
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
        career.decided().forEach(d -> {
            prepared.put(d.result().fixtureId(), d.result());
            preparedHurt.put(d.result().fixtureId(), d.injured());
        });

        Map<Integer, LeaguePlayer> everyone = everyone(career);
        Map<Integer, Long> medical = medical(career);
        Map<Integer, Double> medicalShares = medicalShares(career);

        Map<Integer, PlayerCondition> conditions = new HashMap<>(career.squads().conditions());
        Map<Integer, CareerRecord> records = new HashMap<>(career.squads().records());
        Map<Integer, List<Accolade>> accolades = career.squads().accolades();
        Matchmaking matchmaking = new Matchmaking(career, clubs, book, choices::of);
        // Ordered from the same career the fixtures are set up from, so the step that keeps the groundspeople's records
        // sees the orders the pitches were prepared to, whatever the week changes afterwards
        Map<Long, Pitches.Order> pitches = new HashMap<>(Pitches.of(career, clubs, fixtures));
        // The user's own were prepared before the week's business, as the pick page showed them
        pitches.putAll(Pitches.of(start, new Clubs(repository, start), fixtures.stream()
                .filter(f -> start.own().stream().anyMatch(o -> o.fixtureId() == f.id())).toList()));
        Map<Long, FixtureResult> full = new TreeMap<>();

        Map<Integer, List<Fixture>> days = new TreeMap<>(fixtures.stream()
                .collect(Collectors.groupingBy(SeasonDays::start)));
        for (Map.Entry<Integer, List<Fixture>> day : days.entrySet()) {
            List<Fixture> todo = day.getValue().stream().filter(f -> !prepared.containsKey(f.id())).toList();
            List<FixtureSetup> setups = todo.stream().map(f -> matchmaking.setup(f, conditions)).toList();
            List<PlayedFixture> played = events.playAll(setups);
            Map<Long, PlayedFixture> byId = new HashMap<>();
            for (int i = 0; i < todo.size(); i++) {
                byId.put(todo.get(i).id(), played.get(i));
            }
            for (Fixture fixture : day.getValue()) {
                PlayedFixture playedFixture = byId.get(fixture.id());
                FixtureResult result = playedFixture == null ? prepared.get(fixture.id()) : playedFixture.result();
                Set<Integer> hurt = playedFixture == null ? preparedHurt.getOrDefault(fixture.id(), Set.of())
                        : playedFixture.injured();
                full.put(fixture.id(), result);
                Map<Integer, PlayerCondition> after = career.sport().conditioning().afterFixture(conditions, everyone,
                        fixture, result, medicalShares);
                conditions.clear();
                conditions.putAll(after);
                injure(career.sport().conditioning(), conditions, everyone, result, hurt, medical,
                        injuries(career, fixture));
                records = new HashMap<>(CareerRecord.after(records, fixture, result, career.sport().statBook()));
                accolades = Accolade.after(accolades, fixture, result);
            }
        }

        // Those decided ahead are taken out and put back with the rest, so the results are in the order they'd have
        // been in had the whole week been played now
        List<FixtureResult> slim = new ArrayList<>(career.withoutDecided().competition().results());
        full.values().forEach(r -> slim.add(r.slim()));
        Competition competition = career.competition().withResults(slim);
        career = career.withSquads(career.squads().withConditions(conditions).withRecords(records).withAccolades(accolades)
                        .withDesk(career.squads().desk().afterPlaying(fixtures)))
                .withCompetition(competition)
                .withOwn(career.own().stream().filter(o -> fixtures.stream().noneMatch(f -> f.id() == o.fixtureId()))
                        .toList())
                .withDecided(List.of());

        career = Records.after(career, fixtures, full);
        career = DressingRooms.afterFixtures(career, repository, fixtures, full, start.squads().desk().picks());

        // The women play before the steps, so that the week's money has their crowds
        career = WomensSeason.play(career, repository, events, choices, womensDecided);
        // The user's own women's fixtures of the week are played now too
        career = career.withOwn(career.own().stream().filter(o -> !WomensSeason.isWomens(o.fixtureId())).toList());
        WeeklyStep.Week thisWeek = new WeeklyStep.Week(season, week, clubs, book, fixtures, full, news, arrivals,
                pitches);
        // The sport's own steps come first, so that what they take from the tables is in this week's news and money
        for (WeeklyStep step : career.sport().weeklySteps()) {
            career = step.apply(career, thisWeek);
        }
        for (WeeklyStep step : steps) {
            career = step.apply(career, thisWeek);
        }
        news.addAll(Records.news(start, career, clubs));
        return new Played(career.at(season, week + 1).withNews(news), List.copyOf(full.values()), arrivals);
    }

    /**
     * Plays what of the career's week doesn't wait on the given fixtures, which are the user's, so that the other
     * clubs' results are known while the user plays theirs. What's played is exactly what {@link #play} would play
     * later, which then takes it as it is: so a fixture is left to wait too if a club in it has played earlier in the
     * week in one that waits, which would change the players the club comes to it with.
     * <p>
     * The week's business is done first, as {@link #play} does it, so that clubs pick from the players they'll have,
     * but it's only looked at: {@link #play} does it again, and tells of it. It draws from the career's own generators,
     * so it comes out the same both times, and it costs little beside the cricket.
     *
     * @param waiting   the ids of the fixtures whose results aren't known yet
     * @param cancelled asked before each day's play whether to give up, as the simulator's parallel stream ignores
     *                  interrupts
     * @return the fixtures decided, in the order they're played, or none if cancelled
     */
    List<DecidedFixture> decideAhead(Career start, Set<Long> waiting, BooleanSupplier cancelled) {
        int week = start.week();
        Career career = WomensSeason.prepare(WeeklyMarket.business(start, week,
                new Newcomers(start, repository, players), new ArrayList<>(), new ArrayList<>()), repository, players);
        MarketBook book = MarketBook.open(career.market(), week);
        Matchmaking matchmaking = new Matchmaking(career, new Clubs(repository, career), book, choices::of);
        Map<Integer, LeaguePlayer> everyone = everyone(career);
        Map<Integer, Long> medical = medical(career);
        Map<Integer, Double> medicalShares = medicalShares(career);
        Map<Integer, PlayerCondition> conditions = new HashMap<>(career.squads().conditions());

        // The clubs whose players' conditions can't be known until what waits has been played
        Set<Integer> unsettled = new HashSet<>();
        List<DecidedFixture> decided = new ArrayList<>();
        Map<Integer, List<Fixture>> days = new TreeMap<>(career.competition().fixtures().stream()
                .filter(f -> f.week() == week).sorted(Comparator.comparingLong(Fixture::id))
                .collect(Collectors.groupingBy(SeasonDays::start)));
        for (Map.Entry<Integer, List<Fixture>> day : days.entrySet()) {
            if (cancelled.getAsBoolean()) {
                return List.of();
            }
            List<Fixture> todo = day.getValue().stream().filter(f -> !waiting.contains(f.id())
                    && f.entrants().stream().noneMatch(unsettled::contains)).toList();
            List<PlayedFixture> played = events.playAll(todo.stream()
                    .map(f -> matchmaking.setup(f, conditions)).toList());
            Map<Long, PlayedFixture> byId = new HashMap<>();
            for (int i = 0; i < todo.size(); i++) {
                byId.put(todo.get(i).id(), played.get(i));
            }
            for (Fixture fixture : day.getValue()) {
                PlayedFixture playedFixture = byId.get(fixture.id());
                if (playedFixture == null) {
                    unsettled.addAll(fixture.entrants());
                    continue;
                }
                decided.add(new DecidedFixture(playedFixture.result(), playedFixture.injured()));
                FixtureResult result = playedFixture.result();
                Map<Integer, PlayerCondition> after = career.sport().conditioning().afterFixture(conditions, everyone,
                        fixture, result, medicalShares);
                conditions.clear();
                conditions.putAll(after);
                injure(career.sport().conditioning(), conditions, everyone, result, playedFixture.injured(), medical,
                        injuries(career, fixture));
            }
        }
        // The women's players are none of the men's, so their week waits on none of the men's fixtures
        List<DecidedFixture> women = WomensSeason.decideAhead(career, repository, events, choices, waiting,
                cancelled);
        if (cancelled.getAsBoolean()) {
            return List.of();
        }
        decided.addAll(women);
        return decided;
    }

    private static Map<Integer, LeaguePlayer> everyone(Career career) {
        Map<Integer, LeaguePlayer> everyone = new HashMap<>();
        career.market().players().forEach(p -> everyone.put(p.id(), p));
        career.world().amateurRosters().forEach(r -> r.players().forEach(p -> everyone.put(p.id(), p)));
        return everyone;
    }

    private static Map<Integer, Long> medical(Career career) {
        Map<Integer, Long> medical = new HashMap<>();
        career.money().staff().forEach((club, staff) -> medical.put(club, staff.medical()));
        return medical;
    }

    /**
     * @return each league club's medical spending against its division's standard. Amateur clubs, which have no staff
     * budget, aren't listed, so they carry tiredness as the standard does
     */
    static Map<Integer, Double> medicalShares(Career career) {
        Map<Integer, Double> shares = new HashMap<>();
        career.money().staff().forEach((club, staff) -> {
            Division division = career.competition().divisions().get(club);
            if (division != null) {
                shares.put(club, staff.medicalShare(division));
            }
        });
        return shares;
    }

    /**
     * Sells enough of a club's players to pay its debts, which its finances can force on it at the season's end as well
     * as during it.
     */
    Career forcedSale(Career career, int clubId, int count, List<NewsItem> news) {
        return money.forcedSale(career, clubId, count, news);
    }

    /**
     * Draws the round that's played in the week the career has come to, if there is one.
     */
    Career drawCup(Career career) {
        return cup.drawCup(career);
    }

    // Injuries

    /**
     * Each fixture's injuries are drawn from a generator of its own, so that they don't depend on which of the day's
     * other fixtures have been played, and {@link #decideAhead} comes to what {@link #play} does.
     */
    private static RandomGenerator injuries(Career career, Fixture fixture) {
        return Streams.of(career.seed(), Purpose.INJURIES, career.season(), fixture.week(), fixture.id());
    }

    private static void injure(Conditioning conditioning, Map<Integer, PlayerCondition> conditions,
                               Map<Integer, LeaguePlayer> everyone,
                               FixtureResult result, Set<Integer> hurt, Map<Integer, Long> medical,
                               RandomGenerator random) {
        Map<Integer, PlayerCondition> after = conditioning.injuries(conditions, everyone, result, hurt,
                medical, random);
        conditions.clear();
        conditions.putAll(after);
    }
}
