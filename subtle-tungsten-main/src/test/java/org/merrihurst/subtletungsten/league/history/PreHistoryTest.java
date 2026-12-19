package org.merrihurst.subtletungsten.league.history;

import org.jooq.CloseableDSLContext;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CricketAthletes;
import org.merrihurst.subtletungsten.persistence.AthleteCodec;
import org.merrihurst.subtletungsten.league.versus.ClubMove;
import org.merrihurst.subtletungsten.league.versus.GroundGrading;
import org.merrihurst.subtletungsten.league.competition.PointsSystem;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.world.PlayerGenerator;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.Club;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Ground;
import org.merrihurst.subtletungsten.persistence.Divisions;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import tools.jackson.databind.json.JsonMapper;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class PreHistoryTest {

    private static final JsonMapper JSON = JsonMapper.builder().addModule(Divisions.module(CountyPyramid.PYRAMID)).addModule(AthleteCodec.cricket()).build();
    private static final PreHistory PRE_HISTORY = new PreHistory(new PlayerGenerator(CricketAthletes.INSTANCE));

    private static ClubRepository repository;
    private static final Map<Integer, Ground> GROUNDS = new HashMap<>();
    private static History history;
    private static long elapsedMillis;

    @BeforeAll
    static void play() {
        try (CloseableDSLContext create = DSL.using("jdbc:sqlite::resource:db/static-data.db?open_mode=1")) {
            repository = new ClubRepository(create);
        }
        repository.clubs().forEach(club -> GROUNDS.put(club.id(), repository.ground(club.id())));
        long start = System.nanoTime();
        history = history(11);
        elapsedMillis = (System.nanoTime() - start) / 1_000_000;
    }

    private static History history(long seed) {
        return PRE_HISTORY.play(repository.clubs(), repository.rivalries(), GROUNDS, seed);
    }

    private static History.Season season(int year) {
        return history.seasons().get(year - history.firstSeason());
    }

    @Test
    void theSameSeedGivesTheSameHistory() {
        String json = JSON.writeValueAsString(history);
        assertEquals(json, JSON.writeValueAsString(history(11)));
        assertNotEquals(json, JSON.writeValueAsString(history(12)));
        // A career saves it, so it must read back as it was
        assertEquals(json, JSON.writeValueAsString(JSON.readValue(json, History.class)));
    }

    @Test
    void playingAtTheSameTimeChangesNothing() {
        String json = JSON.writeValueAsString(history);
        List<CompletableFuture<String>> plays = java.util.stream.IntStream.range(0, 4)
                .mapToObj(_ -> CompletableFuture.supplyAsync(() -> JSON.writeValueAsString(history(11)))).toList();
        plays.forEach(play -> assertEquals(json, play.join()));
    }

    @Test
    void theBorderClubCanBeChosenByLatitude() {
        History byLatitude = PRE_HISTORY.play(repository.clubs(), repository.rivalries(), GROUNDS, 11, Set.of(),
                repository.northing());
        assertEquals(history.seasons().size(), byLatitude.seasons().size());
        assertEquals(11, byLatitude.startingDivisions().values().stream()
                .filter(division -> division == CountyPyramid.NATIONAL_SOUTH).count());
    }

    @Test
    void recordsNameTheCountyChampionship() {
        Set<String> names = history.records().stream().map(History.ClubRecord::name).collect(Collectors.toSet());
        assertTrue(names.contains("Most County Championship titles"), names.toString());
        assertTrue(names.contains("Most seasons in the County Championship"), names.toString());
        assertTrue(names.stream().noneMatch(n -> n.contains("Division One")), names.toString());
    }

    @Test
    void recordsSavedForDivisionOneAreRenamedAsTheyLoad() {
        History.ClubRecord saved = JSON.readValue(
                "{\"name\":\"Most seasons in Division One\",\"clubId\":3,\"season\":1990,\"value\":\"40\"}",
                History.ClubRecord.class);
        assertEquals("Most seasons in the County Championship", saved.name());
        assertEquals("Most points in a County Championship season, as a share of the most possible",
                new History.ClubRecord("Most points in a Division One season, as a share of the most possible", 3,
                        1990, "84%").name());
    }

    @Test
    void isQuick() {
        System.out.println("PreHistory took " + elapsedMillis + " ms");
        assertTrue(elapsedMillis < 5_000, "Took " + elapsedMillis + " ms");
    }

    @Test
    void everyClubStartsSomewhereAndNoneIsInvented() {
        Set<Integer> ids = repository.clubs().stream().map(Club::id).collect(Collectors.toSet());
        assertEquals(ids, history.startingDivisions().keySet());
        assertEquals(ids, history.clubs().keySet());
        assertEquals(ids, history.grounds().keySet());
        Map<Division, Long> sizes = history.startingDivisions().values().stream()
                .collect(Collectors.groupingBy(division -> division, () -> new TreeMap<>(),
                        Collectors.counting()));
        assertEquals(Map.of(CountyPyramid.ONE, 12L, CountyPyramid.TWO, 12L, CountyPyramid.THREE, 12L, CountyPyramid.FOUR, 12L,
                CountyPyramid.NATIONAL_NORTH, 11L, CountyPyramid.NATIONAL_SOUTH, 11L), sizes);
    }

    @Test
    void theLeagueGrowsThroughItsHistory() {
        assertEquals(1890, history.firstSeason());
        assertEquals(2026, history.lastSeason());
        assertEquals(137, history.seasons().size());
        assertEquals(Set.of(CountyPyramid.ONE), season(1890).tables().keySet());
        assertEquals(10, season(1890).tables().get(CountyPyramid.ONE).size());
        assertEquals(12, season(1892).tables().get(CountyPyramid.ONE).size());
        assertEquals(Set.of(CountyPyramid.ONE), season(1901).tables().keySet());
        assertEquals(Set.of(CountyPyramid.ONE, CountyPyramid.TWO), season(1902).tables().keySet());
        assertTrue(season(1920).tables().containsKey(CountyPyramid.THREE));
        assertFalse(season(1924).tables().containsKey(CountyPyramid.NATIONAL_NORTH));
        assertTrue(season(1925).tables().containsKey(CountyPyramid.NATIONAL_NORTH));
        assertFalse(season(1945).tables().containsKey(CountyPyramid.FOUR));
        assertTrue(season(1946).tables().containsKey(CountyPyramid.FOUR));
        for (Division division : CountyPyramid.PYRAMID.of(Category.MEN)) {
            assertEquals(division.professional() ? 12 : 11, season(2026).tables().get(division).size());
        }
    }

    @Test
    void theFormatsAndPointsChangeThroughTime() {
        assertEquals(3, season(1945).daysPerLongMatch());
        assertEquals(4, season(1946).daysPerLongMatch());
        assertEquals(PointsSystem.STANDARD, season(2026).points());
        assertNotEquals(PointsSystem.STANDARD, season(1960).points());
        assertEquals(2, season(1890).points().fourDay().win());
        // The one-day game and the T20 join the table when they are invented, and then count in it
        assertEquals(0, Era.of(1904).formats().stream().filter(f -> f != CompetitionFormat.FOUR_DAY).count());
        assertEquals(List.of(CompetitionFormat.FOUR_DAY, CompetitionFormat.ONE_DAY), Era.of(1905).formats());
        assertEquals(3, Era.of(1935).formats().size());
    }

    @Test
    void clubsPlayOnlyOnceTheyExistAndAreInOneDivisionAtATime() {
        for (History.Season season : history.seasons()) {
            Set<Integer> seen = new HashSet<>();
            season.tables().forEach((division, order) -> order.forEach(id -> {
                assertTrue(repository.club(id).founded() <= season.year(), id + " played in " + season.year());
                assertTrue(seen.add(id), id + " is in two divisions in " + season.year());
            }));
            assertTrue(repository.club(season.cupWinner()).founded() <= season.year());
            assertNotEquals(season.cupWinner(), season.cupRunnerUp());
        }
    }

    @Test
    void clubsMoveUpAndDownAndNotOnlyTheSameFewWin() {
        long promotions = history.seasons().stream().flatMap(s -> s.moves().stream())
                .filter(move -> move.reason() == ClubMove.Reason.PROMOTED).count();
        long relegations = history.seasons().stream().flatMap(s -> s.moves().stream())
                .filter(move -> move.reason() == ClubMove.Reason.RELEGATED).count();
        assertTrue(promotions > 400 && relegations > 400, promotions + " up and " + relegations + " down");
        Map<Integer, Long> titles = history.seasons().stream().map(s -> s.champion(CountyPyramid.ONE).orElseThrow())
                .collect(Collectors.groupingBy(id -> id, Collectors.counting()));
        assertTrue(titles.size() >= 12, "Only " + titles.size() + " clubs have won the title");
        assertTrue(titles.values().stream().max(Comparator.naturalOrder()).orElseThrow() <= 45);
        Set<Integer> cups = history.seasons().stream().map(History.Season::cupWinner).collect(Collectors.toSet());
        assertTrue(cups.size() >= 12, "Only " + cups.size() + " clubs have won the cup");
    }

    @Test
    void standingsFollowFromTheHonours() {
        for (History.Legacy legacy : history.clubs().values()) {
            long titles = history.seasons().stream()
                    .filter(s -> s.tables().values().stream().anyMatch(order -> order.getFirst() == legacy.clubId()))
                    .count();
            assertTrue(titles <= legacy.leagueTitles() || titles == legacy.leagueTitles()
                    || history.seasons().stream().anyMatch(s -> s.tables().values().stream()
                    .filter(order -> order.getFirst() == legacy.clubId()).count() > 1));
            assertEquals(history.seasons().stream().filter(s -> s.cupWinner() == legacy.clubId()).count(),
                    legacy.cups());
            assertTrue(legacy.reputation() >= 0 && legacy.reputation() <= 100);
            assertTrue(legacy.popularity() >= 0 && legacy.popularity() <= 100);
            assertTrue(legacy.cash() >= 0 && legacy.debt() >= 0);
        }
        double top = average(CountyPyramid.ONE);
        assertTrue(top > average(CountyPyramid.THREE) && average(CountyPyramid.THREE) > average(CountyPyramid.NATIONAL_NORTH),
                "Reputations don't fall with the divisions");
    }

    private double average(Division division) {
        return history.startingDivisions().entrySet().stream().filter(entry -> entry.getValue() == division)
                .mapToInt(entry -> history.clubs().get(entry.getKey()).reputation()).average().orElseThrow();
    }

    @Test
    void groundsMeetTheGradingOfTheirDivisionAndKeepTheirShape() {
        history.startingDivisions().forEach((id, division) -> {
            Ground ground = history.grounds().get(id);
            Ground before = GROUNDS.get(id);
            assertTrue(GroundGrading.STANDARD.meets(ground, division), repository.club(id).name() + " in " + division);
            assertEquals(before.name(), ground.name());
            assertEquals(before.stands().stream().map(stand -> stand.name()).toList(),
                    ground.stands().stream().map(stand -> stand.name()).toList());
            assertEquals(before.pitchLeaning(), ground.pitchLeaning());
            assertTrue(ground.stands().stream().allMatch(stand -> stand.capacity() % 50 == 0));
        });
    }

    @Test
    void pastGreatsAreGeneratedPlayersWithNewNames() {
        assertTrue(history.greats().size() > 50, "Only " + history.greats().size() + " past greats");
        Set<String> names = history.greats().stream().map(great -> great.player().name())
                .collect(Collectors.toSet());
        assertEquals(history.greats().size(), names.size());
        assertTrue(history.greats().stream().allMatch(great -> great.player().id() < 0));
        assertEquals(history.greats().size(),
                history.greats().stream().map(great -> great.player().id()).distinct().count());
        for (History.PastGreat great : history.greats()) {
            assertTrue(great.firstSeason() >= 1890 && great.lastSeason() <= 2026
                    && great.firstSeason() <= great.lastSeason());
            assertTrue(repository.club(great.clubId()).founded() <= great.lastSeason());
        }
        // A career can have the history keep clear of the names of its own players
        History avoiding = PRE_HISTORY.play(repository.clubs(), repository.rivalries(), GROUNDS, 11, names);
        assertTrue(avoiding.greats().stream().noneMatch(great -> names.contains(great.player().name())));
        assertEquals(history.greats().size(), avoiding.greats().size());
    }

    @Test
    void hasRecords() {
        assertTrue(history.records().size() >= 5);
        assertTrue(history.records().stream().allMatch(
                record -> repository.club(record.clubId()) != null && record.season() >= 1890));
    }

    @Test
    void refusesOtherThanTheSeventyClubs() {
        List<Club> fewer = repository.clubs().subList(0, 69);
        assertThrows(IllegalArgumentException.class, () -> PRE_HISTORY.play(fewer, List.of(), GROUNDS, 1));
        Map<Integer, Ground> missing = new HashMap<>(GROUNDS);
        missing.remove(5);
        assertThrows(IllegalArgumentException.class,
                () -> PRE_HISTORY.play(repository.clubs(), List.of(), missing, 1));
    }
}
