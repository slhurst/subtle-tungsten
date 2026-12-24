package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.Wind;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;

import static org.junit.jupiter.api.Assertions.*;

class BreezeTest {

    private static final BowlingAttributes QUICK = bowling(BowlingArm.RIGHT, BowlingStyle.FAST);
    private static final BowlingAttributes LEFT_ARM_QUICK = bowling(BowlingArm.LEFT, BowlingStyle.FAST);
    private static final BowlingAttributes SPINNER = bowling(BowlingArm.RIGHT, BowlingStyle.FINGER_SPIN);

    private static BowlingAttributes bowling(BowlingArm arm, BowlingStyle style) {
        return new BowlingAttributes(70, arm, style, 70);
    }

    @Test
    void aWindBehindTheBowlerAtOneEndIsInTheirFaceAtTheOther() {
        Wind towardsA = new Wind(10, 0);
        assertEquals(10, Breeze.of(towardsA, End.A).behind(), 1e-9);
        assertEquals(-10, Breeze.of(towardsA, End.B).behind(), 1e-9);
        assertSame(Breeze.NONE, Breeze.of(Wind.CALM, End.A));
    }

    @Test
    void acrossIsFromTheBowlersLeftToTheirRight() {
        // A ball bowled towards A has a right-hander's off side, the bowler's left, towards bearing 90
        assertEquals(-10, Breeze.of(new Wind(10, 90), End.A).across(), 1e-9);
        assertEquals(10, Breeze.of(new Wind(10, 90), End.B).across(), 1e-9);
    }

    @Test
    void quicksLikeItBehindThemAndSpinnersInTheirFace() {
        Breeze behind = new Breeze(12, 0);
        Breeze against = new Breeze(-12, 0);
        assertTrue(behind.rating(QUICK, 30) > 0 && against.rating(QUICK, 30) < 0);
        assertTrue(behind.rating(SPINNER, 30) < 0 && against.rating(SPINNER, 30) > 0);
        assertEquals(0, behind.rating(QUICK, 30) + against.rating(QUICK, 30), 1e-9, "what one end gives the other takes");
        assertTrue(behind.endPreference(QUICK, 30) > 2 * behind.rating(QUICK, 30), "the tiring counts for a captain");
        assertEquals(0, Breeze.NONE.rating(QUICK, 0));
        assertEquals(0, Breeze.NONE.endPreference(SPINNER, 0));
    }

    @Test
    void aCrossBreezeHelpsTheSwingItBlowsWithAndHindersTheOther() {
        Breeze toTheLeft = new Breeze(0, -15);
        assertTrue(toTheLeft.rating(QUICK, 0) > 0, "right-armers swing it to their left");
        assertEquals(-toTheLeft.rating(QUICK, 0), toTheLeft.rating(LEFT_ARM_QUICK, 0), 1e-9);
        assertTrue(toTheLeft.rating(QUICK, 15) < toTheLeft.rating(QUICK, 0), "an older ball swings less");
        assertTrue(toTheLeft.rating(QUICK, 60) < 0, "one that reverses goes the other way");
        assertEquals(0, toTheLeft.rating(SPINNER, 0), 1e-9);
        assertTrue(toTheLeft.swing(QUICK, 0) > 1 && toTheLeft.swing(LEFT_ARM_QUICK, 0) < 1);
        assertEquals(1, Breeze.NONE.swing(QUICK, 0));
    }

    @Test
    void runningIntoTheWindTakesMoreOutOfTheQuicksOnly() {
        assertTrue(new Breeze(-12, 0).effort(BowlingStyle.FAST) > 1);
        assertTrue(new Breeze(12, 0).effort(BowlingStyle.FAST) < 1);
        assertEquals(1, new Breeze(-12, 0).effort(BowlingStyle.WRIST_SPIN));
        assertEquals(1, Breeze.NONE.effort(BowlingStyle.FAST));
    }
}
