package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.finance.StaffBudget;
import org.merrihurst.subtletungsten.model.league.Division;

import java.util.HashMap;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class StaffRolloverTest {

    @Test
    void theUsersLinesKeepTheirShareAndTheComputersGoBackToTheirRuleButCoachingPaysTheCoaches() {
        Career held = Worlds.endOfFirstSeason();
        int user = held.userClub().orElseThrow();
        int computer = held.competition().divisions().keySet().stream().filter(c -> c != user).findFirst()
                .orElseThrow();
        Division userWas = held.competition().divisions().get(user);
        StaffBudget chosen = StaffBudget.standard(userWas)
                .withGroundStaff(StaffBudget.standard(userWas).groundStaff() * 2);
        var staff = new HashMap<>(held.money().staff());
        staff.put(user, chosen);
        staff.put(computer, new StaffBudget(1, 2, 3, 4));
        Career career = held.withMoney(held.money().withStaff(staff));

        while (career.season() == held.season()) {
            Advance advance = Worlds.QUICK.advance(career, _ -> Optional.empty());
            career = advance.career();
            if (advance.decision() instanceof Decision.OwnFixture own) {
                career = Worlds.QUICK.simulateOwn(career, own.fixture().id());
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
        // A season's surplus is enough for some computer clubs to raise their staff above the standard
        Career ended = career;
        assertTrue(ended.competition().divisions().entrySet().stream().filter(e -> e.getKey() != user)
                .anyMatch(e -> ended.money().staff().get(e.getKey()).medical()
                        > StaffBudget.standard(e.getValue()).medical()));
    }
}
