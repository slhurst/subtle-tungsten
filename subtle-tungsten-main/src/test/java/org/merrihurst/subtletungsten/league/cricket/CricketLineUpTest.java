package org.merrihurst.subtletungsten.league.cricket;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.squad.Candidate;
import org.merrihurst.subtletungsten.league.squad.Selection;
import org.merrihurst.subtletungsten.league.squad.SquadFixtures;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.players.CaptaincyAttributes;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
    void theComputersOwnSideIsNeverRefused() {
        List<Candidate> roster = SquadFixtures.roster();
        assertEquals(Optional.empty(), CricketLineUp.INSTANCE.refusal(picked(roster), byId(roster)));
    }

    @Test
    void aSideWithoutAKeeperWhoKeepsWicketIsRefused() {
        List<Candidate> roster = SquadFixtures.roster();
        Selection selection = picked(roster);
        int batter = selection.xi().stream().filter(id -> !id.equals(selection.specialistId())
                && !Cricketer.player(byId(roster).get(id).player()).wicketkeeper()).findFirst().orElseThrow();
        Selection noKeeper = new Selection(selection.squad(), selection.xi(), batter);
        assertTrue(CricketLineUp.INSTANCE.refusal(noKeeper, byId(roster)).orElseThrow().contains("isn't a wicketkeeper"));
        Selection none = new Selection(selection.squad(), selection.xi(), null);
        assertEquals(Optional.of("An XI needs a wicketkeeper"), CricketLineUp.INSTANCE.refusal(none, byId(roster)));
    }

    private static Map<Integer, Candidate> byId(List<Candidate> roster) {
        return roster.stream().collect(Collectors.toMap(c -> c.player().id(), c -> c));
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
