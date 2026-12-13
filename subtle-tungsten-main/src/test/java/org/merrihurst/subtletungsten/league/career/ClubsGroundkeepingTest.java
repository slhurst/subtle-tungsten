package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.Groundkeeping;
import org.merrihurst.subtletungsten.league.finance.StaffBudget;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;

import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

class ClubsGroundkeepingTest {

    private static final Career START = Worlds.founded();
    private static final Fixture FIRST = START.competition().fixtures().getFirst();

    private static Career spending(long groundStaff) {
        var staff = new HashMap<>(START.money().staff());
        staff.put(FIRST.homeClubId(), staff.get(FIRST.homeClubId()).withGroundStaff(groundStaff));
        return START.withMoney(START.money().withStaff(staff));
    }

    @Test
    void theHomeClubsSpendingKeepsItsGround() {
        assertSame(Groundkeeping.STANDARD, new Clubs(Worlds.CLUBS, START).groundkeeping(FIRST));
        Division division = START.competition().divisions().get(FIRST.homeClubId());
        long twice = StaffBudget.standard(division).groundStaff() * 2;
        assertEquals(2, new Clubs(Worlds.CLUBS, spending(twice)).groundkeeping(FIRST).reliability());
    }

    @Test
    void headquartersAndClubsWithNoBudgetAreKeptAsUsual() {
        Career lavish = spending(10_000_000);
        Fixture neutral = new Fixture(FIRST.id(), FIRST.season(), FIRST.week(), CompetitionFormat.ONE_DAY, null, 9,
                FIRST.homeClubId(), FIRST.awayClubId(), true);
        assertSame(Groundkeeping.STANDARD, new Clubs(Worlds.CLUBS, lavish).groundkeeping(neutral));
        var staff = new HashMap<>(START.money().staff());
        staff.remove(FIRST.homeClubId());
        Career unbudgeted = START.withMoney(START.money().withStaff(staff));
        assertSame(Groundkeeping.STANDARD, new Clubs(Worlds.CLUBS, unbudgeted).groundkeeping(FIRST));
    }
}
