package org.merrihurst.subtletungsten.repository;

import org.jooq.CloseableDSLContext;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.ground.CricketGround;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.league.Club;
import org.merrihurst.subtletungsten.model.league.ClubKind;
import org.merrihurst.subtletungsten.model.league.ClubSide;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Ground;
import org.merrihurst.subtletungsten.model.league.Region;

import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class ClubRepositoryTest {

    private static ClubRepository clubs;

    @BeforeAll
    static void load() {
        try (CloseableDSLContext create = DSL.using("jdbc:sqlite::resource:db/static-data.db?open_mode=1")) {
            clubs = new ClubRepository(create);
        }
    }

    @Test
    void thereAreFiftyTwoCountiesAndEighteenCitiesWithFixedIds() {
        assertEquals(IntStream.rangeClosed(1, 70).boxed().toList(), clubs.clubs().stream().map(Club::id).toList());
        for (Club club : clubs.clubs()) {
            assertEquals(club.id() <= ClubIds.LAST_COUNTY ? ClubKind.COUNTY : ClubKind.CITY, club.kind(), club.name());
        }
        assertEquals(70, clubs.clubs().stream().map(Club::name).distinct().count());
        // A career refers to clubs by id, so these must never change
        assertEquals("Bedfordshire", clubs.club(1).name());
        assertEquals("Middlesex", clubs.club(22).name());
        assertEquals("Yorkshire", clubs.club(39).name());
        assertEquals("Anglesey", clubs.club(ClubIds.FIRST_WELSH_COUNTY).name());
        assertEquals("Radnorshire", clubs.club(52).name());
        assertEquals("North London", clubs.club(ClubIds.FIRST_CITY).name());
        assertEquals("Cardiff", clubs.club(ClubIds.CARDIFF).name());
    }

    @Test
    void sevenTownClubsHaveOnlyAWomensSide() {
        assertEquals(IntStream.rangeClosed(ClubIds.FIRST_TOWN, ClubIds.LAST_TOWN).boxed().toList(),
                clubs.towns().stream().map(Club::id).toList());
        for (Club town : clubs.towns()) {
            assertEquals(ClubKind.TOWN, town.kind());
            assertEquals(town, clubs.club(town.id()));
            assertNotNull(clubs.ground(town.id()), town.name());
            assertTrue(clubs.countyOf(town.id()).isPresent(), town.name() + " shares a county's catchment");
            assertFalse(clubs.startingDivisions().containsKey(town.id()), "no men's division");
        }
        assertEquals("Loughborough", clubs.club(ClubIds.FIRST_TOWN).name());
        assertEquals("Exeter", clubs.club(ClubIds.LAST_TOWN).name());
        assertEquals(77, Stream.concat(clubs.clubs().stream(), clubs.towns().stream()).map(Club::name).distinct()
                .count());
    }

    @Test
    void everyClubHasItsMensSideAndFortyWomensSidesFillTheWomensPyramid() {
        assertEquals(clubs.clubs().stream().map(Club::id).toList(),
                clubs.sides(Category.MEN).stream().map(ClubSide::clubId).toList());
        assertTrue(clubs.sides(Category.MEN).stream().allMatch(side -> side.startingDivision() == null
                && side.founded() == clubs.club(side.clubId()).founded()));

        List<ClubSide> womens = clubs.sides(Category.WOMEN);
        assertTrue(womens.stream().map(ClubSide::clubId).collect(Collectors.toSet())
                .containsAll(clubs.towns().stream().map(Club::id).toList()));
        Map<Division, Long> sizes = womens.stream().filter(side -> side.startingDivision() != null)
                .collect(Collectors.groupingBy(ClubSide::startingDivision, Collectors.counting()));
        assertEquals(Map.of(CountyPyramid.WOMEN_PREMIER, 10L, CountyPyramid.WOMEN_CHAMPIONSHIP, 10L, CountyPyramid.WOMEN_NORTH, 10L,
                CountyPyramid.WOMEN_SOUTH, 10L), sizes);
        for (ClubSide side : womens) {
            Club club = clubs.club(side.clubId());
            assertTrue(side.founded() >= club.founded(), club.name() + "'s women can't be older than the club");
            if (side.startingDivision() == CountyPyramid.WOMEN_NORTH || side.startingDivision() == CountyPyramid.WOMEN_SOUTH) {
                assertEquals(side.startingDivision() == CountyPyramid.WOMEN_NORTH, club.region() == Region.NORTH,
                        club.name());
            }
        }
        assertTrue(womens.stream().anyMatch(side -> side.startingDivision() == null), "some start outside it");
        assertTrue(clubs.sides(Category.MEN).stream().map(side -> clubs.startingDivisions().get(side.clubId()))
                .filter(CountyPyramid.ONE::equals).count() > 0);
    }

    @Test
    void theClubIdRangesMatchTheData() {
        for (Club club : clubs.clubs()) {
            assertEquals(club.id() >= ClubIds.FIRST_COUNTY && club.id() <= ClubIds.LAST_COUNTY,
                    club.kind() == ClubKind.COUNTY, club.name());
            assertEquals(club.id() >= ClubIds.FIRST_WELSH_COUNTY && club.id() <= ClubIds.LAST_COUNTY
                    || club.name().equals("Cardiff"), ClubIds.isWelsh(club.id()), club.name());
        }
        assertEquals("Cardiff", clubs.club(ClubIds.CARDIFF).name());
        assertEquals("North London", clubs.club(ClubIds.FIRST_CITY).name());
        assertEquals("Cardiff", clubs.club(ClubIds.LAST_CITY).name());
    }

    @Test
    void unknownClubsAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> clubs.club(0));
        assertThrows(IllegalArgumentException.class, () -> clubs.ground(ClubIds.LAST_TOWN + 1));
    }

    @Test
    void northingPutsTheNorthFurtherNorth() {
        var northing = clubs.northing();
        assertTrue(northing.applyAsDouble(clubs.club(25)) > northing.applyAsDouble(clubs.club(18)));
        double north = clubs.clubs().stream().filter(c -> c.region() == Region.NORTH)
                .mapToDouble(northing).average().orElseThrow();
        double south = clubs.clubs().stream().filter(c -> c.region() == Region.SOUTH)
                .mapToDouble(northing).average().orElseThrow();
        assertTrue(north > south + 1);
        clubs.clubs().forEach(c -> assertTrue(northing.applyAsDouble(c) > 49 && northing.applyAsDouble(c) < 56, c.name()));
        Club amateurSouth = new Club(1001, "A", "A", ClubKind.COUNTY, Region.SOUTH, 1, 1900, "#000000", "#ffffff");
        Club amateurNorth = new Club(1002, "B", "B", ClubKind.COUNTY, Region.NORTH, 1, 1900, "#000000", "#ffffff");
        assertTrue(northing.applyAsDouble(amateurNorth) > northing.applyAsDouble(amateurSouth));
    }

    @Test
    void theLineBetweenNorthAndSouthSplitsTheClubsAboutEvenly() {
        assertEquals(34, clubs.clubs().stream().filter(c -> c.region() == Region.NORTH).count());
        assertEquals(Region.NORTH, clubs.club(39).region());
        assertEquals(Region.SOUTH, clubs.club(22).region());
    }

    @Test
    void everyClubStartsInADivisionOfTheRightSize() {
        Map<Division, Long> sizes = clubs.startingDivisions().values().stream()
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
        assertEquals(Map.of(CountyPyramid.ONE, 12L, CountyPyramid.TWO, 12L, CountyPyramid.THREE, 12L, CountyPyramid.FOUR, 12L,
                CountyPyramid.NATIONAL_NORTH, 11L, CountyPyramid.NATIONAL_SOUTH, 11L), sizes);
        clubs.startingDivisions().forEach((id, division) -> {
            if (division == CountyPyramid.NATIONAL_NORTH) {
                assertEquals(Region.NORTH, clubs.club(id).region(), clubs.club(id).name());
            } else if (division == CountyPyramid.NATIONAL_SOUTH) {
                assertEquals(Region.SOUTH, clubs.club(id).region(), clubs.club(id).name());
            }
        });
    }

    @Test
    void everyClubHasAGroundAndTheTopTwoDivisionsHaveFloodlights() {
        for (Club club : clubs.clubs()) {
            Ground ground = clubs.ground(club.id());
            assertEquals(club.id(), ground.clubId());
            assertTrue(ground.capacity() >= 1000, club.name());
            assertEquals(clubs.startingDivisions().get(club.id()).tier() <= 2, ground.floodlights(), club.name());
        }
        assertEquals(0, clubs.headquarters().clubId());
        assertTrue(clubs.headquarters().capacity() > clubs.ground(39).capacity());
    }

    @Test
    void aCitySharesItsCatchmentWithItsCounty() {
        for (Club club : clubs.clubs()) {
            assertEquals(club.kind() == ClubKind.CITY, clubs.countyOf(club.id()).isPresent(), club.name());
        }
        assertEquals(OptionalInt.of(39), clubs.countyOf(59));
    }

    @Test
    void rivalriesAreBetweenRealClubsAndFoundInEitherOrder() {
        clubs.rivalries().forEach(rivalry -> {
            clubs.club(rivalry.clubId());
            clubs.club(rivalry.otherClubId());
        });
        assertEquals(10, clubs.rivalry(39, 19).orElseThrow().strength());
        assertEquals(10, clubs.rivalry(19, 39).orElseThrow().strength());
        assertTrue(clubs.rivalry(1, 70).isEmpty());
    }

    @Test
    void groundsAreShapedAndAboutTheSizeRealOnesAre() {
        long shaped = clubs.clubs().stream().map(club -> CricketGround.of(clubs.ground(club.id())).boundary())
                .filter(boundary -> !boundary.circular()).count();
        assertTrue(shaped > clubs.clubs().size() / 2, shaped + " shaped");
        for (Club club : clubs.clubs()) {
            double mean = CricketGround.of(clubs.ground(club.id())).boundary().meanM();
            assertTrue(mean >= 55 && mean <= 80, club.name() + " " + mean);
        }
    }
}
