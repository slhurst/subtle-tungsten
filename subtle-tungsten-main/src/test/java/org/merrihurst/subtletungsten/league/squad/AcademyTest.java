package org.merrihurst.subtletungsten.league.squad;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.List;
import java.util.Random;
import java.util.Map;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.*;

class AcademyTest {

    private static LeaguePlayer aged(LeaguePlayer player, int age, int potential) {
        return new LeaguePlayer(player.id(), player.athlete(), age, player.nationality(), player.overseas(), potential);
    }

    @Test
    void aClubWithoutAnEntryHasNeverHadAnAcademy() {
        Academy academy = Academy.NONE.with(3, List.of());
        assertTrue(academy.founded(3));
        assertFalse(academy.founded(4));
        assertEquals(List.of(), academy.of(4));
    }

    @Test
    void aYoungsterIsFoundAndTakenOutWhereverHeIs() {
        LeaguePlayer first = SquadFixtures.batter(1, 40);
        LeaguePlayer second = SquadFixtures.keeper(2, 35);
        Academy academy = new Academy(Map.of(3, List.of(first), 4, List.of(second)));
        assertEquals(OptionalInt.of(4), academy.clubOf(2));
        assertEquals(OptionalInt.empty(), academy.clubOf(9));
        assertEquals(second, academy.player(2).orElseThrow());
        assertEquals(2, academy.players().count());
        Academy without = academy.without(2);
        assertTrue(without.founded(4));
        assertEquals(List.of(), without.of(4));
        assertEquals(List.of(first), without.of(3));
    }

    @Test
    void aYearInAnAcademyIsWorthMoreCricketTheMoreItIsBacked() {
        assertEquals(0, Academy.cricket(0, 24));
        assertEquals(12, Academy.cricket(1, 24));
        assertEquals(24, Academy.cricket(2, 24));
        assertEquals(24, Academy.cricket(5, 24));
    }

    @Test
    void aComputerClubKeepsOnThoseWhoMayGrowIntoItsSide() {
        LeaguePlayer player = SquadFixtures.batter(1, 40);
        assertTrue(Academy.worthKeeping(aged(player, 20, 70), 75));
        assertFalse(Academy.worthKeeping(aged(player, 20, 69), 75));
    }

    @Test
    void youngstersLeaveTheAcademyAtTwenty() {
        LeaguePlayer player = SquadFixtures.batter(1, 40);
        assertFalse(Academy.leaving(aged(player, 19, 60)));
        assertTrue(Academy.leaving(aged(player, 20, 60)));
    }

    @Test
    void aPromotedYoungsterIsRememberedAsTheClubsOwnWhileHePlays() {
        LeaguePlayer player = SquadFixtures.batter(1, 40);
        Academy academy = new Academy(Map.of(3, List.of(player))).promoted(1, 3);
        assertEquals(List.of(), academy.of(3));
        assertTrue(academy.homeGrown(1, 3));
        assertFalse(academy.homeGrown(1, 4));
        assertFalse(academy.homeGrown(2, 3));
        assertFalse(academy.keepingGraduates(_ -> false).homeGrown(1, 3));
        assertTrue(academy.keepingGraduates(id -> id == 1).homeGrown(1, 3));
    }

    @Test
    void richClubsWithBigCatchmentsBringThroughMoreAndBetter() {
        YoungPlayerGenerator generator = (prospect, _) -> {
            assertTrue(prospect.ability() <= prospect.potential());
            assertTrue(prospect.age() >= 16 && prospect.age() <= 17);
            return SquadFixtures.batter(100, prospect.ability());
        };
        Random random = new Random(1);
        assertEquals(2, YouthIntake.intake(1, 0, 200_000, 0, generator, random).size());
        assertEquals(5, YouthIntake.intake(1, 200_000, 2_000_000, 0, generator, random).size());
        assertEquals(1, YouthIntake.intake(1, 0, 200_000, Academy.MOST - 1, generator, random).size());
        assertEquals(0, YouthIntake.intake(1, 200_000, 2_000_000, Academy.MOST, generator, random).size());
        assertTrue(YouthIntake.potential(200_000, 2_000_000) > YouthIntake.potential(0, 200_000) + 10);
    }

    @Test
    void aNewAcademyHasYoungstersOfEveryAgeTheOlderFurtherOn() {
        java.util.Map<Integer, java.util.List<Integer>> byAge = new java.util.TreeMap<>();
        YoungPlayerGenerator generator = (prospect, _) -> {
            byAge.computeIfAbsent(prospect.age(), _ -> new java.util.ArrayList<>()).add(prospect.ability());
            return SquadFixtures.batter(100, prospect.ability());
        };
        Random random = new Random(2);
        for (int club = 0; club < 50; club++) {
            assertEquals(10, YouthIntake.founding(club, 200_000, 2_000_000, generator, random).size());
            assertEquals(4, YouthIntake.founding(club, 0, 200_000, generator, random).size());
        }
        assertEquals(java.util.List.of(16, 17, 18, 19), java.util.List.copyOf(byAge.keySet()));
        double youngest = byAge.get(16).stream().mapToInt(Integer::intValue).average().orElseThrow();
        double oldest = byAge.get(19).stream().mapToInt(Integer::intValue).average().orElseThrow();
        assertTrue(oldest > youngest + 8, youngest + " at 16 against " + oldest + " at 19");
    }
}
