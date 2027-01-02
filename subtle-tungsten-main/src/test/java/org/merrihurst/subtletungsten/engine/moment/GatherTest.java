package org.merrihurst.subtletungsten.engine.moment;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.moment.Flight.Gather;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Each way a ball played for less than a boundary is picked up, one at a time: {@link MomentDirectorTest} has what
 * the scripts they end up in show.
 */
class GatherTest {

    private static final int HIT_MS = 1_000;

    /** Where the bat meets the ball, and where one hit square for thirty metres stops or comes down. */
    private static final Vec MET = square(0);
    private static final Vec THIRTY_M = square(30);

    /** How long a ball takes from the grass to the hand, and the longest it's shown in one before it's thrown in. */
    private static final int PICK_UP_MS = 350;
    private static final int HELD_AT_MOST_MS = 900;

    /** How soon after the batters are home a throw may get to the stumps, and how much later than that at most. */
    private static final int HOME_FIRST_MS = 100;
    private static final int LATEST_THROW_MS = 600;

    /** A fielder on the ball's line, who can cut it off early, and one who has eight metres to come to it. */
    private static final Vec ON_THE_LINE = Vec.onGround(20, Vec.CREASE_Z);
    private static final Vec OFF_THE_LINE = Vec.onGround(24, Vec.CREASE_Z + 8);

    @Test
    void ballAlongTheGroundIsCutOffWhereTheFielderFirstGetsToIt() {
        Gather gather = Gather.of(false, MET, THIRTY_M, ON_THE_LINE, HIT_MS, null);

        assertTrue(gather.shown());
        assertTrue(gather.atMs() < gather.stopsMs(), "it's still rolling");
        // They came in to meet it, on its line
        assertTrue(gather.at().x() > 5 && gather.at().x() < 20, "met at " + gather.at());
        assertEquals(Vec.CREASE_Z, gather.at().z(), 1e-9);
    }

    @Test
    void ballWithNoRunToStopIsKept() {
        assertFalse(Gather.of(false, MET, THIRTY_M, ON_THE_LINE, HIT_MS, null).thrown());
    }

    @Test
    void ballHitInTheAirIsPickedUpWhereItComesDown() {
        Gather gather = Gather.of(true, MET, THIRTY_M, Vec.onGround(28, Vec.CREASE_Z + 3), HIT_MS, null);

        assertTrue(gather.shown());
        assertEquals(THIRTY_M, gather.at());
        assertEquals(gather.stopsMs(), gather.atMs());
    }

    @Test
    void ballThatStopsBeforeTheFielderGetsToItIsPickedUpWhereItStopped() {
        Vec stops = square(5);
        Gather gather = Gather.of(false, MET, stops, Vec.onGround(6.5, Vec.CREASE_Z), HIT_MS, null);

        assertTrue(gather.shown());
        assertEquals(stops, gather.at());
        assertTrue(gather.atMs() > gather.stopsMs(), "it had stopped");
    }

    @Test
    void ballCutOffWithARunToStopIsThrownInOnceItIsInTheHand() {
        Gather gather = Gather.of(false, MET, THIRTY_M, OFF_THE_LINE, HIT_MS, running(1));

        assertTrue(gather.shown());
        assertTrue(gather.atMs() < gather.stopsMs(), "it's still rolling");
        assertTrue(gather.thrown());
        assertTrue(inHandMs(gather) >= 0 && inHandMs(gather) <= HELD_AT_MOST_MS, "held for " + inHandMs(gather));
    }

    /** Nobody was run out, so a ball that would be in a hand long before the batters were home got past instead. */
    @Test
    void ballThatCouldBeCutOffLongBeforeTheBattersAreHomeIsFetchedFromWhereItStops() {
        Gather unhurried = Gather.of(false, MET, THIRTY_M, ON_THE_LINE, HIT_MS, null);
        Gather gather = Gather.of(false, MET, THIRTY_M, ON_THE_LINE, HIT_MS, running(1));

        assertTrue(unhurried.at().x() < 20, "they could have cut it off");
        assertEquals(THIRTY_M, gather.at());
        assertEquals(unhurried.stopsMs(), gather.stopsMs());
        assertEquals(gather.stopsMs(), gather.atMs());
        assertTrue(gather.thrown());
        // By then it's late for the run, so it goes as soon as it's in the hand and gets there after the batters
        assertEquals(gather.atMs() + PICK_UP_MS, gather.thrownMs());
        int afterHomeMs = gather.takenMs() - running(1).doneMs();
        assertTrue(afterHomeMs > HOME_FIRST_MS && afterHomeMs <= HOME_FIRST_MS + LATEST_THROW_MS,
                afterHomeMs + "ms after they were home");
    }

    /** Fetched from where it stops it would still be in a hand too long before two runs were made. */
    @Test
    void ballFetchedTooSoonForTheRunsWasNotHitSoHard() {
        Gather unhurried = Gather.of(false, MET, THIRTY_M, ON_THE_LINE, HIT_MS, null);
        Gather gather = Gather.of(false, MET, THIRTY_M, ON_THE_LINE, HIT_MS, running(2));

        assertEquals(THIRTY_M, gather.at());
        int rolled = unhurried.stopsMs() - HIT_MS;
        assertTrue(gather.stopsMs() > unhurried.stopsMs() && gather.stopsMs() <= HIT_MS + 2 * rolled,
                "it rolled until " + gather.stopsMs() + ", not " + unhurried.stopsMs());
        assertTrue(gather.atMs() >= gather.stopsMs());
        assertTrue(gather.thrown());
        assertEquals(HELD_AT_MOST_MS, inHandMs(gather));
    }

    @Test
    void ballInTheAirIsNotSlowedForTheRunsButItsFielderIs() {
        Vec under = Vec.onGround(28, Vec.CREASE_Z + 3);
        Gather unhurried = Gather.of(true, MET, THIRTY_M, under, HIT_MS, null);
        Gather gather = Gather.of(true, MET, THIRTY_M, under, HIT_MS, running(2));

        assertEquals(unhurried.stopsMs(), gather.stopsMs());
        assertTrue(gather.atMs() > unhurried.atMs());
        assertEquals(HELD_AT_MOST_MS, inHandMs(gather));
    }

    @Test
    void ballThatCouldOnlyComeInLongAfterTheRunIsPickedUpAndKept() {
        Gather gather = Gather.of(false, MET, THIRTY_M, Vec.onGround(30, Vec.CREASE_Z + 16), HIT_MS, running(1));

        assertTrue(gather.shown());
        assertEquals(THIRTY_M, gather.at());
        assertFalse(gather.thrown());
    }

    @Test
    void ballStillBeingChasedOnceTheBattersAreHomeIsNotShownPickedUp() {
        Gather gather = Gather.of(false, MET, THIRTY_M, Vec.onGround(30, Vec.CREASE_Z + 30), HIT_MS, running(1));

        assertFalse(gather.shown());
        assertFalse(gather.thrown());
    }

    @Test
    void ballThatStopsFarFromAnybodyWithNoRunIsNotShownPickedUp() {
        Gather gather = Gather.of(false, MET, square(5), ON_THE_LINE, HIT_MS, null);

        assertFalse(gather.shown());
        assertFalse(gather.thrown());
    }

    /**
     * Nobody was run out: wherever the fielder stands and however many are run, a throw is at the stumps only once
     * the batters are home, and not so long after that anybody is left waiting for it.
     */
    @Test
    void throwNeverGetsToTheStumpsBeforeTheBattersAreHomeNorLongAfter() {
        int thrown = 0;
        int held = 0;
        for (int runs = 1; runs <= 3; runs++) {
            Flight.Running running = running(runs);
            for (boolean aerial : new boolean[]{false, true}) {
                for (double x = 2; x <= 60; x += 4) {
                    for (double z = -30; z <= 30; z += 4) {
                        Gather gather = Gather.of(aerial, MET, THIRTY_M, Vec.onGround(x, Vec.CREASE_Z + z), HIT_MS,
                                running);
                        if (!gather.thrown()) {
                            continue;
                        }
                        thrown++;
                        held += inHandMs(gather) > 0 ? 1 : 0;
                        String how = runs + " runs, fielder at " + x + ", " + z + (aerial ? " in the air: " : ": ")
                                + gather;
                        assertTrue(gather.shown(), how);
                        assertTrue(inHandMs(gather) >= 0 && inHandMs(gather) <= HELD_AT_MOST_MS, how);
                        int afterHomeMs = gather.takenMs() - running.doneMs();
                        assertTrue(afterHomeMs >= HOME_FIRST_MS && afterHomeMs <= HOME_FIRST_MS + LATEST_THROW_MS,
                                afterHomeMs + "ms after they were home: " + how);
                        // One that is held is held only to get there as soon as it may
                        assertTrue(inHandMs(gather) == 0 || afterHomeMs == HOME_FIRST_MS, how);
                    }
                }
            }
        }
        assertTrue(thrown > 200 && held > 100 && held < thrown, thrown + " thrown, " + held + " of them held first");
    }

    private static Vec square(double metres) {
        return Vec.onGround(metres, Vec.CREASE_Z).atHeight(Vec.BALL_RADIUS);
    }

    /** The batters setting off as {@code Flight} has them, a little after the ball is hit, at three seconds a run. */
    private static Flight.Running running(int runs) {
        return new Flight.Running(HIT_MS + 150, 3_000, runs, -1);
    }

    /** How long the ball is in the fielder's hand before it's thrown. */
    private static int inHandMs(Gather gather) {
        return gather.thrownMs() - gather.atMs() - PICK_UP_MS;
    }
}
