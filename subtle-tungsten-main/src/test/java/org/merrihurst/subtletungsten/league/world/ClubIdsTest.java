package org.merrihurst.subtletungsten.league.world;

import org.merrihurst.subtletungsten.model.league.Category;

import org.junit.jupiter.api.Test;

import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ClubIdsTest {

    @Test
    void everySideOfEveryClubGoesBackToItsClubAndCategory() {
        IntStream.concat(IntStream.rangeClosed(ClubIds.FIRST_COUNTY, ClubIds.LAST_TOWN),
                IntStream.range(ClubIds.FIRST_AMATEUR, ClubIds.FIRST_AMATEUR + WorldGenerator.AMATEUR_CLUBS)).forEach(club -> {
            for (Category category : Category.values()) {
                int side = ClubIds.sideOf(club, category);
                assertEquals(club, ClubIds.clubOf(side));
                assertEquals(category, ClubIds.categoryOf(side));
            }
            assertEquals(club, ClubIds.sideOf(club, Category.MEN), "a men's side is its club, as before");
        });
        assertEquals(11_001, ClubIds.sideOf(ClubIds.FIRST_AMATEUR, Category.WOMEN));
    }

    @Test
    void noClubIdReachesTheWomensRange() {
        assertThrows(IllegalArgumentException.class, () -> ClubIds.sideOf(ClubIds.WOMEN, Category.MEN));
        assertThrows(IllegalArgumentException.class, () -> ClubIds.sideOf(-1, Category.WOMEN));
    }
}
