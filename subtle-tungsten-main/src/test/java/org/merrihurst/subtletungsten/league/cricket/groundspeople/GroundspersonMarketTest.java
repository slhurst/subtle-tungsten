package org.merrihurst.subtletungsten.league.cricket.groundspeople;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.finance.Ledger;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Groundsperson;
import org.merrihurst.subtletungsten.model.league.GroundspersonContract;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.SplittableRandom;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GroundspersonMarketTest {

    private static final int SEASON = 1990;

    private static Groundsperson person(int id, int age, int skill, PitchType specialism) {
        return new Groundsperson(id, "Groundsperson " + id, age, skill, Optional.ofNullable(specialism),
                Groundsperson.PitchRecord.NONE);
    }

    private static Map<Integer, Division> divisions() {
        Map<Integer, Division> divisions = new HashMap<>();
        IntStream.rangeClosed(1, 10).forEach(club -> divisions.put(club, CountyPyramid.ONE));
        IntStream.rangeClosed(11, 20).forEach(club -> divisions.put(club, CountyPyramid.NATIONAL_NORTH));
        return divisions;
    }

    private static Groundstaff founded() {
        Map<Integer, PitchType> leanings = new HashMap<>();
        divisions().keySet().forEach(club -> leanings.put(club, PitchType.DUSTBOWL));
        return GroundspersonMarket.found(divisions(), leanings, SEASON, new HashSet<>(), new SplittableRandom(7));
    }

    @Test
    void everyClubStartsWithAGroundspersonAndThePoolIsFilled() {
        Groundstaff staff = founded();
        divisions().keySet().forEach(club -> assertTrue(staff.employedBy(club).isPresent(), "club " + club));
        assertEquals(GroundspersonMarket.POOL_AT_START, staff.pool().size());
        assertEquals(staff.people().size(), staff.people().stream().map(Groundsperson::name).distinct().count());
        staff.contracts().forEach(c -> assertTrue(c.expirySeason() >= SEASON
                && c.expirySeason() < SEASON + GroundspersonMarket.MOST_SEASONS, c::toString));
    }

    @Test
    void aClubsFirstGroundspersonSuitsItsLevelAndOftenItsGround() {
        Groundstaff staff = founded();
        double top = IntStream.rangeClosed(1, 10).map(c -> staff.employedBy(c).orElseThrow().skill()).average()
                .orElseThrow();
        double bottom = IntStream.rangeClosed(11, 20).map(c -> staff.employedBy(c).orElseThrow().skill()).average()
                .orElseThrow();
        assertTrue(top > bottom + 20, top + " against " + bottom);
        long specialists = IntStream.rangeClosed(1, 20).filter(c -> staff.employedBy(c).orElseThrow().specialism()
                .equals(Optional.of(PitchType.DUSTBOWL))).count();
        assertTrue(specialists >= 8, specialists + " dustbowl specialists");
        // Each is paid what they're worth at their club's level
        staff.contracts().forEach(c -> assertEquals(GroundspersonMarket.demand(
                staff.person(c.groundspersonId()).orElseThrow(), divisions().get(c.clubId())), c.annualWage()));
    }

    @Test
    void theBetterTheGroundspersonAndTheHigherTheClubTheMoreTheyWant() {
        Groundsperson usual = person(1, 40, GroundspersonMarket.typicalSkill(CountyPyramid.TWO), null);
        Groundsperson better = person(2, 40, GroundspersonMarket.typicalSkill(CountyPyramid.TWO) + 15, null);
        assertEquals(GroundspersonMarket.typicalWage(CountyPyramid.TWO), GroundspersonMarket.demand(usual, CountyPyramid.TWO));
        assertTrue(GroundspersonMarket.demand(better, CountyPyramid.TWO) > GroundspersonMarket.demand(usual, CountyPyramid.TWO));
        assertTrue(GroundspersonMarket.demand(usual, CountyPyramid.ONE) > GroundspersonMarket.demand(usual, CountyPyramid.TWO));
        assertEquals(GroundspersonMarket.LEAST_WAGE, GroundspersonMarket.demand(person(3, 40, 1, null),
                CountyPyramid.NATIONAL_SOUTH));
    }

    @Test
    void severanceIsHalfTheWagesStillToCome() {
        GroundspersonContract contract = new GroundspersonContract(1, 1, 52_000, SEASON + 1);
        assertEquals(52_000, GroundspersonMarket.severance(contract, SEASON, 0));
        assertEquals((52_000 - 52_000 * 26 / Ledger.WEEKS + 52_000) / 2,
                GroundspersonMarket.severance(contract, SEASON, 27));
        assertEquals(26_000 / 2, GroundspersonMarket.severance(new GroundspersonContract(1, 1, 52_000, SEASON),
                SEASON, 27));
    }

    @Test
    void hiringLetsTheOldGroundspersonGoToThePool() {
        Groundstaff staff = founded();
        int old = staff.contract(1).orElseThrow().groundspersonId();
        Groundsperson free = staff.pool().getFirst();
        long demand = GroundspersonMarket.demand(free, CountyPyramid.ONE);

        Groundstaff hired = GroundspersonMarket.hire(staff, 1, free.id(), demand, 2, CountyPyramid.ONE, SEASON);

        assertEquals(new GroundspersonContract(free.id(), 1, demand, SEASON + 1), hired.contract(1).orElseThrow());
        assertTrue(hired.pool().stream().anyMatch(p -> p.id() == old));
        assertFalse(hired.pool().contains(free));
    }

    @Test
    void aGroundspersonTurnsDownLessThanTheirSkillEarns() {
        Groundstaff staff = founded();
        Groundsperson free = staff.pool().getFirst();
        long demand = GroundspersonMarket.demand(free, CountyPyramid.ONE);
        IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                () -> GroundspersonMarket.hire(staff, 1, free.id(), demand - 1, 2, CountyPyramid.ONE, SEASON));
        assertTrue(refusal.getMessage().contains("won't work for less than"), refusal.getMessage());
    }

    @Test
    void onlyAFreeGroundspersonCanBeHiredForOneToThreeSeasons() {
        Groundstaff staff = founded();
        int employed = staff.contract(2).orElseThrow().groundspersonId();
        Groundsperson free = staff.pool().getFirst();
        assertThrows(IllegalArgumentException.class,
                () -> GroundspersonMarket.hire(staff, 1, employed, 1_000_000, 2, CountyPyramid.ONE, SEASON));
        assertThrows(IllegalArgumentException.class,
                () -> GroundspersonMarket.hire(staff, 1, 9_999, 1_000_000, 2, CountyPyramid.ONE, SEASON));
        assertThrows(IllegalArgumentException.class,
                () -> GroundspersonMarket.hire(staff, 1, free.id(), 1_000_000, 0, CountyPyramid.ONE, SEASON));
        assertThrows(IllegalArgumentException.class, () -> GroundspersonMarket.hire(staff, 1, free.id(), 1_000_000,
                GroundspersonMarket.MOST_SEASONS + 1, CountyPyramid.ONE, SEASON));
    }

    @Test
    void theComputerTakesTheBestItCanAffordAndValuesTheSpecialismItWants() {
        Groundsperson star = person(1, 40, 100, null);
        Groundsperson good = person(2, 40, 72, null);
        Groundsperson specialist = person(3, 40, 63, PitchType.GREEN_SEAMER);
        List<Groundsperson> pool = List.of(star, good, specialist);
        assertEquals(good, GroundspersonMarket.choose(pool, CountyPyramid.ONE, null, 1_000_000));
        assertEquals(specialist, GroundspersonMarket.choose(pool, CountyPyramid.ONE, PitchType.GREEN_SEAMER, 1_000_000));
        // In the red, it pays no more than what's usual
        assertEquals(specialist, GroundspersonMarket.choose(pool, CountyPyramid.ONE, null, -1));
        // And when it can afford no one, the cheapest
        assertEquals(person(4, 40, 90, null), GroundspersonMarket.choose(
                List.of(person(5, 40, 99, null), person(4, 40, 90, null)), CountyPyramid.ONE, null, -1));
    }

    @Test
    void theComputerFillsEveryVacancyTheHighestClubsFirst() {
        Groundstaff staff = new Groundstaff(List.of(person(1, 40, 75, null), person(2, 40, 30, null)), List.of());
        Map<Integer, Division> divisions = Map.of(5, CountyPyramid.NATIONAL_NORTH, 9, CountyPyramid.ONE, 7, CountyPyramid.TWO);

        GroundspersonMarket.Filled filled = GroundspersonMarket.fill(staff, divisions, Map.of(), Map.of(9, 1L),
                SEASON + 1, new HashSet<>(), new SplittableRandom(1));

        assertEquals(List.of(9, 7, 5), filled.hires().stream().map(GroundspersonContract::clubId).toList());
        assertEquals(1, filled.staff().contract(9).orElseThrow().groundspersonId());
        assertEquals(2, filled.staff().contract(7).orElseThrow().groundspersonId());
        // The pool ran dry, so someone was found for the last
        assertEquals(3, filled.staff().contract(5).orElseThrow().groundspersonId());
        filled.hires().forEach(c -> assertEquals(SEASON + GroundspersonMarket.MOST_SEASONS, c.expirySeason()));
        assertTrue(GroundspersonMarket.fill(filled.staff(), divisions, Map.of(), Map.of(), SEASON + 1,
                new HashSet<>(), new SplittableRandom(1)).hires().isEmpty());
    }

    @Test
    void skillRisesUntilFiftyAndThenFalls() {
        Groundsperson young = person(1, 30, 50, null);
        Groundsperson old = person(2, 55, 50, null);
        Groundstaff staff = new Groundstaff(List.of(young, old), List.of());
        int youngSkill = young.skill();
        int oldSkill = old.skill();
        SplittableRandom random = new SplittableRandom(3);
        for (int winter = 0; winter < 4; winter++) {
            staff = GroundspersonMarket.winter(staff, Map.of(), SEASON + winter, new HashSet<>(), random).staff();
        }
        Groundstaff after = staff;
        assertTrue(after.person(1).orElseThrow().skill() > youngSkill);
        assertEquals(34, after.person(1).orElseThrow().age());
        after.person(2).ifPresent(p -> assertTrue(p.skill() < oldSkill));
    }

    @Test
    void groundspeopleRetireInTheirSixtiesAndNewcomersJoinThePool() {
        List<Groundsperson> people = IntStream.rangeClosed(1, 50).mapToObj(id -> person(id, 60, 50, null)).toList();
        GroundspersonMarket.Winter winter = GroundspersonMarket.winter(new Groundstaff(people, List.of()), Map.of(),
                SEASON, new HashSet<>(), new SplittableRandom(5));
        assertFalse(winter.retired().isEmpty());
        assertTrue(winter.retired().size() < 50);
        assertEquals(50 - winter.retired().size() + GroundspersonMarket.NEWCOMERS, winter.staff().people().size());
        winter.retired().forEach(r -> assertTrue(r.clubId().isEmpty()));

        Groundstaff last = new Groundstaff(List.of(person(1, GroundspersonMarket.LAST_AGE, 50, null)), List.of());
        assertTrue(GroundspersonMarket.winter(last, Map.of(), SEASON, new HashSet<>(), new SplittableRandom(5))
                .staff().person(1).isEmpty());
    }

    @Test
    void anEndedContractIsRenewedAtWhatTheGroundspersonIsNowWorth() {
        Groundsperson person = person(1, 40, 60, null);
        Groundsperson other = person(2, 40, 60, null);
        Groundstaff staff = new Groundstaff(List.of(person, other), List.of(
                new GroundspersonContract(1, 7, 1_000, SEASON), new GroundspersonContract(2, 8, 1_000, SEASON + 1)));

        GroundspersonMarket.Winter winter = GroundspersonMarket.winter(staff, Map.of(7, CountyPyramid.ONE, 8,
                CountyPyramid.ONE), SEASON, new HashSet<>(), new SplittableRandom(5));

        GroundspersonContract renewed = winter.staff().contract(7).orElseThrow();
        assertEquals(List.of(renewed), winter.renewed());
        assertEquals(SEASON + GroundspersonMarket.MOST_SEASONS, renewed.expirySeason());
        assertEquals(GroundspersonMarket.demand(winter.staff().person(1).orElseThrow(), CountyPyramid.ONE),
                renewed.annualWage());
        assertNotEquals(1_000, renewed.annualWage());
        assertEquals(new GroundspersonContract(2, 8, 1_000, SEASON + 1), winter.staff().contract(8).orElseThrow());
    }

    @Test
    void aRetiringGroundspersonLeavesTheirClubToFill() {
        Groundstaff staff = new Groundstaff(List.of(person(1, GroundspersonMarket.LAST_AGE, 60, null)),
                List.of(new GroundspersonContract(1, 7, 1_000, SEASON + 2)));
        GroundspersonMarket.Winter winter = GroundspersonMarket.winter(staff, Map.of(7, CountyPyramid.ONE), SEASON,
                new HashSet<>(), new SplittableRandom(5));
        assertEquals(List.of(OptionalInt.of(7)), winter.retired().stream().map(GroundspersonMarket.Retirement::clubId).toList());
        assertTrue(winter.staff().contract(7).isEmpty());
    }
}
