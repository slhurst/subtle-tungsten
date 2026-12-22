package org.merrihurst.subtletungsten.league.cricket;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.Career;
import org.merrihurst.career.Worlds;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.squad.LineUp;
import org.merrihurst.subtletungsten.league.cricket.rules.Rule;
import org.merrihurst.subtletungsten.league.cricket.rules.RuleChange;
import org.merrihurst.subtletungsten.league.cricket.rules.Rulebook;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.squad.Candidate;
import org.merrihurst.career.squad.Selection;
import org.merrihurst.career.squad.SquadFixtures;
import org.merrihurst.subtletungsten.model.players.CaptaincyAttributes;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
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

    @Test
    void theSeasonsLimitOfOverseasPlayersIsTheLeagues() {
        List<Candidate> roster = SquadFixtures.roster().stream().map(c -> {
            LeaguePlayer p = c.player();
            return p.id() < 11 || p.id() > 15 ? c : new Candidate(new LeaguePlayer(p.id(), p.athlete(), p.age(),
                    "Australian", true, p.potential()), c.condition(), c.available());
        }).toList();
        Career career = Worlds.founded();
        assertSame(CricketLineUp.INSTANCE, CricketLineUp.INSTANCE.forSeason(career));
        LineUp three = CricketLineUp.INSTANCE.forSeason(career.withExtension(Rulebook.EXTENSION,
                Rulebook.EMPTY.with(new RuleChange(career.season(), Rule.OVERSEAS, 2, 3))));
        Selection picked = three.select(roster, SquadFixtures.fixture(CricketFormats.ONE_DAY));
        assertEquals(3, picked.xi().stream().filter(id -> id >= 11 && id <= 15).count());
        assertEquals(Optional.empty(), three.refusal(picked, byId(roster)));
        assertEquals(Optional.of("An XI has at most 2 overseas players"),
                CricketLineUp.INSTANCE.refusal(picked, byId(roster)));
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
