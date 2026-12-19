package org.merrihurst.subtletungsten.league.cricket;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CricketFormatsTest {

    private static final CompetitionFormat RACE = new CompetitionFormat("RACE", 0, false);

    @Test
    void formatsSortAsTheEnumsDid() {
        List<CompetitionFormat> shuffled = new ArrayList<>(CricketFormats.ALL);
        Collections.reverse(shuffled);
        Collections.sort(shuffled);
        assertEquals(CricketFormats.ALL, shuffled);
    }

    @Test
    void aSortedMapIteratesInTheEnumsOrder() {
        Map<CompetitionFormat, Integer> map = new TreeMap<>();
        map.put(CricketFormats.T20, 3);
        map.put(CricketFormats.FOUR_DAY, 1);
        map.put(CricketFormats.ONE_DAY, 2);
        assertEquals(CricketFormats.ALL, List.copyOf(map.keySet()));
    }

    @Test
    void onlyTheFourDayMatchCanBeDrawn() {
        assertTrue(CricketFormats.FOUR_DAY.canBeDrawn());
        assertFalse(CricketFormats.ONE_DAY.canBeDrawn());
        assertFalse(CricketFormats.T20.canBeDrawn());
    }

    @Test
    void aFormatIsFoundByName() {
        assertSame(CricketFormats.T20, CricketFormats.named("T20"));
        assertThrows(IllegalArgumentException.class, () -> CricketFormats.named("RACE"));
    }

    @Test
    void pickingChoosesTheFormatsOwnValue() {
        assertEquals("four", CricketFormats.pick(CricketFormats.FOUR_DAY, "four", "one", "twenty"));
        assertEquals("one", CricketFormats.pick(CricketFormats.ONE_DAY, "four", "one", "twenty"));
        assertEquals("twenty", CricketFormats.pick(CricketFormats.T20, "four", "one", "twenty"));
    }

    @Test
    void aFormatThatIsntCricketsHasNoValueToPick() {
        assertThrows(IllegalArgumentException.class, () -> CricketFormats.pick(RACE, 1, 2, 3));
    }

    @Test
    void formatsAreEqualByName() {
        assertEquals(CricketFormats.T20, new CompetitionFormat("T20", 7, true));
        assertEquals(CricketFormats.T20.hashCode(), new CompetitionFormat("T20", 7, true).hashCode());
        assertEquals("T20", CricketFormats.T20.toString());
    }

    @Test
    void onlyTheFourDayMatchLastsMoreThanADay() {
        assertTrue(CricketFormats.FOUR_DAY.traits().multiDay());
        assertEquals(4, CricketFormats.FOUR_DAY.traits().days());
        assertFalse(CricketFormats.ONE_DAY.traits().multiDay());
        assertFalse(CricketFormats.T20.traits().multiDay());
    }

    @Test
    void theT20IsTheYardstickTheOthersAreMeasuredAgainst() {
        CompetitionFormat.Traits t20 = CricketFormats.T20.traits();
        assertEquals(1.0, t20.crowdDraw());
        assertEquals(1.0, t20.priceShare());
        assertTrue(CricketFormats.FOUR_DAY.traits().crowdDraw() < CricketFormats.ONE_DAY.traits().crowdDraw());
        assertTrue(CricketFormats.FOUR_DAY.traits().priceShare() < 1);
    }

    @Test
    void aFormatWithNoTraitsGivenIsADayOnASundayAtTheYardstick() {
        CompetitionFormat.Traits plain = RACE.traits();
        assertEquals("RACE", plain.label());
        assertEquals(1, plain.days());
        assertEquals(java.time.DayOfWeek.SUNDAY, plain.usualDay());
        assertEquals(1.0, plain.crowdDraw());
        assertThrows(IllegalArgumentException.class, () -> new CompetitionFormat.Traits("Never", 0,
                java.time.DayOfWeek.SUNDAY, java.time.DayOfWeek.SUNDAY, 1, 1, 1, 1));
    }

    @Test
    void aFormatsSharesMustBeFiniteAndNotNegative() {
        assertThrows(IllegalArgumentException.class, () -> new CompetitionFormat.Traits("Odd", 1,
                java.time.DayOfWeek.SUNDAY, java.time.DayOfWeek.SUNDAY, -0.1, 1, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> new CompetitionFormat.Traits("Odd", 1,
                java.time.DayOfWeek.SUNDAY, java.time.DayOfWeek.SUNDAY, 1, Double.NaN, 1, 1));
    }

    @Test
    void everySkyOfCricketsWeatherIsOneTheMoneyKnows() {
        // MatchDayTakings hands a day's sky to the money by name
        for (org.merrihurst.subtletungsten.model.Weather.Sky sky
                : org.merrihurst.subtletungsten.model.Weather.Sky.values()) {
            assertEquals(sky.name(), org.merrihurst.subtletungsten.league.finance.Sky.valueOf(sky.name()).name());
        }
    }
}
