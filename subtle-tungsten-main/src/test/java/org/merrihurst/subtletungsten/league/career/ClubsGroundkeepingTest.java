package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.cricket.Venues;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.Groundkeeping;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.finance.StaffBudget;
import org.merrihurst.subtletungsten.league.versus.Sides;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;

import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

class ClubsGroundkeepingTest {

    private static final Career START = Worlds.founded();
    private static final Fixture FIRST = START.competition().fixtures().getFirst();

    private static Career spending(long groundStaff) {
        var staff = new HashMap<>(START.money().staff());
        staff.put(Sides.home(FIRST), staff.get(Sides.home(FIRST)).withGroundStaff(groundStaff));
        return START.withMoney(START.money().withStaff(staff));
    }

    @Test
    void theHomeClubsSpendingKeepsItsGround() {
        assertSame(Groundkeeping.STANDARD, Venues.groundkeeping(new Clubs(Worlds.CLUBS, START), FIRST));
        Division division = START.competition().divisions().get(Sides.home(FIRST));
        long twice = StaffBudget.standard(division).groundStaff() * 2;
        assertEquals(2, Venues.groundkeeping(new Clubs(Worlds.CLUBS, spending(twice)), FIRST).reliability());
    }

    @Test
    void headquartersAndClubsWithNoBudgetAreKeptAsUsual() {
        Career lavish = spending(10_000_000);
        Fixture neutral = new Fixture(FIRST.id(), FIRST.season(), FIRST.week(), CricketFormats.ONE_DAY, null, 9,
                Sides.home(FIRST), Sides.away(FIRST), true);
        assertSame(Groundkeeping.STANDARD, Venues.groundkeeping(new Clubs(Worlds.CLUBS, lavish), neutral));
        var staff = new HashMap<>(START.money().staff());
        staff.remove(Sides.home(FIRST));
        Career unbudgeted = START.withMoney(START.money().withStaff(staff));
        assertSame(Groundkeeping.STANDARD, Venues.groundkeeping(new Clubs(Worlds.CLUBS, unbudgeted), FIRST));
    }
}
