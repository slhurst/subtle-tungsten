package org.merrihurst.subtletungsten.league.cricket;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.league.Division;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.merrihurst.subtletungsten.league.cricket.CountyPyramid.*;

class CountyPyramidTest {

    @Test
    void topDivisionIsTheCountyChampionshipAndTheRestAreNumberedBelowIt() {
        assertEquals("County Championship", ONE.label());
        assertEquals("County Championship", ONE.shortLabel());
        assertEquals("the County Championship", ONE.inSentence());
        assertEquals("League Division One", TWO.inSentence());
        assertEquals("Division One", TWO.shortLabel());
        assertEquals("National North", NATIONAL_NORTH.shortLabel());
    }

    @Test
    void onlyTheNationalLeaguesAreSemiProfessional() {
        for (Division division : PYRAMID.of(Category.MEN)) {
            assertEquals(division.tier() < 5, division.professional(), division.label());
        }
        for (Division division : PYRAMID.of(Category.WOMEN)) {
            assertEquals(division.tier() < 3, division.professional(), division.label());
        }
    }

    @Test
    void eachPyramidIsItsOwnFromTheTopAndAWomensDivisionStandsWithAMens() {
        assertEquals(List.of(ONE, TWO, THREE, FOUR, NATIONAL_NORTH, NATIONAL_SOUTH), PYRAMID.of(Category.MEN));
        assertEquals(List.of(WOMEN_PREMIER, WOMEN_CHAMPIONSHIP, WOMEN_NORTH, WOMEN_SOUTH), PYRAMID.of(Category.WOMEN));
        for (Division division : PYRAMID.divisions()) {
            assertEquals(Category.MEN, division.standing().category(), division.label());
            assertEquals(division.category() == Category.MEN, division.standing() == division, division.label());
        }
        assertEquals(ONE, WOMEN_PREMIER.standing());
        assertEquals("the Women's Premier Division", WOMEN_PREMIER.inSentence());
    }

    @Test
    void championsAimAtTheDivisionAboveAndTheRegionsAtTheLowestNational() {
        assertEquals(ONE, ONE.aimedAt());
        assertEquals(ONE, TWO.aimedAt());
        assertEquals(FOUR, NATIONAL_NORTH.aimedAt());
        assertEquals(FOUR, NATIONAL_SOUTH.aimedAt());
        assertEquals(WOMEN_PREMIER, WOMEN_CHAMPIONSHIP.aimedAt());
        assertEquals(WOMEN_CHAMPIONSHIP, WOMEN_SOUTH.aimedAt());
    }

    @Test
    void eachDivisionsLevelIsItsStandingsTier() {
        assertEquals(List.of(1, 2, 3, 4, 5, 5, 1, 2, 5, 5), PYRAMID.divisions().stream().map(Division::level).toList());
        assertEquals(List.of(true, false, false, false, false, false, true, false, false, false),
                PYRAMID.divisions().stream().map(Division::top).toList());
    }

    @Test
    void theNamesAreThoseCareersAreSavedUnder() {
        assertEquals(List.of("ONE", "TWO", "THREE", "FOUR", "NATIONAL_NORTH", "NATIONAL_SOUTH", "WOMEN_PREMIER",
                "WOMEN_CHAMPIONSHIP", "WOMEN_NORTH", "WOMEN_SOUTH"),
                PYRAMID.divisions().stream().map(Division::name).toList());
    }
}
