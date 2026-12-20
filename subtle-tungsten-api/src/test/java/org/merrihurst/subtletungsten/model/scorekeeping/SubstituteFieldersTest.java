package org.merrihurst.subtletungsten.model.scorekeeping;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SubstituteFieldersTest {

    private static final Team BATTING = Teams.numbered("Batting", 1, "A");
    private static final Team NUMBERED = Teams.numbered("Fielding", 2, "B", (i, b) -> i == 5 ? b.keeper() : b);
    private static final Team FIELDING = new Team(NUMBERED.players(), "Fielding", 2, NUMBERED.players().get(4));
    private static final Player SUB = Players.player("Sub One");
    private static final Player SECOND_SUB = Players.player("Sub Two");

    private static Player fielder(int number) {
        return FIELDING.players().get(number - 1);
    }

    private static Innings innings() {
        return new Innings(FIELDING, BATTING, _ -> false, MatchType.FIFTY_OVER)
                .withSubstitutes(List.of(SUB, SECOND_SUB));
    }

    private static Over over(Player bowler) {
        ImmutableList.Builder<BallResult> balls = ImmutableList.builder();
        for (int i = 0; i < 6; i++) {
            balls.add(new BallResult(0, false, BATTING.players().getFirst(), null));
        }
        return new Over(bowler, balls.build(), BATTING.players().getFirst(), BATTING.players().get(1));
    }

    @Test
    void aSideWithNobodyHurtFieldsItsXI() {
        assertSame(FIELDING, innings().getFieldingTeam());
    }

    @Test
    void aSubstituteFieldsForSomeoneHurtBeforeTheInnings() {
        Innings innings = innings();
        innings.injure(fielder(9));
        Team fielding = innings.getFieldingTeam();
        assertTrue(fielding.players().contains(SUB));
        assertFalse(fielding.players().contains(fielder(9)));
        assertEquals(FIELDING.wicketkeeper(), fielding.wicketkeeper());
        assertSame(FIELDING, innings.getBowlingTeam(), "but nobody bowls who isn't in the XI");
    }

    @Test
    void aBowlerWhoBreaksDownIsFieldedForOnlyAfterTheirLastOver() {
        Innings innings = innings();
        innings.addOver(over(fielder(10)));
        innings.addOver(over(fielder(11)));
        innings.addOver(over(fielder(10)));
        innings.injure(fielder(10));
        innings.addOver(over(fielder(11)));
        for (int overs = 0; overs <= 2; overs++) {
            assertTrue(innings.fieldingSide(overs).players().contains(fielder(10)), "they field over " + overs);
        }
        assertTrue(innings.fieldingSide(3).players().contains(SUB));
        assertTrue(innings.getFieldingTeam().players().contains(SUB));
    }

    @Test
    void theFirstToLeaveHasTheFirstSubstitute() {
        Innings innings = innings();
        innings.addOver(over(fielder(10)));
        innings.injure(fielder(10));
        innings.injure(fielder(8));
        Team fielding = innings.getFieldingTeam();
        assertEquals(SUB, fielding.players().get(7), "the one hurt before the innings left first");
        assertEquals(SECOND_SUB, fielding.players().get(9));
    }

    @Test
    void withoutSubstitutesTheHurtFieldOn() {
        Innings innings = new Innings(FIELDING, BATTING, _ -> false, MatchType.FIFTY_OVER)
                .withSubstitutes(List.of(SUB));
        innings.injure(fielder(8));
        innings.injure(fielder(9));
        assertTrue(innings.getFieldingTeam().players().contains(fielder(9)), "there's only one substitute");
        Innings none = new Innings(FIELDING, BATTING, _ -> false, MatchType.FIFTY_OVER);
        none.injure(fielder(8));
        assertSame(FIELDING, none.getFieldingTeam());
    }

    @Test
    void aHurtKeeperKeepsWicket() {
        Innings innings = innings();
        innings.injure(FIELDING.wicketkeeper());
        assertSame(FIELDING, innings.getFieldingTeam());
    }

    @Test
    void aCopyFieldsTheSameSubstitutes() {
        Innings innings = innings();
        innings.injure(fielder(9));
        assertEquals(innings.getFieldingTeam(), innings.copyAt(0, null, _ -> false).getFieldingTeam());
        assertEquals(List.of(SUB, SECOND_SUB), innings.copyAt(0, null, _ -> false).getSubstitutes());
    }

    @Test
    void aSubstitutesCatchIsSaidToBeTheirs() {
        Player bowler = fielder(11);
        BallResult caught = new BallResult(0, true, BATTING.players().getFirst(), WicketType.CAUGHT, SUB, null);
        assertEquals("c sub (Sub One) b " + bowler.name(), Scorecard.dismissal(caught, bowler, FIELDING));
        assertEquals("c Sub One b " + bowler.name(), Scorecard.dismissal(caught, bowler));
        BallResult runOut = BallResult.runOut(0, BATTING.players().getFirst(), false).withFielder(SUB);
        assertEquals("run out (sub (Sub One))", Scorecard.dismissal(runOut, bowler, FIELDING));
        BallResult byTheXI = new BallResult(0, true, BATTING.players().getFirst(), WicketType.CAUGHT, fielder(3),
                null);
        assertEquals("c " + fielder(3).name() + " b " + bowler.name(), Scorecard.dismissal(byTheXI, bowler, FIELDING));
    }
}
