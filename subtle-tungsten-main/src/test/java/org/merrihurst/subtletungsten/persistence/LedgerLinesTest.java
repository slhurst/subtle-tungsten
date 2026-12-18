package org.merrihurst.subtletungsten.persistence;

import org.merrihurst.subtletungsten.league.finance.Ledger;
import org.merrihurst.subtletungsten.league.finance.LedgerCategory;
import org.merrihurst.subtletungsten.league.finance.LedgerEntry;
import org.merrihurst.subtletungsten.league.finance.LedgerLine;
import org.merrihurst.subtletungsten.league.finance.SeasonSummary;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LedgerLinesTest {

    /**
     * A line a sport brings of its own, as motorsport's would be for developing its cars.
     */
    private enum Garage implements LedgerLine {
        CAR_DEVELOPMENT;

        @Override
        public boolean income() {
            return false;
        }

        @Override
        public int place() {
            return LedgerCategory.WAGES.place() + 5;
        }
    }

    private static final List<LedgerLine> KNOWN = List.of(LedgerCategory.WAGES, LedgerCategory.GATE,
            Garage.CAR_DEVELOPMENT);

    private static JsonMapper mapper(List<LedgerLine> lines) {
        return JsonMapper.builder().addModule(LedgerLines.module(lines)).build();
    }

    @Test
    void aSportsOwnLineIsSavedAndReadBackBesideTheCareers() {
        Ledger ledger = new Ledger(-500, List.of(
                new LedgerEntry(3, 2, Garage.CAR_DEVELOPMENT, -400, "Floor upgrade"),
                new LedgerEntry(3, 2, LedgerCategory.GATE, 100, "Gate")),
                List.of(new SeasonSummary(2, Map.of(Garage.CAR_DEVELOPMENT, -200L, LedgerCategory.WAGES, -100L), 0)));
        JsonMapper mapper = mapper(KNOWN);

        String json = mapper.writeValueAsString(ledger);

        assertTrue(json.contains("\"CAR_DEVELOPMENT\""), json);
        assertEquals(ledger, mapper.readValue(json, Ledger.class));
    }

    @Test
    void aLineTheGameDoesntKnowIsRefused() {
        String json = mapper(KNOWN).writeValueAsString(
                new LedgerEntry(1, 1, Garage.CAR_DEVELOPMENT, -1, "Floor upgrade"));

        Exception refused = assertThrows(RuntimeException.class,
                () -> mapper(List.of(LedgerCategory.values())).readValue(json, LedgerEntry.class));

        assertTrue(refused.getMessage().contains("CAR_DEVELOPMENT"), refused.getMessage());
    }

    @Test
    void twoLinesOfOneNameAreRefused() {
        Exception refused = assertThrows(IllegalArgumentException.class,
                () -> LedgerLines.module(List.of(LedgerCategory.GATE, LedgerCategory.GATE)));

        assertTrue(refused.getMessage().contains("GATE"), refused.getMessage());
    }

    @Test
    void aLineSharingAPlaceIsListedByName() {
        LedgerLine sharing = new LedgerLine() {
            @Override
            public String name() {
                return "AWARDS";
            }

            @Override
            public boolean income() {
                return true;
            }

            @Override
            public int place() {
                return LedgerCategory.GATE.place();
            }
        };

        assertEquals(List.of(sharing, LedgerCategory.GATE),
                java.util.stream.Stream.of(LedgerCategory.GATE, sharing).sorted(LedgerLine.ORDER).toList());
    }

    @Test
    void aSeasonsTotalsAreHeldInTheAccountsOrder() {
        SeasonSummary season = new SeasonSummary(1, Map.of(Garage.CAR_DEVELOPMENT, -1L, LedgerCategory.WAGES, -2L,
                LedgerCategory.GATE, 3L), 0);

        assertEquals(List.of(LedgerCategory.GATE, LedgerCategory.WAGES, Garage.CAR_DEVELOPMENT),
                List.copyOf(season.totals().keySet()));
    }

    @Test
    void aSportsLineIsListedAmongTheCareersByItsPlace() {
        List<LedgerLine> ordered = KNOWN.stream().sorted(LedgerLine.ORDER).toList();

        assertEquals(List.of(LedgerCategory.GATE, LedgerCategory.WAGES, Garage.CAR_DEVELOPMENT), ordered);
    }
}
