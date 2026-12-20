package org.merrihurst.career.finance;

import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.model.ground.CricketGround;
import org.merrihurst.career.model.Ground;
import org.merrihurst.career.model.Stand;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StadiumTest {

    private static final Ground GROUND = new Ground(1, "Meadow", List.of(new Stand("North", 1_000),
            new Stand("South", 2_000)), false, 1, 0, new CricketGround(PitchType.BALANCED, 70));

    private static Stadium finish(Stadium stadium) {
        while (!stadium.works().isEmpty()) {
            stadium = stadium.weekPasses();
        }
        return stadium;
    }

    @Test
    void standBeingExtendedIsClosedUntilItIsDone() {
        Stadium building = Stadium.of(GROUND).start(BuildingProject.extendStand("North", 500));
        assertEquals(2_000, building.openCapacity());
        for (int week = 1; week < 10; week++) {
            building = building.weekPasses();
        }
        assertEquals(1, building.works().size());
        Stadium built = building.weekPasses();
        assertEquals(3_500, built.openCapacity());
        assertEquals(3_500, built.ground().capacity());
    }

    @Test
    void manyWeeksPassAtOnceAsOneAtATime() {
        Stadium stadium = Stadium.of(GROUND).start(BuildingProject.hospitality(2))
                .start(BuildingProject.floodlights());
        Stadium weekly = stadium;
        for (int week = 0; week < 8; week++) {
            weekly = weekly.weekPasses();
        }
        assertEquals(weekly, stadium.weeksPass(8));
        assertEquals(List.of(new BuildingWork(BuildingProject.floodlights(), 4)), weekly.works());
        assertEquals(finish(stadium), stadium.weeksPass(100));
    }

    @Test
    void everythingCanBeBuilt() {
        Stadium stadium = Stadium.of(GROUND)
                .start(BuildingProject.newStand("East", 800))
                .start(BuildingProject.floodlights())
                .start(BuildingProject.hospitality(4))
                .start(BuildingProject.facilities());
        assertEquals(3_000, stadium.openCapacity());
        Ground built = finish(stadium).ground();
        assertEquals(3_800, built.capacity());
        assertTrue(built.floodlights());
        assertEquals(4, built.hospitalityBoxes());
        assertEquals(2, built.facilities());
    }

    @Test
    void nonsenseAndDoubleWorkAreRefused() {
        Stadium stadium = Stadium.of(GROUND).start(BuildingProject.extendStand("North", 500))
                .start(BuildingProject.floodlights());
        assertFalse(stadium.canStart(BuildingProject.extendStand("North", 100)));
        assertFalse(stadium.canStart(BuildingProject.floodlights()));
        assertFalse(stadium.canStart(BuildingProject.extendStand("West", 100)));
        assertFalse(stadium.canStart(BuildingProject.newStand("South", 100)));
        assertThrows(IllegalArgumentException.class, () -> stadium.start(BuildingProject.floodlights()));
        Ground best = new Ground(1, "Lights", List.of(), true, 5, 0, new CricketGround(PitchType.BALANCED, 70));
        assertFalse(Stadium.of(best).canStart(BuildingProject.floodlights()));
        assertThrows(IllegalArgumentException.class, () -> BuildingProject.newStand(null, 5));
        assertThrows(IllegalArgumentException.class, () -> BuildingProject.hospitality(0));
    }

    @Test
    void aPavilionCanBeRaisedBeyondTheGradedBestAtTwiceTheLastCost() {
        Ground best = new Ground(1, "Lights", List.of(), true, BuildingProject.BEST_FACILITIES, 0,
                new CricketGround(PitchType.BALANCED, 70));
        assertTrue(Stadium.of(best).canStart(BuildingProject.facilities()));
        int top = BuildingProject.BEST_FACILITIES;
        assertEquals(2 * BuildingProject.facilities().cost(top - 1), BuildingProject.facilities().cost(top));
        assertEquals(2 * BuildingProject.facilities().cost(top), BuildingProject.facilities().cost(top + 1));
        assertTrue(BuildingProject.facilities().cost(1_000) > 0, "a standard nobody reaches doesn't overflow");
    }

    @Test
    void aStandardBeyondTheGradedBestCostsAShareOfWhatItCostToKeepUp() {
        int top = BuildingProject.BEST_FACILITIES;
        assertEquals(0, BuildingProject.upkeepBeyondBest(top));
        long built = BuildingProject.facilities().cost(top) + BuildingProject.facilities().cost(top + 1);
        assertEquals(Math.round(built * BuildingProject.UPKEEP_BEYOND_BEST), BuildingProject.upkeepBeyondBest(top + 2),
                1);
        Ground graded = new Ground(1, "Lights", List.of(), true, top, 0, new CricketGround(PitchType.BALANCED, 70));
        Ground beyond = new Ground(1, "Lights", List.of(), true, top + 1, 0, new CricketGround(PitchType.BALANCED, 70));
        assertTrue(FinanceEngine.upkeep(beyond) - FinanceEngine.upkeep(graded) > BuildingProject.upkeepBeyondBest(top + 1));
    }

    @Test
    void costsAndTimesGrowWithSize() {
        assertTrue(BuildingProject.newStand("A", 2_000).cost(1) > BuildingProject.newStand("A", 1_000).cost(1));
        assertTrue(BuildingProject.newStand("A", 2_000).weeks(1) > BuildingProject.newStand("A", 1_000).weeks(1));
        assertTrue(BuildingProject.facilities().cost(4) > BuildingProject.facilities().cost(1));
        assertTrue(BuildingProject.facilities().weeks(4) > BuildingProject.facilities().weeks(1));
        assertTrue(BuildingProject.floodlights().cost(1) > BuildingProject.hospitality(1).cost(1));
        assertTrue(BuildingProject.floodlights().weeks(1) > BuildingProject.hospitality(1).weeks(1));
    }

    @Test
    void computerClubsChargeMoreOnlyWhenTheirFollowingOutgrowsTheirGround() {
        Support club = new Support(1_000_000, Popularity.ORDINARY, CountyPyramid.TWO);
        TicketPrices usual = TicketPrices.usual(CountyPyramid.TWO, CricketFormats.ALL);
        TicketPrices roomy = ComputerClubPolicy.ticketPrices(club, 100_000, CricketFormats.ALL);
        TicketPrices small = ComputerClubPolicy.ticketPrices(club, 4_000, CricketFormats.ALL);
        // With seats to spare, a club charges a little under the going price for the crowd's spending inside
        assertTrue(roomy.price(CricketFormats.T20) <= usual.price(CricketFormats.T20) && roomy.price(CricketFormats.T20) >= usual.price(CricketFormats.T20) * ComputerClubPolicy.CHEAPEST,
                roomy.toString());
        assertTrue(small.price(CricketFormats.T20) > usual.price(CricketFormats.T20), small.toString());
        assertTrue(small.price(CricketFormats.T20) <= 2 * usual.price(CricketFormats.T20), small.toString());
        assertEquals(usual, ComputerClubPolicy.ticketPrices(club, 0, CricketFormats.ALL));
    }

    @Test
    void computerClubsBuildForGradingThenForCrowds() {
        ClubFinances rich = ClubFinances.opening(1, 10_000_000);
        GroundRequirement grading = new GroundRequirement(4_000, true, 2);
        assertEquals(BuildingProject.extendStand("North", 1_000), plan(Stadium.of(GROUND), rich, List.of(), grading));
        assertEquals(BuildingProject.floodlights(),
                plan(Stadium.of(GROUND), rich, List.of(), new GroundRequirement(0, true, 2)));
        assertEquals(BuildingProject.facilities(),
                plan(Stadium.of(GROUND), rich, List.of(), new GroundRequirement(0, false, 2)));
        assertEquals(BuildingProject.extendStand("North", 600),
                plan(Stadium.of(GROUND), rich, List.of(1.0, 0.2), GroundRequirement.NONE));
        Ground bare = new Ground(1, "Field", List.of(), false, 1, 0, new CricketGround(PitchType.BALANCED, 70));
        assertEquals(BuildingProject.newStand("Main Stand", 500),
                plan(Stadium.of(bare), rich, List.of(1.0), GroundRequirement.NONE));
    }

    private static BuildingProject plan(Stadium stadium, ClubFinances finances, List<Double> fills,
                                        GroundRequirement requirement) {
        return ComputerClubPolicy.building(stadium, finances, CountyPyramid.FOUR, 800_000, fills, requirement)
                .orElseThrow().project();
    }

    @Test
    void computerClubsBuildOnlyWhatTheyCanPayFor() {
        List<Double> full = List.of(1.0);
        Stadium stadium = Stadium.of(GROUND);
        // A wage bill as big as the balance leaves nothing to spare for improvements
        assertTrue(ComputerClubPolicy.building(stadium, ClubFinances.opening(1, 10_000_000), CountyPyramid.FOUR,
                10_000_000, List.of(0.5), GroundRequirement.NONE).isEmpty());
        assertTrue(ComputerClubPolicy.building(stadium.start(BuildingProject.floodlights()),
                ClubFinances.opening(1, 10_000_000), CountyPyramid.FOUR, 10_000_000, full, GroundRequirement.NONE)
                .isEmpty());
        assertTrue(ComputerClubPolicy.building(stadium,
                ClubFinances.opening(1, 10_000_000).withAdministration(new Administration(1900, 1)), CountyPyramid.FOUR,
                0, full, GroundRequirement.NONE).isEmpty());
        // Floodlights are beyond a National League club's cash and credit
        assertTrue(ComputerClubPolicy.building(stadium, ClubFinances.opening(1, 0), CountyPyramid.NATIONAL_NORTH, 0,
                List.of(), new GroundRequirement(0, true, 0)).isEmpty());
    }

    @Test
    void buildingBorrowsWhatCashDoesNotCover() {
        Stadium stadium = Stadium.of(GROUND);
        ClubFinances finances = ClubFinances.opening(1, 30_000);
        BuildingPlan plan = ComputerClubPolicy.building(stadium, finances, CountyPyramid.FOUR, 0, List.of(1.0),
                GroundRequirement.NONE).orElseThrow();
        assertEquals(72_000, plan.cost());
        assertEquals(42_000, plan.borrow());
        ComputerClubPolicy.Built built = ComputerClubPolicy.build(plan, stadium, finances, CountyPyramid.FOUR, 1900, 30);
        assertEquals(0, built.finances().balance());
        assertEquals(42_000, built.finances().debt());
        assertEquals(1, built.stadium().works().size());
        ComputerClubPolicy.Built cash = ComputerClubPolicy.build(new BuildingPlan(plan.project(), 72_000, 0),
                stadium, ClubFinances.opening(1, 400_000), CountyPyramid.FOUR, 1900, 30);
        assertEquals(328_000, cash.finances().balance());
    }

    @Test
    void aNationalLeagueClubCanReachTheGradingAboveInPhases() {
        Ground small = new Ground(1, "Rec", List.of(new Stand("Main", 900)), false, 1, 0, new CricketGround(PitchType.BALANCED, 60));
        GroundRequirement grading = new GroundRequirement(2_500, false, 1);
        // The whole 1,600 seats are within the credit a National League club now has
        assertTrue(BuildingProject.extendStand("Main", 1_600).cost(1)
                <= TierEconomics.of(CountyPyramid.NATIONAL_NORTH).creditLimit());
        // A club with no cash and little credit left builds what it can instead of nothing
        ClubFinances thin = ClubFinances.opening(1, 0).withLoans(List.of(BankLoan.of(300_000, 10)));
        BuildingPlan phase = ComputerClubPolicy.building(Stadium.of(small), thin, CountyPyramid.NATIONAL_NORTH, 0,
                List.of(), grading).orElseThrow();
        assertTrue(phase.project().amount() < 1_600 && phase.project().amount() >= BuildingProject.PHASE_SEATS);
        assertTrue(phase.cost() <= 50_000);
        assertTrue(ComputerClubPolicy.building(Stadium.of(small),
                ClubFinances.opening(1, 0).withLoans(List.of(BankLoan.of(349_000, 10))), CountyPyramid.NATIONAL_NORTH, 0,
                List.of(), grading).isEmpty());
    }

    @Test
    void aClubWithMoneyToSpareImprovesItsGroundInCashWithSeveralWorksAtOnce() {
        ClubFinances rich = ClubFinances.opening(1, 10_000_000);
        // Its limited-overs days sell out though its four-day days don't
        List<Double> fills = List.of(1.0, 0.4, 0.3, 0.5);
        Stadium stadium = Stadium.of(GROUND);
        BuildingPlan seats = ComputerClubPolicy.building(stadium, rich, CountyPyramid.FOUR, 800_000, fills,
                GroundRequirement.NONE).orElseThrow();
        assertEquals(BuildingProject.Kind.EXTEND_STAND, seats.project().kind());
        assertEquals(0, seats.borrow());
        stadium = stadium.start(seats.project());
        assertEquals(BuildingProject.floodlights(), plan(stadium, rich, fills));
        stadium = stadium.start(BuildingProject.floodlights());
        assertEquals(BuildingProject.facilities(), plan(stadium, rich, fills));
        stadium = stadium.start(BuildingProject.facilities());
        assertEquals(BuildingProject.Kind.HOSPITALITY, plan(stadium, rich, fills).kind());
        stadium = stadium.start(plan(stadium, rich, fills));
        assertTrue(ComputerClubPolicy.building(stadium, rich, CountyPyramid.FOUR, 800_000, fills, GroundRequirement.NONE)
                .isEmpty());
        // Without a surplus it waits for its crowds to fill the ground more often
        assertTrue(ComputerClubPolicy.building(Stadium.of(GROUND), ClubFinances.opening(1, 850_000), CountyPyramid.FOUR,
                800_000, fills, GroundRequirement.NONE).isEmpty());
    }

    private static BuildingProject plan(Stadium stadium, ClubFinances finances, List<Double> fills) {
        return ComputerClubPolicy.building(stadium, finances, CountyPyramid.FOUR, 800_000, fills, GroundRequirement.NONE)
                .orElseThrow().project();
    }

    @Test
    void aClubWithMoneyToSpareSpendsUpToTwiceTheStandardOnItsStaff() {
        StaffBudget standard = StaffBudget.standard(CountyPyramid.ONE);
        assertEquals(standard, ComputerClubPolicy.staff(CountyPyramid.ONE, ClubFinances.opening(1, 5_000_000), 10_000_000));
        StaffBudget some = ComputerClubPolicy.staff(CountyPyramid.ONE,
                ClubFinances.opening(1, 10_000_000 + standard.total() * 5 / 2), 10_000_000);
        assertEquals(standard.coaching(), some.coaching());
        assertEquals(standard.medical() * 3 / 2, some.medical());
        StaffBudget most = ComputerClubPolicy.staff(CountyPyramid.ONE, ClubFinances.opening(1, 500_000_000), 10_000_000);
        assertEquals(new StaffBudget(standard.coaching(), 2 * standard.medical(), 2 * standard.youth(),
                2 * standard.groundStaff()), most);
        assertEquals(standard, ComputerClubPolicy.staff(CountyPyramid.ONE,
                ClubFinances.opening(1, 500_000_000).withAdministration(new Administration(1900, 1)), 0));
    }
}
