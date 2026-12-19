package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.Worlds;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.competition.Rivalries;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.squad.Candidate;
import org.merrihurst.subtletungsten.league.squad.PlayerCondition;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Fixture;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * How the pages show a career's rivalries.
 */
class RivalryPagesTest {

    @Test
    void aRivalryIsPutInWords() {
        assertNull(Rivalries.describe(0));
        assertEquals("Neighbours", Rivalries.describe(3));
        assertEquals("Rivals", Rivalries.describe(6));
        assertEquals("Fierce rivals", Rivalries.describe(8));
        assertEquals("Bitter rivals", Rivalries.describe(10));
    }

    @Test
    void onlyAMeetingOfRivalsIsFlaggedAsADerby() {
        assertNull(CareerFixturesController.derby(0));
        assertNull(CareerFixturesController.derby(3));
        assertEquals("Derby: rivals", CareerFixturesController.derby(4));
        assertEquals("Derby: bitter rivals", CareerFixturesController.derby(10));
    }

    @Test
    void theTeamSheetSaysWhoWillFeelADerbyMost() {
        Career career = Worlds.founded();
        Clubs clubs = new Clubs(Worlds.CLUBS, career);
        int mine = career.userClub().orElseThrow();
        int rival = clubs.rivalsOf(mine).getFirst().otherClubId() == mine ? clubs.rivalsOf(mine).getFirst().clubId()
                : clubs.rivalsOf(mine).getFirst().otherClubId();
        int stranger = career.competition().divisions().keySet().stream()
                .filter(c -> c != mine && clubs.rivalry(c, mine) == 0).findFirst().orElseThrow();
        List<Candidate> roster = career.market().contracts().stream().filter(c -> c.clubId() == mine)
                .flatMap(c -> career.market().players().stream().filter(p -> p.id() == c.playerId()))
                .map(p -> new Candidate(p, new PlayerCondition(0, 0, 0, 0, 0), true)).toList();

        String derby = SquadPickController.derby(career, clubs, fixture(mine, rival), roster);
        assertTrue(derby.startsWith("A derby: " + clubs.club(rival).name() + " are "), derby);
        assertTrue(derby.endsWith(" above all."), derby);
        assertNull(SquadPickController.derby(career, clubs, fixture(stranger, mine), roster));
    }

    private static Fixture fixture(int home, int away) {
        return new Fixture(1, 2027, 3, CricketFormats.T20, CountyPyramid.ONE, 0, home, away, false);
    }
}
