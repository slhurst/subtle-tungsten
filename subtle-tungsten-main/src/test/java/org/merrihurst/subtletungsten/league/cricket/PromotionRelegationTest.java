package org.merrihurst.subtletungsten.league.cricket;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.competition.ClubMove;
import org.merrihurst.subtletungsten.league.competition.LeagueTable;
import org.merrihurst.subtletungsten.league.competition.Leagues;
import org.merrihurst.subtletungsten.league.cricket.PointsSystem;
import org.merrihurst.subtletungsten.league.competition.SeasonMovement;
import org.merrihurst.subtletungsten.league.competition.Standing;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.finance.GroundRequirement;
import org.merrihurst.subtletungsten.model.ground.CricketGround;
import org.merrihurst.subtletungsten.model.league.*;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.persistence.Divisions;
import tools.jackson.databind.json.JsonMapper;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class PromotionRelegationTest {

    private final PromotionRelegation rules = new PromotionRelegation(GroundGrading.STANDARD);
    private final Map<Integer, Club> clubs = new HashMap<>();
    private final Map<Integer, Ground> grounds = new HashMap<>();
    private final Map<Division, LeagueTable> tables = new TreeMap<>();

    PromotionRelegationTest() {
        Leagues.pyramid().forEach((division, ids) -> {
            tables.put(division, table(division, ids));
            for (int id : ids) {
                clubs.put(id, club(id, division == CountyPyramid.NATIONAL_SOUTH ? Region.SOUTH : Region.NORTH));
                grounds.put(id, ground(id, 20_000, true, 5));
            }
        });
    }

    /** A table that finished in the order given. */
    private static LeagueTable table(Division division, List<Integer> ids) {
        List<Standing> standings = new ArrayList<>();
        for (int id : ids) {
            standings.add(new Standing(standings.size() + 1, id, 0, 0, 0, 0, 0, 0, 0, 0, null));
        }
        return new LeagueTable(division, standings);
    }

    private static Club club(int id, Region region) {
        return new Club(id, "Club " + id, "C" + id, ClubKind.COUNTY, region, 100_000, 1880, "#000000", "#ffffff");
    }

    private static Ground ground(int id, int capacity, boolean floodlights, int pavilion) {
        return new Ground(id, "Ground " + id, List.of(new Stand("Main", capacity)), floodlights, pavilion, 0,
                new CricketGround(PitchType.BALANCED, 70));
    }

    private SeasonMovement settle() {
        // The higher a club's id, the further south it is.
        return rules.settle(tables, clubs, grounds, club -> -club.id());
    }

    private static void assertSizes(SeasonMovement movement) {
        movement.divisions().forEach((division, ids) ->
                assertEquals(division.professional() ? 12 : 11, ids.size(), division.label()));
        assertEquals(70, movement.divisions().values().stream().flatMap(List::stream).distinct().count());
    }

    private void assertMoved(SeasonMovement movement, Division to, int... ids) {
        for (int id : ids) {
            assertTrue(movement.divisions().get(to).contains(id), id + " should be in " + to.label());
        }
    }

    @Test
    void theWomensPyramidMovesAsTheMensDoes() {
        assertEquals(List.of(0, 2, 1, 1), CountyPyramid.PYRAMID.of(Category.WOMEN).stream()
                .map(PromotionRelegation::promotionPlaces).toList());
        assertEquals(List.of(2, 2, 0, 0), CountyPyramid.PYRAMID.of(Category.WOMEN).stream()
                .map(PromotionRelegation::relegationPlaces).toList());
    }

    @Test
    void twoGoUpAndTwoGoDown() {
        clubs.put(47, club(47, Region.NORTH));
        clubs.put(48, club(48, Region.SOUTH));
        SeasonMovement movement = settle();
        assertSizes(movement);
        assertMoved(movement, CountyPyramid.ONE, 13, 14);
        assertMoved(movement, CountyPyramid.TWO, 11, 12, 25, 26);
        assertMoved(movement, CountyPyramid.THREE, 23, 24, 37, 38);
        assertMoved(movement, CountyPyramid.FOUR, 35, 36, 49, 60);
        assertMoved(movement, CountyPyramid.NATIONAL_NORTH, 47);
        assertMoved(movement, CountyPyramid.NATIONAL_SOUTH, 48);
        assertTrue(movement.refusedGrading().isEmpty());
        assertTrue(movement.moves().stream().noneMatch(move -> move.reason() == ClubMove.Reason.REGION_TRANSFER));
    }

    @Test
    void theSouthernmostNorthernClubCrossesWhenTheNorthIsTooBig() {
        SeasonMovement movement = settle();
        assertSizes(movement);
        // Both relegated clubs are northern; 59 is the furthest south of the north's thirteen.
        assertTrue(movement.moves().contains(new ClubMove(59, CountyPyramid.NATIONAL_NORTH, CountyPyramid.NATIONAL_SOUTH,
                ClubMove.Reason.REGION_TRANSFER)));
    }

    @Test
    void theNorthernmostSouthernClubCrossesWhenTheSouthIsTooBig() {
        clubs.put(47, club(47, Region.SOUTH));
        clubs.put(48, club(48, Region.SOUTH));
        SeasonMovement movement = settle();
        assertSizes(movement);
        assertTrue(movement.moves().contains(new ClubMove(47, CountyPyramid.NATIONAL_SOUTH, CountyPyramid.NATIONAL_NORTH,
                ClubMove.Reason.REGION_TRANSFER)));
    }

    @Test
    void aClubWithoutTheGroundStaysDownAndTheNextTakesItsPlace() {
        grounds.put(13, ground(13, 20_000, false, 5));
        grounds.put(14, ground(14, 20_000, true, 3));
        grounds.put(49, ground(49, 100, false, 1));
        SeasonMovement movement = settle();
        assertSizes(movement);
        assertMoved(movement, CountyPyramid.ONE, 15, 16);
        assertMoved(movement, CountyPyramid.TWO, 13, 14);
        assertMoved(movement, CountyPyramid.FOUR, 50);
        assertEquals(List.of(13, 14, 49), movement.refusedGrading());
    }

    @Test
    void asFewComeDownAsGoUp() {
        for (int id : Leagues.ids(13, 24)) {
            grounds.put(id, ground(id, 100, false, 1));
        }
        grounds.put(24, ground(24, 20_000, true, 5));
        for (int id : Leagues.ids(49, 59)) {
            grounds.put(id, ground(id, 100, false, 1));
        }
        SeasonMovement movement = settle();
        assertEquals(12, movement.divisions().get(CountyPyramid.ONE).size());
        assertMoved(movement, CountyPyramid.ONE, 11, 24);
        assertMoved(movement, CountyPyramid.TWO, 12);
        // Only the south sent a champion up, so only the bottom club went down.
        assertMoved(movement, CountyPyramid.FOUR, 47, 60);
        assertEquals(11, movement.divisions().get(CountyPyramid.NATIONAL_NORTH).size());
        assertEquals(11, movement.divisions().get(CountyPyramid.NATIONAL_SOUTH).size());
    }

    @Test
    void aClubGoingUpIsNotAlsoRelegated() {
        // Only the bottom two of Division Three can go up.
        for (int id : Leagues.ids(37, 46)) {
            grounds.put(id, ground(id, 100, false, 1));
        }
        SeasonMovement movement = settle();
        assertSizes(movement);
        assertMoved(movement, CountyPyramid.THREE, 47, 48);
        assertTrue(movement.moves().contains(new ClubMove(46, CountyPyramid.FOUR, CountyPyramid.NATIONAL_NORTH,
                ClubMove.Reason.RELEGATED)));
    }

    @Test
    void gradingAsksMoreOfHigherDivisions() {
        GroundGrading grading = GroundGrading.STANDARD;
        Ground modest = ground(1, 5_000, false, 3);
        assertTrue(grading.meets(modest, CountyPyramid.NATIONAL_NORTH));
        assertTrue(grading.meets(modest, CountyPyramid.THREE));
        assertFalse(grading.meets(modest, CountyPyramid.TWO));
        assertFalse(grading.meets(ground(1, 4_999, false, 3), CountyPyramid.THREE));
    }

    @Test
    void survivesBeingSaved() {
        SeasonMovement movement = settle();
        JsonMapper json = JsonMapper.builder().addModule(Divisions.module(CountyPyramid.PYRAMID)).build();
        assertEquals(movement, json.readValue(json.writeValueAsString(movement), SeasonMovement.class));
        assertEquals(GroundGrading.STANDARD,
                json.readValue(json.writeValueAsString(GroundGrading.STANDARD), GroundGrading.class));
        assertEquals(PointsSystem.STANDARD,
                json.readValue(json.writeValueAsString(PointsSystem.STANDARD), PointsSystem.class));
    }

    @Test
    void groundGradingSaysWhatEachDivisionNeeds() {
        assertEquals(new GroundRequirement(12_000, true, 4), GroundGrading.STANDARD.requirementOf(CountyPyramid.ONE));
        assertEquals(GroundRequirement.NONE, GroundGrading.STANDARD.requirementOf(CountyPyramid.NATIONAL_NORTH));
    }
}
