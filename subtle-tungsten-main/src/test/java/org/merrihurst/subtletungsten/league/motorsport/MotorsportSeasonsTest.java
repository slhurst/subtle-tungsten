package org.merrihurst.subtletungsten.league.motorsport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.random.RandomGenerator;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.competition.LeagueTable;
import org.merrihurst.subtletungsten.league.competition.PlayerMove;
import org.merrihurst.subtletungsten.league.sport.StatBook;
import org.merrihurst.subtletungsten.league.squad.CareerLine;
import org.merrihurst.subtletungsten.league.squad.CareerRecord;
import org.merrihurst.subtletungsten.league.competition.SeasonCalendar;
import org.merrihurst.subtletungsten.league.competition.SeasonMovement;
import org.merrihurst.subtletungsten.league.competition.Standing;
import org.merrihurst.subtletungsten.league.competition.Standings;
import org.merrihurst.subtletungsten.league.extension.Extensions;
import org.merrihurst.subtletungsten.league.finance.Cash;
import org.merrihurst.subtletungsten.league.finance.LedgerCategory;
import org.merrihurst.subtletungsten.league.finance.Ledger;
import org.merrihurst.subtletungsten.league.finance.LedgerEntry;
import org.merrihurst.subtletungsten.league.sport.Sport;
import org.merrihurst.subtletungsten.league.squad.Candidate;
import org.merrihurst.subtletungsten.league.squad.PlayerCondition;
import org.merrihurst.subtletungsten.league.squad.PlayerModel;
import org.merrihurst.subtletungsten.league.squad.Selection;
import org.merrihurst.subtletungsten.league.world.Nationality;
import org.merrihurst.subtletungsten.league.world.PlayerBrief;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.league.Region;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

/**
 * Plays whole seasons of the minimal motorsport on the career's seams, through its {@link Sport} alone: a calendar from
 * its structure, races with every team of a series in each, the constructors' table and the drivers' standings from
 * the same races, the drivers' development and fitness, the car's development in its extension slot with its cost on
 * its own ledger line, and drivers climbing the ladder while the teams stay where they are.
 * <p>
 * It plays the seasons itself rather than founding a career, because the career's weekly loop still builds cricket's
 * fixtures (see the plan's phase 9 notes); what it shows is that each seam holds a sport without two sides.
 */
class MotorsportSeasonsTest {

    private static final Sport SPORT = Motorsport.SPORT;
    private static final int TEAMS_PER_SERIES = 6;
    private static final int DRIVERS_PER_TEAM = 3;
    private static final int SEASONS = 3;
    private static final int FIRST_SEASON = 2030;
    private static final long OPENING_BALANCE = 2_000_000;
    private static final long PRIZE_PER_POINT = 5_000;
    private static final long SPONSORS_A_WEEK = 30_000;

    private static final List<Played> PLAYED = new ArrayList<>();

    /**
     * What one season left behind.
     */
    private record Played(int season, Map<Division, List<Integer>> series, List<Fixture> races,
                          Map<Long, FixtureResult> results, Map<Division, LeagueTable> tables,
                          Map<Division, Standings> drivers, Map<Integer, Integer> seatOf, List<Integer> promoted,
                          SeasonMovement movement) {
    }

    private static final Map<Integer, LeaguePlayer> players = new HashMap<>();
    private static final Map<Integer, Integer> teamOf = new HashMap<>();
    private static final Map<Integer, PlayerCondition> conditions = new HashMap<>();
    private static final Map<Integer, Ledger> ledgers = new HashMap<>();
    private static final Map<Integer, Integer> carsAtStart = new HashMap<>();
    private static final Map<Integer, Integer> agesAtStart = new HashMap<>();
    private static Extensions extensions = Extensions.NONE;
    private static Map<Division, List<Integer>> series;

    @BeforeAll
    static void playSeasons() {
        RandomGenerator random = new SplittableRandom(7);
        series = new HashMap<>();
        Garage garage = Garage.SLOT.initial();
        int team = 1;
        int driverId = 1;
        for (Division division : SPORT.pyramid().of(Category.MEN)) {
            List<Integer> teams = new ArrayList<>();
            int level = 80 - division.rank() * 15;
            for (int i = 0; i < TEAMS_PER_SERIES; i++, team++) {
                teams.add(team);
                ledgers.put(team, Ledger.opening(OPENING_BALANCE));
                garage = new Garage(with(garage.cars(), team, level - 10 + random.nextInt(10)), garage.budgets())
                        .withBudget(team, 10_000L * (1 + random.nextInt(4)));
                for (int d = 0; d < DRIVERS_PER_TEAM; d++, driverId++) {
                    LeaguePlayer driver = new LeaguePlayer(driverId, SPORT.athletes().athlete(driverId,
                            "Driver " + driverId, brief(level), level, Category.MEN, random), 18 + random.nextInt(16),
                            "British", false, level + random.nextInt(15), Category.MEN, 0);
                    players.put(driverId, driver);
                    teamOf.put(driverId, team);
                }
            }
            series.put(division, teams);
        }
        carsAtStart.putAll(garage.cars());
        players.forEach((id, p) -> agesAtStart.put(id, p.age()));
        extensions = extensions.with(Garage.SLOT, garage);

        long fixtureId = 1;
        for (int season = FIRST_SEASON; season < FIRST_SEASON + SEASONS; season++) {
            players.keySet().stream().sorted()
                    .forEach(id -> conditions.put(id, SPORT.conditioning().atStartOfSeason(random)));
            List<Fixture> races = SPORT.structure().schedule(Category.MEN, season, series, List.of(), List.of(),
                    List.of(), fixtureId, random);
            fixtureId += races.size();
            Map<Long, FixtureResult> results = new HashMap<>();
            for (int week = 1; week <= SeasonCalendar.WEEKS; week++) {
                playWeek(season, week, races, results, random);
            }
            Map<Division, LeagueTable> tables = new HashMap<>();
            Map<Division, Standings> drivers = new HashMap<>();
            for (Map.Entry<Division, List<Integer>> entry : series.entrySet()) {
                tables.put(entry.getKey(), LeagueTable.of(entry.getKey(), entry.getValue(), races, results.values(),
                        List.of(), SPORT.points(), SPORT.table(), random));
                List<Standings.Counted> classified = races.stream()
                        .filter(r -> r.division().equals(entry.getKey()))
                        .map(r -> new Standings.Counted(r,
                                SPORT.championship().classify(results.get(r.id())).orElseThrow())).toList();
                Set<Integer> raced = new HashSet<>();
                classified.forEach(c -> raced.addAll(c.finish().entrants()));
                drivers.put(entry.getKey(), Standings.of(raced.stream().sorted().toList(), classified,
                        SPORT.championship().points(), Map.of(), List.of(), random));
            }
            SeasonMovement movement = SPORT.structure().settle(Category.MEN, tables, Map.of(), Map.of(), _ -> 0);
            Map<Integer, Integer> seatOf = Map.copyOf(teamOf);
            List<Integer> promoted = climb(drivers);
            PLAYED.add(new Played(season, Map.copyOf(series), races, Map.copyOf(results), tables, drivers, seatOf,
                    promoted, movement));
            series = movement.divisions();
            winter(random);
        }
    }

    private static void playWeek(int season, int week, List<Fixture> races, Map<Long, FixtureResult> results,
                                 RandomGenerator random) {
        Garage garage = extensions.get(Garage.SLOT);
        int day = (week - 1) * 7;
        for (Fixture race : races.stream().filter(r -> r.week() == week).toList()) {
            List<Race.Entry> grid = new ArrayList<>();
            for (int team : race.entrants()) {
                List<Candidate> roster = teamOf.entrySet().stream().filter(e -> e.getValue() == team)
                        .map(e -> new Candidate(players.get(e.getKey()), conditions.get(e.getKey()),
                                conditions.get(e.getKey()).fitOn(day)))
                        .sorted(Comparator.comparingInt(c -> c.player().id())).toList();
                Selection picked = SPORT.lineUp().select(roster, race);
                Map<Integer, Integer> form = new HashMap<>();
                picked.xi().forEach(id -> form.put(id, SPORT.conditioning().matchForm(conditions.get(id), random)));
                grid.add(new Race.Entry(team, picked.xi().stream().map(players::get).toList(), garage.car(team),
                        form));
            }
            FixtureResult result = Race.run(race, grid, random);
            results.put(race.id(), result);
            conditions.putAll(SPORT.conditioning().afterFixture(conditions, players, race, result, Map.of()));
            conditions.putAll(SPORT.conditioning().injuries(conditions, players, result, Set.of(), Map.of(), random));
            Map<Integer, Integer> points = new HashMap<>();
            result.performances().forEach(p -> points.merge(p.clubId(),
                    ((RaceFigures) p.figures()).points(), Integer::sum));
            points.forEach((team, scored) -> post(team, season, week,
                    new Cash(LedgerCategory.PRIZE, scored * PRIZE_PER_POINT, "Prize money")));
        }
        // The extension's weekly step: spend on each car, and pay for it on the sport's own line
        Garage.Week developed = garage.develop(random);
        extensions = extensions.with(Garage.SLOT, developed.garage());
        developed.costs().forEach((team, cash) -> cash.forEach(c -> post(team, season, week, c)));
        ledgers.keySet().forEach(team -> post(team, season, week,
                new Cash(LedgerCategory.SPONSORSHIP, SPONSORS_A_WEEK, "Sponsors")));
    }

    private static void post(int team, int season, int week, Cash cash) {
        ledgers.computeIfPresent(team, (_, ledger) -> ledger.post(season, week, List.of(cash)));
    }

    /**
     * The structure's ladder, applied to the test's own seats as the career's rollover applies it to contracts.
     */
    private static List<Integer> climb(Map<Division, Standings> drivers) {
        Map<Integer, List<Integer>> rosters = new HashMap<>();
        teamOf.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .forEach(e -> rosters.computeIfAbsent(e.getValue(), _ -> new ArrayList<>()).add(e.getKey()));
        List<PlayerMove> moves = SPORT.structure().climb(Category.MEN, drivers, series, rosters,
                id -> players.get(id).athlete().ability());
        List<Integer> promoted = new ArrayList<>();
        for (PlayerMove move : moves) {
            assertEquals(move.fromClub(), teamOf.get(move.playerId()));
            teamOf.put(move.playerId(), move.toClub());
            if (division(series, move.toClub()).rank() < division(series, move.fromClub()).rank()) {
                promoted.add(move.playerId());
            }
        }
        return promoted;
    }

    private static void winter(RandomGenerator random) {
        players.keySet().stream().sorted().toList().forEach(id -> players.put(id, SPORT.players().winter(
                players.get(id), PlayerModel.Season.of(conditions.get(id).appearances(), 0, true), random)));
    }

    private static PlayerBrief brief(int level) {
        return new PlayerBrief(SPORT.athletes().youngster(new SplittableRandom(0)), Nationality.ENGLISH,
                Region.SOUTH, 25, level);
    }

    private static <K, V> Map<K, V> with(Map<K, V> map, K key, V value) {
        Map<K, V> next = new HashMap<>(map);
        next.put(key, value);
        return next;
    }

    @Test
    void aRaceTakesItsWeeksSundayAsTheStructuresDaysHaveIt() {
        Fixture race = new Fixture(1, 2030, 3, Ladder.GRAND_PRIX, Ladder.FORMULA_A, 0, List.of(1, 2, 3), true);
        // Week 3's Sunday, numbered from 0 on the season's first Monday
        assertEquals(List.of(20), SPORT.structure().days(race));
        assertEquals(20, SPORT.structure().startDay(race));
        assertThrows(IllegalStateException.class, () -> SPORT.structure().cupWeek(1));
    }

    @Test
    void everyRoleIsADriversAndDrawsNothing() {
        RandomGenerator drawsNothing = () -> {
            throw new AssertionError("A driver's role was drawn");
        };
        assertEquals(List.of(Driver.Seat.DRIVER, Driver.Seat.DRIVER, Driver.Seat.DRIVER), SPORT.athletes().roster());
        assertEquals(0, SPORT.athletes().specialists());
        assertEquals(Driver.Seat.DRIVER, SPORT.athletes().filling(drawsNothing));
        assertEquals(Driver.Seat.DRIVER, SPORT.athletes().youngster(drawsNothing));
        assertEquals(Driver.Seat.DRIVER, SPORT.athletes().specialist());
    }

    @Test
    void everyRaceClassifiesEveryTeamOfItsSeriesAndEveryCar() {
        for (Played played : PLAYED) {
            assertEquals(RaceCalendar.ROUNDS * played.series().size(), played.races().size());
            for (Fixture race : played.races()) {
                FixtureResult result = played.results().get(race.id());
                assertEquals(Set.copyOf(race.entrants()), Set.copyOf(result.classification().entrants()));
                assertEquals(race.entrants().size() * Cockpits.CARS, result.performances().size());
                assertTrue(race.neutralVenue(), "A race is at a circuit, not a team's ground");
                assertTrue(SPORT.structure().host(race).isEmpty());
            }
        }
    }

    @Test
    void theConstructorsTableAddsUpWhatEachTeamsCarsScored() {
        for (Played played : PLAYED) {
            for (Map.Entry<Division, LeagueTable> entry : played.tables().entrySet()) {
                LeagueTable table = entry.getValue();
                assertEquals(TEAMS_PER_SERIES, table.standings().size());
                for (Standing standing : table.standings()) {
                    int scored = played.races().stream().filter(r -> r.division().equals(entry.getKey()))
                            .flatMap(r -> played.results().get(r.id()).performances().stream())
                            .filter(p -> p.clubId() == standing.clubId())
                            .mapToInt(p -> ((RaceFigures) p.figures()).points()).sum();
                    assertEquals(scored, standing.points());
                    assertEquals(RaceCalendar.ROUNDS, standing.played());
                }
                List<Integer> points = table.standings().stream().map(Standing::points).toList();
                assertEquals(points.stream().sorted(Comparator.reverseOrder()).toList(), points);
                // A race has a winner, and every other team lost it
                int wins = table.standings().stream().mapToInt(Standing::won).sum();
                assertEquals(RaceCalendar.ROUNDS, wins);
            }
        }
    }

    @Test
    void theMostATeamCanTakeFromARaceIsAOneTwo() {
        Fixture race = PLAYED.getFirst().races().getFirst();
        assertEquals(43, SPORT.points().most(race));
        assertTrue(PLAYED.stream().flatMap(p -> p.races().stream()).allMatch(r -> PLAYED.stream()
                .map(p -> p.results().get(r.id())).filter(java.util.Objects::nonNull).findFirst()
                .map(result -> r.entrants().stream().allMatch(t -> SPORT.points().points(r, result, t) <= 43))
                .orElseThrow()));
    }

    @Test
    void theDriversStandingsComeFromTheSameRaces() {
        for (Played played : PLAYED) {
            for (Map.Entry<Division, Standings> entry : played.drivers().entrySet()) {
                Standings standings = entry.getValue();
                // Every car's driver, and a reserve who raced for an injured driver
                assertTrue(standings.order().size() >= TEAMS_PER_SERIES * Cockpits.CARS, "Every driver who raced");
                int byDrivers = standings.points().values().stream().mapToInt(Integer::intValue).sum();
                int byTeams = played.tables().get(entry.getKey()).standings().stream()
                        .mapToInt(Standing::points).sum();
                assertEquals(byTeams, byDrivers);
            }
        }
    }

    @Test
    void aDriversCareerFiguresAddUpThroughTheCoresRecord() {
        Map<Integer, CareerRecord> records = new HashMap<>();
        int races = 0;
        int points = 0;
        for (Played played : PLAYED) {
            for (Fixture race : played.races()) {
                records = CareerRecord.after(records, race, played.results().get(race.id()), SPORT.statBook());
                races++;
            }
            points += played.drivers().values().stream()
                    .mapToInt(s -> s.points().values().stream().mapToInt(Integer::intValue).sum()).sum();
        }
        List<RaceLine> lines = records.values().stream().map(r -> (RaceLine) r.total()).toList();
        assertEquals(races, lines.stream().mapToInt(RaceLine::wins).sum(), "One winner a race");
        assertEquals(points, lines.stream().mapToInt(RaceLine::points).sum());
        RaceLine best = lines.stream().max(Comparator.comparingInt(RaceLine::points)).orElseThrow();
        assertEquals(List.of(String.valueOf(best.wins()), String.valueOf(best.points())),
                SPORT.statBook().brief(best).stream().map(StatBook.Cell::text).toList());
        assertEquals(SPORT.statBook().figureColumns().size(), SPORT.statBook().figures(CareerLine.NONE).size());
    }

    @Test
    void driversClimbTheLadderWhileTeamsStayInTheirSeries() {
        for (Played played : PLAYED) {
            assertEquals(SPORT.pyramid().of(Category.MEN).size() - 1, played.promoted().size());
            assertTrue(played.movement().moves().isEmpty());
            assertEquals(played.series(), played.movement().divisions());
            for (int champion : played.promoted()) {
                int from = played.seatOf().get(champion);
                Division was = division(played.series(), from);
                Division now = division(played.series(), PLAYED.getLast() == played ? teamOf.get(champion)
                        : PLAYED.get(PLAYED.indexOf(played) + 1).seatOf().get(champion));
                assertTrue(now.rank() <= was.rank(), "A champion never drops: " + champion);
            }
        }
    }

    private static Division division(Map<Division, List<Integer>> series, int team) {
        return series.entrySet().stream().filter(e -> e.getValue().contains(team)).map(Map.Entry::getKey)
                .findFirst().orElseThrow();
    }

    @Test
    void theMoneyBalancesWithTheCarsCostOnItsOwnLine() {
        ledgers.forEach((team, ledger) -> {
            long posted = ledger.entries().stream().mapToLong(LedgerEntry::amount).sum();
            assertEquals(OPENING_BALANCE + posted, ledger.balance());
            assertTrue(ledger.entries().stream().anyMatch(e -> e.category() == MotorsportLine.CAR_DEVELOPMENT));
            long developed = -ledger.total(FIRST_SEASON, MotorsportLine.CAR_DEVELOPMENT);
            // The car is developed every week, races or none
            assertEquals(SeasonCalendar.WEEKS * extensions.get(Garage.SLOT).budgets().get(team), developed);
        });
    }

    @Test
    void spendingOnTheCarsMakesThemFaster() {
        Garage garage = extensions.get(Garage.SLOT);
        int better = 0;
        for (Map.Entry<Integer, Integer> start : carsAtStart.entrySet()) {
            assertTrue(garage.car(start.getKey()) >= start.getValue());
            better += garage.car(start.getKey()) > start.getValue() ? 1 : 0;
        }
        assertTrue(better > carsAtStart.size() / 2, "Most cars improved: " + better);
    }

    @Test
    void theCarsRatingTellsInTheRaces() {
        // Over three seasons the team with the best car of a series should outscore the one with the worst
        Garage garage = extensions.get(Garage.SLOT);
        Played last = PLAYED.getLast();
        int ahead = 0;
        for (Map.Entry<Division, LeagueTable> entry : last.tables().entrySet()) {
            List<Integer> teams = entry.getValue().clubIds();
            int best = teams.stream().max(Comparator.comparingInt(garage::car)).orElseThrow();
            int worst = teams.stream().min(Comparator.comparingInt(garage::car)).orElseThrow();
            ahead += entry.getValue().standingOf(best).points() > entry.getValue().standingOf(worst).points() ? 1 : 0;
        }
        assertTrue(ahead >= 2, "The best car outscored the worst in " + ahead + " series");
    }

    @Test
    void driversAgeEachWinter() {
        assertFalse(players.isEmpty());
        players.forEach((id, p) -> assertEquals(agesAtStart.get(id) + SEASONS, p.age()));
        assertTrue(players.values().stream().allMatch(p -> p.athlete() instanceof Driver));
    }

    @Test
    void aMotorsportHasNoCup() {
        assertEquals(0, SPORT.structure().cupRounds());
        assertEquals(List.of(), SPORT.structure().carriedOver(PLAYED.getFirst().races()));
        assertThrows(IllegalStateException.class, () -> SPORT.structure().drawCup(Category.MEN, 1,
                FIRST_SEASON, List.of(), List.of(), Map.of(), 1, new SplittableRandom(1)));
    }
}
