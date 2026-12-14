package org.merrihurst.subtletungsten.league.finance;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.league.Division;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class FinanceSerialisationTest {

    private static final JsonMapper MAPPER = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private static void assertSurvives(Object state) {
        assertEquals(state, MAPPER.readValue(MAPPER.writeValueAsString(state), state.getClass()));
    }

    @Test
    void stateSurvivesJson() {
        ClubFinances finances = FinanceEngine.relegatedFromTop(
                TypicalSeason.play(Division.FOUR, new Random(1)), 1900)
                .withLoans(List.of(BankLoan.of(1_000, 5)))
                .withAdministration(new Administration(1900, 3));
        assertSurvives(finances);
        assertSurvives(new Popularity(61.5));
        assertSurvives(Sponsorship.of(new SponsorOffer(new SponsorSlot(SlotType.STAND_NAME, "North"),
                "Larchholt Cider", 2, 10, 1, 1, 10, true), 1900, Division.TWO));
        assertSurvives(Stadium.of(TypicalSeason.ground(Division.ONE))
                .start(BuildingProject.extendStand("North", 100)));
    }

    // The bounds were widened on purpose when the economy report's tuning raised central money: clubs run a surplus
    // that building, cups and transfers use up in a career, which the report measures.
    @Test
    void typicalClubsRoughlyBreakEvenAtEveryLevel() {
        for (Division division : Division.values()) {
            ClubFinances finances = TypicalSeason.play(division, new Random(1));
            long income = finances.ledger().entries().stream().mapToLong(LedgerEntry::amount)
                    .filter(a -> a > 0).sum();
            long costs = income - finances.balance();
            assertTrue(income > costs * 0.9 && income < costs * (division.professional() ? 1.5 : 1.8),
                    division + " takes " + income + " and spends " + costs);
        }
    }

    @Test
    void divisionOneTakesManyTimesDivisionFour() {
        long one = income(Division.ONE);
        long four = income(Division.FOUR);
        assertTrue(one > 5 * four && one < 20 * four, one + " to " + four);
    }

    private static long income(Division division) {
        return TypicalSeason.play(division, new Random(1)).ledger().entries().stream()
                .mapToLong(LedgerEntry::amount).filter(a -> a > 0).sum();
    }
}
