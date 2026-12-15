package org.merrihurst.subtletungsten.model.players;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CaptainTest {

    private static List<Player> eleven() {
        return Players.numbered("P", 11, (i, b) -> b.keeper(i == 1).captaincy(60 + i, 60 + i));
    }

    @Test
    void aTeamNamesNoCaptainUnlessOneIsChosen() {
        assertNull(new Team(eleven(), "Side", 1).captain());
    }

    @Test
    void aCaptainMustBeInTheXi() {
        Team team = new Team(eleven(), "Side", 1);
        Player outsider = Players.named("Outsider").build();
        assertThrows(IllegalArgumentException.class, () -> team.captainedBy(outsider));
    }

    @Test
    void aTeamKeepsItsOwnCopyOfItsCaptain() {
        Team team = new Team(eleven(), "Side", 1);
        Team captained = team.captainedBy(team.players().get(3).withForm(9));
        assertSame(captained.players().get(3), captained.captain());
        assertEquals(0, captained.captain().form());
    }

    @Test
    void aCaptainCaptainsStillWhenEachPlayerIsChanged() {
        Team team = new Team(eleven(), "Side", 1).captainedBy(eleven().get(5));
        Team inForm = team.withEach(p -> p.withForm(3));
        assertEquals(team.captain(), inForm.captain());
        assertEquals(3, inForm.captain().form());
        assertEquals(team.wicketkeeper(), inForm.wicketkeeper());
    }

    @Test
    void theSelectorsChooseTheBestManagerAndTacticianSteadiestUnderPressure() {
        List<Player> players = new ArrayList<>(eleven());
        // The last of the eleven has the best captaincy, but the steadiest nerve wins out
        players.set(2, Players.named("Steady").batting(50).composure(70).captaincy(62, 62).build());
        assertEquals("Steady", Team.bestCaptain(players).name());
        assertEquals("P11", Team.bestCaptain(eleven()).name());
    }

    @Test
    void aSideNobodyHasRatedToCaptainHasNoBestCaptain() {
        assertNull(Team.bestCaptain(Players.numbered("U", 11, (i, b) -> b)));
    }

    @Test
    void aReplacedCaptainHandsOverToTheBestOfTheRest() {
        List<Player> players = eleven();
        Team team = new Team(players, "Side", 1).captainedBy(players.getLast());
        Player replacement = Players.named("Sub").captaincy(100, 100).build();

        Team replaced = team.withReplacement(players.getLast(), replacement);

        // The replacement has only just arrived, so the vice-captain is the next best of the others
        assertEquals("P10", replaced.captain().name());
        assertEquals(team.captain(), team.withReplacement(players.get(4), replacement).captain());
    }

    @Test
    void captaincyRatingsAreOutOf100() {
        assertThrows(IllegalArgumentException.class, () -> new CaptaincyAttributes(101, 50));
        assertThrows(IllegalArgumentException.class, () -> new CaptaincyAttributes(50, -1));
        assertEquals(CaptaincyAttributes.AVERAGE, Players.player("Anyone").captaincy());
    }
}
