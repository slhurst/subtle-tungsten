package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.Career;
import org.merrihurst.career.Worlds;
import org.merrihurst.career.commerce.CoachDesk;
import org.merrihurst.career.commerce.StaffDesk;
import org.merrihurst.subtletungsten.league.cricket.groundspeople.Groundstaff;
import org.merrihurst.subtletungsten.league.cricket.records.Bests;
import org.merrihurst.subtletungsten.league.cricket.records.Feats;
import org.merrihurst.subtletungsten.league.cricket.records.Matchups;
import org.merrihurst.subtletungsten.league.cricket.records.RecordBook;
import org.merrihurst.subtletungsten.league.cricket.records.Splits;
import org.merrihurst.subtletungsten.league.cricket.rules.Rulebook;
import org.merrihurst.subtletungsten.league.cricket.seconds.SecondElevens;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CricketSportTest {

    @Test
    void cricketKeepsItsNineFeaturesInSlots() {
        assertEquals(List.of(Groundstaff.EXTENSION, RecordBook.EXTENSION, Matchups.EXTENSION, Feats.EXTENSION,
                        Bests.EXTENSION, Splits.EXTENSION, Rulebook.EXTENSION, SecondElevens.EXTENSION,
                        DayNightRounds.EXTENSION),
                CricketSport.SPORT.extensions());
    }

    @Test
    void aFoundedCareerPlaysCricket() {
        assertSame(CricketSport.SPORT, Worlds.founded().sport());
    }

    @Test
    void aCareerNotGivenItsSportSaysSo() {
        Career unsported = Worlds.founded().withSport(null);
        assertThrows(IllegalStateException.class, unsported::sport);
    }

    @Test
    void theStaffDesksSpeakOfCricket() {
        assertEquals(List.of("Pays the head coach, batting coach and bowling coach, so it follows whom the club hires."
                        + " Better coaches bring players on faster and keep them in better form."),
                StaffDesk.effects(StaffDesk.Kind.COACHING, 1, 2, CountyPyramid.ONE, CricketSport.SPORT));
        assertEquals("Bowlers carry 20% less of a match's tiredness into the next than usual.",
                StaffDesk.effects(StaffDesk.Kind.MEDICAL, 200_000, 100_000, CountyPyramid.ONE, CricketSport.SPORT).get(1));
        assertEquals(1, StaffDesk.effects(StaffDesk.Kind.GROUND_STAFF, 35_000, 35_000, CountyPyramid.FOUR,
                CricketSport.SPORT).size());
        assertEquals(List.of("100% of pitches have a crack or patch their type doesn't call for.",
                        "Rain holds play up 30% more than usual."),
                StaffDesk.effects(StaffDesk.Kind.GROUND_STAFF, 0, 35_000, CountyPyramid.FOUR, CricketSport.SPORT));
        assertEquals("Bowling comes on 12% faster than usual.", CoachDesk.effect(CricketCoaches.ROLES,
                CricketCoaches.BOWLING, 70, CountyPyramid.THREE));
        assertEquals("Fielding and keeping come on 30% faster than usual, and form is +1.5 a match.",
                CoachDesk.effect(CricketCoaches.ROLES, CricketCoaches.HEAD, 100, CountyPyramid.NATIONAL_NORTH));
    }
}
