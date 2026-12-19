package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Worlds;
import org.merrihurst.subtletungsten.league.cricket.groundspeople.Groundstaff;
import org.merrihurst.subtletungsten.league.cricket.records.Feats;
import org.merrihurst.subtletungsten.league.cricket.records.Matchups;
import org.merrihurst.subtletungsten.league.cricket.records.RecordBook;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CricketSportTest {

    @Test
    void cricketKeepsItsFourFeaturesInSlots() {
        assertEquals(List.of(Groundstaff.EXTENSION, RecordBook.EXTENSION, Matchups.EXTENSION, Feats.EXTENSION),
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
}
