package org.merrihurst.career.market;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketSport;
import org.merrihurst.subtletungsten.league.cricket.Role;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WealthTest {

    private static final int SQUAD = CricketSport.SQUADS.target();

    /** What a club holds with the given seasons of a typical squad's wages at its level in the bank. */
    private static long seasons(double seasons, Division division) {
        return Math.round(PlayerValuation.averageWage(division) * SQUAD * seasons);
    }

    @Test
    void aClubWithNoMoreThanItNeedsIsAskedTheGoingRate() {
        assertEquals(1, Wealth.premium(seasons(Wealth.FREE_SEASONS, CountyPyramid.ONE), CountyPyramid.ONE, SQUAD));
        assertEquals(1, Wealth.premium(0, CountyPyramid.ONE, SQUAD));
        assertEquals(1, Wealth.premium(-5_000_000, CountyPyramid.ONE, SQUAD));
    }

    @Test
    void eachSeasonsWagesBeyondThatIsAskedForAgain() {
        double oneMore = Wealth.premium(seasons(Wealth.FREE_SEASONS + 1, CountyPyramid.TWO), CountyPyramid.TWO, SQUAD);
        assertEquals(1 + Wealth.PER_SEASON, oneMore, 1e-9);
    }

    @Test
    void richesAreMeasuredAgainstTheDivisionsWages() {
        long cash = seasons(Wealth.FREE_SEASONS + 1, CountyPyramid.ONE);
        assertTrue(Wealth.premium(cash, CountyPyramid.FOUR, SQUAD) > Wealth.premium(cash, CountyPyramid.ONE, SQUAD));
    }

    @Test
    void howeverRichAClubIsItsAskedNoMoreThanTheMost() {
        assertEquals(Wealth.MOST, Wealth.premium(Long.MAX_VALUE / 2, CountyPyramid.ONE, SQUAD));
    }

    @Test
    void partTimersAskNoMoreOfARichClub() {
        assertEquals(1, Wealth.premium(100_000_000, CountyPyramid.NATIONAL_SOUTH, SQUAD));
    }

    @Test
    void aRichClubIsAskedMoreInWagesAndFees() {
        MarketWorld world = new MarketWorld().club(1, CountyPyramid.ONE).club(2, CountyPyramid.ONE)
                .club(3, CountyPyramid.ONE);
        LeaguePlayer star = world.signed(3, Role.BATTER, 80, 26);
        world.clubs.set(1, new MarketClub(2, CountyPyramid.ONE, world.clubs.get(1).wageBudget(),
                seasons(Wealth.FREE_SEASONS + 2, CountyPyramid.ONE), false));
        MarketBook book = world.open(0);

        double premium = book.wealth(2);
        assertEquals(1 + 2 * Wealth.PER_SEASON, premium, 1e-9);
        assertEquals(1, book.wealth(1));
        assertEquals(PlayerValuation.roundToHundred(book.goingRate(star.id(), 1).annualWage() * premium),
                book.goingRate(star.id(), 2).annualWage(), 100);
        assertEquals(book.baseAskingPrice(star.id()), book.askingPrice(star.id(), 1));
        assertEquals(PlayerValuation.roundToHundred(book.baseAskingPrice(star.id()) * premium),
                book.askingPrice(star.id(), 2));
    }

    @Test
    void aRichClubInALowerDivisionIsAskedForItsRichesOnTopOfTheStepDown() {
        MarketWorld world = new MarketWorld().club(1, CountyPyramid.ONE).club(2, CountyPyramid.TWO)
                .club(3, CountyPyramid.TWO);
        LeaguePlayer player = world.signed(1, Role.BATTER, 70, 26);
        world.clubs.set(2, new MarketClub(3, CountyPyramid.TWO, world.clubs.get(2).wageBudget(),
                seasons(Wealth.FREE_SEASONS + 1, CountyPyramid.TWO), false));
        MarketBook book = world.open(0);

        long plain = book.goingRate(player.id(), 2).annualWage();
        long rich = book.goingRate(player.id(), 3).annualWage();
        assertEquals(plain * (1 + Wealth.PER_SEASON), rich, 200);
    }
}
