package org.merrihurst.subtletungsten.model.pitch;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FootmarksTest {

    private static final PitchAttributes SURFACE = new PitchAttributes(50, 30, 40);

    private static List<Footmarks.FollowThrough> balls(int count, BowlingArm arm, Angle angle, int speed) {
        return Collections.nCopies(count, new Footmarks.FollowThrough(End.A, arm, angle, speed));
    }

    private static Footmarks.Rough onlyPatch(List<Footmarks.FollowThrough> balls) {
        List<Footmarks.Rough> patches = Footmarks.of(balls).patches();
        assertEquals(1, patches.size());
        return patches.getFirst();
    }

    @Test
    void noBallsLeaveNoRough() {
        assertEquals(Footmarks.NONE, Footmarks.of(List.of()));
        assertSame(SURFACE, Footmarks.NONE.apply(SURFACE, End.A, new PitchSpot(3.5, 40), 1));
    }

    @Test
    void rightArmOverRoughsOutsideALeftHandersOffStump() {
        Footmarks.Rough rough = onlyPatch(balls(6, BowlingArm.RIGHT, Angle.OVER_THE_WICKET, 85));
        assertEquals(End.A, rough.end());
        assertEquals(Line.OFF_CHANNEL, Line.of(rough.centre(), BattingHand.LEFT));
    }

    @Test
    void armAndAngleDecideTheSide() {
        assertTrue(onlyPatch(balls(6, BowlingArm.LEFT, Angle.ROUND_THE_WICKET, 85)).centre().lineCm() > 0);
        assertTrue(onlyPatch(balls(6, BowlingArm.LEFT, Angle.OVER_THE_WICKET, 85)).centre().lineCm() < 0);
        assertTrue(onlyPatch(balls(6, BowlingArm.RIGHT, Angle.ROUND_THE_WICKET, 85)).centre().lineCm() < 0);
        // Wide of the crease is still the same side of the stumps
        assertTrue(onlyPatch(balls(6, BowlingArm.RIGHT, Angle.WIDE_ROUND_THE_WICKET, 85)).centre().lineCm() < 0);
        assertTrue(onlyPatch(balls(6, BowlingArm.RIGHT, Angle.WIDE_OVER_THE_WICKET, 85)).centre().lineCm() > 0);
    }

    @Test
    void roughDeepensWithBallsAndPace() {
        double few = onlyPatch(balls(60, BowlingArm.RIGHT, Angle.OVER_THE_WICKET, 52)).depth();
        double many = onlyPatch(balls(600, BowlingArm.RIGHT, Angle.OVER_THE_WICKET, 52)).depth();
        double quick = onlyPatch(balls(600, BowlingArm.RIGHT, Angle.OVER_THE_WICKET, 90)).depth();
        assertTrue(few < many);
        assertTrue(many < quick);
        assertTrue(quick < 1);
    }

    @Test
    void roughTurnsMoreAsThePitchDries() {
        // 600 fast balls are 1800 wear, so the rough is two thirds as deep as it can get.
        Footmarks footmarks = Footmarks.of(balls(600, BowlingArm.RIGHT, Angle.OVER_THE_WICKET, 85));
        PitchSpot spot = footmarks.patches().getFirst().centre();
        PitchAttributes fresh = footmarks.apply(SURFACE, End.A, spot, 0);
        PitchAttributes dry = footmarks.apply(SURFACE, End.A, spot, 1);
        assertEquals(new PitchAttributes(50, 45, 51), fresh);
        assertEquals(new PitchAttributes(50, 67, 67), dry);
        assertEquals(dry, footmarks.apply(SURFACE, End.A, spot, 2));
    }

    @Test
    void ratingsStopAtOneHundred() {
        Footmarks footmarks = Footmarks.of(balls(600, BowlingArm.RIGHT, Angle.OVER_THE_WICKET, 85));
        assertEquals(new PitchAttributes(0, 100, 100),
                footmarks.apply(new PitchAttributes(0, 95, 90), End.A, new PitchSpot(3.5, 40), 1));
    }

    @Test
    void spotsOutsideTheRoughPlayAsBefore() {
        Footmarks footmarks = Footmarks.of(balls(600, BowlingArm.RIGHT, Angle.OVER_THE_WICKET, 85));
        for (PitchSpot spot : List.of(new PitchSpot(1.9, 40), new PitchSpot(5.1, 40), new PitchSpot(3.5, 14),
                new PitchSpot(3.5, 66), new PitchSpot(3.5, -40))) {
            assertSame(SURFACE, footmarks.apply(SURFACE, End.A, spot, 1), spot.toString());
        }
        assertSame(SURFACE, footmarks.apply(SURFACE, End.B, new PitchSpot(3.5, 40), 1));
    }

    @Test
    void eachEndAndSideWearsOnItsOwn() {
        Footmarks footmarks = Footmarks.of(List.of(
                new Footmarks.FollowThrough(End.A, BowlingArm.RIGHT, Angle.OVER_THE_WICKET, 85),
                new Footmarks.FollowThrough(End.A, BowlingArm.LEFT, Angle.OVER_THE_WICKET, 85),
                new Footmarks.FollowThrough(End.B, BowlingArm.RIGHT, Angle.OVER_THE_WICKET, 85),
                new Footmarks.FollowThrough(End.B, BowlingArm.LEFT, Angle.OVER_THE_WICKET, 85)));
        assertEquals(4, footmarks.patches().size());
        assertEquals(1, footmarks.patches().stream().map(Footmarks.Rough::depth).distinct().count());
        assertTrue(footmarks.patches().stream().anyMatch(rough -> rough.covers(End.B, new PitchSpot(3.5, -40))));
    }

    @Test
    void depthMustBeAFraction() {
        PitchSpot spot = new PitchSpot(3.5, 40);
        for (double depth : new double[]{-0.1, 1.1, Double.NaN}) {
            assertThrows(IllegalArgumentException.class, () -> new Footmarks.Rough(End.A, spot, depth));
        }
    }

    @Test
    void wearIsAddedUpExactlyAsAStreamWouldSumIt() {
        // Speeds between a spinner's and a fast bowler's, whose wear has no exact binary fraction
        List<Footmarks.FollowThrough> balls = new ArrayList<>();
        for (int i = 0; i < 2000; i++) {
            balls.add(new Footmarks.FollowThrough(End.A, BowlingArm.RIGHT, Angle.OVER_THE_WICKET, 51 + i * 7 % 34));
        }
        double wear = balls.stream()
                .mapToDouble(ball -> 1 + 2 * Math.clamp(
                        (ball.speedInMph() - Length.SPIN_MPH) / (double) (Length.PACE_MPH - Length.SPIN_MPH), 0, 1))
                .sum();

        // To the last bit, as a seeded match depends on it
        assertEquals(wear / (wear + 900), onlyPatch(balls).depth(), 0);
    }
}
