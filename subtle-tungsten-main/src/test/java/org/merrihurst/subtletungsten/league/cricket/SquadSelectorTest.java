package org.merrihurst.subtletungsten.league.cricket;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.squad.Candidate;
import org.merrihurst.career.squad.Selection;
import org.merrihurst.career.squad.SquadFixtures;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Squad;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SquadSelectorTest {
    private static List<Candidate> change(Predicate<LeaguePlayer> who, UnaryOperator<Candidate> how) {
        return SquadFixtures.roster().stream().map(c -> who.test(c.player()) ? how.apply(c) : c).toList();
    }

    private static Selection select(List<Candidate> roster) {
        return SquadSelector.select(roster, SquadFixtures.fixture(CricketFormats.FOUR_DAY));
    }

    @Test
    void picksAKeeperFiveBowlersAndTheBestBatters() {
        Selection selection = select(SquadFixtures.roster());
        assertEquals(11, selection.xi().size());
        assertEquals(Squad.MAX_PLAYERS, selection.squad().size());
        assertEquals(1, selection.specialistId());
        assertTrue(selection.xi().containsAll(List.of(11, 12, 13, 14, 18, 3, 4, 5, 6, 7)), selection.toString());
        assertEquals(3, selection.xi().getFirst());
    }

    @Test
    void buildsTheSquadAndTeamTheEnginePlays() {
        List<Candidate> roster = SquadFixtures.roster();
        Selection selection = select(roster);
        Squad squad = CricketLineUp.matchSquad(selection, roster, "Kent", 7);
        assertEquals(selection.squad().size(), squad.players().size());
        assertEquals(11, squad.defaultXi().size());
        Team team = CricketLineUp.team(selection, roster, "Kent", 7, new Random(1));
        assertEquals("Player 1", team.wicketkeeper().name());
        assertEquals("Player 3", team.players().getFirst().name());
        assertTrue(team.players().stream().anyMatch(p -> p.form() != 0));
    }

    @Test
    void picksForStaminaInFourDayCricketAndTheDeathInTheShorterFormats() {
        BowlingAttributes stayer = new BowlingAttributes(60).withStaminaAndDeath(80, 50);
        assertEquals(20 * SquadSelector.STAMINA_SHARE, SquadSelector.style(stayer, CricketFormats.FOUR_DAY), 1e-9);
        assertEquals(-10 * SquadSelector.DEATH_SHARE, SquadSelector.style(stayer, CricketFormats.ONE_DAY), 1e-9);
        assertEquals(-10 * SquadSelector.DEATH_SHARE, SquadSelector.style(stayer, CricketFormats.T20), 1e-9);
        for (CompetitionFormat format : CricketFormats.ALL) {
            assertEquals(0, SquadSelector.style(new BowlingAttributes(60), format), format.toString());
        }
    }

    @Test
    void restsATiredBowler() {
        Selection selection = select(change(p -> p.id() == 11, c -> SquadFixtures.candidate(c.player(), 80, true)));
        assertFalse(selection.xi().contains(11));
        assertTrue(selection.xi().contains(15));
    }

    @Test
    void playsNoMoreThanTwoOverseas() {
        Selection selection = select(change(p -> p.id() >= 11 && p.id() <= 15, c -> {
            LeaguePlayer p = c.player();
            return SquadFixtures.candidate(new LeaguePlayer(p.id(), p.athlete(), p.age(), "Australian", true, 80), 0,
                    true);
        }));
        assertEquals(2, selection.xi().stream().filter(id -> id >= 11 && id <= 15).count());
        assertEquals(11, selection.xi().size());
    }

    @Test
    void playsAThirdOverseasPlayerWhenTheLeagueAllowsIt() {
        List<Candidate> roster = change(p -> p.id() >= 11 && p.id() <= 15, c -> {
            LeaguePlayer p = c.player();
            return SquadFixtures.candidate(new LeaguePlayer(p.id(), p.athlete(), p.age(), "Australian", true, 80), 0,
                    true);
        });
        Selection selection = SquadSelector.select(roster, SquadFixtures.fixture(CricketFormats.FOUR_DAY), 3);
        assertEquals(3, selection.xi().stream().filter(id -> id >= 11 && id <= 15).count());
    }

    @Test
    void leavesOutTheInjuredAndUnavailable() {
        List<Candidate> roster = change(p -> p.id() == 3 || p.id() == 1, c -> c.player().id() == 3
                ? new Candidate(c.player(), c.condition().injuredFor(3), true)
                : new Candidate(c.player(), c.condition(), false));
        Selection selection = select(roster);
        assertFalse(selection.xi().contains(3));
        assertFalse(selection.xi().contains(1));
        assertEquals(2, selection.specialistId());
        assertEquals(Squad.MAX_PLAYERS, selection.squad().size());
        assertFalse(selection.squad().contains(3));
    }

    @Test
    void callsOnPartTimersBeforeTheInjuredWhenShort() {
        // Only players 1 to 8 are ready; 9 to 13 can't make it and the rest are hurt
        List<Candidate> roster = change(p -> p.id() > 8, c -> c.player().id() <= 13
                ? new Candidate(c.player(), c.condition(), false)
                : new Candidate(c.player(), c.condition().injuredFor(c.player().id()), true));
        Selection selection = select(roster);
        assertEquals(11, selection.xi().size());
        assertTrue(selection.xi().stream().allMatch(id -> id <= 13), selection.toString());
        assertEquals(Squad.MIN_PLAYERS, selection.squad().size());
    }

    @Test
    void needsAKeeperAndElevenWhoCanPlay() {
        List<Candidate> noKeeper = SquadFixtures.roster().stream().skip(2).toList();
        assertThrows(IllegalStateException.class, () -> select(noKeeper));
        List<Candidate> tooFew = SquadFixtures.roster().subList(0, 10);
        assertThrows(IllegalStateException.class, () -> select(tooFew));
    }

    @Test
    void picksWithoutASpinnerIfThereIsNone() {
        List<Candidate> roster = new ArrayList<>(SquadFixtures.roster());
        roster.removeIf(c -> Cricketer.player(c.player()).bowlingAttributes().style() == BowlingStyle.FINGER_SPIN);
        for (CompetitionFormat format : CricketFormats.ALL) {
            Selection selection = SquadSelector.select(roster, SquadFixtures.fixture(format));
            assertTrue(selection.xi().containsAll(List.of(11, 12, 13, 14, 15)));
        }
    }
}
