package org.merrihurst.subtletungsten.league.coaches;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.finance.StaffBudget;
import org.merrihurst.subtletungsten.model.league.Coach;
import org.merrihurst.subtletungsten.model.league.CoachContract;
import org.merrihurst.subtletungsten.model.league.CoachRole;
import org.merrihurst.subtletungsten.model.league.Division;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoachMarketTest {

    private static Coach coach(int id, CoachRole role, int age, int skill) {
        return new Coach(id, "Coach " + id, age, role, skill);
    }

    @Test
    void theUsualCoachesCostTheStandardCoachingSpending() {
        for (Division division : CountyPyramid.PYRAMID.divisions()) {
            long usual = 0;
            for (CoachRole role : CoachRole.values()) {
                long wage = CoachMarket.typicalWage(division, role);
                usual += wage;
                assertEquals(wage, CoachMarket.demand(coach(1, role, 40, CoachMarket.typicalSkill(division)), division));
            }
            long standard = StaffBudget.standard(division).coaching();
            assertEquals(standard, usual, standard * 0.03, division.name());
        }
    }

    @Test
    void theBestAreDearer() {
        Coach good = coach(1, CoachRole.HEAD, 40, 90);
        Coach poor = coach(2, CoachRole.HEAD, 40, 20);
        assertTrue(CoachMarket.demand(good, CountyPyramid.ONE) > CoachMarket.typicalWage(CountyPyramid.ONE, CoachRole.HEAD));
        assertTrue(CoachMarket.demand(good, CountyPyramid.FOUR) < CoachMarket.demand(good, CountyPyramid.ONE));
        assertEquals(CoachMarket.LEAST_WAGE, CoachMarket.demand(coach(3, CoachRole.BOWLING, 40, 1),
                CountyPyramid.NATIONAL_NORTH));
        assertTrue(CoachMarket.demand(poor, CountyPyramid.ONE) < CoachMarket.typicalWage(CountyPyramid.ONE, CoachRole.HEAD));
    }

    @Test
    void severanceIsAShareOfWhatsStillOwed() {
        CoachContract contract = new CoachContract(1, 1, 52_000, 2028);
        // Two whole seasons are owed from the first week of the season before last
        assertEquals(104_000 * 50 / 100, CoachMarket.severance(contract, 2027, 1));
        assertEquals(78_000 * 50 / 100, CoachMarket.severance(contract, 2027, 27));
    }

    @Test
    void foundingGivesEveryClubACoachInEachRoleAndFillsThePool() {
        Map<Integer, Division> divisions = Map.of(1, CountyPyramid.ONE, 2, CountyPyramid.FOUR);
        Set<String> taken = new HashSet<>();
        Coaches coaches = CoachMarket.found(divisions, 2026, taken, new Random(1));
        for (int club : divisions.keySet()) {
            for (CoachRole role : CoachRole.values()) {
                Coach coach = coaches.employedBy(club, role).orElseThrow();
                assertEquals(CoachMarket.typicalSkill(divisions.get(club)), coach.skill(), 25);
                CoachContract contract = coaches.contract(club, role).orElseThrow();
                assertEquals(CoachMarket.demand(coach, divisions.get(club)), contract.annualWage());
                assertTrue(contract.expirySeason() >= 2026 && contract.expirySeason() < 2026 + CoachMarket.MOST_SEASONS);
            }
            assertEquals(CoachMarket.POOL_AT_START, coaches.pool(CoachRole.BATTING).size());
        }
        assertEquals(coaches.people().size(), taken.size());
    }

    @Test
    void hiringReplacesTheCoachInTheRole() {
        Coaches coaches = new Coaches(List.of(coach(1, CoachRole.BATTING, 40, 50), coach(2, CoachRole.BATTING, 40, 60),
                coach(3, CoachRole.HEAD, 40, 50)),
                List.of(new CoachContract(1, 7, 40_000, 2027), new CoachContract(3, 7, 60_000, 2027)));
        long wage = CoachMarket.demand(coaches.person(2).orElseThrow(), CountyPyramid.THREE);
        Coaches hired = CoachMarket.hire(coaches, 7, 2, wage, 2, CountyPyramid.THREE, 2026);
        assertEquals(new CoachContract(2, 7, wage, 2027), hired.contract(7, CoachRole.BATTING).orElseThrow());
        assertEquals(3, hired.employedBy(7, CoachRole.HEAD).orElseThrow().id());
        assertEquals(List.of(1), hired.pool(CoachRole.BATTING).stream().map(Coach::id).toList());

        assertThrows(IllegalArgumentException.class, () -> CoachMarket.hire(coaches, 7, 2, wage - 1, 2,
                CountyPyramid.THREE, 2026));
        assertThrows(IllegalArgumentException.class, () -> CoachMarket.hire(coaches, 7, 2, wage, 4,
                CountyPyramid.THREE, 2026));
        assertThrows(IllegalArgumentException.class, () -> CoachMarket.hire(coaches, 7, 2, wage, 0,
                CountyPyramid.THREE, 2026));
        assertThrows(IllegalArgumentException.class, () -> CoachMarket.hire(coaches, 8, 1, 1_000_000, 1,
                CountyPyramid.THREE, 2026));
        assertThrows(IllegalArgumentException.class, () -> CoachMarket.hire(coaches, 8, 99, 1_000_000, 1,
                CountyPyramid.THREE, 2026));
    }

    @Test
    void theComputerHiresNoBetterThanTheUsual() {
        List<Coach> people = new ArrayList<>();
        people.add(coach(1, CoachRole.HEAD, 40, 90));
        people.add(coach(2, CoachRole.HEAD, 40, 48));
        people.add(coach(3, CoachRole.HEAD, 40, 30));
        Coaches coaches = new Coaches(people, List.of());
        CoachMarket.Filled filled = CoachMarket.fill(coaches, Map.of(5, CountyPyramid.THREE), 2027, new HashSet<>(),
                new Random(1));
        assertEquals(2, filled.coaches().employedBy(5, CoachRole.HEAD).orElseThrow().id());
        // The pools of the other roles were empty, so newcomers of the usual skill were found
        Coach batting = filled.coaches().employedBy(5, CoachRole.BATTING).orElseThrow();
        assertEquals(CoachMarket.typicalSkill(CountyPyramid.THREE), batting.skill());
        assertEquals(3, filled.hires().size());
        assertEquals(2029, filled.hires().getFirst().expirySeason());

        // With only the dear to choose from it takes the cheapest
        assertEquals(1, CoachMarket.choose(List.of(coach(1, CoachRole.HEAD, 40, 80), coach(2, CoachRole.HEAD, 40, 95)),
                CountyPyramid.THREE).id());
    }

    @Test
    void aWinterAgesCoachesRenewsSomeAndLetsTheStrayedGo() {
        List<Coach> people = List.of(coach(1, CoachRole.HEAD, 40, 50), coach(2, CoachRole.HEAD, 40, 85),
                coach(3, CoachRole.BATTING, 40, 85), coach(4, CoachRole.BOWLING, 40, 50),
                coach(5, CoachRole.BOWLING, 70, 50));
        Coaches coaches = new Coaches(people, List.of(new CoachContract(1, 1, 1_000, 2026),
                new CoachContract(2, 2, 1_000, 2026), new CoachContract(3, 1, 1_000, 2026),
                new CoachContract(4, 1, 1_000, 2028), new CoachContract(5, 3, 1_000, 2028)));
        Map<Integer, Division> divisions = Map.of(1, CountyPyramid.THREE, 2, CountyPyramid.THREE, 3, CountyPyramid.THREE);
        CoachMarket.Winter winter = CoachMarket.winter(coaches, divisions, Set.of(1), 2026, new HashSet<>(),
                new Random(3));
        Coaches after = winter.coaches();
        assertEquals(41, after.person(1).orElseThrow().age());
        // The user's club keeps even a coach far above the usual; the computer's lets one go
        assertEquals(List.of(1, 3), winter.renewed().stream().map(CoachContract::coachId).toList());
        assertEquals(2029, winter.renewed().getFirst().expirySeason());
        assertEquals(List.of(2), winter.released().stream().map(CoachContract::coachId).toList());
        assertTrue(after.contract(2, CoachRole.HEAD).isEmpty());
        // Those whose contracts run on keep them as they were
        assertEquals(new CoachContract(4, 1, 1_000, 2028), after.contractOf(4).orElseThrow());
        // No one works past the last age
        assertEquals(List.of(5), winter.retired().stream().map(r -> r.coach().id()).toList());
        assertEquals(3, winter.retired().getFirst().clubId().orElseThrow());
        assertEquals(people.size() - 1 + 3 * CoachMarket.NEWCOMERS, after.people().size());
    }

    @Test
    void aClubThatLeftTheLeagueLosesItsCoaches() {
        Coaches coaches = new Coaches(List.of(coach(1, CoachRole.HEAD, 40, 50)),
                List.of(new CoachContract(1, 9, 1_000, 2030)));
        CoachMarket.Winter winter = CoachMarket.winter(coaches, Map.of(), Set.of(), 2026, new HashSet<>(),
                new Random(1));
        assertTrue(winter.coaches().contracts().isEmpty());
    }
}
