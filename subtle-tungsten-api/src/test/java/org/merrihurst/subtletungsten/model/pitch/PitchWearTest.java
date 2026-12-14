package org.merrihurst.subtletungsten.model.pitch;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PitchWearTest {

    private static final Team BATTING = team("Bat", 1);
    private static final Team BOWLING = team("Bowl", 2);
    private static final Player BOWLER = BOWLING.players().getLast();
    private static final PitchSpot SPOT = new PitchSpot(5, 0);

    /** A patch over the whole of the end that the first over is bowled towards. */
    private static final PitchArea EVERYWHERE = new PitchArea(new PitchSpot(10, 0), 60, 1000);

    private static Team team(String name, long id) {
        ImmutableList.Builder<Player> players = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            players.add(new Player(name + i, new BattingAttributes(50), new BowlingAttributes(50), false));
        }
        return new Team(players.build(), name, id);
    }

    private static BallResult ball(Bounce bounce) {
        return new BallResult(0, false, BATTING.players().getFirst(), null)
                .withTrajectory(new Trajectory(Angle.OVER_THE_WICKET, SPOT, SPOT, 0, 0, bounce));
    }

    private static Over over(List<BallResult> balls) {
        return new Over(BOWLER, ImmutableList.copyOf(balls), BATTING.players().get(0), BATTING.players().get(1));
    }

    private static Innings innings(Over... overs) {
        Innings innings = new Innings(BOWLING, BATTING, _ -> false, MatchType.TEST);
        for (Over over : overs) {
            innings.addOver(over);
        }
        return innings;
    }

    private static Footmarks bowledFromA(int balls) {
        BowlingAttributes bowling = BOWLER.bowlingAttributes();
        return Footmarks.of(Collections.nCopies(balls, new Footmarks.FollowThrough(End.A, bowling.arm(),
                Angle.OVER_THE_WICKET, bowling.speedInMph())));
    }

    @Test
    void aBallWithoutATrajectoryLeavesNoMark() {
        BallResult untracked = new BallResult(0, false, BATTING.players().getFirst(), null);

        assertEquals(Footmarks.NONE, PitchWear.footmarks(List.of(innings(over(Collections.nCopies(6, untracked))))));
    }

    @Test
    void footmarksBeforeAnOverLeaveOutThatOverOfTheLatestInningsOnly() {
        Over fromA = over(Collections.nCopies(6, ball(Bounce.TRUE)));
        Over fromB = over(Collections.nCopies(6, ball(Bounce.TRUE)));
        List<Innings> inningses = List.of(innings(fromA, fromB), innings(fromA, fromB));

        // Every over of the first innings counts, and only the first of the latest
        Footmarks before = PitchWear.footmarksBefore(inningses, 1);

        assertEquals(PitchWear.footmarks(List.of(innings(fromA, fromB), innings(fromA))), before);
        assertEquals(bowledFromA(6), PitchWear.footmarks(List.of(innings(fromA))));
    }

    @Test
    void aPatchIsOnlyLearntOnceTwoBallsHaveGivenItAway() {
        PitchFeature low = new PitchFeature.LowPatch(End.B, EVERYWHERE);
        PitchSurface surface = new PitchSurface(PitchType.BALANCED, List.of(low));

        assertTrue(PitchWear.learntPatches(surface, List.of(innings(over(List.of(ball(Bounce.KEPT_LOW),
                ball(Bounce.TRUE)))))).isEmpty());
        assertEquals(List.of(low), PitchWear.learntPatches(surface,
                List.of(innings(over(List.of(ball(Bounce.KEPT_LOW), ball(Bounce.KEPT_LOW)))))));
    }

    @Test
    void cracksAreSeenSoNeverLearnt() {
        PitchSurface surface = new PitchSurface(PitchType.BALANCED, List.of(new PitchFeature.Crack(End.B, EVERYWHERE)));

        assertTrue(PitchWear.learntPatches(surface, List.of(innings(over(Collections.nCopies(6,
                ball(Bounce.KEPT_LOW)))))).isEmpty());
    }

    private static PitchSurface patchySurface() {
        return new PitchSurface(PitchType.BALANCED, List.of(new PitchFeature.LowPatch(End.B, EVERYWHERE),
                new PitchFeature.LowPatch(End.A, EVERYWHERE)));
    }

    private static void assertFollows(PitchSurface surface, PitchWear.Tracker tracker, List<Innings> inningses) {
        assertEquals(PitchWear.footmarks(inningses), tracker.footmarks(inningses));
        assertEquals(PitchWear.learntPatches(surface, inningses), tracker.learntPatches(inningses));
    }

    @Test
    void aTrackerGivesTheSameWearAsTheWholeMatchAfterEveryOver() {
        PitchSurface surface = patchySurface();
        PitchWear.Tracker tracker = new PitchWear.Tracker(surface);
        Over quiet = over(Collections.nCopies(6, ball(Bounce.TRUE)));
        Over low = over(List.of(ball(Bounce.KEPT_LOW), ball(Bounce.TRUE)));
        Innings first = innings();
        assertFollows(surface, tracker, List.of(first));
        for (Over over : List.of(quiet, low, quiet, low)) {
            first.addOver(over);
            assertFollows(surface, tracker, List.of(first));
        }
        Innings second = innings();
        for (Over over : List.of(low, quiet, low)) {
            second.addOver(over);
            assertFollows(surface, tracker, List.of(first, second));
        }
        assertEquals(2, tracker.learntPatches(List.of(first, second)).size());
    }

    @Test
    void aTrackerCountsAPartOverWithoutKeepingIt() {
        PitchSurface surface = patchySurface();
        PitchWear.Tracker tracker = new PitchWear.Tracker(surface);
        Innings innings = innings(over(Collections.nCopies(6, ball(Bounce.TRUE))));
        innings.setPartOver(new PartOver(BOWLER, ImmutableList.of(ball(Bounce.KEPT_LOW)),
                BATTING.players().get(0), BATTING.players().get(1)));
        assertFollows(surface, tracker, List.of(innings));

        // The part-over grows, so its first ball mustn't be counted twice
        innings.setPartOver(new PartOver(BOWLER, ImmutableList.of(ball(Bounce.KEPT_LOW), ball(Bounce.KEPT_LOW)),
                BATTING.players().get(0), BATTING.players().get(1)));
        assertFollows(surface, tracker, List.of(innings));

        // An innings left with a part-over keeps it once the next has begun
        Innings next = innings(over(Collections.nCopies(6, ball(Bounce.KEPT_LOW))));
        assertFollows(surface, tracker, List.of(innings, next));
        assertFollows(surface, tracker, List.of(innings, next));
    }

    @Test
    void aTrackerShownLessThanItCountedStartsAgain() {
        PitchSurface surface = patchySurface();
        PitchWear.Tracker tracker = new PitchWear.Tracker(surface);
        Over over = over(Collections.nCopies(6, ball(Bounce.KEPT_LOW)));
        assertFollows(surface, tracker, List.of(innings(over, over), innings(over, over)));

        assertFollows(surface, tracker, List.of(innings(over, over), innings(over)));
        assertFollows(surface, tracker, List.of(innings(over)));
        assertFollows(surface, tracker, List.of(innings(over, over, over), innings(over)));
        assertFollows(surface, tracker, List.of(innings(over), innings(over)));
    }

    @Test
    void aTrackerOfASurfaceWithNothingHiddenLearnsNothing() {
        PitchWear.Tracker tracker = new PitchWear.Tracker(new PitchSurface(PitchType.BALANCED, List.of()));

        assertTrue(tracker.learntPatches(List.of(innings(over(Collections.nCopies(6, ball(Bounce.KEPT_LOW))))))
                .isEmpty());
    }

    @Test
    void aTrackerShownAnotherInningsOfTheSameLengthStartsAgain() {
        PitchSurface surface = patchySurface();
        PitchWear.Tracker tracker = new PitchWear.Tracker(surface);
        assertFollows(surface, tracker, List.of(innings(over(Collections.nCopies(6, ball(Bounce.KEPT_LOW))))));

        List<Innings> another = List.of(innings(over(List.of(ball(Bounce.TRUE)))));

        assertFollows(surface, tracker, another);
        assertTrue(tracker.learntPatches(another).isEmpty());
    }
}
