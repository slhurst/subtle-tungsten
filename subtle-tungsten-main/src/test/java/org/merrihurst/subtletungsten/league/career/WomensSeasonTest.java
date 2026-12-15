package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;

import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class WomensSeasonTest {

    @Test
    void aNewCareersWomenHaveTheirSeasonsFixturesInEachFormat() {
        Career career = Worlds.founded();
        Competition women = career.women().competition();
        // Ten sides in each division meet once in each of the three formats
        assertEquals(4 * 45 * CompetitionFormat.values().length, women.fixtures().size());
        for (Fixture fixture : women.fixtures()) {
            assertTrue(fixture.id() >= Women.FIRST_FIXTURE_ID);
            assertEquals(Category.WOMEN, fixture.division().category());
            assertEquals(fixture.division(), women.divisions().get(fixture.homeClubId()));
            assertEquals(fixture.division(), women.divisions().get(fixture.awayClubId()));
            assertEquals(career.season(), fixture.season());
        }
        assertEquals(women.nextFixtureId(), Women.FIRST_FIXTURE_ID + women.fixtures().size());
        assertTrue(women.fixtures().stream().allMatch(f -> f.id() < women.nextFixtureId()));
        assertTrue(career.women().players().allMatch(p -> career.squads().conditions().containsKey(p.id())));
    }

    @Test
    void theWomensLeagueIsPlayedThroughTheSeasonAndItsPlayersHaveTheirRecords() {
        Career career = Worlds.endOfFirstSeason();
        Competition women = career.women().competition();
        assertEquals(women.fixtures().stream().map(Fixture::id).collect(Collectors.toSet()),
                women.results().stream().map(FixtureResult::fixtureId).collect(Collectors.toSet()));
        Set<Integer> played = women.results().stream().flatMap(r -> r.performances().stream())
                .map(p -> p.playerId()).collect(Collectors.toSet());
        assertTrue(played.stream().allMatch(id -> id >= Women.FIRST_PLAYER_ID));
        assertTrue(played.stream().allMatch(id -> career.squads().records().get(id).of(career.season()).stream()
                .allMatch(e -> ClubIds.categoryOf(e.clubId()) == Category.WOMEN)));
        // The men's season is the men's alone
        assertTrue(career.competition().results().stream().flatMap(r -> r.performances().stream())
                .allMatch(p -> p.playerId() < Women.FIRST_PLAYER_ID));
        assertTrue(Tables.all(WomensSeason.view(career), Category.WOMEN).values().stream()
                .allMatch(table -> table.standings().size() == 10 && table.standings().getFirst().points() > 0));
    }

    @Test
    void theWomensSeasonEndsWithPromotionAndRelegationAndTheNextIsMade() {
        Career career = Worlds.afterFirstSeason();
        Competition women = career.women().competition();
        assertEquals(1, women.honours().size());
        Honour honour = women.honours().getFirst();
        assertEquals(career.season() - 1, honour.season());
        assertEquals(Set.copyOf(Division.of(Category.WOMEN)), honour.champions().keySet());
        assertTrue(honour.moves().size() >= 4, "two up and two down at least, if every ground grades");
        Map<Division, Long> sizes = women.divisions().values().stream()
                .collect(Collectors.groupingBy(d -> d, Collectors.counting()));
        assertEquals(10, sizes.get(Division.WOMEN_PREMIER));
        assertEquals(10, sizes.get(Division.WOMEN_CHAMPIONSHIP));
        assertEquals(20, sizes.get(Division.WOMEN_NORTH) + sizes.get(Division.WOMEN_SOUTH));
        assertTrue(women.results().isEmpty());
        assertFalse(women.fixtures().isEmpty());
        assertTrue(women.fixtures().stream().allMatch(f -> f.season() == career.season()));
        assertFalse(women.lastFourDay().isEmpty());
    }
}
