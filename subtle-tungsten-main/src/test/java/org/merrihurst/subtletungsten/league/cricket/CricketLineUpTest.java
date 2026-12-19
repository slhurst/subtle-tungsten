package org.merrihurst.subtletungsten.league.cricket;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.squad.Candidate;
import org.merrihurst.subtletungsten.league.squad.Selection;
import org.merrihurst.subtletungsten.league.squad.SquadFixtures;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.players.CaptaincyAttributes;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class CricketLineUpTest {

    private static Selection picked(List<Candidate> roster) {
        return CricketLineUp.INSTANCE.select(roster, SquadFixtures.fixture(CricketFormats.ONE_DAY));
    }

    /** The roster with the given player rated as a fine captain. */
    private static List<Candidate> withCaptain(int id) {
        return SquadFixtures.roster().stream().map(c -> {
            if (c.player().id() != id) {
                return c;
            }
            LeaguePlayer p = c.player();
            var player = Cricketer.player(p).withCaptaincy(new CaptaincyAttributes(90, 90));
            return new Candidate(new LeaguePlayer(p.id(), new Cricketer(player), p.age(), p.nationality(),
                    p.overseas(), p.potential()), c.condition(), c.available());
        }).toList();
    }

    @Test
    void theCaptainChosenCaptains() {
        List<Candidate> roster = SquadFixtures.roster();
        Selection selection = picked(roster);
        int chosen = selection.xi().getLast();
        Selection captained = new Selection(selection.squad(), selection.xi(), selection.specialistId(), chosen);
        assertEquals(chosen, CricketLineUp.captainIn(captained, roster));
    }

    @Test
    void nobodyCaptainsASideWhoseCaptaincyNobodyHasRated() {
        List<Candidate> roster = SquadFixtures.roster();
        assertNull(CricketLineUp.captainIn(picked(roster), roster));
    }

    @Test
    void withNoneChosenTheBestCaptainOfTheXiCaptains() {
        int captain = picked(SquadFixtures.roster()).xi().get(3);
        List<Candidate> roster = withCaptain(captain);
        Selection selection = picked(roster);
        assertEquals(captain, CricketLineUp.captainIn(selection, roster));
        assertEquals(roster.stream().filter(c -> c.player().id() == captain).findFirst().orElseThrow().player().name(),
                CricketLineUp.team(selection, roster, "Kent", 7, new Random(1)).captain().name());
    }
}
