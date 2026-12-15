package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.finance.StaffBudget;
import org.merrihurst.subtletungsten.model.league.Division;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class MedicalSharesTest {

    @Test
    void eachLeagueClubsMedicalSpendingIsMeasuredAgainstItsDivision() {
        Career career = Worlds.founded();
        int club = career.userClub().orElseThrow();
        Division division = career.competition().divisions().get(club);
        Map<Integer, StaffBudget> staff = new HashMap<>(career.money().staff());
        StaffBudget standard = StaffBudget.standard(division);
        staff.put(club, new StaffBudget(standard.coaching(), standard.medical() * 2, standard.youth(),
                standard.groundStaff()));
        Map<Integer, Double> shares = Weekly.medicalShares(career.withMoney(career.money().withStaff(staff)));

        assertEquals(2.0, shares.get(club));
        career.competition().divisions().keySet().stream().filter(c -> c != club)
                .forEach(c -> assertEquals(1.0, shares.get(c), "club " + c));
        // Amateur clubs have no budget, so they count as the standard
        career.world().amateurClubs().forEach(c -> assertFalse(shares.containsKey(c.id()), "club " + c.id()));
    }
}
