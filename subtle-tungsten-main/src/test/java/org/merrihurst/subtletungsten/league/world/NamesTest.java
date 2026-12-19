package org.merrihurst.subtletungsten.league.world;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.league.Region;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class NamesTest {

    private static Names welsh(List<String> first, Set<String> famous) {
        return new Names(Map.of("Welsh.first", first, "Welsh.surname", List.of("Jones")), famous);
    }

    @Test
    void playersWhoRunOutOfNamesAreToldApartByInitials() {
        Names names = welsh(List.of("Huw"), Set.of());
        Set<String> taken = new HashSet<>();
        Random random = new Random(1);
        assertEquals("Huw Jones", names.next(Nationality.WELSH, Region.SOUTH, taken, random));
        assertEquals("Huw A Jones", names.next(Nationality.WELSH, Region.SOUTH, taken, random));
        for (int i = 0; i < 25; i++) {
            names.next(Nationality.WELSH, Region.SOUTH, taken, random);
        }
        assertEquals("Huw AA Jones", names.next(Nationality.WELSH, Region.SOUTH, taken, random));
        assertEquals(28, taken.size());
    }

    @Test
    void nobodyGetsAFamousName() {
        Names names = welsh(List.of("Huw", "Alun"), Set.of("HUW JONES"));
        Set<String> taken = new HashSet<>();
        Random random = new Random(1);
        for (int i = 0; i < 40; i++) {
            assertTrue(names.next(Nationality.WELSH, Region.SOUTH, taken, random).startsWith("Alun "));
        }
    }

    @Test
    void everyNationalityAndRegionHasNames() {
        Names names = Names.load();
        Set<String> taken = new HashSet<>();
        Random random = new Random(2);
        for (Nationality nationality : Nationality.values()) {
            for (Region region : Region.values()) {
                for (int i = 0; i < 50; i++) {
                    names.next(nationality, region, taken, random);
                }
            }
        }
        assertEquals(Nationality.values().length * Region.values().length * 50, taken.size());
        assertTrue(Names.famousNames().contains("Joe Root"));
    }

    @Test
    void everyNationalityHasWomensNames() {
        Names names = Names.load();
        Set<String> taken = new HashSet<>();
        Random random = new Random(3);
        for (Nationality nationality : Nationality.values()) {
            for (int i = 0; i < 50; i++) {
                names.next(nationality, Region.NORTH, Category.WOMEN, taken, random);
            }
        }
        assertEquals(Nationality.values().length * 50, taken.size());
        assertTrue(Names.famousNames().contains("Heather Knight"));
    }

    @Test
    void aWomansNameIsDrawnFromTheWomensListWithTheSameNumbers() {
        Names names = new Names(Map.of("Welsh.first", List.of("Huw", "Alun"), "Welsh.women.first",
                List.of("Nia", "Seren"), "Welsh.surname", List.of("Jones", "Evans")), Set.of());
        String man = names.next(Nationality.WELSH, Region.SOUTH, new HashSet<>(), new Random(4));
        String woman = names.next(Nationality.WELSH, Region.SOUTH, Category.WOMEN, new HashSet<>(), new Random(4));

        assertEquals(man.replace("Huw", "Nia").replace("Alun", "Seren"), woman);
    }
}
