package org.merrihurst.subtletungsten.model;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.merrihurst.subtletungsten.model.players.Players;

import static org.junit.jupiter.api.Assertions.*;

class BallResultTest {

    private static final Player BATTER = Players.player("A");

    @Test
    void runsOffTheBatAreAllTheBattersAndTheBowlers() {
        BallResult four = new BallResult(4, false, BATTER, null);
        assertTrue(four.isLegal());
        assertTrue(four.faced());
        assertEquals(4, four.batterRuns());
        assertEquals(0, four.extraRuns());
        assertEquals(4, four.bowlerRuns());
        assertEquals(4, four.runsRun());
    }

    @Test
    void aWideIsBowledAgainAndNotFaced() {
        BallResult wide = BallResult.extra(Extra.WIDE, 2, BATTER);
        assertFalse(wide.isLegal());
        assertFalse(wide.faced());
        assertEquals(0, wide.batterRuns());
        assertEquals(2, wide.extraRuns());
        assertEquals(2, wide.bowlerRuns());
        assertEquals(1, wide.runsRun(), "the penalty isn't run");
    }

    @Test
    void theBatterScoresOffANoBallButItIsBowledAgain() {
        BallResult noBall = BallResult.extra(Extra.NO_BALL, 7, BATTER);
        assertFalse(noBall.isLegal());
        assertTrue(noBall.faced());
        assertEquals(6, noBall.batterRuns());
        assertEquals(1, noBall.extraRuns());
        assertEquals(7, noBall.bowlerRuns());
        assertEquals(6, noBall.runsRun());
    }

    @Test
    void byesAndLegByesCountButAreNobodysRuns() {
        for (Extra extra : new Extra[]{Extra.BYE, Extra.LEG_BYE}) {
            BallResult ball = BallResult.extra(extra, 3, BATTER);
            assertTrue(ball.isLegal());
            assertTrue(ball.faced());
            assertEquals(0, ball.batterRuns());
            assertEquals(3, ball.extraRuns());
            assertEquals(0, ball.bowlerRuns());
            assertEquals(3, ball.runsRun());
        }
    }

    @Test
    void aWideOrNoBallCostsAtLeastThePenalty() {
        assertThrows(IllegalArgumentException.class, () -> BallResult.extra(Extra.WIDE, 0, BATTER));
        assertThrows(IllegalArgumentException.class, () -> BallResult.extra(Extra.NO_BALL, 0, BATTER));
        assertEquals(0, BallResult.extra(Extra.BYE, 0, BATTER).runs());
    }

    @Test
    void addingAFielderKeepsTheExtra() {
        Player fielder = Players.player("F");
        BallResult ball = BallResult.extra(Extra.LEG_BYE, 1, BATTER).withFielder(fielder);
        assertEquals(Extra.LEG_BYE, ball.extra());
        assertEquals(fielder, ball.fielder());
    }

    @Test
    void onlyLegalBallsCountTowardsTheOver() {
        PartOver partOver = new PartOver(BATTER, ImmutableList.of(BallResult.extra(Extra.WIDE, 1, BATTER),
                BallResult.extra(Extra.NO_BALL, 1, BATTER), BallResult.extra(Extra.BYE, 1, BATTER),
                new BallResult(0, false, BATTER, null)), BATTER, null);
        assertEquals(2, partOver.legalBalls());
    }

    @Test
    void theStrikerIsOutUnlessTheNonStrikerIsRunOut() {
        Player other = Players.player("B");
        assertNull(new BallResult(1, false, BATTER, null).withNonStriker(other).dismissed());
        assertEquals(BATTER, new BallResult(0, true, BATTER, WicketType.CAUGHT).withNonStriker(other).dismissed());
        assertEquals(BATTER, BallResult.runOut(1, BATTER, false).withNonStriker(other).dismissed());
        BallResult nonStrikerOut = BallResult.runOut(2, BATTER, true);
        assertThrows(IllegalStateException.class, nonStrikerOut::dismissed, "not known until the non-striker is filled in");
        assertEquals(other, nonStrikerOut.withNonStriker(other).withFielder(BATTER).dismissed());
        assertEquals(2, nonStrikerOut.batterRuns(), "the runs completed are the striker's");
    }

    @Test
    void onlyARunOutCanDismissTheNonStriker() {
        assertThrows(IllegalArgumentException.class,
                () -> new BallResult(0, true, BATTER, WicketType.CAUGHT, null, null, null, true, null));
    }

    @Test
    void extrasHaveScorecardSymbols() {
        assertEquals("wd", Extra.WIDE.symbol());
        assertEquals("nb", Extra.NO_BALL.symbol());
        assertEquals("b", Extra.BYE.symbol());
        assertEquals("lb", Extra.LEG_BYE.symbol());
    }

    @Test
    void aMissedChanceIsADotBallThatRemembersWhoLetItGo() {
        Player batter = Players.player("Batter");
        Player other = Players.player("Other");
        MissedChance dropped = new MissedChance(WicketType.CAUGHT, other);
        BallResult ball = BallResult.missedChance(batter, dropped).withNonStriker(other);

        assertEquals(dropped, ball.missed(), "kept when the non-striker is filled in");
        assertEquals(dropped, ball.withFielder(null).missed());
        assertEquals(0, ball.runs());
        assertFalse(ball.wicket());
        assertTrue(ball.isLegal() && ball.faced());
    }

    @Test
    void onlyACatchOrAStumpingCanBeMissedAndNeverOnAWicket() {
        Player fielder = Players.player("Fielder");
        assertThrows(IllegalArgumentException.class, () -> new MissedChance(WicketType.RUN_OUT, fielder));
        assertThrows(IllegalArgumentException.class, () -> new BallResult(0, true, fielder, WicketType.BOWLED, null,
                null, null, false, new MissedChance(WicketType.STUMPED, fielder)));
    }

    @Test
    void whereTheBallWentIsKeptAsTheRestIsFilledIn() {
        Shot shot = new Shot(60, 40, false, Position.COVER);
        BallResult ball = new BallResult(1, false, BATTER, null).withShot(shot);
        assertEquals(shot, ball.withNonStriker(BATTER).withFielder(null).withTrajectory(null).shot());
        assertNull(new BallResult(1, false, BATTER, null).shot(), "not modelled");
    }

    @Test
    void aFumbleAddsItsRunsToTheBattersAndKeepsTheRest() {
        Player fielder = Players.player("F");
        BallResult single = new BallResult(1, false, BATTER, null).withShot(Shot.NOWHERE);
        BallResult five = single.withFumble(new Fumble(Fumble.Kind.OVERTHROW, fielder, 4));

        assertEquals(5, five.runs());
        assertEquals(5, five.batterRuns());
        assertEquals(Shot.NOWHERE, five.shot());
        assertTrue(five.fumble().toTheRope());
        assertEquals(five, five.withNonStriker(null));
        assertFalse(new Fumble(Fumble.Kind.MISFIELD, fielder, 4).toTheRope());
        assertFalse(new Fumble(Fumble.Kind.OVERTHROW, fielder, 1).toTheRope());
    }

    @Test
    void onlyRunsOffTheBatCanBeFumbled() {
        Fumble fumble = new Fumble(Fumble.Kind.MISFIELD, Players.player("F"), 1);
        assertThrows(IllegalArgumentException.class,
                () -> new BallResult(0, true, BATTER, WicketType.BOWLED).withFumble(fumble));
        assertThrows(IllegalArgumentException.class, () -> BallResult.extra(Extra.BYE, 1, BATTER).withFumble(fumble));
        assertThrows(IllegalArgumentException.class, () -> new BallResult(0, false, BATTER, null, null, null, null,
                false, null, null, null, null, null, fumble));
        assertThrows(IllegalArgumentException.class, () -> new Fumble(Fumble.Kind.MISFIELD, Players.player("F"), 0));
        assertThrows(NullPointerException.class, () -> new Fumble(null, Players.player("F"), 1));
    }

    @Test
    void aShortRunCostsARunButNotTheEndsTheyRanTo() {
        BallResult ball = new BallResult(2, false, null, null).withRareCall(RareCall.SHORT_RUN);
        assertEquals(1, ball.runs());
        assertEquals(1, ball.batterRuns());
        assertEquals(1, ball.bowlerRuns());
        assertEquals(2, ball.runsRun(), "they ran two, so the same batter is on strike");
        assertTrue(ball.ranShort());
    }

    @Test
    void penaltyRunsAreExtrasNobodyRanOrBowled() {
        for (RareCall call : new RareCall[]{RareCall.HELMET_STRUCK, RareCall.FIELDER_ON_PITCH}) {
            BallResult ball = new BallResult(0, false, null, null).withRareCall(call);
            assertEquals(5, ball.runs());
            assertEquals(5, ball.penaltyRuns());
            assertEquals(0, ball.batterRuns());
            assertEquals(0, ball.bowlerRuns());
            assertEquals(0, ball.runsRun());
            assertTrue(ball.isLegal(), "the ball counts");
        }
    }

    @Test
    void runsRunShortOnPurposeDontCount() {
        BallResult ball = new BallResult(3, false, null, null).withRareCall(RareCall.DELIBERATE_SHORT_RUN);
        assertEquals(0, ball.runs());
        assertEquals(0, ball.runsRun(), "they go back to where they started");
        assertEquals(0, ball.penaltyRuns(), "the five aren't the batting side's");
    }

    @Test
    void nothingRareIsCalledOnAWicketOrAnExtra() {
        BallResult out = new BallResult(0, true, null, WicketType.BOWLED);
        assertThrows(IllegalArgumentException.class, () -> out.withRareCall(RareCall.HELMET_STRUCK));
        BallResult byes = BallResult.extra(Extra.BYE, 2, null);
        assertThrows(IllegalArgumentException.class, () -> byes.withRareCall(RareCall.SHORT_RUN));
        BallResult dot = new BallResult(1, false, null, null);
        assertThrows(IllegalArgumentException.class, () -> dot.withRareCall(RareCall.SHORT_RUN), "one can't be short");
        BallResult four = new BallResult(4, false, null, null);
        assertThrows(IllegalArgumentException.class, () -> four.withRareCall(RareCall.SHORT_RUN), "nor a boundary");
    }
}
