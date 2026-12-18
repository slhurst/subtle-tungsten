package org.merrihurst.subtletungsten.league.finance;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.persistence.LedgerLines;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class FinanceSerialisationTest {

    private static final JsonMapper MAPPER = JsonMapper.builder()
            .addModule(LedgerLines.module(List.of(LedgerCategory.values())))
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

    @Test
    void aLedgerLineSavedBeforeTheSidesWereToldApartIsTheMens() {
        LedgerEntry old = MAPPER.readValue(
                "{\"season\":1900,\"week\":3,\"category\":\"GATE\",\"amount\":100,\"note\":\"Gate\"}",
                LedgerEntry.class);
        assertEquals(org.merrihurst.subtletungsten.model.Category.MEN, old.side());
        assertSurvives(new LedgerEntry(1900, 3, LedgerCategory.GATE, 100, "Gate",
                org.merrihurst.subtletungsten.model.Category.WOMEN));
    }

    // The bounds were widened on purpose when the economy report's tuning raised central money, and again when crowds
    // were made to follow popularity more steeply: a club of typical popularity runs a surplus that building, cups and
    // transfers use up in a career, which the report measures.
    @Test
    void typicalClubsPayTheirWayAtEveryLevel() {
        for (Division division : Division.values()) {
            ClubFinances finances = TypicalSeason.play(division, new Random(1));
            long income = income(finances);
            long costs = income - finances.balance();
            assertTrue(income > costs * 0.9 && income < costs * 2.1, division + " takes " + income + " and spends " + costs);
        }
    }

    @Test
    void anUnlovedClubAtTheTopLosesMoneyWhereAPopularOneMakesIt() {
        ClubFinances unloved = TypicalSeason.play(Division.ONE, Popularity.ORDINARY, new Random(1));
        ClubFinances popular = TypicalSeason.play(Division.ONE, new Popularity(90), new Random(1));
        assertTrue(unloved.balance() < 0, "unloved " + unloved.balance());
        assertTrue(income(popular) > 1.5 * income(unloved), income(popular) + " to " + income(unloved));
    }

    @Test
    void divisionOneTakesManyTimesDivisionFour() {
        long one = income(Division.ONE);
        long four = income(Division.FOUR);
        assertTrue(one > 5 * four && one < 20 * four, one + " to " + four);
    }

    private static long income(Division division) {
        return income(TypicalSeason.play(division, new Random(1)));
    }

    private static long income(ClubFinances finances) {
        return finances.ledger().entries().stream().mapToLong(LedgerEntry::amount).filter(a -> a > 0).sum();
    }
}
