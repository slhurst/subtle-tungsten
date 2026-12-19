package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CricketCompetitions;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.versus.CupRound;
import org.merrihurst.subtletungsten.league.competition.SeasonCalendar;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.versus.SharedGrounds;
import org.merrihurst.subtletungsten.league.cricket.history.WomensPreHistory;
import org.merrihurst.subtletungsten.league.squad.SeasonDays;
import org.merrihurst.subtletungsten.league.versus.Sides;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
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
        assertEquals(4 * 45 * CricketFormats.ALL.size(), women.fixtures().size());
        for (Fixture fixture : women.fixtures()) {
            assertTrue(fixture.id() >= Women.FIRST_FIXTURE_ID);
            assertEquals(Category.WOMEN, fixture.division().category());
            assertEquals(fixture.division(), women.divisions().get(Sides.home(fixture)));
            assertEquals(fixture.division(), women.divisions().get(Sides.away(fixture)));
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
    void theWomensCupIsPlayedFromTheAmateursToAFinalAtHeadquarters() {
        Career career = Worlds.endOfFirstSeason();
        Competition women = career.women().competition();
        CupState cup = women.cup();
        assertTrue(cup.over(CupRound.values().length));
        assertNotEquals(0, cup.winner());
        List<Fixture> ties = women.fixtures().stream().filter(Fixture::isCup).toList();
        assertTrue(ties.stream().allMatch(t -> CricketFormats.ONE_DAY.equals(t.format())));
        Fixture last = ties.stream().filter(t -> t.cupRound() == CupRound.FINAL.number()).findFirst().orElseThrow();
        assertTrue(last.neutralVenue());
        assertTrue(ties.stream().anyMatch(t -> t.cupRound() == 1 && ClubIds.clubOf(Sides.home(t)) >= ClubIds.FIRST_AMATEUR),
                "amateur women's sides start it");
        women.divisions().forEach((side, division) -> assertTrue(
                cup.reached().getOrDefault(side, 0) >= CricketCompetitions.joining(division).number(), side + " entered"));
        assertEquals(32, ties.stream().filter(t -> t.cupRound() == CupRound.THIRD.number()).count() * 2);
        assertEquals(cup.winner(), Worlds.afterFirstSeason().women().competition().honours().getLast().cupWinner());
    }

    @Test
    void eachRoundOfTheWomensCupLeavesTheMensNumbersFromTheThird() {
        assertEquals(24, CricketCompetitions.survivors(CupRound.FIRST_QUALIFYING, 48));
        assertEquals(12, CricketCompetitions.survivors(CupRound.SECOND_QUALIFYING, 24));
        assertEquals(20, CricketCompetitions.survivors(CupRound.FIRST, 32));
        assertEquals(22, CricketCompetitions.survivors(CupRound.SECOND, 30));
        assertEquals(16, CricketCompetitions.survivors(CupRound.THIRD, 32));
        assertEquals(1, CricketCompetitions.survivors(CupRound.FINAL, 2));
        // Never more ties than half the entrants
        assertEquals(22, CricketCompetitions.survivors(CupRound.FIRST, 44));
    }

    @Test
    void theWomensSeasonEndsWithPromotionAndRelegationAndTheNextIsMade() {
        Career career = Worlds.afterFirstSeason();
        Competition women = career.women().competition();
        // The Women's League's past, and the career's first season after it
        assertEquals(career.season() - WomensPreHistory.FIRST_SEASON, women.honours().size());
        Honour honour = women.honours().getLast();
        assertEquals(career.season() - 1, honour.season());
        assertEquals(Set.copyOf(CountyPyramid.PYRAMID.of(Category.WOMEN)), honour.champions().keySet());
        assertTrue(honour.moves().size() >= 4, "two up and two down at least, if every ground grades");
        Map<Division, Long> sizes = women.divisions().values().stream()
                .collect(Collectors.groupingBy(d -> d, Collectors.counting()));
        assertEquals(10, sizes.get(CountyPyramid.WOMEN_PREMIER));
        assertEquals(10, sizes.get(CountyPyramid.WOMEN_CHAMPIONSHIP));
        assertEquals(20, sizes.get(CountyPyramid.WOMEN_NORTH) + sizes.get(CountyPyramid.WOMEN_SOUTH));
        assertTrue(women.results().isEmpty());
        assertFalse(women.fixtures().isEmpty());
        assertTrue(women.fixtures().stream().allMatch(f -> f.season() == career.season()));
        assertFalse(women.lastFourDay().isEmpty());
    }

    @Test
    void aWomensSideIsAtHomeWithItsMenOnlyForADoubleHeaderOrWhenBothGroundsAreTaken() {
        Career career = Worlds.founded();
        Map<Integer, Set<Integer>> mens = new HashMap<>();
        Map<Integer, Set<Integer>> evenings = new HashMap<>();
        career.competition().fixtures().forEach(f -> {
            mens.computeIfAbsent(Sides.home(f), _ -> new HashSet<>()).addAll(SeasonCalendar.days(f));
            if (SharedGrounds.doubleHeader(f)) {
                evenings.computeIfAbsent(Sides.home(f), _ -> new HashSet<>()).add(SeasonDays.start(f));
            }
        });
        int doubleHeaders = 0;
        for (Fixture f : career.women().competition().fixtures()) {
            int home = ClubIds.clubOf(Sides.home(f));
            if (SharedGrounds.doubleHeader(f) && evenings.getOrDefault(home, Set.of()).contains(SeasonDays.start(f))) {
                doubleHeaders++;
            } else if (SeasonCalendar.days(f).stream().anyMatch(mens.getOrDefault(home, Set.of())::contains)) {
                Set<Integer> away = mens.getOrDefault(ClubIds.clubOf(Sides.away(f)), Set.of());
                assertTrue(SeasonCalendar.days(f).stream().anyMatch(away::contains), f + " could have moved");
            }
        }
        assertTrue(doubleHeaders > 0);
    }

    @Test
    void noTwoWomensFixturesShareAGroundOnADay() {
        Set<List<Integer>> used = new HashSet<>();
        Worlds.founded().women().competition().fixtures().forEach(f -> SeasonCalendar.days(f).forEach(day ->
                assertTrue(used.add(List.of(ClubIds.clubOf(Sides.home(f)), day)), f + " shares its ground")));
    }
}
