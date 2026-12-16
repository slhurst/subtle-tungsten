package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;

import java.util.Comparator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SquadOrderTest {

    private static SquadController.PlayerRow row(String name, int age, int ability, String form, int expires) {
        return new SquadController.PlayerRow(1, name, "Batter", age, "England", false, ability, 50, 20,
                "Full-time to " + expires, true, false, false, false, form, "Steady", "Settled", "Fresh", "Low", "Fit", false, "0",
                "0", "0", expires);
    }

    private static List<String> sorted(SquadController.SquadOrder order, List<SquadController.PlayerRow> rows) {
        Comparator<SquadController.PlayerRow> by = order.comparator();
        return rows.stream().sorted(by).map(SquadController.PlayerRow::name).toList();
    }

    private final List<SquadController.PlayerRow> squad = List.of(row("Cole", 31, 60, "-2", 2028),
            row("Ames", 19, 45, "+5", 2030), row("Bains", 25, 70, "+0", 2027));

    @Test
    void theSquadIsBestFirstUnlessAskedOtherwise() {
        assertEquals(SquadController.SquadOrder.ABILITY, SquadController.SquadOrder.of(null));
        assertEquals(SquadController.SquadOrder.ABILITY, SquadController.SquadOrder.of("NONSENSE"));
        assertEquals(List.of("Bains", "Cole", "Ames"), sorted(SquadController.SquadOrder.ABILITY, squad));
    }

    @Test
    void eachHeadingOrdersByItsColumn() {
        assertEquals(List.of("Ames", "Bains", "Cole"), sorted(SquadController.SquadOrder.AGE, squad));
        assertEquals(List.of("Ames", "Bains", "Cole"), sorted(SquadController.SquadOrder.FORM, squad));
        assertEquals(List.of("Bains", "Cole", "Ames"), sorted(SquadController.SquadOrder.CONTRACT, squad));
        assertEquals(List.of("Ames", "Bains", "Cole"), sorted(SquadController.SquadOrder.NAME, squad));
    }
}
