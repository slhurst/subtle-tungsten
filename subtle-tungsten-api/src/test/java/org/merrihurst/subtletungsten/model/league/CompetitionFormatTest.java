package org.merrihurst.subtletungsten.model.league;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CompetitionFormatTest {

    private static final CompetitionFormat SPRINT = new CompetitionFormat("SPRINT", 1, false);

    @Test
    void formatsSortByRank() {
        List<CompetitionFormat> formats = new ArrayList<>(List.of(SPRINT, PyramidTest.RACE));
        formats.sort(null);
        assertEquals(List.of(PyramidTest.RACE, SPRINT), formats);
    }

    @Test
    void formatsAreEqualByNameAndShownByIt() {
        assertEquals(PyramidTest.RACE, new CompetitionFormat("RACE", 5, true));
        assertEquals(PyramidTest.RACE.hashCode(), new CompetitionFormat("RACE", 5, true).hashCode());
        assertNotEquals(PyramidTest.RACE, SPRINT);
        assertNotEquals(PyramidTest.RACE, "RACE");
        assertEquals("SPRINT", SPRINT.toString());
    }

    @Test
    void aFormatNeedsANameAndAPlace() {
        assertThrows(NullPointerException.class, () -> new CompetitionFormat(null, 0, false));
        assertThrows(IllegalArgumentException.class, () -> new CompetitionFormat("RACE", -1, false));
    }
}
