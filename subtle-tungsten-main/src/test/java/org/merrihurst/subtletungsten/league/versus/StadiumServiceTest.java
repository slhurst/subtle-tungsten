package org.merrihurst.subtletungsten.league.versus;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Worlds;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.finance.TierEconomics;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StadiumServiceTest {

    private static final Career START = Worlds.founded();
    private static final int CLUB = START.userClub().orElseThrow();

    private static Career withFinances(Career career, ClubFinances finances) {
        Map<Integer, ClubFinances> all = new HashMap<>(career.money().finances());
        all.put(CLUB, finances);
        return career.withMoney(career.money().withFinances(all));
    }

    @Test
    void buildingStartsWorkAndIsPaidForAsTheUserSays() {
        List<StadiumService.Option> options = StadiumService.options(START.money().stadiums().get(CLUB));
        assertFalse(options.isEmpty());
        StadiumService.Option cheapest = options.stream().min(Comparator.comparingLong(
                StadiumService.Option::cost)).orElseThrow();
        Career rich = withFinances(START, ClubFinances.opening(CLUB, cheapest.cost() * 2));
        Career built = StadiumService.build(rich, cheapest.key(), StadiumService.Funding.CASH);
        assertEquals(cheapest.cost(), rich.money().finances().get(CLUB).balance()
                - built.money().finances().get(CLUB).balance());
        assertEquals(1, built.money().stadiums().get(CLUB).works().size());
        assertTrue(built.news().getFirst().text().startsWith("Work has started"));

        Career borrowed = StadiumService.build(rich, cheapest.key(), StadiumService.Funding.LOAN);
        assertEquals(1, borrowed.money().finances().get(CLUB).loans().size());
        assertEquals(rich.money().finances().get(CLUB).balance() + cheapest.cost() - cheapest.cost(),
                borrowed.money().finances().get(CLUB).balance(), "a loan for all of it leaves the cash alone");

        Career poor = withFinances(START, ClubFinances.opening(CLUB, 0));
        assertThrows(IllegalArgumentException.class, () -> StadiumService.build(poor, cheapest.key(),
                StadiumService.Funding.CASH));
        assertThrows(IllegalArgumentException.class, () -> StadiumService.build(rich, "NOPE|x|1",
                StadiumService.Funding.CASH));
        Career shortfall = StadiumService.build(poor, cheapest.key(), StadiumService.Funding.SHORTFALL);
        assertEquals(1, shortfall.money().finances().get(CLUB).loans().size());
        Career huge = withFinances(START, ClubFinances.opening(CLUB, 0));
        StadiumService.Option dear = options.stream().max(Comparator.comparingLong(
                StadiumService.Option::cost)).orElseThrow();
        long limit = TierEconomics.of(
                START.competition().divisions().get(CLUB)).creditLimit();
        if (dear.cost() > limit) {
            assertThrows(IllegalArgumentException.class, () -> StadiumService.build(huge, dear.key(),
                    StadiumService.Funding.LOAN));
        }
        assertEquals(1, StadiumService.build(rich, cheapest.key(), StadiumService.Funding.CASH).money().stadiums()
                .get(CLUB).works().size());
    }

    @Test
    void theGroundIsMeasuredAgainstTheDivisionAbove() {
        StadiumService.Report report = StadiumService.report(START);
        assertEquals(3, report.needs().size());
        assertEquals(StadiumService.target(START.competition().divisions().get(CLUB)), report.target());
        assertEquals(CountyPyramid.ONE, StadiumService.target(
                CountyPyramid.TWO));
        assertEquals(CountyPyramid.FOUR, StadiumService.target(
                CountyPyramid.NATIONAL_NORTH));
    }
}
