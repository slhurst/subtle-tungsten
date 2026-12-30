package org.merrihurst.subtletungsten.engine.moment;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.CameraKind;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.CameraShot;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Cue;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.CueKind;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Judgement;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Keyframe;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Tracking;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Verdict;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.merrihurst.subtletungsten.engine.moment.MomentDirectorTest.HALF_STUMPS_M;
import static org.merrihurst.subtletungsten.engine.moment.MomentDirectorTest.KEEPER;
import static org.merrihurst.subtletungsten.engine.moment.MomentDirectorTest.LEFT_HANDER;
import static org.merrihurst.subtletungsten.engine.moment.MomentDirectorTest.MILLIMETRE;
import static org.merrihurst.subtletungsten.engine.moment.MomentDirectorTest.QUICK;
import static org.merrihurst.subtletungsten.engine.moment.MomentDirectorTest.RIGHT_HANDER;
import static org.merrihurst.subtletungsten.engine.moment.MomentDirectorTest.SEAMER;
import static org.merrihurst.subtletungsten.engine.moment.MomentDirectorTest.SPINNER;
import static org.merrihurst.subtletungsten.engine.moment.MomentDirectorTest.STUMPS_HIGH_M;
import static org.merrihurst.subtletungsten.engine.moment.MomentDirectorTest.STUMPS_Z;
import static org.merrihurst.subtletungsten.engine.moment.MomentDirectorTest.ballAt;
import static org.merrihurst.subtletungsten.engine.moment.MomentDirectorTest.cue;
import static org.merrihurst.subtletungsten.engine.moment.MomentDirectorTest.has;
import static org.merrihurst.subtletungsten.engine.moment.MomentDirectorTest.script;
import static org.merrihurst.subtletungsten.engine.moment.MomentDirectorTest.track;
import static org.merrihurst.subtletungsten.engine.moment.MomentDirectorTest.trajectory;

/**
 * A review's script: the appeal, the review, the ball looked at again and the verdict. For an LBW the ball-tracking
 * has to tell a story that ends in the verdict the engine gave, without contradicting where the ball pitched or
 * bending it at the pad, so most of this is the law applied again, to the picture the page is sent.
 */
class ReviewTrackingTest {

    private static final double BALL_RADIUS_M = 0.036;

    /** How many made-up balls each kind of review is tried with. */
    private static final int BALLS = 400;

    /** A straight ball on a good length, which could be given either way. */
    private static final Trajectory STRAIGHT = trajectory(5.5, 2, BattingHand.RIGHT, 0, 0);

    /** One made-up ball that was appealed for and reviewed. */
    private record Reviewed(BallResult result, Player bowler) {
    }

    static BallResult reviewed(WicketType type, boolean givenOut, boolean out, int doubt, Player batter,
                               Trajectory trajectory) {
        Appeal appeal = new Appeal(type, type == WicketType.CAUGHT ? KEEPER : null, givenOut, out, doubt,
                givenOut == out ? Appeal.Status.UPHELD : Appeal.Status.OVERTURNED);
        return new BallResult(0, false, batter, null).withTrajectory(trajectory).withShot(Shot.NOWHERE)
                .withAppeal(appeal);
    }

    private static BallResult lbw(boolean givenOut, boolean out, int doubt, Trajectory trajectory) {
        return reviewed(WicketType.LBW, givenOut, out, doubt, RIGHT_HANDER, trajectory);
    }

    /** Balls of every length and line that could be appealed for, and some that hardly could, to either hand. */
    private static List<Reviewed> balls(boolean givenOut, boolean out) {
        Random random = new Random(givenOut ? out ? 1 : 2 : out ? 3 : 4);
        List<Reviewed> balls = new ArrayList<>();
        for (int i = 0; i < BALLS; i++) {
            Player batter = random.nextBoolean() ? RIGHT_HANDER : LEFT_HANDER;
            PitchSpot landed = PitchSpot.forBatter(-0.5 + 10 * random.nextDouble(), -30 + 60 * random.nextDouble(),
                    batter.battingAttributes().hand());
            Trajectory trajectory = new Trajectory(random.nextBoolean() ? Angle.OVER_THE_WICKET
                    : Angle.ROUND_THE_WICKET, landed, landed, -10 + 20 * random.nextDouble(),
                    -12 + 24 * random.nextDouble(), Bounce.values()[random.nextInt(Bounce.values().length)]);
            balls.add(new Reviewed(reviewed(WicketType.LBW, givenOut, out, random.nextInt(101), batter, trajectory),
                    List.of(QUICK, SEAMER, SPINNER).get(random.nextInt(3))));
        }
        return balls;
    }

    private static int offSign(BallResult result) {
        return result.batter().battingAttributes().hand() == BattingHand.LEFT ? -1 : 1;
    }

    private static Keyframe atStumps(Tracking tracking) {
        return tracking.projected().stream().filter(k -> k.z() == STUMPS_Z).findFirst().orElseThrow();
    }

    /** How far outside the stumps the middle of a ball in their plane is, which is 0 if it's hitting them squarely. */
    private static double outsideStumps(Keyframe at) {
        return Math.hypot(Math.max(0, Math.abs(at.x()) - HALF_STUMPS_M), Math.max(0, at.y() - STUMPS_HIGH_M));
    }

    /** The law, applied to the picture rather than to the judgements the script claims for it. */
    private static Verdict lawOn(BallResult result, Tracking tracking) {
        int off = offSign(result);
        // Where it pitched is judged as saved, which the keyframe has only to the millimetre
        boolean pitchedOutsideLeg = tracking.pitchedAt() != null
                && result.trajectory().landed().offsideCm(result.batter().battingAttributes().hand())
                < -PitchSpot.HALF_STUMPS_CM;
        double struck = Math.abs(tracking.impactAt().x());
        double outside = outsideStumps(atStumps(tracking));
        if (pitchedOutsideLeg || struck > HALF_STUMPS_M + BALL_RADIUS_M || outside > BALL_RADIUS_M) {
            return Verdict.NOT_OUT;
        }
        return struck > HALF_STUMPS_M || outside > 0 ? tracking.decision() : Verdict.OUT;
    }

    /**
     * A short ball from a saved match that struck the pad high, given not out and reviewed. The page's camera once made
     * it look as if it went on to hit the stumps, so this pins what the script says: that it passed over the top.
     */
    @Test
    void aShortBallStruckHighIsShownGoingOverTheStumps() {
        Player bowler = Players.named("Barnaby Hardy").bowling(90, BowlingArm.LEFT, BowlingStyle.MEDIUM_FAST, 81)
                .build();
        Trajectory trajectory = new Trajectory(Angle.OVER_THE_WICKET, new PitchSpot(10.571, 0),
                new PitchSpot(11.44, -7.58), 0, -10.87, Bounce.TRUE);
        Tracking tracking = script(lbw(false, false, 18, trajectory), bowler).tracking();
        assertEquals(Judgement.MISSING, tracking.wickets());
        assertEquals(Verdict.NOT_OUT, tracking.verdict());
        assertTrue(atStumps(tracking).y() > STUMPS_HIGH_M + BALL_RADIUS_M, "over the top at " + atStumps(tracking));
    }

    @Test
    void trackingAgreesWithTheVerdictWhateverTheUmpireGave() {
        for (boolean givenOut : List.of(true, false)) {
            for (boolean out : List.of(true, false)) {
                int tracked = 0;
                int called = 0;
                for (Reviewed ball : balls(givenOut, out)) {
                    MomentScript script = script(ball.result(), ball.bowler());
                    assertEquals(out ? "OUT" : "NOT_OUT", cue(script, CueKind.VERDICT).detail());
                    Tracking tracking = script.tracking();
                    if (tracking == null) {
                        continue;
                    }
                    tracked++;
                    assertEquals(givenOut ? Verdict.OUT : Verdict.NOT_OUT, tracking.decision());
                    assertEquals(out ? Verdict.OUT : Verdict.NOT_OUT, tracking.verdict());
                    assertEquals(tracking.verdict(), lawOn(ball.result(), tracking));
                    assertEquals(tracking.verdict(), BallTracking.verdict(tracking.pitching(), tracking.impact(),
                            tracking.wickets(), tracking.decision()));
                    assertJudgementsDescribeThePicture(ball.result(), tracking);
                    boolean call = tracking.impact() == Judgement.UMPIRES_CALL
                            || tracking.wickets() == Judgement.UMPIRES_CALL;
                    boolean saved = tracking.pitching() == Judgement.OUTSIDE_LEG
                            || tracking.wickets() == Judgement.MISSING || tracking.impact() == Judgement.OUTSIDE_OFF
                            || tracking.impact() == Judgement.OUTSIDE_LEG;
                    assertEquals(call && !saved, tracking.umpiresCall());
                    if (tracking.umpiresCall()) {
                        // Umpire's call alone only ever leaves the decision as it was
                        assertEquals(givenOut, out);
                        called++;
                    }
                }
                // An out can't be shown for a ball that pitched outside leg, and little else is out of reach
                assertTrue(tracked >= BALLS * (out ? 0.6 : 0.9), tracked + " tracked when given "
                        + (givenOut ? "out" : "not out") + " and really " + (out ? "out" : "not out"));
                assertEquals(givenOut == out, called > 0, called + " were umpire's call");
            }
        }
    }

    private static void assertJudgementsDescribeThePicture(BallResult result, Tracking tracking) {
        int off = offSign(result);
        if (tracking.pitchedAt() == null) {
            assertNull(tracking.pitching());
        } else {
            double pitched = result.trajectory().landed().offsideCm(result.batter().battingAttributes().hand());
            assertEquals(pitched < -PitchSpot.HALF_STUMPS_CM ? Judgement.OUTSIDE_LEG
                    : pitched <= PitchSpot.HALF_STUMPS_CM ? Judgement.IN_LINE : Judgement.OUTSIDE_OFF,
                    tracking.pitching());
        }
        double struck = tracking.impactAt().x() * off;
        switch (tracking.impact()) {
            case IN_LINE -> assertTrue(Math.abs(struck) <= HALF_STUMPS_M);
            case UMPIRES_CALL -> assertTrue(Math.abs(struck) > HALF_STUMPS_M
                    && Math.abs(struck) <= HALF_STUMPS_M + BALL_RADIUS_M);
            case OUTSIDE_OFF -> assertTrue(struck > HALF_STUMPS_M + BALL_RADIUS_M);
            case OUTSIDE_LEG -> assertTrue(struck < -HALF_STUMPS_M - BALL_RADIUS_M);
            default -> throw new AssertionError("The impact can't be " + tracking.impact());
        }
        Keyframe atStumps = atStumps(tracking);
        double outside = outsideStumps(atStumps);
        switch (tracking.wickets()) {
            case HITTING -> {
                assertTrue(Math.abs(atStumps.x()) <= HALF_STUMPS_M, "within the stumps' width");
                assertTrue(atStumps.y() <= STUMPS_HIGH_M && atStumps.y() >= BALL_RADIUS_M, "within their height");
            }
            // It clips them with less than half its width
            case UMPIRES_CALL -> assertTrue(outside > 0 && outside <= BALL_RADIUS_M, "clipping, not " + outside);
            case MISSING -> assertTrue(outside > BALL_RADIUS_M, "clear of the stumps, not " + outside);
            default -> throw new AssertionError("The wickets can't be " + tracking.wickets());
        }
    }

    @Test
    void trackingShowsTheBallWhereItPitchedAndCarriesItOnWithoutABend() {
        List<Reviewed> balls = new ArrayList<>();
        for (boolean givenOut : List.of(true, false)) {
            for (boolean out : List.of(true, false)) {
                balls.addAll(balls(givenOut, out));
            }
        }
        {
            for (Reviewed ball : balls) {
                MomentScript script = script(ball.result(), ball.bowler());
                Tracking tracking = script.tracking();
                if (tracking == null) {
                    continue;
                }
                Trajectory saved = ball.result().trajectory();
                if (tracking.pitchedAt() == null) {
                    assertFalse(has(script, CueKind.PITCH));
                } else {
                    assertEquals(-saved.landed().lineCm() / 100, tracking.pitchedAt().x(), MILLIMETRE);
                    assertEquals(STUMPS_Z - saved.landed().fromStumpsM(), tracking.pitchedAt().z(), MILLIMETRE);
                    assertEquals(ballAt(script, CueKind.PITCH), tracking.pitchedAt());
                }
                // The pad is struck in front of the stumps, where the script's ball is as the batter misses it
                assertEquals(ballAt(script, CueKind.BAT), tracking.impactAt());
                assertEquals(tracking.impactAt(), tracking.projected().getFirst());
                assertTrue(tracking.impactAt().z() < STUMPS_Z - 0.5 && tracking.impactAt().z() > STUMPS_Z - 2.1);
                assertTrue(tracking.impactAt().y() >= 0.1 && tracking.impactAt().y() <= 0.85);
                assertTrue(Math.abs(tracking.impactAt().x()) <= 0.45);

                // Far enough back along the real path for the millimetres the places are rounded to not to matter
                Keyframe before = track(script, "ball").keyframes().stream()
                        .filter(k -> k.t() <= tracking.impactAt().t() - 20).toList().getLast();
                boolean sincePitching = tracking.pitchedAt() == null || before.t() >= tracking.pitchedAt().t();
                Keyframe struck = tracking.impactAt();
                Keyframe atStumps = atStumps(tracking);
                // Off the pitch it goes straight, so its line is the one from where it pitched
                Keyframe lineFrom = tracking.pitchedAt() == null ? before : tracking.pitchedAt();
                assertEquals(slope(lineFrom.x(), struck.x(), lineFrom, struck),
                        slope(struck.x(), atStumps.x(), struck, atStumps), 0.02, "it carries on in the line it was on");
                if (sincePitching) {
                    Keyframe next = tracking.projected().get(1);
                    assertEquals(slope(before.y(), struck.y(), before, struck),
                            slope(struck.y(), next.y(), struck, next), 0.06, "and as it was climbing or falling");
                }

                for (int i = 1; i < tracking.projected().size(); i++) {
                    assertTrue(tracking.projected().get(i).t() > tracking.projected().get(i - 1).t());
                    assertTrue(tracking.projected().get(i).z() > tracking.projected().get(i - 1).z());
                }
                // A ball that misses is followed past the stumps, and any other stops at them
                assertEquals(tracking.wickets() == Judgement.MISSING,
                        tracking.projected().getLast().z() > STUMPS_Z);
            }
        }
    }

    private static double slope(double from, double to, Keyframe a, Keyframe b) {
        return (to - from) / (b.z() - a.z());
    }

    @Test
    void sameBallGivesTheSameTracking() {
        for (Reviewed ball : balls(true, false).subList(0, 50)) {
            assertEquals(script(ball.result(), ball.bowler()), script(ball.result(), ball.bowler()));
        }
    }

    @Test
    void ballThatPitchedOutsideLegIsNeverShownAsOut() {
        Trajectory outsideLeg = trajectory(6, -25, BattingHand.RIGHT, 0, 0);
        // The engine gives nobody out to one, but an old save might hold anything: it gets the review, not a picture
        // that contradicts where the ball pitched
        MomentScript out = script(lbw(false, true, 80, outsideLeg), QUICK);
        assertNull(out.tracking());
        assertEquals(kinds(CameraKind.SIDE_ON),
                out.shots().stream().map(CameraShot::kind).toList());
        assertEquals("OUT", cue(out, CueKind.VERDICT).detail());

        MomentDirector.Staged notOut = MomentDirector.stage(MomentDirectorTest.ball(lbw(true, false, 80, outsideLeg),
                QUICK)).orElseThrow();
        assertEquals(Judgement.OUTSIDE_LEG, notOut.script().tracking().pitching());
        assertEquals(0, notOut.correctionCm(), "that alone saves the batter, so nothing is moved");
    }

    @Test
    void ballThatPitchedInLineIsNeverSaidToHavePitchedOutsideLeg() {
        for (boolean givenOut : List.of(true, false)) {
            Tracking tracking = script(lbw(givenOut, false, 20, STRAIGHT), QUICK).tracking();
            assertEquals(Judgement.IN_LINE, tracking.pitching());
            assertTrue(tracking.impact() == Judgement.OUTSIDE_OFF || tracking.wickets() == Judgement.MISSING,
                    "saved by where it struck or where it was going");
        }
    }

    @Test
    void outOverturnedIsPlumb() {
        Tracking tracking = script(lbw(false, true, 90, STRAIGHT), QUICK).tracking();
        assertEquals(List.of(Judgement.IN_LINE, Judgement.IN_LINE, Judgement.HITTING),
                List.of(tracking.pitching(), tracking.impact(), tracking.wickets()));
        assertEquals(Verdict.NOT_OUT, tracking.decision());
        assertEquals(Verdict.OUT, tracking.verdict());
    }

    @Test
    void reviewThatStandsAgainstASideSureOfItselfIsUmpiresCall() {
        for (boolean out : List.of(true, false)) {
            Tracking close = script(lbw(out, out, BallTracking.CLOSE_DOUBT, STRAIGHT), QUICK).tracking();
            assertTrue(close.umpiresCall());
            assertEquals(close.decision(), close.verdict());
            Tracking clear = script(lbw(out, out, BallTracking.CLOSE_DOUBT - 1, STRAIGHT), QUICK).tracking();
            assertFalse(clear.umpiresCall());
        }
    }

    @Test
    void fullTossIsJudgedOnlyOnWhereItStruckAndWhereItWasGoing() {
        MomentScript script = script(lbw(true, true, 20, trajectory(0.4, 0, BattingHand.RIGHT, 0, 0)), QUICK);
        assertNull(script.tracking().pitchedAt());
        assertNull(script.tracking().pitching());
        assertEquals(Judgement.HITTING, script.tracking().wickets());
    }

    @Test
    void ballTooWideToHaveStruckAPadHasNoTracking() {
        MomentScript script = script(lbw(true, false, 80, trajectory(6, 90, BattingHand.RIGHT, 0, 0)), QUICK);
        assertNull(script.tracking());
        assertTrue(has(script, CueKind.REVIEW));
    }

    /**
     * @return a review's cameras: the umpire is cut to as they first give it out or turn it down
     */
    private static List<CameraKind> kinds(CameraKind again) {
        return List.of(CameraKind.BEHIND_ARM, CameraKind.UMPIRE, CameraKind.BEHIND_ARM, again,
                CameraKind.UMPIRE, CameraKind.CELEBRATION);
    }

    @Test
    void reviewIsPlayedAsTheAppealTheReviewTheReplayAndTheVerdict() {
        for (boolean givenOut : List.of(true, false)) {
            for (boolean out : List.of(true, false)) {
                for (Player bowler : List.of(QUICK, SPINNER)) {
                    MomentScript script = script(lbw(givenOut, out, 50, STRAIGHT), bowler);
                    List<CueKind> kinds = script.cues().stream().map(Cue::kind).toList();
                    assertEquals(givenOut
                            ? List.of(CueKind.RELEASE, CueKind.PITCH, CueKind.BAT, CueKind.APPEAL, CueKind.FINGER,
                            CueKind.REVIEW, CueKind.VERDICT, CueKind.CELEBRATE)
                            : List.of(CueKind.RELEASE, CueKind.PITCH, CueKind.BAT, CueKind.APPEAL, CueKind.SIGNAL,
                            CueKind.REVIEW, CueKind.VERDICT, CueKind.CELEBRATE), kinds);
                    for (int i = 1; i < script.cues().size(); i++) {
                        assertTrue(script.cues().get(i).t() >= script.cues().get(i - 1).t());
                    }
                    assertEquals("PADDED", cue(script, CueKind.BAT).detail());
                    if (!givenOut) {
                        assertEquals("NOT_OUT", cue(script, CueKind.SIGNAL).detail());
                    }
                    // The side the decision went against asks
                    assertEquals(givenOut ? "striker" : "bowler", cue(script, CueKind.REVIEW).actor());
                    assertEquals("umpire", cue(script, CueKind.VERDICT).actor());
                    assertEquals(out ? "OUT" : "NOT_OUT", cue(script, CueKind.VERDICT).detail());
                    assertNull(cue(script, CueKind.CELEBRATE).actor());
                    assertTrue(script.cues().getLast().t() < script.durationMs());

                    List<CameraShot> shots = script.shots();
                    assertEquals(kinds(CameraKind.TRACKING), shots.stream().map(CameraShot::kind).toList());
                    int replay = shots.size() - 3;
                    for (int i = 0; i < shots.size(); i++) {
                        assertEquals(i == replay, shots.get(i).replay());
                    }
                    // Live until the review is asked for, then back to the umpire for the verdict and on to whoever
                    // it pleased
                    CameraShot before = shots.get(replay - 1);
                    CameraShot umpire = shots.get(replay + 1);
                    assertTrue(before.toMs() > cue(script, CueKind.REVIEW).t());
                    assertEquals(before.toMs(), umpire.fromMs());
                    assertTrue(umpire.fromMs() < cue(script, CueKind.VERDICT).t());
                    assertTrue(umpire.toMs() > cue(script, CueKind.VERDICT).t());
                    assertEquals(umpire.toMs(), shots.getLast().fromMs());
                    assertEquals(script.durationMs(), shots.getLast().toMs());
                    // The tracking is watched from before the ball pitches until after it gets to the stumps
                    Tracking tracking = script.tracking();
                    assertTrue(shots.get(replay).fromMs() < tracking.pitchedAt().t());
                    assertTrue(shots.get(replay).fromMs() >= cue(script, CueKind.RELEASE).t());
                    assertTrue(shots.get(replay).toMs() >= tracking.projected().getLast().t() + 400);
                    assertTrue(shots.get(replay).toMs() <= script.durationMs());
                    assertEquals(BallTracking.PROJECTED_MS,
                            atStumps(tracking).t() - tracking.impactAt().t());
                    int watched = Cameras.watchedMs(shots);
                    assertTrue(watched >= 7_000 && watched <= Cameras.LONGEST_REVIEW_MS, "watched for " + watched + "ms");
                }
            }
        }
    }

    @Test
    void reviewedCatchBehindIsLookedAtFromSideOnWithoutTracking() {
        for (boolean givenOut : List.of(true, false)) {
            for (boolean out : List.of(true, false)) {
                MomentScript script = script(reviewed(WicketType.CAUGHT, givenOut, out, 50, RIGHT_HANDER,
                        MomentDirectorTest.CHANNEL), QUICK);
                assertNull(script.tracking());
                assertEquals(kinds(CameraKind.SIDE_ON),
                        script.shots().stream().map(CameraShot::kind).toList());
                CameraShot again = script.shots().stream().filter(CameraShot::replay).findFirst().orElseThrow();
                assertEquals(0.3, again.rate());
                int watched = Cameras.watchedMs(script.shots());
                assertTrue(watched >= 7_000 && watched <= Cameras.LONGEST_REVIEW_MS, "watched for " + watched + "ms");
                // An edge is caught, and a ball that missed the bat is only taken
                assertEquals(out, has(script, CueKind.CATCH));
                assertEquals(givenOut, has(script, CueKind.FINGER));
                assertEquals(givenOut ? "striker" : "bowler", cue(script, CueKind.REVIEW).actor());
                assertEquals(out ? "OUT" : "NOT_OUT", cue(script, CueKind.VERDICT).detail());
                assertEquals(1, script.cues().stream().filter(c -> c.kind() == CueKind.CELEBRATE).count());
                assertTrue(cue(script, CueKind.CELEBRATE).t() > cue(script, CueKind.VERDICT).t());
                // The replay goes past the bat
                assertTrue(again.fromMs() < cue(script, CueKind.BAT).t());
                assertTrue(again.toMs() > cue(script, CueKind.BAT).t());
            }
        }
    }

    @Test
    void appealNobodyReviewedHasNoReview() {
        Appeal appeal = new Appeal(WicketType.LBW, null, true, true, 50, Appeal.Status.NOT_REVIEWED);
        MomentScript script = script(new BallResult(0, false, RIGHT_HANDER, null).withTrajectory(STRAIGHT)
                .withShot(Shot.NOWHERE).withAppeal(appeal), QUICK);
        assertNull(script.tracking());
        assertFalse(has(script, CueKind.REVIEW));
        assertFalse(has(script, CueKind.VERDICT));
        assertEquals(List.of(CameraKind.BEHIND_ARM, CameraKind.UMPIRE, CameraKind.SIDE_ON),
                script.shots().stream().map(CameraShot::kind).toList());
    }

    @Test
    void reviewThatBringsAMilestoneEndsOnItsVerdictLikeAnyOther() {
        BallResult out = lbw(true, true, 50, STRAIGHT);
        MomentScript plain = script(out, QUICK);
        MomentScript fifth = MomentDirector.script(MomentDirectorTest.ball(out, QUICK)
                .withMoment(new Moment(Moment.Kind.MILESTONE, 100, Moment.Celebration.BOWLING_MILESTONE))).orElseThrow();
        assertTrue(has(plain, CueKind.VERDICT));
        assertEquals(plain, fifth);
    }

    @Test
    void trackingIsWrittenWithTheContractsNames() {
        MomentScript script = script(lbw(true, true, 90, STRAIGHT), QUICK);
        JsonNode json = JsonMapper.builder().build().valueToTree(script).get("tracking");
        assertEquals(List.of("pitchedAt", "impactAt", "projected", "pitching", "impact", "wickets", "decision",
                "verdict", "umpiresCall"), List.copyOf(json.propertyNames()));
        assertEquals(List.of("t", "x", "y", "z"), List.copyOf(json.get("impactAt").propertyNames()));
        assertEquals("IN_LINE", json.get("pitching").asString());
        assertEquals("OUT", json.get("verdict").asString());
        assertNotNull(json.get("projected").get(8));
        assertTrue(JsonMapper.builder().build().valueToTree(script(MomentDirectorTest.bowled(STRAIGHT), QUICK))
                .get("tracking").isNull());
    }
}
