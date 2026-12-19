package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketAthletes;
import org.merrihurst.subtletungsten.league.cricket.history.PreHistory;
import org.merrihurst.subtletungsten.league.cricket.history.PreHistoryBeginnings;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.league.world.ClubRoster;
import org.merrihurst.subtletungsten.league.world.PlayerGenerator;
import org.merrihurst.subtletungsten.league.world.WorldGenerator;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class WomensSidesTest {

    private static final WorldGenerator WORLDS = new WorldGenerator(new PlayerGenerator(CricketAthletes.INSTANCE));
    private static final Beginnings BEGINNINGS = new PreHistoryBeginnings(
            new PreHistory(new PlayerGenerator(CricketAthletes.INSTANCE)), Worlds.CLUBS);

    @Test
    void aNewCareerHasEveryWomensSideWithItsSquad() {
        Women women = Worlds.founded().women();
        assertTrue(women.founded());
        assertEquals(Map.of(CountyPyramid.WOMEN_PREMIER, 10L, CountyPyramid.WOMEN_CHAMPIONSHIP, 10L, CountyPyramid.WOMEN_NORTH, 10L,
                CountyPyramid.WOMEN_SOUTH, 10L), women.divisions().values().stream()
                .collect(Collectors.groupingBy(d -> d, Collectors.counting())));
        // Eight of the static data's sides, and the cup's amateurs
        assertEquals(8, women.outside().stream().filter(r -> ClubIds.clubOf(r.clubId()) < ClubIds.FIRST_AMATEUR)
                .count());
        assertEquals(WomensSides.CUP_AMATEURS, women.outside().stream()
                .filter(r -> ClubIds.clubOf(r.clubId()) >= ClubIds.FIRST_AMATEUR).count());
        assertTrue(women.outside().stream().allMatch(r -> ClubIds.categoryOf(r.clubId()) == Category.WOMEN));
        for (int side : women.divisions().keySet()) {
            assertEquals(Category.WOMEN, ClubIds.categoryOf(side));
            long signed = women.market().contracts().stream().filter(c -> c.clubId() == side).count();
            assertTrue(signed >= 18, side + " has " + signed);
        }
        for (ClubRoster roster : women.outside()) {
            assertFalse(women.divisions().containsKey(roster.clubId()));
            assertTrue(roster.players().size() >= 18);
        }
        Set<Integer> contracted = women.market().contracts().stream().map(Contract::playerId)
                .collect(Collectors.toSet());
        assertTrue(women.market().players().stream().anyMatch(p -> !contracted.contains(p.id())),
                "some start out of contract");
        assertTrue(women.players().allMatch(p -> p.category() == Category.WOMEN
                && p.id() >= Women.FIRST_PLAYER_ID));
        assertTrue(Worlds.founded().market().players().stream().allMatch(p -> p.category() == Category.MEN
                && p.id() < Women.FIRST_PLAYER_ID));
        assertTrue(PlayerIds.nextMan(Worlds.founded()) < Women.FIRST_PLAYER_ID, "the men's ids go on as before");
    }

    @Test
    void theWomenAreNamedApartFromTheMenAndBowlAtTheirOwnPace() {
        Career career = Worlds.founded();
        Set<String> men = career.market().players().stream().map(p -> p.name()).collect(Collectors.toSet());
        assertTrue(career.women().players().noneMatch(p -> men.contains(p.name())));
        assertEquals(career.women().players().count(),
                career.women().players().map(p -> p.name()).distinct().count());
        for (BowlingStyle style : BowlingStyle.values()) {
            double speed = career.women().players().map(Cricketer::player)
                    .filter(p -> p.bowlingAttributes().style() == style)
                    .mapToInt(p -> p.bowlingAttributes().speedInMph()).average().orElseThrow();
            assertEquals(style.typicalSpeedInMph(Category.WOMEN), speed, 4, style.name());
        }
    }

    @Test
    void foundingIsTheSameEachTimeAndOnlyOnce() {
        Career career = Worlds.founded();
        assertSame(career, WomensSides.found(career, Worlds.CLUBS, WORLDS, BEGINNINGS));
        assertSame(career, WomensSides.amateurs(career, WORLDS));
        Women once = WomensSides.amateurs(WomensSides.found(career.withWomen(Women.NONE), Worlds.CLUBS, WORLDS, BEGINNINGS),
                WORLDS).women();
        Women again = WomensSides.amateurs(WomensSides.found(career.withWomen(Women.NONE), Worlds.CLUBS, WORLDS, BEGINNINGS),
                WORLDS).women();
        assertEquals(once, again);
        assertEquals(career.women().divisions(), again.divisions());
        assertEquals(career.women().outside(), again.outside());
        // The founded career's sides have done their pre-season business since, so its market is theirs, moved on
        assertEquals(career.women().market().season(), again.market().season());
    }

    @Test
    void aCareerWithoutWomenGetsThemAsItsNextSeasonBeginsAndTheMensLeagueIsTheSame() {
        Career held = Worlds.endOfFirstSeason();
        Career rolled = Worlds.QUICK.advance(held.withWomen(Women.NONE), _ -> Optional.empty()).career();
        assertEquals(held.season() + 1, rolled.season());
        assertTrue(rolled.women().founded());
        Career withWomen = Worlds.QUICK.advance(held, _ -> Optional.empty()).career();
        // The clubs' money, and so the men's market and who goes into administration over the winter, isn't: their
        // women's sides' prizes and winter wages are posted
        assertEquals(withWomen.competition().divisions(), rolled.competition().divisions());
        assertEquals(withWomen.competition().honours(), rolled.competition().honours());
        assertEquals(withWomen.competition().fixtures(), rolled.competition().fixtures());
        assertEquals(withWomen.competition().cup(), rolled.competition().cup());
    }

    @Test
    void theWomensSidesStartWhereTheirHistoryLeavesThemWithItsHonours() {
        Career career = Worlds.founded();
        assertEquals(BEGINNINGS.women(career.seed(), career.season()).startingDivisions(),
                career.women().competition().divisions());
        List<Honour> honours = career.women().competition().honours();
        assertEquals(org.merrihurst.subtletungsten.league.cricket.history.WomensPreHistory.FIRST_SEASON,
                honours.getFirst().season());
        assertEquals(career.season() - 1, honours.getLast().season());
        // A side's titles are counted from the honours, as the women's history keeps no totals
        Map<Integer, Integer> titles = Titles.leagueTitles(WomensSeason.view(career));
        assertEquals(honours.stream().mapToLong(h -> h.champions().size()).sum(),
                titles.entrySet().stream().filter(e -> ClubIds.categoryOf(e.getKey()) == Category.WOMEN)
                        .mapToLong(Map.Entry::getValue).sum());
    }
}
