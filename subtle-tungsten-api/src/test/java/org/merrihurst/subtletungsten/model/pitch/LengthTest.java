package org.merrihurst.subtletungsten.model.pitch;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LengthTest {

    private static Length length(double fromStumpsM, int speedInMph) {
        return Length.of(new PitchSpot(fromStumpsM, 0), speedInMph);
    }

    @Test
    void aFastBowlersLengthsRunFromTheFullTossToTheShortBall() {
        assertEquals(Length.FULL_TOSS, length(-0.5, 90));
        assertEquals(Length.YORKER, length(1, 90));
        assertEquals(Length.FULL, length(4, 90));
        assertEquals(Length.GOOD, length(7, 90));
        assertEquals(Length.BACK_OF_LENGTH, length(9, 90));
        assertEquals(Length.SHORT, length(12, 90));
    }

    @Test
    void aSpinnersGoodLengthIsFuller() {
        assertEquals(Length.GOOD, length(4.5, 50));
        assertEquals(Length.FULL, length(4.5, 85));
        assertEquals(Length.SHORT, length(7, 50));
        assertEquals(Length.GOOD, length(7, 85));
    }

    @Test
    void lengthsMoveEvenlyBetweenSpinAndPace() {
        // 64 mph is two fifths of the way from 50 to 85, so the good length ends two fifths of the way from 5m to 8m
        assertEquals(6.2, Length.GOOD.upToM(64), 1e-9);
        assertEquals(5, Length.GOOD.upToM(30));
        assertEquals(8, Length.GOOD.upToM(100));
        assertEquals(Double.POSITIVE_INFINITY, Length.SHORT.upToM(70));
    }

    @Test
    void aBallOnTheBoundaryIsTheFullerLength() {
        assertEquals(Length.FULL_TOSS, length(0, 90));
        assertEquals(Length.GOOD, length(8, 90));
    }

    @Test
    void theMiddleOfEachLengthIsThatLength() {
        for (Length length : Length.values()) {
            for (int speed : new int[]{50, 70, 90}) {
                assertEquals(length, length(length.middleM(speed), speed));
            }
        }
    }

    @Test
    void everySpeedsLengthsAreWhereTheSpinnersAndTheFastBowlersPutThem() {
        // Where each length but the last ends, for a spinner and for a fast bowler, fullest first
        double[][] ends = {{0, 0}, {1, 2}, {3, 6}, {5, 8}, {6.5, 10}};
        Length[] lengths = Length.values();
        for (int speed = 0; speed <= 120; speed++) {
            double pace = Math.clamp((speed - 50) / 35.0, 0, 1);
            for (int i = 0; i < ends.length; i++) {
                double end = ends[i][0] + (ends[i][1] - ends[i][0]) * pace;

                assertEquals(end, lengths[i].upToM(speed), "where " + lengths[i] + " ends at " + speed + " mph");
                assertEquals(lengths[i], length(end, speed), "the end of " + lengths[i] + " at " + speed + " mph");
                // A yorker is no length at all for a spinner's full toss to end at, so the next along may be two on
                Length next = length(Math.nextUp(end), speed);
                assertTrue(next.ordinal() > i, "just past " + lengths[i] + " at " + speed + " mph was " + next);
            }
            assertEquals(Length.FULL_TOSS, length(-1, speed));
            assertEquals(Length.SHORT, length(15, speed));
        }
    }
}
