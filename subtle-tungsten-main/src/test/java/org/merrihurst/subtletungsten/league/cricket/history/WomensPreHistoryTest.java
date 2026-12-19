package org.merrihurst.subtletungsten.league.cricket.history;

import org.jooq.CloseableDSLContext;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.career.Beginnings;
import org.merrihurst.subtletungsten.league.career.Purpose;
import org.merrihurst.subtletungsten.league.career.Streams;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.competition.ClubMove;
import org.merrihurst.subtletungsten.league.history.History;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.league.Club;
import org.merrihurst.subtletungsten.model.league.ClubSide;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.repository.ClubRepository;

import java.util.HashMap;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class WomensPreHistoryTest {

    private static final ClubRepository CLUBS;
    private static final Map<ClubSide, Club> SIDES = new HashMap<>();

    static {
        try (CloseableDSLContext create = DSL.using("jdbc:sqlite::resource:db/static-data.db?open_mode=1")) {
            CLUBS = new ClubRepository(create);
        }
        CLUBS.sides(Category.WOMEN).forEach(s -> SIDES.put(s, CLUBS.club(s.clubId())));
    }

    private static WomensPreHistory.Played play(long seed) {
        return WomensPreHistory.play(SIDES, 2025, new SplittableRandom(seed), CLUBS.northing());
    }

    @Test
    void theSameGeneratorGivesTheSameHistory() {
        assertEquals(play(7), play(7));
        assertNotEquals(play(7).seasons(), play(8).seasons());
    }

    @Test
    void theHistoryLeavesTenSidesInEachDivisionOfThePyramid() {
        for (long seed = 0; seed < 20; seed++) {
            WomensPreHistory.Played played = play(seed);
            Map<Division, Long> sizes = played.startingDivisions().values().stream()
                    .collect(Collectors.groupingBy(d -> d, Collectors.counting()));
            for (Division division : CountyPyramid.PYRAMID.of(Category.WOMEN)) {
                assertEquals(10L, sizes.get(division), seed + ": " + division);
            }
            long inPyramid = SIDES.keySet().stream().filter(s -> s.startingDivision() != null).count();
            assertEquals(inPyramid, played.startingDivisions().size());
            assertTrue(played.startingDivisions().keySet().stream()
                    .allMatch(id -> ClubIds.categoryOf(id) == Category.WOMEN));
        }
    }

    @Test
    void everySeasonFromTheLeaguesFoundingHasAChampionAndTheCupComesLater() {
        WomensPreHistory.Played played = play(3);
        assertEquals(WomensPreHistory.FIRST_SEASON, played.seasons().getFirst().year());
        assertEquals(2025, played.seasons().getLast().year());
        assertEquals(2025 - WomensPreHistory.FIRST_SEASON + 1, played.seasons().size());
        for (History.Season season : played.seasons()) {
            assertTrue(season.champion(CountyPyramid.WOMEN_PREMIER).isPresent(), "" + season.year());
            assertEquals(season.year() >= WomensPreHistory.CUP_FROM, season.cupWinner() != 0, "" + season.year());
            if (season.cupWinner() != 0) {
                assertNotEquals(season.cupWinner(), season.cupRunnerUp());
            }
        }
    }

    @Test
    void eachMoveStartsWhereTheSideFinishedAndTheNextSeasonFindsItThere() {
        WomensPreHistory.Played played = play(5);
        for (int i = 0; i + 1 < played.seasons().size(); i++) {
            History.Season season = played.seasons().get(i);
            Map<Integer, Division> where = new HashMap<>();
            season.tables().forEach((division, order) -> order.forEach(id -> where.put(id, division)));
            for (ClubMove move : season.moves()) {
                assertEquals(where.get(move.clubId()), move.from(), season.year() + " " + move);
                where.put(move.clubId(), move.to());
            }
            History.Season next = played.seasons().get(i + 1);
            next.tables().forEach((division, order) -> order.stream().filter(where::containsKey)
                    .forEach(id -> assertEquals(where.get(id), division, next.year() + " " + id)));
        }
    }

    @Test
    void theSidesTheStaticDataPutsAtTheTopMostlyEndThere() {
        int atTheTop = 0;
        int seeds = 20;
        for (long seed = 0; seed < seeds; seed++) {
            Map<Integer, Division> starting = play(seed).startingDivisions();
            atTheTop += (int) SIDES.keySet().stream().filter(s -> s.startingDivision() == CountyPyramid.WOMEN_PREMIER)
                    .filter(s -> starting.get(ClubIds.sideOf(s.clubId(), Category.WOMEN)) == CountyPyramid.WOMEN_PREMIER)
                    .count();
        }
        double share = atTheTop / (10.0 * seeds);
        assertTrue(share > 0.5 && share < 0.95, "share " + share);
    }

    @Test
    void aSideNotYetFoundedIsLeftOut() {
        WomensPreHistory.Played played = WomensPreHistory.play(SIDES, 1930, new SplittableRandom(1), CLUBS.northing());
        assertEquals(SIDES.keySet().stream().filter(s -> s.startingDivision() != null && s.founded() <= 1930).count(),
                played.startingDivisions().size());
    }

    @Test
    void theCareersBeginningPlaysTheWomensHistoryOnItsOwnStream() {
        PreHistoryBeginnings beginnings = new PreHistoryBeginnings(null, CLUBS);
        Beginnings.Women women = beginnings.women(42, 2027);
        WomensPreHistory.Played played = WomensPreHistory.play(SIDES, 2026,
                Streams.of(42, Purpose.WOMEN, 2027, 10), CLUBS.northing());
        assertEquals(played.startingDivisions(), women.startingDivisions());
        assertEquals(played.seasons().stream().map(PreHistoryBeginnings::honour).toList(), women.honours());
        assertEquals(women, beginnings.women(42, 2027));
    }
}
