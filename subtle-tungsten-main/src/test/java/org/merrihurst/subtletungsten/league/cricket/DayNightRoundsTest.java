package org.merrihurst.subtletungsten.league.cricket;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.Career;
import org.merrihurst.career.Worlds;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.subtletungsten.model.MatchWeather;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DayNightRoundsTest {

    private static List<Fixture> dayNight(Career career) {
        return career.competition().fixtures().stream().filter(f -> DayNightRounds.isDayNight(career, f)).toList();
    }

    @Test
    void aSeasonHasOneRoundAtTheGroundsWithFloodlights() {
        Career career = Worlds.founded();
        Clubs clubs = new Clubs(Worlds.CLUBS, career);
        List<Fixture> round = dayNight(career);

        assertFalse(round.isEmpty());
        assertEquals(career.competition().fixtures().stream()
                .filter(f -> f.week() == DayNightRounds.WEEK && !f.isCup() && f.division().professional()
                        && CricketFormats.FOUR_DAY.equals(f.format()) && clubs.ground(Sides.home(f)).floodlights())
                .toList(), round);
        assertTrue(CricketCalendar.leagueWeeks(CricketFormats.FOUR_DAY, true).contains(DayNightRounds.WEEK));
    }

    @Test
    void theNextSeasonHasItsOwn() {
        Career career = Worlds.afterFirstSeason();
        assertEquals(career.season(), career.extension(DayNightRounds.EXTENSION).season());
        assertFalse(dayNight(career).isEmpty());
    }

    @Test
    void aCareerSavedBeforeThereWereAnyHasNoneThisSeason() {
        Career old = Worlds.founded().withExtension(DayNightRounds.EXTENSION, DayNightRounds.EXTENSION.initial());
        assertEquals(List.of(), dayNight(old));
        assertEquals(new DayNightRounds(0, List.of()), new DayNightRounds(0, null));
    }

    @Test
    void theFixtureSaysSoAndDrawsABiggerCrowd() {
        Career career = Worlds.founded();
        Clubs clubs = new Clubs(Worlds.CLUBS, career);
        Fixture lit = dayNight(career).getFirst();
        assertNotNull(DayNightRounds.badge(career, lit));
        assertNotNull(DayNightRounds.note(career, lit));
        assertTrue(MatchDayTakings.matchDay(career, clubs, lit, MatchWeather.NEUTRAL, 0, false).floodlights());

        Fixture other = career.competition().fixtures().stream()
                .filter(f -> f.week() == 1 && CricketFormats.FOUR_DAY.equals(f.format())).findFirst().orElseThrow();
        assertNull(DayNightRounds.badge(career, other));
        assertNull(DayNightRounds.note(career, other));
        assertFalse(MatchDayTakings.matchDay(career, clubs, other, MatchWeather.NEUTRAL, 0, false).floodlights());
    }
}
