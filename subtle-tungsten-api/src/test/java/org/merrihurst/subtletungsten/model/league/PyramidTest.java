package org.merrihurst.subtletungsten.model.league;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.Category;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A pyramid as a motorsport would have it, a ladder of series with one in each tier, and a women's ladder beside it,
 * so that what a pyramid is doesn't lean on cricket's.
 */
class PyramidTest {

    private static final Division FORMULA = new Division("FORMULA", "Formula Championship", "Formula", true, 1,
            Category.MEN, null, null, 0);
    private static final Division FEEDER = new Division("FEEDER", "Feeder Series", "Feeder", true, 2,
            Category.MEN, null, FORMULA, 1);
    private static final Division KARTS = new Division("KARTS", "Karting Cup", "Karts", false, 5,
            Category.MEN, null, FEEDER, 2);
    private static final Division WOMENS = new Division("WOMENS", "Women's Series", "Women's", true, 1,
            Category.WOMEN, FEEDER, null, 3);

    /**
     * A motorsport's one format: a race, which is never drawn.
     */
    static final CompetitionFormat RACE = new CompetitionFormat("RACE", 0, false);

    static final Pyramid LADDER = new Pyramid(List.of(FORMULA, FEEDER, KARTS, WOMENS));

    @Test
    void eachCategoryIsListedFromTheTop() {
        assertEquals(List.of(FORMULA, FEEDER, KARTS), LADDER.of(Category.MEN));
        assertEquals(List.of(WOMENS), LADDER.of(Category.WOMEN));
        assertEquals(FORMULA, LADDER.top(Category.MEN));
        assertEquals(WOMENS, LADDER.top(Category.WOMEN));
        assertThrows(IllegalArgumentException.class, () -> new Pyramid(List.of(FORMULA)).top(Category.WOMEN));
    }

    @Test
    void aDivisionIsFoundByTheNameItsSavedUnder() {
        assertEquals(FEEDER, LADDER.named("FEEDER"));
        assertThrows(IllegalArgumentException.class, () -> LADDER.named("Feeder"));
    }

    @Test
    void divisionsSortAsTheyreListedAndAreKnownByName() {
        assertTrue(FORMULA.compareTo(KARTS) < 0);
        assertTrue(WOMENS.compareTo(KARTS) > 0);
        assertEquals(FEEDER, new Division("FEEDER", "Renamed", "Renamed", false, 2, Category.MEN, null, FORMULA, 1));
        assertNotEquals(FEEDER, FORMULA);
        assertEquals("FEEDER", FEEDER.toString());
    }

    @Test
    void aDivisionsClubsAimAtTheOneAboveUntilTheTop() {
        assertEquals(FEEDER, KARTS.aimedAt());
        assertEquals(FORMULA, FORMULA.aimedAt());
        assertTrue(FORMULA.top());
        assertFalse(FEEDER.top());
    }

    @Test
    void aWomensDivisionGoesByTheMensItStandsWith() {
        assertEquals(FEEDER, WOMENS.standing());
        assertEquals(KARTS, KARTS.standing());
        assertEquals(2, WOMENS.level());
        assertEquals(5, KARTS.level());
        assertTrue(WOMENS.professional());
        assertFalse(KARTS.professional());
        assertEquals("the Women's Series", WOMENS.inSentence());
        assertEquals("Karting Cup", KARTS.inSentence());
    }

    @Test
    void aPyramidRefusesWhatItCantList() {
        assertThrows(IllegalArgumentException.class, () -> new Pyramid(List.of(FEEDER, FORMULA)));
        assertThrows(IllegalArgumentException.class, () -> new Pyramid(List.of(FORMULA,
                new Division("FORMULA", "Again", "Again", false, 2, Category.MEN, null, FORMULA, 1))));
        assertThrows(IllegalArgumentException.class, () -> new Division("BAD", "Bad", "Bad", false, 0,
                Category.MEN, null, null, 0));
        assertThrows(IllegalArgumentException.class, () -> new Division("BAD", "Bad", "Bad", false, 2,
                Category.WOMEN, WOMENS, null, 0));
        assertThrows(IllegalArgumentException.class, () -> new Division("BAD", "Bad", "Bad", false, 2,
                Category.WOMEN, null, FORMULA, 0));
        assertThrows(IllegalArgumentException.class, () -> new Division("BAD", "Bad", "Bad", false, 1,
                Category.MEN, null, FEEDER, 0));
    }
}
