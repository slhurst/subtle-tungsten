package org.merrihurst.subtletungsten.match;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MissedChance;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;

class CommentaryMemoryTest {

    private final Player cook = Players.named("Cook").build();
    private final Player amla = Players.named("Amla").build();
    private final Player rabada = Players.named("Rabada").build();
    private final Player curran = Players.named("Curran").build();

    private CommentaryMemory memory = memory(MatchType.TEST);

    private CommentaryMemory memory(MatchType type) {
        CommentaryMemory fresh = new CommentaryMemory(type, Player::name);
        fresh.startInnings();
        fresh.startOver();
        return fresh;
    }

    private BallResult runs(Player batter, int runs) {
        return new BallResult(runs, false, batter, null).withNonStriker(batter.equals(cook) ? amla : cook);
    }

    private BallResult out(Player batter) {
        return new BallResult(0, true, batter, WicketType.BOWLED).withNonStriker(amla);
    }

    private BallResult dropped(Player batter) {
        return BallResult.missedChance(batter, new MissedChance(WicketType.CAUGHT, curran)).withNonStriker(amla);
    }

    private String told(BallResult ball) {
        return memory.remember(ball, rabada, false);
    }

    private void dots(Player batter, int balls) {
        Collections.nCopies(balls, runs(batter, 0)).forEach(this::told);
    }

    private void nextOver(Player bowled) {
        memory.endOver(bowled);
        memory.startOver();
    }

    private void nextInnings() {
        memory.startInnings();
        memory.startOver();
    }

    @Test
    void theFirstBoundaryAfterALongWaitSaysHowLong() {
        told(runs(cook, 4));
        dots(cook, 39);
        assertEquals("Cook's first boundary in 40 balls", told(runs(cook, 4)));
    }

    @Test
    void aBoundarySoonAfterAnotherIsNothingNew() {
        told(runs(cook, 4));
        dots(cook, 38);
        assertNull(told(runs(cook, 4)));
    }

    @Test
    void aShortGameCountsAShorterWaitAsLong() {
        memory = memory(MatchType.TWENTY_OVER);
        dots(cook, 11);
        assertEquals("Cook finds a first boundary, from the 12th ball faced", told(runs(cook, 6)));
    }

    @Test
    void gettingOffTheMarkLateIsRemarkedOn() {
        dots(cook, 20);
        assertEquals("Cook is off the mark at last, from the 21st ball", told(runs(cook, 1)));
    }

    @Test
    void boundariesInARowAndInAnOverAreCounted() {
        assertNull(told(runs(cook, 4)));
        assertNull(told(runs(cook, 4)));
        assertEquals("Three boundaries in a row for Cook", told(runs(cook, 6)));
        told(runs(cook, 1));
        assertEquals("That's the 4th boundary of the over", told(runs(amla, 4)));
    }

    @Test
    void wicketsOffSuccessiveDeliveriesMakeAHatTrick() {
        dots(cook, 1);
        assertNull(told(out(cook)));
        assertEquals("Rabada is on a hat-trick", told(out(amla)));
        // Across the end of the over, and with another bowler's over in between
        nextOver(rabada);
        memory.remember(runs(cook, 1), curran, true);
        nextOver(curran);
        assertEquals("A hat-trick for Rabada!", told(out(curran)));
    }

    @Test
    void theBallThatMissesTheHatTrickSaysSo() {
        told(out(cook));
        told(out(amla));
        assertEquals("No hat-trick for Rabada", told(runs(curran, 0)));
    }

    @Test
    void aRunOutDoesNotCountTowardsTheBowlersWickets() {
        told(out(cook));
        told(BallResult.runOut(0, amla, false).withNonStriker(curran));
        assertNull(told(runs(curran, 0)));
    }

    @Test
    void aBatterFirstBallIsAGoldenDuck() {
        assertEquals("A golden duck for Cook", told(out(cook)));
    }

    @Test
    void aSecondNoughtIsAPair() {
        dots(cook, 3);
        told(out(cook));
        nextInnings();
        dots(cook, 2);
        assertEquals("A pair for Cook", told(out(cook)));
    }

    @Test
    void theBowlerWhoHadTheBatterBeforeIsRecalledWhenTheyMeetAndWhenTheyDoItAgain() {
        told(runs(cook, 4));
        told(out(cook));
        nextInnings();
        assertEquals("Rabada had Cook in the first innings", told(runs(cook, 1)));
        assertNull(told(runs(cook, 1)));
        assertEquals("Rabada gets Cook again, as in the first innings", told(out(cook)));
    }

    @Test
    void aDroppedCatchIsCountedAgainstWhatItCost() {
        told(runs(cook, 4));
        told(dropped(cook));
        told(runs(cook, 6));
        assertEquals("Cook was let off on 4, and it cost 6 runs", told(out(cook)));
    }

    @Test
    void aSecondDropIsASecondReprieveOfTheSameBatter() {
        assertNull(told(dropped(cook)));
        assertEquals("That's Cook's 2nd life", told(dropped(cook)));
    }

    @Test
    void appealsPileUpOverAnOver() {
        BallResult appealed = runs(cook, 0)
                .withAppeal(new Appeal(WicketType.LBW, null, false, false, 0, Appeal.Status.NOT_REVIEWED));
        assertNull(told(appealed));
        assertEquals("That's the 2nd big appeal of the over", told(appealed));
    }

    @Test
    void aBowlerComingBackIsRemindedOfTheirLastOver() {
        told(runs(cook, 6));
        told(runs(amla, 6));
        told(runs(cook, 4));
        nextOver(rabada);
        assertEquals("Rabada went for 16 last over", memory.remember(runs(cook, 0), rabada, true));
    }

    @Test
    void twoWicketsInTheLastOverAreRecalled() {
        told(out(cook));
        told(runs(amla, 0));
        told(out(amla));
        nextOver(rabada);
        assertEquals("Rabada took two wickets last over", memory.remember(runs(curran, 0), rabada, true));
    }
}
