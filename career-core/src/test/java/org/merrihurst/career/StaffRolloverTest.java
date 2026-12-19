package org.merrihurst.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.finance.Cash;
import org.merrihurst.career.finance.LedgerCategory;
import org.merrihurst.career.finance.StaffBudget;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.motorsport.Careers;

import java.util.HashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StaffRolloverTest {

    @Test
    void theUsersLinesKeepTheirShareAndTheComputersGoBackToTheirRuleButCoachingPaysTheCoaches() {
        Career held = Careers.endOfFirstSeason();
        int user = held.userClub().orElseThrow();
        List<Integer> others = held.competition().divisions().keySet().stream().filter(c -> c != user).sorted()
                .toList();
        assertTrue(others.size() >= 2, "the test needs two computer clubs");
        int computer = others.get(0);
        // A computer club with money to spare, which it spends on its staff. No motorsport team has a surplus after
        // a season of its own, so it's given one, far more than its rule needs to raise its staff to the most.
        int rich = others.get(1);
        Division userWas = held.competition().divisions().get(user);
        StaffBudget chosen = StaffBudget.standard(userWas)
                .withGroundStaff(StaffBudget.standard(userWas).groundStaff() * 2);
        var staff = new HashMap<>(held.money().staff());
        staff.put(user, chosen);
        staff.put(computer, new StaffBudget(1, 2, 3, 4));
        Career career = held.withMoney(Treasury.post(held.money().withStaff(staff), rich, held.season(), held.week(),
                List.of(new Cash(LedgerCategory.CENTRAL, 100_000_000, "A windfall"))));

        while (career.season() == held.season()) {
            Advance advance = Careers.ENGINE.advance(career, UserEvents.NONE);
            career = advance.career();
            if (advance.decision() instanceof Decision.OwnFixture own) {
                career = Careers.ENGINE.simulateOwn(career, own.fixture().id());
            }
        }

        Division userNow = career.competition().divisions().get(user);
        assertEquals(chosen.movedTo(userWas, userNow).withCoaching(career.coaches().annualWages(user)),
                career.money().staff().get(user));
        // The computer goes back to its own rule: the standard, raised towards twice it by what it has to spare
        StaffBudget standard = StaffBudget.standard(career.competition().divisions().get(computer));
        StaffBudget computers = career.money().staff().get(computer);
        assertEquals(career.coaches().annualWages(computer), computers.coaching());
        for (long[] line : new long[][]{{computers.medical(), standard.medical()},
                {computers.youth(), standard.youth()}, {computers.groundStaff(), standard.groundStaff()}}) {
            assertTrue(line[0] >= line[1] && line[0] <= 2 * line[1], line[0] + " against " + line[1]);
        }
        // The windfall is enough to raise the rich club's staff above the standard
        assertTrue(career.money().staff().get(rich).medical()
                > StaffBudget.standard(career.competition().divisions().get(rich)).medical());
    }
}
