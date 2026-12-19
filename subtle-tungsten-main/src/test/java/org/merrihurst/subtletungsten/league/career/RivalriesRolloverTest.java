package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.competition.LeagueTable;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.competition.Rivalries;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RivalriesRolloverTest {

    @Test
    void aCareerStartsWithGeographysRivalries() {
        Career career = Worlds.founded();
        assertEquals(Rivalries.GEOGRAPHIC, career.competition().rivalries());
        Clubs clubs = new Clubs(Worlds.CLUBS, career);
        assertEquals(Worlds.CLUBS.rivalries(), clubs.rivalries());
        assertEquals(10, clubs.rivalry(39, 19));
    }

    @Test
    void theEndOfASeasonWarmsTheClubsThatRacedEachOther() {
        Career ended = Worlds.endOfFirstSeason();
        LeagueTable top = Tables.of(ended, CountyPyramid.ONE);
        int champions = top.clubIds().get(0);
        int runnersUp = top.clubIds().get(1);
        int before = new Clubs(Worlds.CLUBS, ended).rivalry(champions, runnersUp);

        Career after = Worlds.afterFirstSeason();
        assertFalse(after.competition().rivalries().heat().isEmpty());
        int now = new Clubs(Worlds.CLUBS, after).rivalry(champions, runnersUp);
        assertTrue(now > before || before == Rivalries.FIERCEST, before + " became " + now);
    }
}
