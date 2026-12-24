package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.PlayingLight;
import org.merrihurst.subtletungsten.model.Wind;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;

import static org.merrihurst.subtletungsten.model.PlayingLight.ORDINARY;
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
        assertTrue(behind.rating(QUICK, 30, ORDINARY) > 0 && against.rating(QUICK, 30, ORDINARY) < 0);
        assertTrue(behind.rating(SPINNER, 30, ORDINARY) < 0 && against.rating(SPINNER, 30, ORDINARY) > 0);
        assertEquals(0, behind.rating(QUICK, 30, ORDINARY) + against.rating(QUICK, 30, ORDINARY), 1e-9,
                "what one end gives the other takes");
        assertTrue(behind.endPreference(QUICK, 30, ORDINARY) > 2 * behind.rating(QUICK, 30, ORDINARY),
                "the tiring counts for a captain");
        assertEquals(0, Breeze.NONE.rating(QUICK, 0, ORDINARY));
        assertEquals(0, Breeze.NONE.endPreference(SPINNER, 0, ORDINARY));
    }

    @Test
    void aCrossBreezeHelpsTheSwingItBlowsWithAndHindersTheOther() {
        Breeze toTheLeft = new Breeze(0, -15);
        assertTrue(toTheLeft.rating(QUICK, 0, ORDINARY) > 0, "right-armers swing it to their left");
        assertEquals(-toTheLeft.rating(QUICK, 0, ORDINARY), toTheLeft.rating(LEFT_ARM_QUICK, 0, ORDINARY), 1e-9);
        assertTrue(toTheLeft.rating(QUICK, 15, ORDINARY) < toTheLeft.rating(QUICK, 0, ORDINARY), "an older ball swings less");
        assertTrue(toTheLeft.rating(QUICK, 60, ORDINARY) < 0, "one that reverses goes the other way");
        assertEquals(0, toTheLeft.rating(SPINNER, 0, ORDINARY), 1e-9);
        assertTrue(toTheLeft.swing(QUICK, 0, ORDINARY) > 1 && toTheLeft.swing(LEFT_ARM_QUICK, 0, ORDINARY) < 1);
        assertEquals(1, Breeze.NONE.swing(QUICK, 0, ORDINARY));
    }

    @Test
    void anOldPinkBallDoesNotReverseSoTheWindStillHelpsItTheUsualWay() {
        Breeze toTheLeft = new Breeze(0, -15);
        for (PlayingLight light : PlayingLight.values()) {
            assertEquals(light == ORDINARY, toTheLeft.swing(QUICK, 60, light) < 1, light + " swing");
            assertEquals(light == ORDINARY, toTheLeft.rating(QUICK, 60, light) < 0, light + " rating");
            assertEquals(toTheLeft.rating(QUICK, 5, ORDINARY), toTheLeft.rating(QUICK, 5, light), 1e-9,
                    "the lights are PinkBall's to count");
        }
    }

    @Test
    void runningIntoTheWindTakesMoreOutOfTheQuicksOnly() {
        assertTrue(new Breeze(-12, 0).effort(BowlingStyle.FAST) > 1);
        assertTrue(new Breeze(12, 0).effort(BowlingStyle.FAST) < 1);
        assertEquals(1, new Breeze(-12, 0).effort(BowlingStyle.WRIST_SPIN));
        assertEquals(1, Breeze.NONE.effort(BowlingStyle.FAST));
    }
}
