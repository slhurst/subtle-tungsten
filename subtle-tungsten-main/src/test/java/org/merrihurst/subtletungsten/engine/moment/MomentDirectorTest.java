package org.merrihurst.subtletungsten.engine.moment;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.CameraKind;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.CameraShot;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Cue;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.CueKind;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Keyframe;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Pace;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Track;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript;
import org.merrihurst.subtletungsten.engine.FieldPlacement;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.RetiredHurt;
import org.merrihurst.subtletungsten.model.MissedChance;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.pitch.Variation;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MomentDirectorTest {

    static final int BOUNDARY_M = 68;
    static final double STUMPS_Z = 10.06;
    static final double HALF_STUMPS_M = PitchSpot.HALF_STUMPS_CM / 100;
    static final double STUMPS_HIGH_M = 0.711;
    static final double MILLIMETRE = 0.0011;

    static final Field FIELD = Field.of(Position.FIRST_SLIP, Position.SECOND_SLIP, Position.GULLY, Position.POINT,
            Position.COVER, Position.MID_OFF, Position.MID_ON, Position.MIDWICKET, Position.LONG_LEG);
    static final Team SIDE = Teams.numbered("Fielders", 2, "Fielder", (i, b) -> i == 7 ? b.keeper() : b);
    static final Player KEEPER = SIDE.wicketkeeper();
    static final Player QUICK = Players.named("Quick").bowling(60, BowlingArm.RIGHT, BowlingStyle.FAST).build();
    static final Player SEAMER = Players.named("Seamer").bowling(60, BowlingArm.RIGHT, BowlingStyle.MEDIUM).build();
    static final Player SPINNER = Players.named("Spinner").bowling(60, BowlingArm.LEFT, BowlingStyle.FINGER_SPIN)
            .build();
    static final Player RIGHT_HANDER = Players.named("Right").batting(50, BattingHand.RIGHT).build();
    static final Player LEFT_HANDER = Players.named("Left").batting(50, BattingHand.LEFT).build();

    /** A good-length ball outside a right-hander's off stump that swings and seams a little. */
    static final Trajectory CHANNEL = trajectory(7, 20, BattingHand.RIGHT, 6, -3);

    static Trajectory trajectory(double fromStumpsM, double offsideCm, BattingHand hand, double swingCm,
                                 double deviationCm) {
        PitchSpot landed = PitchSpot.forBatter(fromStumpsM, offsideCm, hand);
        return new Trajectory(Angle.OVER_THE_WICKET, landed, landed, swingCm, deviationCm, Bounce.TRUE);
    }

    static BallResult result(int runs, WicketType wicket, Player fielder, Trajectory trajectory, Shot shot) {
        return new BallResult(runs, wicket != null, RIGHT_HANDER, wicket, fielder, null).withTrajectory(trajectory)
                .withShot(shot);
    }

    static MomentBall ball(BallResult result, Player bowler) {
        return new MomentBall(result, bowler, KEEPER, FieldPlacement.of(FIELD, SIDE, bowler), End.A, BOUNDARY_M, 12,
                1, 5, 3);
    }

    static MomentScript script(BallResult result, Player bowler) {
        return MomentDirector.script(ball(result, bowler)).orElseThrow();
    }

    static BallResult bowled(Trajectory trajectory) {
        return result(0, WicketType.BOWLED, null, trajectory, Shot.NOWHERE);
    }

    static BallResult six() {
        return result(6, null, null, CHANNEL, new Shot(-20, 118, true, null));
    }

    static BallResult four(boolean aerial) {
        return result(4, null, null, CHANNEL, new Shot(70, 100, aerial, null));
    }

    static BallResult caughtAt(Position position) {
        Player catcher = FieldPlacement.of(FIELD, SIDE, QUICK).players().get(position);
        return result(0, WicketType.CAUGHT, catcher, CHANNEL,
                new Shot(position.angle() + 1, 38, true, position));
    }

    /** One of every kind of script, bowled by each pace, to check what's true of them all. */
    static List<MomentScript> everyKind() {
        List<MomentScript> scripts = new ArrayList<>();
        for (Player bowler : List.of(QUICK, SEAMER, SPINNER)) {
            scripts.add(script(bowled(CHANNEL), bowler));
            scripts.add(script(result(0, WicketType.LBW, null, CHANNEL, Shot.NOWHERE), bowler));
            scripts.add(script(six(), bowler));
            scripts.add(script(four(false), bowler));
            scripts.add(script(four(true), bowler));
            scripts.add(script(caughtAt(Position.COVER), bowler));
            scripts.add(script(result(0, WicketType.CAUGHT, KEEPER, CHANNEL, new Shot(172, 19, true, null)),
                    bowler));
            scripts.add(script(result(0, WicketType.CAUGHT, bowler, CHANNEL, new Shot(3, 18, true, null)), bowler));
            scripts.add(script(result(0, null, null, CHANNEL, Shot.NOWHERE), bowler));
            scripts.add(script(result(1, null, null, CHANNEL, new Shot(-55, 38, false, Position.MIDWICKET)),
                    bowler));
            scripts.add(script(result(2, null, null, CHANNEL, new Shot(100, 70, true, null)), bowler));
            scripts.add(script(bowled(trajectory(-0.6, 0, BattingHand.RIGHT, 0, 0)), bowler));
            scripts.add(script(stumped(), bowler));
            scripts.add(script(missedStumping(), bowler));
            scripts.add(script(hitWicket(), bowler));
            scripts.add(script(droppedAt(Position.COVER), bowler));
            scripts.add(script(droppedAt(Position.SECOND_SLIP), bowler));
            for (int over = 1; over <= 3; over++) {
                scripts.add(scriptInOver(runOut(over - 1, over == 2, null), bowler, over));
            }
            scripts.add(script(result(3, null, null, CHANNEL, new Shot(60, 90, false, null)), bowler));
            scripts.add(script(hurting(RetiredHurt.Injury.KNOCK, result(0, null, null, CHANNEL, Shot.NOWHERE)),
                    bowler));
            scripts.add(script(hurting(RetiredHurt.Injury.CONCUSSION, result(0, null, null, CHANNEL, Shot.NOWHERE)),
                    bowler));
            scripts.add(script(hurting(RetiredHurt.Injury.SERIOUS, single()), bowler));
            scripts.add(script(hurting(RetiredHurt.Injury.CONCUSSION, four(false)), bowler));
        }
        return scripts;
    }

    /** A ball that hurt the batter, who retires. */
    static BallResult hurting(RetiredHurt.Injury injury, BallResult result) {
        return result.withRetired(new RetiredHurt(injury));
    }

    static Track track(MomentScript script, String actor) {
        return script.tracks().stream().filter(t -> t.actor().equals(actor)).findFirst().orElseThrow();
    }

    static Cue cue(MomentScript script, CueKind kind) {
        return script.cues().stream().filter(c -> c.kind() == kind).findFirst().orElseThrow();
    }

    static boolean has(MomentScript script, CueKind kind) {
        return script.cues().stream().anyMatch(c -> c.kind() == kind);
    }

    static Keyframe ballAt(MomentScript script, CueKind kind) {
        int t = cue(script, kind).t();
        return track(script, "ball").keyframes().stream().filter(k -> k.t() == t).findFirst().orElseThrow();
    }

    static Keyframe last(MomentScript script, String actor) {
        return track(script, actor).keyframes().getLast();
    }

    static double fromMiddle(Keyframe keyframe) {
        return Math.hypot(keyframe.x(), keyframe.z());
    }

    @Test
    void aWomensBallIsScriptedForWomenAndAMensAsBefore() {
        MomentScript.MomentCast mens = script(bowled(CHANNEL), QUICK).cast();
        MomentScript.MomentCast womens = MomentDirector.script(ball(bowled(CHANNEL), QUICK)
                .withCategory(Category.WOMEN)).orElseThrow().cast();

        assertEquals(new MomentScript.MomentCast(mens.strikerLeftHanded(), mens.bowlerLeftArm(), mens.bowlerPace())
                .withBowlerAction(mens.bowlerAction()).withLooks(mens.looks()), mens);
        assertEquals(mens.withCategory(Category.WOMEN), womens);
        assertTrue(womens.ballRadiusM() < mens.ballRadiusM());
    }

    @Test
    void bowledBallEndsOnTheStumps() {
        for (Player bowler : List.of(QUICK, SPINNER)) {
            Keyframe atStumps = ballAt(script(bowled(CHANNEL), bowler), CueKind.STUMPS);
            assertEquals(STUMPS_Z, atStumps.z(), MILLIMETRE);
            assertTrue(Math.abs(atStumps.x()) <= HALF_STUMPS_M, "on the stumps, not " + atStumps.x());
            assertTrue(atStumps.y() > 0 && atStumps.y() < STUMPS_HIGH_M, "below the bails, not " + atStumps.y());
        }
    }

    @Test
    void batIsPlayedAtABallThatBowlsTheBatterAsItPassesAndNotAtTheStumps() {
        for (Player bowler : List.of(QUICK, SEAMER, SPINNER)) {
            MomentScript script = script(bowled(CHANNEL), bowler);
            Keyframe atBat = ballAt(script, CueKind.BAT);
            assertTrue(atBat.z() < STUMPS_Z - 1.22, "in front of the crease, not " + atBat.z());
            assertTrue(cue(script, CueKind.BAT).t() < cue(script, CueKind.STUMPS).t());
            // What the page knows a ball that bowls the batter by (bowled in moments3d.js)
            assertEquals("MISS", cue(script, CueKind.BAT).detail());
            assertNull(cue(script, CueKind.STUMPS).actor());
        }
    }

    @Test
    void bowledBallThatWasMovingAwayIsCorrectedOnToTheStumps() {
        // It pitched well outside off and seamed further away, towards the bowler's left, so only a correction
        // brings it back
        MomentDirector.Staged strained = MomentDirector.stage(ball(
                bowled(trajectory(7, 30, BattingHand.RIGHT, 0, -10)), QUICK)).orElseThrow();
        MomentDirector.Staged straight = MomentDirector.stage(ball(
                bowled(trajectory(7, 0, BattingHand.RIGHT, 0, 2)), QUICK)).orElseThrow();
        assertEquals(31, strained.correctionCm(), 0.01);
        assertEquals(0, straight.correctionCm(), 0.01);
        assertTrue(Math.abs(ballAt(strained.script(), CueKind.STUMPS).x()) <= HALF_STUMPS_M);
    }

    @Test
    void lbwBallHitsThePadInFrontOfTheStumpsAndTheUmpireGivesIt() {
        MomentScript script = script(result(0, WicketType.LBW, null, CHANNEL, Shot.NOWHERE), QUICK);
        Keyframe atPad = ballAt(script, CueKind.BAT);
        assertTrue(atPad.z() < STUMPS_Z && atPad.z() > STUMPS_Z - 1.22, "in the crease, not " + atPad.z());
        assertTrue(Math.abs(atPad.x()) <= HALF_STUMPS_M);
        assertTrue(atPad.y() < 0.6);
        assertEquals("PADDED", cue(script, CueKind.BAT).detail());
        assertTrue(cue(script, CueKind.APPEAL).t() > cue(script, CueKind.BAT).t());
        assertEquals("umpire", cue(script, CueKind.FINGER).actor());
        assertEquals(List.of(CameraKind.BEHIND_ARM, CameraKind.UMPIRE, CameraKind.SIDE_ON),
                script.shots().stream().map(CameraShot::kind).toList());
    }

    @Test
    void umpireIsCutToAsTheyGiveADecision() {
        List<MomentScript> given = List.of(script(result(0, WicketType.LBW, null, CHANNEL, Shot.NOWHERE), QUICK),
                script(stumped(), SPINNER), script(runOut(0, false, null), QUICK), script(runOut(2, true, null), QUICK),
                celebrated(runOut(1, false, null), Moment.Celebration.FIELDING_WIN));
        for (MomentScript script : given) {
            int finger = cue(script, CueKind.FINGER).t();
            List<CameraShot> live = script.shots().stream().filter(shot -> !shot.replay()).toList();
            CameraShot umpire = live.stream().filter(shot -> shot.kind() == CameraKind.UMPIRE).findFirst().orElseThrow();
            // Just before the finger, so that it goes up on them, and long enough after to see it
            assertTrue(umpire.fromMs() < finger && umpire.fromMs() >= finger - 500);
            assertTrue(umpire.toMs() >= finger + 400);
            // The rest of the live picture is as it was, but for the cut
            int i = live.indexOf(umpire);
            assertEquals(live.get(i - 1).toMs(), umpire.fromMs());
            if (i + 1 < live.size()) {
                assertTrue(umpire.toMs() <= live.get(i + 1).fromMs());
                assertTrue(live.get(i + 1).toMs() - live.get(i + 1).fromMs() >= 500, "not a flicker");
            }
        }
        // Nobody asks about these
        for (BallResult plain : List.of(bowled(CHANNEL), hitWicket(), missedStumping(), caughtAt(Position.COVER))) {
            assertTrue(script(plain, QUICK).shots().stream().noneMatch(shot -> shot.kind() == CameraKind.UMPIRE));
        }
    }

    @Test
    void sixLandsBeyondTheRope() {
        MomentScript script = script(six(), QUICK);
        assertEquals(BOUNDARY_M, fromMiddle(ballAt(script, CueKind.ROPE)), 0.05);
        assertTrue(ballAt(script, CueKind.ROPE).y() > 1, "still in the air over the rope");
        assertTrue(fromMiddle(last(script, "ball")) > BOUNDARY_M + 5);
        assertEquals("LOFT", cue(script, CueKind.BAT).detail());
        assertEquals(List.of(CameraKind.BEHIND_ARM, CameraKind.FOLLOW_BALL, CameraKind.UMPIRE, CameraKind.STUMP),
                cameras(script));
    }

    @Test
    void sixOrAnUnorthodoxStrokeIsShownAgainFromTheStumpsUnlessThereIsSomethingToCelebrate() {
        List<BallResult> strokes = new ArrayList<>(List.of(six()));
        for (ShotKind kind : List.of(ShotKind.RAMP, ShotKind.REVERSE_SWEEP, ShotKind.SWITCH_HIT)) {
            strokes.add(result(4, null, null, CHANNEL, new Shot(130, 100, false, null).with(kind)));
        }
        for (BallResult stroke : strokes) {
            MomentScript script = script(stroke, QUICK);
            CameraShot again = script.shots().getLast();
            assertEquals(CameraKind.STUMP, again.kind());
            assertTrue(again.replay());
            int bat = cue(script, CueKind.BAT).t();
            assertTrue(again.fromMs() < bat && again.toMs() > bat, "the stroke is in it");
            // It has gone to the rope by then, so the replay gives nothing away
            assertTrue(script.shots().get(1).toMs() >= cue(script, CueKind.ROPE).t());
            for (Moment.Celebration celebration : List.of(Moment.Celebration.BATTING_MILESTONE,
                    Moment.Celebration.BATTING_WIN)) {
                MomentScript celebrated = celebrated(stroke, celebration);
                assertEquals(CameraKind.CELEBRATION, celebrated.shots().getLast().kind());
                assertTrue(celebrated.shots().stream().noneMatch(CameraShot::replay));
            }
        }
        assertTrue(script(four(false), QUICK).shots().stream().noneMatch(CameraShot::replay));
    }

    @Test
    void fourAlongTheGroundRunsToTheRope() {
        MomentScript script = script(four(false), QUICK);
        Keyframe atRope = ballAt(script, CueKind.ROPE);
        assertEquals(BOUNDARY_M, fromMiddle(atRope), 0.01);
        assertEquals(Vec.BALL_RADIUS, atRope.y(), MILLIMETRE);
        // It's on the grass well before the ring, and stays there
        List<Keyframe> ball = track(script, "ball").keyframes();
        assertTrue(ball.stream().filter(k -> k.t() > cue(script, CueKind.BAT).t() + 400)
                .allMatch(k -> k.y() <= Vec.BALL_RADIUS + MILLIMETRE));
        assertEquals(List.of(CameraKind.BEHIND_ARM, CameraKind.WIDE, CameraKind.UMPIRE), cameras(script));
    }

    @Test
    void umpireSignalsABoundaryOnceItHasReachedTheRope() {
        for (BallResult boundary : List.of(four(false), four(true), six())) {
            MomentScript script = script(boundary, QUICK);
            Cue signal = cue(script, CueKind.SIGNAL);
            assertEquals("umpire", signal.actor());
            assertEquals(boundary.runs() == 6 ? "SIX" : "FOUR", signal.detail());
            CameraShot umpire = script.shots().stream().filter(shot -> shot.kind() == CameraKind.UMPIRE).findFirst()
                    .orElseThrow();
            // The ball is seen over the rope first, and then the signal for long enough to read it
            assertTrue(umpire.fromMs() > cue(script, CueKind.ROPE).t() && umpire.fromMs() <= signal.t());
            assertTrue(umpire.toMs() >= signal.t() + 800 && umpire.toMs() <= script.durationMs());
            // With something to celebrate it's signalled all the same, but that is what is filmed
            MomentScript celebrated = celebrated(boundary, Moment.Celebration.BATTING_MILESTONE);
            assertTrue(has(celebrated, CueKind.SIGNAL));
            assertFalse(cameras(celebrated).contains(CameraKind.UMPIRE));
        }
        assertFalse(has(script(bowled(CHANNEL), QUICK), CueKind.SIGNAL));
    }

    @Test
    void noBallIsCalledAsItIsBowled() {
        MomentScript script = script(BallResult.extra(Extra.NO_BALL, 5, RIGHT_HANDER).withTrajectory(CHANNEL)
                .withShot(new Shot(70, 100, false, null)), QUICK);
        Cue called = cue(script, CueKind.NO_BALL);
        assertEquals("umpire", called.actor());
        assertTrue(called.t() > cue(script, CueKind.RELEASE).t() && called.t() < cue(script, CueKind.BAT).t());
        assertEquals("FOUR", cue(script, CueKind.SIGNAL).detail());
        assertFalse(has(script(four(false), QUICK), CueKind.NO_BALL));
    }

    @Test
    void fourInTheAirBouncesBeforeTheRope() {
        MomentScript script = script(four(true), QUICK);
        assertEquals(BOUNDARY_M, fromMiddle(ballAt(script, CueKind.ROPE)), 0.01);
        List<Keyframe> ball = track(script, "ball").keyframes();
        int bat = cue(script, CueKind.BAT).t();
        assertTrue(ball.stream().anyMatch(k -> k.t() > bat && k.y() > 3), "it goes over the infield");
        assertTrue(ball.stream().anyMatch(k -> k.t() > bat && k.t() < cue(script, CueKind.ROPE).t()
                && k.y() <= Vec.BALL_RADIUS + MILLIMETRE && fromMiddle(k) < BOUNDARY_M - 5), "and bounces inside");
    }

    private static void assertCaughtBy(MomentScript script, String catcher) {
        Cue caught = cue(script, CueKind.CATCH);
        assertEquals(catcher, caught.actor());
        Keyframe ball = ballAt(script, CueKind.CATCH);
        Keyframe hands = track(script, catcher).keyframes().stream().filter(k -> k.t() == caught.t()).findFirst()
                .orElseThrow();
        assertEquals(hands.x(), ball.x(), MILLIMETRE);
        assertEquals(hands.z(), ball.z(), MILLIMETRE);
        assertTrue(ball.y() >= 0.2 && ball.y() <= 2.3, "at a catchable height, not " + ball.y());
        // It stays caught
        assertEquals(ball, last(script, "ball"));
        assertTrue(has(script, CueKind.CELEBRATE));
    }

    @Test
    void catchInTheFieldIsInTheFieldersHands() {
        MomentScript script = script(caughtAt(Position.COVER), QUICK);
        assertCaughtBy(script, "COVER");
        assertEquals(List.of(CameraKind.BEHIND_ARM, CameraKind.WIDE, CameraKind.CATCH),
                script.shots().stream().map(CameraShot::kind).toList());
    }

    @Test
    void catchAtSlipComesOffTheEdge() {
        BallResult edged = result(0, WicketType.CAUGHT, null, CHANNEL,
                new Shot(156, 27, true, Position.SECOND_SLIP));
        MomentScript script = script(edged, QUICK);
        assertCaughtBy(script, "SECOND_SLIP");
        // It passes the outside edge: outside the line of the stumps on the off side, at a height a bat is
        Keyframe atBat = ballAt(script, CueKind.BAT);
        assertTrue(atBat.x() > HALF_STUMPS_M && atBat.x() < 0.6);
        assertEquals("FORWARD", cue(script, CueKind.BAT).detail());
        assertEquals(CameraKind.SIDE_ON, script.shots().getLast().kind());
        assertTrue(script.shots().getLast().replay());
        assertEquals(0.3, script.shots().getLast().rate());
    }

    @Test
    void catchBehindIsInTheKeepersGlovesWhereTheyStand() {
        BallResult behind = result(0, WicketType.CAUGHT, KEEPER, CHANNEL, new Shot(172, 19, true, null));
        MomentScript back = script(behind, QUICK);
        MomentScript up = script(behind, SPINNER);
        assertCaughtBy(back, "keeper");
        assertCaughtBy(up, "keeper");
        assertTrue(ballAt(back, CueKind.CATCH).z() > STUMPS_Z + 8, "standing back to pace");
        assertTrue(ballAt(up, CueKind.CATCH).z() < STUMPS_Z + 1.5, "standing up to spin");
    }

    @Test
    void catchBehindGivenOnAppealIsAThinEdgeToTheKeeper() {
        // The engine saves these as going nowhere, as it does the appeals that are turned down
        Appeal appeal = new Appeal(WicketType.CAUGHT, KEEPER, true, true, 50, Appeal.Status.NOT_REVIEWED);
        BallResult given = new BallResult(0, false, RIGHT_HANDER, null).withTrajectory(CHANNEL)
                .withShot(Shot.NOWHERE).withAppeal(appeal);
        for (Player bowler : List.of(QUICK, SPINNER)) {
            MomentScript script = script(given, bowler);
            assertCaughtBy(script, "keeper");
            assertTrue(ballAt(script, CueKind.BAT).x() > HALF_STUMPS_M, "past the outside edge");
        }
        assertCaughtBy(script(result(0, WicketType.CAUGHT, KEEPER, CHANNEL, Shot.NOWHERE), QUICK), "keeper");
    }

    @Test
    void anOverturnedCatchBehindGoesThroughToTheKeeperUntouched() {
        // The ball was placed as the catch the umpire gave, before the review found the batter hadn't hit it
        Appeal appeal = new Appeal(WicketType.CAUGHT, KEEPER, true, false, 90, Appeal.Status.OVERTURNED);
        BallResult overturned = new BallResult(0, false, RIGHT_HANDER, null).withTrajectory(CHANNEL)
                .withShot(new Shot(172, 19, false, null)).withAppeal(appeal);
        for (Player bowler : List.of(QUICK, SPINNER)) {
            MomentScript script = script(overturned, bowler);
            assertEquals(script(overturned.withShot(Shot.NOWHERE), bowler), script);
            assertTrue(last(script, "ball").y() > 0.2, "it's taken, not run along the grass");
        }
    }

    @Test
    void catchDownTheLegSideComesOffTheInsideEdge() {
        BallResult behind = result(0, WicketType.CAUGHT, KEEPER, CHANNEL, new Shot(-172, 19, true, null));
        MomentScript script = script(behind, QUICK);
        assertCaughtBy(script, "keeper");
        assertTrue(ballAt(script, CueKind.BAT).x() < 0);
    }

    @Test
    void caughtAndBowledIsInTheBowlersHands() {
        BallResult returned = result(0, WicketType.CAUGHT, QUICK, CHANNEL, new Shot(3, 18, true, null));
        MomentScript script = script(returned, QUICK);
        assertCaughtBy(script, "bowler");
        // The bowler goes from the crease to the catch, rather than off on a follow-through
        assertEquals(3, track(script, "bowler").keyframes().size());
    }

    @Test
    void catchByAFielderTheShotDoesntNameGoesToTheScorecardsCatcher() {
        Player catcher = FieldPlacement.of(FIELD, SIDE, QUICK).players().get(Position.MID_ON);
        MomentScript named = script(result(0, WicketType.CAUGHT, catcher, CHANNEL, new Shot(60, 40, true, null)),
                QUICK);
        MomentScript nobody = script(result(0, WicketType.CAUGHT, null, CHANNEL, new Shot(60, 40, true, null)),
                QUICK);
        assertCaughtBy(named, "MID_ON");
        // With nobody to go on, whoever is nearest takes it
        assertCaughtBy(nobody, "COVER");
    }

    @Test
    void everyPathPassesThroughTheLandingSpotAsItPitches() {
        for (BattingHand hand : BattingHand.values()) {
            Trajectory trajectory = trajectory(6.5, 14, hand, -8, 5);
            List<BallResult> results = List.of(bowled(trajectory),
                    result(0, WicketType.LBW, null, trajectory, Shot.NOWHERE),
                    result(6, null, null, trajectory, new Shot(-20, 118, true, null)),
                    result(4, null, null, trajectory, new Shot(70, 100, false, null)),
                    result(0, WicketType.CAUGHT, KEEPER, trajectory, new Shot(172, 19, true, null)),
                    result(0, null, null, trajectory, Shot.NOWHERE));
            for (BallResult result : results) {
                Keyframe pitched = ballAt(script(result, SEAMER), CueKind.PITCH);
                assertEquals(-trajectory.landed().lineCm() / 100, pitched.x(), MILLIMETRE);
                assertEquals(Vec.BALL_RADIUS, pitched.y(), MILLIMETRE);
                assertEquals(STUMPS_Z - 6.5, pitched.z(), MILLIMETRE);
                // +x is a right-hander's off side and a left-hander's leg side
                int off = hand == BattingHand.RIGHT ? 1 : -1;
                assertEquals(trajectory.landed().offsideCm(hand) / 100, pitched.x() * off, MILLIMETRE);
            }
        }
    }

    @Test
    void swingBendsTheBallInTheAirWithoutMovingWhereItLands() {
        // Positive swing is towards the bowler's right, which is -x
        Trajectory straight = trajectory(7, 20, BattingHand.RIGHT, 0, 0);
        Trajectory swung = trajectory(7, 20, BattingHand.RIGHT, 30, 0);
        MomentScript without = script(bowled(straight), QUICK);
        MomentScript with = script(bowled(swung), QUICK);
        assertEquals(ballAt(without, CueKind.PITCH), ballAt(with, CueKind.PITCH));
        int halfway = (cue(with, CueKind.RELEASE).t() + cue(with, CueKind.PITCH).t()) / 2;
        Keyframe bent = track(with, "ball").keyframes().stream().filter(k -> k.t() >= halfway).findFirst()
                .orElseThrow();
        Keyframe unbent = track(without, "ball").keyframes().stream().filter(k -> k.t() == bent.t()).findFirst()
                .orElseThrow();
        // Half way there it's still a quarter of the swing short of the straight line, on the side it started from
        assertEquals(0.075, bent.x() - unbent.x(), 0.01);
    }

    @Test
    void fullTossReachesTheBatterWithoutPitching() {
        MomentScript script = script(bowled(trajectory(-0.6, 0, BattingHand.RIGHT, 0, 0)), QUICK);
        assertFalse(has(script, CueKind.PITCH));
        Keyframe atStumps = ballAt(script, CueKind.STUMPS);
        assertEquals(STUMPS_Z, atStumps.z(), MILLIMETRE);
        assertTrue(atStumps.y() < STUMPS_HIGH_M);
        // The replay still starts before it gets there
        assertTrue(script.shots().getLast().fromMs() < cue(script, CueKind.STUMPS).t());
    }

    @Test
    void bounceDecidesHowHighTheBallGetsUp() {
        double[] heights = new double[Bounce.values().length];
        for (Bounce bounce : Bounce.values()) {
            PitchSpot landed = PitchSpot.forBatter(9, 20, BattingHand.RIGHT);
            Trajectory trajectory = new Trajectory(Angle.OVER_THE_WICKET, landed, landed, 0, 0, bounce);
            MomentScript script = script(result(0, null, null, trajectory, Shot.NOWHERE), QUICK);
            heights[bounce.ordinal()] = last(script, "ball").y();
        }
        assertTrue(heights[Bounce.KEPT_LOW.ordinal()] < heights[Bounce.TRUE.ordinal()]);
        assertTrue(heights[Bounce.TRUE.ordinal()] < heights[Bounce.STEEP.ordinal()]);
    }

    @Test
    void ballKeyframesAreInOrderCloseTogetherAndExactAtEachCue() {
        for (MomentScript script : everyKind()) {
            List<Keyframe> ball = track(script, "ball").keyframes();
            assertEquals(cue(script, CueKind.RELEASE).t(), ball.getFirst().t(), "the ball appears as it's let go");
            for (int i = 1; i < ball.size(); i++) {
                int gap = ball.get(i).t() - ball.get(i - 1).t();
                assertTrue(gap > 0 && gap <= 40, "keyframes " + gap + "ms apart");
                assertTrue(ball.get(i).y() >= Vec.BALL_RADIUS - MILLIMETRE, "never under the ground");
            }
            for (Cue cue : script.cues()) {
                if (cue.t() <= ball.getLast().t()) {
                    assertTrue(ball.stream().anyMatch(k -> k.t() == cue.t()), "a keyframe at " + cue.kind());
                }
            }
        }
    }

    @Test
    void everyTrackAndCueIsInTimeOrderAndInsideTheScript() {
        for (MomentScript script : everyKind()) {
            for (Track track : script.tracks()) {
                List<Keyframe> keyframes = track.keyframes();
                assertFalse(keyframes.isEmpty());
                for (int i = 1; i < keyframes.size(); i++) {
                    assertTrue(keyframes.get(i).t() > keyframes.get(i - 1).t(), track.actor() + " out of order");
                }
                assertTrue(keyframes.getLast().t() <= script.durationMs(), track.actor() + " runs over");
                if (!track.actor().equals("ball")) {
                    assertEquals(0, keyframes.getFirst().t());
                    assertTrue(keyframes.stream().allMatch(k -> k.y() == 0), "figures stay on the ground");
                }
            }
            for (int i = 1; i < script.cues().size(); i++) {
                assertTrue(script.cues().get(i).t() >= script.cues().get(i - 1).t());
            }
            assertTrue(script.cues().getLast().t() <= script.durationMs());
            assertEquals(CueKind.RELEASE, script.cues().getFirst().kind());
        }
    }

    @Test
    void camerasShowAFewSecondsAndReplayWicketsInSlowMotion() {
        for (MomentScript script : everyKind()) {
            int watched = Cameras.watchedMs(script.shots());
            // A ball with nothing to it is over sooner, but anything shown again isn't
            boolean again = script.shots().stream().anyMatch(CameraShot::replay);
            assertTrue(watched >= (again ? 4_000 : 1_500) && watched <= longestMs(script),
                    "watched for " + watched + "ms: " + script.cues() + script.shots());
            assertEquals(CameraKind.BEHIND_ARM, script.shots().getFirst().kind());
            assertTrue(script.shots().getFirst().fromMs() < cue(script, CueKind.RELEASE).t());
            // A wicket is shown again, and so are a chance that went down and a six
            boolean wicket = has(script, CueKind.STUMPS) || has(script, CueKind.CATCH) || has(script, CueKind.FINGER)
                    || has(script, CueKind.DROP);
            boolean six = has(script, CueKind.ROPE) && fromMiddle(last(script, "ball")) > BOUNDARY_M + 5;
            assertEquals(wicket || six, script.shots().getLast().replay());
            for (CameraShot shot : script.shots()) {
                assertTrue(shot.fromMs() >= 0 && shot.fromMs() < shot.toMs() && shot.toMs() <= script.durationMs());
                assertEquals(shot.replay() ? 0.3 : 1, shot.rate());
            }
        }
        assertTrue(Cameras.watchedMs(script(six(), QUICK).shots()) <= 7_500);
        assertTrue(Cameras.watchedMs(script(four(false), QUICK).shots()) <= 6_000);
    }

    /**
     * The longest a script may take to watch: the running isn't cut, so it's as much longer as that is long, before a quarter of
     * a second may have been taken off the end of it.
     */
    private static int longestMs(MomentScript script) {
        boolean ran = Math.abs(last(script, "striker").z() - track(script, "striker").keyframes().getFirst().z()) > 3
                || track(script, "striker").keyframes().stream().anyMatch(k -> k.z() < 0);
        int running = script.shots().stream()
                .filter(shot -> List.of(CameraKind.WIDE, CameraKind.UMPIRE).contains(shot.kind()))
                .mapToInt(shot -> shot.toMs() - shot.fromMs()).sum();
        return Cameras.LONGEST_MS + (ran ? Math.max(0, running + 250 - Cameras.RUNNING_ROOM_MS) + 1 : 0);
    }

    @Test
    void battersAreWatchedRunningWithoutACut() {
        List<MomentScript> scripts = new ArrayList<>();
        for (int runs = 1; runs <= 3; runs++) {
            BallResult run = result(runs, null, null, CHANNEL, new Shot(60, 70, false, null));
            scripts.add(script(run, QUICK));
            scripts.add(celebrated(run, Moment.Celebration.BATTING_WIN));
            scripts.add(celebrated(run, Moment.Celebration.BATTING_MILESTONE));
            for (boolean nonStrikerOut : List.of(false, true)) {
                scripts.add(script(runOut(runs - 1, nonStrikerOut, null), QUICK));
                scripts.add(celebrated(runOut(runs - 1, nonStrikerOut, null), Moment.Celebration.FIELDING_WIN));
            }
        }
        for (MomentScript script : scripts) {
            List<CameraShot> live = script.shots().stream()
                    .filter(shot -> !shot.replay() && shot.kind() != CameraKind.CELEBRATION).toList();
            for (int i = 1; i < live.size(); i++) {
                assertEquals(live.get(i - 1).toMs(), live.get(i).fromMs(), "a jump in " + live);
            }
            assertEquals(1, live.stream().filter(shot -> shot.kind() == CameraKind.WIDE).count());
        }
    }

    @Test
    void battersPullUpAtTheCreaseTurnAndComeBackForAnotherRun() {
        for (MomentScript script : List.of(script(runOut(1, false, null), QUICK),
                script(result(2, null, null, CHANNEL, new Shot(60, 70, false, null)), QUICK))) {
            for (String batter : List.of("striker", "nonStriker")) {
                int end = batter.equals("striker") ? -1 : 1;
                List<Keyframe> keys = track(script, batter).keyframes();
                int turn = 0;
                while (Math.abs(keys.get(turn).z() - end * Flight.Running.TURN_Z) > MILLIMETRE) {
                    turn++;
                }
                Keyframe there = keys.get(turn);
                Keyframe leaves = keys.get(turn + 1);
                assertEquals(there.z(), leaves.z(), MILLIMETRE, "they are still as they turn");
                assertEquals(Flight.Running.TURNING_MS, leaves.t() - there.t());
                // In at half pace and out at half pace, with the full run on either side. The non-striker had backed
                // up, and so had a little less to run at first
                double flatOut = speed(keys.get(turn - 2), keys.get(turn - 1));
                assertEquals(flatOut / 2, speed(keys.get(turn - 1), there), 0.25);
                assertEquals(flatOut / 2, speed(leaves, keys.get(turn + 2)), 0.25);
                assertEquals(flatOut, speed(keys.get(turn + 2), keys.get(turn + 3)), 0.5);
                // And the way back is the other way
                assertTrue((keys.get(turn + 3).z() - leaves.z()) * end < -10);
            }
        }
    }

    @Test
    void fielderHoldsTheBallUntilABatterTakesOnTheSecondAndThrowsThemOut() {
        MomentScript script = script(runOut(1, false, null), QUICK);
        Cue thrown = cue(script, CueKind.THROW);
        int heldMs = thrown.t() - cue(script, CueKind.GATHER).t() - 350;
        assertTrue(heldMs > 0 && heldMs <= 900, "held for " + heldMs + "ms");
        assertEquals(ballAt(script, CueKind.GATHER).x(), ballAt(script, CueKind.THROW).x(), MILLIMETRE);
        // By the throw the batters have turned, and are on their way back
        assertTrue(at(script, "striker", thrown.t()).z() > -Flight.Running.TURN_Z + 1);
        assertTrue(cue(script, CueKind.STUMPS).t() > thrown.t());
    }

    @Test
    void nobodyDawdlesToTheBallOrUpToTheStumps() {
        for (MomentScript script : List.of(script(runOut(0, false, null), QUICK), script(runOut(1, false, null), QUICK),
                script(single(), QUICK))) {
            for (String actor : List.of("keeper", "MIDWICKET")) {
                List<Keyframe> keys = track(script, actor).keyframes();
                assertTrue(speed(keys.get(keys.size() - 2), keys.getLast()) > 3.4, actor + " dawdles");
            }
        }
    }

    private static double speed(Keyframe a, Keyframe b) {
        return Math.hypot(b.x() - a.x(), b.z() - a.z()) / (b.t() - a.t()) * 1_000;
    }

    @Test
    void everyActorHasATrackInTheContractsOrder() {
        MomentScript script = script(bowled(CHANNEL), QUICK);
        assertEquals(List.of("ball", "bowler", "striker", "nonStriker", "keeper", "umpire", "squareLegUmpire",
                        "FIRST_SLIP", "SECOND_SLIP", "GULLY", "POINT", "COVER", "MID_OFF", "MID_ON", "MIDWICKET",
                        "LONG_LEG"),
                script.tracks().stream().map(Track::actor).toList());
        assertEquals(BOUNDARY_M, script.ground().boundaryM());
        assertEquals(End.A, script.end());
        assertEquals(cue(script, CueKind.CELEBRATE).t(), script.durationMs() - 900);
    }

    @Test
    void fieldersStandWhereTheGroundPictureDrawsThem() {
        MomentScript script = script(bowled(CHANNEL), QUICK);
        // Point is square on the off side, 40% of the way from the bat to a rope that's a circle about the middle
        double toRope = Math.sqrt(BOUNDARY_M * BOUNDARY_M - 8.84 * 8.84);
        Keyframe point = last(script, "POINT");
        assertEquals(0.4 * toRope, point.x(), MILLIMETRE);
        assertEquals(8.84, point.z(), MILLIMETRE);
        // Mid-off is 20 degrees to the off side of straight, where the rope is furthest from the bat
        Keyframe midOff = last(script, "MID_OFF");
        assertEquals(Math.toDegrees(Math.atan2(midOff.x(), 8.84 - midOff.z())), 20, 0.01);
        Keyframe slip = last(script, "FIRST_SLIP");
        assertTrue(slip.x() > 0 && slip.z() > STUMPS_Z, "behind the bat on the off side");
        // The square leg umpire is on the leg side, level with the crease
        assertTrue(last(script, "squareLegUmpire").x() < 0);
        assertTrue(last(script, "umpire").z() < -STUMPS_Z);
    }

    @Test
    void fieldersInTheRingWalkInAndAreInTheirPlacesAsTheBallIsBowled() {
        for (Player bowler : List.of(QUICK, SPINNER)) {
            MomentScript script = script(bowled(CHANNEL), bowler);
            int release = cue(script, CueKind.RELEASE).t();
            for (String fielder : List.of("POINT", "COVER", "MID_OFF", "LONG_LEG")) {
                List<Keyframe> walk = track(script, fielder).keyframes();
                Keyframe place = walk.getLast();
                assertEquals(release, place.t());
                double walked = fromBat(walk.getFirst()) - fromBat(place);
                assertTrue(walked >= 0.5 && walked <= 2.5, fielder + " walked in " + walked + "m");
                assertTrue(fromMiddle(walk.getFirst()) < BOUNDARY_M, fielder + " is over the rope");
                Keyframe sets = walk.get(walk.size() - 2);
                assertTrue(walked / (release - sets.t()) * 1_000 < 1.4, fielder + " walks and doesn't run");
            }
            assertEquals(1, track(script, "FIRST_SLIP").keyframes().size());
        }
    }

    private static double fromBat(Keyframe keyframe) {
        return Math.hypot(keyframe.x(), keyframe.z() - 8.84);
    }

    @Test
    void leftHandersMirror() {
        Shot shot = new Shot(70, 100, false, null);
        MomentScript right = script(new BallResult(4, false, RIGHT_HANDER, null)
                .withTrajectory(trajectory(7, 20, BattingHand.RIGHT, 0, 0)).withShot(shot), QUICK);
        MomentScript left = script(new BallResult(4, false, LEFT_HANDER, null)
                .withTrajectory(trajectory(7, 20, BattingHand.LEFT, 0, 0)).withShot(shot), QUICK);
        assertFalse(right.cast().strikerLeftHanded());
        assertTrue(left.cast().strikerLeftHanded());
        // The field, the square leg umpire, where it pitched and where it went are all on the other side
        for (String actor : List.of("POINT", "FIRST_SLIP", "MID_ON", "LONG_LEG", "striker", "squareLegUmpire",
                "keeper")) {
            assertEquals(-last(right, actor).x(), last(left, actor).x(), MILLIMETRE, actor);
            assertEquals(last(right, actor).z(), last(left, actor).z(), MILLIMETRE, actor);
        }
        assertTrue(last(right, "POINT").x() > 0);
        assertEquals(-ballAt(right, CueKind.PITCH).x(), ballAt(left, CueKind.PITCH).x(), MILLIMETRE);
        assertEquals(-ballAt(right, CueKind.ROPE).x(), ballAt(left, CueKind.ROPE).x(), MILLIMETRE);
        assertEquals(ballAt(right, CueKind.ROPE).z(), ballAt(left, CueKind.ROPE).z(), MILLIMETRE);
        assertTrue(ballAt(right, CueKind.ROPE).x() > 0, "a right-hander's off side is +x");
        // The bowler doesn't change sides for the batter
        assertEquals(track(right, "bowler"), track(left, "bowler"));
    }

    @Test
    void bowlerRunsInFromTheirSideOfTheStumpsAtTheirPace() {
        MomentScript quick = script(bowled(CHANNEL), QUICK);
        MomentScript slow = script(bowled(CHANNEL), SPINNER);
        assertEquals(Pace.FAST, quick.cast().bowlerPace());
        assertEquals(Pace.MEDIUM, script(bowled(CHANNEL), SEAMER).cast().bowlerPace());
        assertEquals(Pace.SPIN, slow.cast().bowlerPace());
        assertFalse(quick.cast().bowlerLeftArm());
        assertTrue(slow.cast().bowlerLeftArm());
        List<Keyframe> runUp = track(quick, "bowler").keyframes();
        assertTrue(runUp.get(1).z() - runUp.get(0).z() > track(slow, "bowler").keyframes().get(1).z()
                - track(slow, "bowler").keyframes().get(0).z(), "a quick bowler runs further");
        assertEquals(cue(quick, CueKind.RELEASE).t(), runUp.get(1).t());
        assertTrue(cue(quick, CueKind.RELEASE).t() > cue(slow, CueKind.RELEASE).t());
        assertTrue(runUp.get(2).z() > runUp.get(1).z(), "and follows through down the pitch");
        // Over the wicket the arm is next to the stumps: a right-armer's body is on +x and a left-armer's on -x
        Keyframe rightArmOver = track(quick, "ball").keyframes().getFirst();
        Keyframe leftArmOver = track(slow, "ball").keyframes().getFirst();
        assertTrue(rightArmOver.x() > 0 && rightArmOver.x() < runUp.get(1).x());
        assertTrue(leftArmOver.x() < 0 && leftArmOver.x() > track(slow, "bowler").keyframes().get(1).x());
        PitchSpot landed = CHANNEL.landed();
        Trajectory round = new Trajectory(Angle.ROUND_THE_WICKET, landed, landed, 0, 0, Bounce.TRUE);
        Keyframe rightArmRound = track(script(bowled(round), QUICK), "ball").keyframes().getFirst();
        assertTrue(rightArmRound.x() < -0.75, "round the wicket the arm is the far one");
        Trajectory wide = new Trajectory(Angle.WIDE_ROUND_THE_WICKET, landed, landed, 0, 0, Bounce.TRUE);
        Keyframe rightArmWide = track(script(bowled(wide), QUICK), "ball").keyframes().getFirst();
        assertTrue(rightArmWide.x() < rightArmRound.x() - 0.2, "and wide of the crease it's further out");
        // The non-striker stands on the other side from the bowler
        assertTrue(last(quick, "nonStriker").x() < 0);
    }

    @Test
    void quickerBallsGetThereSooner() {
        MomentScript quick = script(bowled(CHANNEL), QUICK);
        MomentScript slow = script(bowled(CHANNEL), SPINNER);
        assertTrue(cue(quick, CueKind.STUMPS).t() - cue(quick, CueKind.RELEASE).t()
                < cue(slow, CueKind.STUMPS).t() - cue(slow, CueKind.RELEASE).t());
    }

    @Test
    void aSlowerBallTakesLongerToGetThere() {
        MomentScript stock = script(bowled(CHANNEL), QUICK);
        MomentScript slower = script(bowled(CHANNEL.withVariation(new Variation(Variation.Kind.SLOWER_BALL, false))),
                QUICK);
        assertTrue(cue(slower, CueKind.STUMPS).t() - cue(slower, CueKind.RELEASE).t()
                > cue(stock, CueKind.STUMPS).t() - cue(stock, CueKind.RELEASE).t());
        assertEquals(track(stock, "bowler").keyframes(), track(slower, "bowler").keyframes(),
                "the bowler runs in as for any other");
    }

    @Test
    void ballLeftAloneCarriesThroughToTheKeeper() {
        MomentScript script = script(result(0, null, null, trajectory(7, 40, BattingHand.RIGHT, 0, 0),
                Shot.NOWHERE), QUICK);
        assertEquals("LEAVE", cue(script, CueKind.BAT).detail());
        Keyframe taken = last(script, "ball");
        assertEquals(last(script, "keeper").x(), taken.x(), MILLIMETRE);
        assertTrue(taken.z() > STUMPS_Z + 8 && taken.y() >= 0.3);
        assertEquals(8.84, ballAt(script, CueKind.BAT).z(), 0.03);
        assertEquals(1, script.shots().size());
    }

    @Test
    void ballMissedThatWasHeadingForTheStumpsIsMovedPastThem() {
        MomentDirector.Staged straight = MomentDirector.stage(ball(
                result(0, null, null, trajectory(4, 0, BattingHand.RIGHT, 0, 0), Shot.NOWHERE), QUICK)).orElseThrow();
        assertEquals("MISS", cue(straight.script(), CueKind.BAT).detail());
        assertEquals(22, straight.correctionCm(), 0.01);
        // A bouncer on the same line goes over them, so needs no help
        MomentDirector.Staged bouncer = MomentDirector.stage(ball(
                result(0, null, null, trajectory(12, 0, BattingHand.RIGHT, 0, 0), Shot.NOWHERE), QUICK)).orElseThrow();
        assertEquals(0, bouncer.correctionCm(), 0.01);
        // One going down the leg side stays on that side
        MomentDirector.Staged legSide = MomentDirector.stage(ball(
                result(0, null, null, trajectory(4, -10, BattingHand.RIGHT, 0, 0), Shot.NOWHERE), QUICK))
                .orElseThrow();
        assertEquals(12, legSide.correctionCm(), 0.01);
        assertTrue(last(legSide.script(), "ball").x() < 0);
    }

    @Test
    void appealTurnedDownIsNeverALeave() {
        Appeal appeal = new Appeal(WicketType.LBW, null, false, false, 50, Appeal.Status.NOT_REVIEWED);
        BallResult notOut = new BallResult(0, false, RIGHT_HANDER, null)
                .withTrajectory(trajectory(7, 40, BattingHand.RIGHT, 0, 0)).withShot(Shot.NOWHERE).withAppeal(appeal);
        assertEquals("MISS", cue(script(notOut, QUICK), CueKind.BAT).detail());
    }

    @Test
    void ballPlayedToAFielderIsMetByThem() {
        MomentScript script = script(single(), QUICK);
        Cue gathered = cue(script, CueKind.GATHER);
        assertEquals("MIDWICKET", gathered.actor());
        Keyframe ball = ballAt(script, CueKind.GATHER);
        assertEquals(last(script, "MIDWICKET").t(), gathered.t());
        // It's in front of them, a stride away
        assertEquals(0.4, Math.hypot(last(script, "MIDWICKET").x() - ball.x(), last(script, "MIDWICKET").z() - ball.z()),
                MILLIMETRE);
        assertEquals(Vec.BALL_RADIUS, ball.y(), MILLIMETRE);
        assertEquals(2, script.shots().size());
        // They come in to it once they have seen it, no faster than anybody runs, and get to it before it would
        // have got to them
        List<Keyframe> fielder = track(script, "MIDWICKET").keyframes();
        Keyframe from = fielder.get(fielder.size() - 2);
        assertTrue(from.t() > cue(script, CueKind.BAT).t(), "they set off after it's hit");
        double metres = Math.hypot(ball.x() - from.x(), ball.z() - from.z());
        assertTrue(metres > 2, "they come " + metres + "m in to it");
        assertTrue(metres / (gathered.t() - from.t()) * 1_000 <= 6.51);
        assertTrue(fromMiddle(ball) < fromMiddle(from), "it's met on its way to them");
    }

    @Test
    void ballPlayedForARunIsThrownInToTheKeeperOnceTheBattersAreHome() {
        MomentScript script = script(single(), QUICK);
        Cue gathered = cue(script, CueKind.GATHER);
        Cue thrown = cue(script, CueKind.THROW);
        assertEquals(gathered.actor(), thrown.actor());
        assertTrue(thrown.t() > gathered.t(), "it's picked up before it's thrown");
        // Until it's thrown it is where it was picked up
        assertEquals(ballAt(script, CueKind.GATHER).x(), ballAt(script, CueKind.THROW).x(), MILLIMETRE);
        assertEquals(ballAt(script, CueKind.GATHER).z(), ballAt(script, CueKind.THROW).z(), MILLIMETRE);
        Keyframe taken = last(script, "ball");
        assertEquals(0, taken.x(), 0.5);
        assertTrue(taken.z() > STUMPS_Z && taken.z() < STUMPS_Z + 1, "it comes in to the keeper's stumps");
        assertTrue(taken.y() > 0.5, "into the gloves, and not along the ground");
        Keyframe keeper = last(script, "keeper");
        assertTrue(keeper.t() <= taken.t(), "the keeper is there for it");
        // And has it from then on
        assertEquals("keeper", cue(script, CueKind.TAKE).actor());
        assertEquals(taken.t(), cue(script, CueKind.TAKE).t());
        assertEquals(0.4, Math.hypot(keeper.x() - taken.x(), keeper.z() - taken.z()), MILLIMETRE,
                "in front of them, and not where they stand");
        assertTrue(taken.x() < keeper.x(), "on the side it came from");
        // Nobody was run out, so the batters are home before it is
        assertTrue(last(script, "striker").t() < taken.t());
        assertTrue(last(script, "nonStriker").t() < taken.t());
        assertTrue(taken.t() <= script.durationMs());
        assertFalse(has(script, CueKind.STUMPS));
    }

    @Test
    void ballRunForTwoIsNotInAHandLongBeforeItIsThrownIn() {
        // Past cover, who could have cut it off a second after it was hit
        MomentScript script = script(result(2, null, null, CHANNEL, new Shot(60, 70, false, null)), QUICK);
        Cue gathered = cue(script, CueKind.GATHER);
        Cue thrown = cue(script, CueKind.THROW);
        assertTrue(thrown.t() - gathered.t() <= 350 + 900, "held for " + (thrown.t() - gathered.t()) + "ms");
        Keyframe fielder = last(script, gathered.actor());
        Keyframe ball = ballAt(script, CueKind.GATHER);
        assertEquals(0.4, Math.hypot(fielder.x() - ball.x(), fielder.z() - ball.z()), MILLIMETRE);
        assertTrue(fromMiddle(ball) > 35, "it's fetched from where it stopped, " + fromMiddle(ball) + "m out");
        assertTrue(last(script, "striker").t() < last(script, "ball").t(), "the batters are home before it is");
    }

    @Test
    void ballPlayedForNoRunIsPickedUpAndKept() {
        MomentScript script = script(result(0, null, null, CHANNEL, new Shot(-55, 38, false, Position.MIDWICKET)),
                QUICK);
        assertEquals("MIDWICKET", cue(script, CueKind.GATHER).actor());
        assertFalse(has(script, CueKind.THROW));
        assertFalse(has(script, CueKind.TAKE));
        assertEquals(cue(script, CueKind.GATHER).t(), last(script, "ball").t());
        assertEquals(1, track(script, "keeper").keyframes().size(), "the keeper has nothing to come up for");
    }

    @Test
    void ballThatNobodyGetsToWhileItIsWatchedIsStillBeingChasedAtTheEnd() {
        // Straight past the bowler and a long way beyond mid-off and mid-on, with only a single to run
        MomentScript script = script(result(1, null, null, CHANNEL, new Shot(0, 90, false, null)), QUICK);
        assertFalse(has(script, CueKind.GATHER));
        assertFalse(has(script, CueKind.THROW));
        assertEquals(Vec.BALL_RADIUS, last(script, "ball").y(), MILLIMETRE);
        Track chaser = script.tracks().stream().filter(t -> !List.of("ball", "bowler", "striker", "nonStriker")
                .contains(t.actor()) && t.keyframes().getLast().t() > cue(script, CueKind.BAT).t()).findFirst()
                .orElseThrow();
        Keyframe got = chaser.keyframes().getLast();
        assertTrue(Math.hypot(got.x() - last(script, "ball").x(), got.z() - last(script, "ball").z()) > 1,
                "they haven't got to it");
    }

    @Test
    void ballPlayedIntoAGapIsChasedByTheNearestFielderAtARun() {
        MomentScript script = script(result(2, null, null, CHANNEL, new Shot(100, 70, false, null)), QUICK);
        List<Keyframe> chase = track(script, "POINT").keyframes();
        // They walk in with the bowler first
        assertEquals(5, chase.size());
        Keyframe from = chase.get(3);
        Keyframe to = chase.get(4);
        double speed = Math.hypot(to.x() - from.x(), to.z() - from.z()) / (to.t() - from.t()) * 1_000;
        assertTrue(speed > 3 && speed <= 6.51, "running at " + speed);
    }

    @Test
    void boundaryIsChasedButNotCaughtUpWith() {
        for (MomentScript script : List.of(script(four(false), QUICK), script(six(), QUICK))) {
            Keyframe rope = ballAt(script, CueKind.ROPE);
            List<Track> chasers = script.tracks().stream()
                    .filter(t -> !t.actor().equals("ball") && !t.actor().equals("bowler")
                            && !t.actor().equals("striker") && !t.actor().equals("nonStriker")
                            && t.keyframes().getLast().t() > cue(script, CueKind.BAT).t()).toList();
            assertEquals(2, chasers.size());
            for (Track chaser : chasers) {
                Keyframe from = chaser.keyframes().get(chaser.keyframes().size() - 2);
                Keyframe to = chaser.keyframes().getLast();
                assertTrue(from.t() > cue(script, CueKind.BAT).t(), "they react after it's hit");
                double metres = Math.hypot(to.x() - from.x(), to.z() - from.z());
                assertTrue(metres / (to.t() - from.t()) * 1_000 <= 6.51);
                assertTrue(Math.hypot(to.x() - rope.x(), to.z() - rope.z()) >= 2.99, "beaten to the rope");
            }
        }
    }

    @Test
    void sameBallGivesTheSameScriptEveryTime() {
        BallResult unmodelled = new BallResult(6, false, RIGHT_HANDER, null);
        for (BallResult result : List.of(bowled(CHANNEL), six(), unmodelled)) {
            MomentScript once = script(result, QUICK);
            assertEquals(once, script(result, QUICK));
            assertTrue(once.seed() >= 0);
        }
        // The seed is the ball's own
        MomentBall ball = ball(six(), QUICK);
        MomentBall next = new MomentBall(ball.result(), QUICK, KEEPER, ball.placement(), End.B, BOUNDARY_M, 12, 1, 5,
                4);
        assertNotEquals(MomentDirector.script(ball).orElseThrow().seed(),
                MomentDirector.script(next).orElseThrow().seed());
    }

    @ParameterizedTest
    @EnumSource(value = WicketType.class, names = {"BOWLED", "LBW", "CAUGHT"})
    void ballSavedWithoutATrajectoryOrShotHasThemMadeUp(WicketType type) {
        for (int delivery = 1; delivery <= 30; delivery++) {
            Player fielder = type == WicketType.CAUGHT ? SIDE.players().get(delivery % 6) : null;
            BallResult result = new BallResult(0, true, delivery % 2 == 0 ? RIGHT_HANDER : LEFT_HANDER, type, fielder,
                    null);
            MomentBall ball = new MomentBall(result, delivery % 3 == 0 ? SPINNER : QUICK, KEEPER,
                    FieldPlacement.of(FIELD, SIDE, QUICK), End.B, BOUNDARY_M, 99, 2, 14, delivery);
            MomentScript script = MomentDirector.script(ball).orElseThrow();
            assertEquals(script, MomentDirector.script(ball).orElseThrow());
            assertTrue(has(script, type == WicketType.BOWLED ? CueKind.STUMPS
                    : type == WicketType.LBW ? CueKind.FINGER : CueKind.CATCH));
        }
    }

    @Test
    void boundariesSavedWithoutATrajectoryOrShotHaveThemMadeUp() {
        for (int delivery = 1; delivery <= 30; delivery++) {
            BallResult result = new BallResult(delivery % 2 == 0 ? 4 : 6, false, RIGHT_HANDER, null);
            MomentBall ball = new MomentBall(result, QUICK, null, FieldPlacement.of(FIELD, SIDE, QUICK), End.A,
                    MomentBall.DEFAULT_BOUNDARY_M, 7, 1, 3, delivery);
            MomentScript script = MomentDirector.script(ball).orElseThrow();
            assertEquals(MomentBall.DEFAULT_BOUNDARY_M, fromMiddle(ballAt(script, CueKind.ROPE)), 0.05);
        }
    }

    @Test
    void ballsNotOffTheBatAndDismissalsThatArentAboutTheBallHaveNoScript() {
        List<BallResult> unscripted = List.of(
                BallResult.extra(Extra.WIDE, 1, RIGHT_HANDER),
                BallResult.extra(Extra.BYE, 4, RIGHT_HANDER),
                BallResult.extra(Extra.LEG_BYE, 1, RIGHT_HANDER),
                new BallResult(0, true, RIGHT_HANDER, WicketType.OBSTRUCTING_THE_FIELD),
                new BallResult(0, true, RIGHT_HANDER, WicketType.HIT_THE_BALL_TWICE),
                new BallResult(0, true, RIGHT_HANDER, WicketType.RETIRED_OUT),
                new BallResult(0, true, RIGHT_HANDER, WicketType.TIMED_OUT));
        for (BallResult result : unscripted) {
            assertEquals(Optional.empty(), MomentDirector.script(ball(result.withTrajectory(CHANNEL), QUICK)),
                    result.toString());
        }
        // Runs off a no-ball are off the bat, so they have one
        BallResult noBall = BallResult.extra(Extra.NO_BALL, 5, RIGHT_HANDER).withTrajectory(CHANNEL)
                .withShot(new Shot(70, 100, false, null));
        assertTrue(has(script(noBall, QUICK), CueKind.ROPE));
    }

    @Test
    void dismissalsAndChancesSavedWithoutAShotHaveOneMadeUp() {
        Player fielder = SIDE.players().getFirst();
        List<BallResult> scripted = List.of(
                BallResult.runOut(1, RIGHT_HANDER, false).withFielder(fielder),
                new BallResult(0, true, RIGHT_HANDER, WicketType.STUMPED, KEEPER, null),
                new BallResult(0, true, RIGHT_HANDER, WicketType.HIT_WICKET),
                BallResult.missedChance(RIGHT_HANDER, new MissedChance(WicketType.CAUGHT, fielder)),
                BallResult.missedChance(RIGHT_HANDER, new MissedChance(WicketType.STUMPED, KEEPER)));
        for (BallResult result : scripted) {
            assertTrue(MomentDirector.script(ball(result.withTrajectory(CHANNEL), QUICK)).isPresent(),
                    result.toString());
        }
    }

    static BallResult stumped() {
        return new BallResult(0, true, RIGHT_HANDER, WicketType.STUMPED, KEEPER, null).withTrajectory(CHANNEL)
                .withShot(Shot.NOWHERE);
    }

    static BallResult missedStumping() {
        return BallResult.missedChance(RIGHT_HANDER, new MissedChance(WicketType.STUMPED, KEEPER))
                .withTrajectory(CHANNEL).withShot(Shot.NOWHERE);
    }

    static BallResult hitWicket() {
        return new BallResult(0, true, RIGHT_HANDER, WicketType.HIT_WICKET).withTrajectory(CHANNEL)
                .withShot(Shot.NOWHERE);
    }

    static BallResult droppedAt(Position position) {
        Player fielder = FieldPlacement.of(FIELD, SIDE, QUICK).players().get(position);
        return BallResult.missedChance(RIGHT_HANDER, new MissedChance(WicketType.CAUGHT, fielder))
                .withTrajectory(CHANNEL).withShot(new Shot(position.angle() + 1, 38, true, position));
    }

    /** A run out off a push to midwicket. */
    static BallResult runOut(int completed, boolean nonStrikerOut, Player fielder) {
        return BallResult.runOut(completed, RIGHT_HANDER, nonStrikerOut).withFielder(fielder)
                .withTrajectory(CHANNEL).withShot(new Shot(-55, 38, false, Position.MIDWICKET));
    }

    static BallResult single() {
        return result(1, null, null, CHANNEL, new Shot(-55, 38, false, Position.MIDWICKET));
    }

    /** The same ball of a different over, which changes what's made up from its numbers. */
    static MomentScript scriptInOver(BallResult result, Player bowler, int over) {
        return MomentDirector.script(new MomentBall(result, bowler, KEEPER, FieldPlacement.of(FIELD, SIDE, bowler),
                End.A, BOUNDARY_M, 12, 1, over, 3)).orElseThrow();
    }

    static MomentScript celebrated(BallResult result, Moment.Celebration celebration) {
        return MomentDirector.script(ball(result, QUICK).withMoment(new Moment(Moment.Kind.RESULT, 100, celebration)))
                .orElseThrow();
    }

    /** Where an actor is at a time, between its keyframes as the page has it. */
    static Keyframe at(MomentScript script, String actor, int t) {
        List<Keyframe> keyframes = track(script, actor).keyframes();
        if (t <= keyframes.getFirst().t()) {
            return keyframes.getFirst();
        }
        for (int i = 1; i < keyframes.size(); i++) {
            Keyframe a = keyframes.get(i - 1);
            Keyframe b = keyframes.get(i);
            if (t <= b.t()) {
                double u = (t - a.t()) / (double) (b.t() - a.t());
                return new Keyframe(t, a.x() + (b.x() - a.x()) * u, a.y() + (b.y() - a.y()) * u,
                        a.z() + (b.z() - a.z()) * u);
            }
        }
        return keyframes.getLast();
    }

    static List<CameraKind> cameras(MomentScript script) {
        return script.shots().stream().map(CameraShot::kind).toList();
    }

    @Test
    void stumpedStrikerIsOutOfTheirGroundAsTheKeeperTakesTheBailsOff() {
        for (Player bowler : List.of(SPINNER, QUICK)) {
            MomentScript script = script(stumped(), bowler);
            Cue stumps = cue(script, CueKind.STUMPS);
            assertEquals("keeper", stumps.actor());
            Keyframe ball = ballAt(script, CueKind.STUMPS);
            assertEquals(STUMPS_Z, ball.z(), 0.05);
            assertTrue(Math.abs(ball.x()) <= HALF_STUMPS_M, "at the stumps, not " + ball.x());
            assertEquals(STUMPS_HIGH_M, ball.y(), 0.02);
            assertTrue(at(script, "striker", stumps.t()).z() < 8.84 - 0.3, "in front of the popping crease");
            // The keeper is up at the stumps whoever is bowling, and takes the ball there
            assertTrue(track(script, "keeper").keyframes().getFirst().z() < STUMPS_Z + 1.5);
            assertTrue(last(script, "keeper").z() < STUMPS_Z + 1);
            // It beat the outside edge on its way through
            assertEquals("MISS", cue(script, CueKind.BAT).detail());
            assertTrue(ballAt(script, CueKind.BAT).x() > HALF_STUMPS_M + 0.05);
            assertTrue(cue(script, CueKind.BAT).t() < stumps.t());
            assertTrue(cue(script, CueKind.APPEAL).t() > stumps.t());
            assertEquals("squareLegUmpire", cue(script, CueKind.FINGER).actor());
            assertTrue(cue(script, CueKind.CELEBRATE).t() > cue(script, CueKind.FINGER).t());
            assertEquals(List.of(CameraKind.BEHIND_ARM, CameraKind.UMPIRE, CameraKind.BEHIND_ARM,
                CameraKind.SIDE_ON), cameras(script));
        }
    }

    @Test
    void missedStumpingGoesDownAndTheStrikerGetsBack() {
        MomentScript script = script(missedStumping(), SPINNER);
        assertEquals("keeper", cue(script, CueKind.DROP).actor());
        assertFalse(has(script, CueKind.STUMPS));
        assertFalse(has(script, CueKind.FINGER));
        assertFalse(has(script, CueKind.CELEBRATE));
        assertTrue(at(script, "striker", cue(script, CueKind.DROP).t()).z() < 8.84, "out of their ground");
        assertTrue(last(script, "striker").z() > 8.84, "and back in it");
        assertEquals(Vec.BALL_RADIUS, last(script, "ball").y(), MILLIMETRE);
        assertTrue(last(script, "ball").z() > STUMPS_Z, "on the grass behind the stumps");
    }

    @Test
    void hitWicketStrikerIsBackOnTheStumpsAsTheBallGoesBy() {
        MomentScript script = script(hitWicket(), QUICK);
        Cue stumps = cue(script, CueKind.STUMPS);
        assertEquals("striker", stumps.actor());
        assertTrue(at(script, "striker", stumps.t()).z() > STUMPS_Z - 0.5);
        // The ball misses the stumps and goes through to the keeper
        Keyframe passing = track(script, "ball").keyframes().stream().filter(k -> k.z() >= STUMPS_Z).findFirst()
                .orElseThrow();
        assertTrue(Math.abs(passing.x()) > HALF_STUMPS_M || passing.y() > STUMPS_HIGH_M);
        assertEquals(last(script, "keeper").z(), last(script, "ball").z(), MILLIMETRE);
        assertTrue(has(script, CueKind.CELEBRATE));
        assertFalse(has(script, CueKind.FINGER));
        assertEquals(List.of(CameraKind.BEHIND_ARM, CameraKind.STUMP), cameras(script));
    }

    @Test
    void droppedCatchReachesTheFieldersHandsAndThenTheGround() {
        for (Position position : List.of(Position.COVER, Position.SECOND_SLIP)) {
            MomentScript script = script(droppedAt(position), QUICK);
            Cue drop = cue(script, CueKind.DROP);
            assertEquals(position.name(), drop.actor());
            Keyframe ball = ballAt(script, CueKind.DROP);
            Keyframe hands = last(script, position.name());
            assertEquals(drop.t(), hands.t());
            assertEquals(hands.x(), ball.x(), MILLIMETRE);
            assertEquals(hands.z(), ball.z(), MILLIMETRE);
            assertTrue(ball.y() >= 0.2 && ball.y() <= 2.3, "at a catchable height, not " + ball.y());
            assertEquals(Vec.BALL_RADIUS, last(script, "ball").y(), MILLIMETRE);
            assertTrue(last(script, "ball").t() > drop.t());
            assertFalse(has(script, CueKind.CATCH));
            assertFalse(has(script, CueKind.CELEBRATE));
            assertTrue(script.shots().getLast().replay());
        }
        assertEquals(List.of(CameraKind.BEHIND_ARM, CameraKind.WIDE, CameraKind.CATCH),
                cameras(script(droppedAt(Position.COVER), QUICK)));
        // One in the field pops out in front of the catcher, where the camera on the striker's side sees it fall
        MomentScript cover = script(droppedAt(Position.COVER), QUICK);
        Keyframe bat = ballAt(cover, CueKind.BAT);
        Keyframe hands = ballAt(cover, CueKind.DROP);
        Keyframe down = last(cover, "ball");
        assertTrue(Math.hypot(down.x() - bat.x(), down.z() - bat.z())
                < Math.hypot(hands.x() - bat.x(), hands.z() - bat.z()) - 1);
    }

    @Test
    void chanceBehindSavedAsGoingNowhereIsTheKeepersToDrop() {
        BallResult behind = BallResult.missedChance(RIGHT_HANDER, new MissedChance(WicketType.CAUGHT, KEEPER))
                .withTrajectory(CHANNEL).withShot(Shot.NOWHERE);
        assertEquals("keeper", cue(script(behind, QUICK), CueKind.DROP).actor());
        BallResult bowlers = BallResult.missedChance(RIGHT_HANDER, new MissedChance(WicketType.CAUGHT, QUICK))
                .withTrajectory(CHANNEL).withShot(new Shot(3, 18, true, null));
        assertEquals("bowler", cue(script(bowlers, QUICK), CueKind.DROP).actor());
    }

    @Test
    void runOutEndsAtTheStumpsOfTheEndTheBatterWasShortOf() {
        Player midwicket = FieldPlacement.of(FIELD, SIDE, QUICK).players().get(Position.MIDWICKET);
        for (int completed = 0; completed <= 2; completed++) {
            for (boolean nonStrikerOut : List.of(false, true)) {
                for (int over = 1; over <= 6; over++) {
                    MomentScript script = scriptInOver(runOut(completed, nonStrikerOut, midwicket), QUICK, over);
                    // The striker runs to the bowler's end first, and each run finished swaps the batters over
                    boolean strikersEnd = (completed % 2 == 1) != nonStrikerOut;
                    int end = strikersEnd ? 1 : -1;
                    Cue stumps = cue(script, CueKind.STUMPS);
                    Keyframe ball = ballAt(script, CueKind.STUMPS);
                    assertEquals(end * STUMPS_Z, ball.z(), 0.05);
                    assertTrue(Math.abs(ball.x()) <= HALF_STUMPS_M && ball.y() <= STUMPS_HIGH_M);
                    Keyframe out = at(script, nonStrikerOut ? "nonStriker" : "striker", stumps.t());
                    double shortBy = 8.84 - out.z() * end;
                    assertTrue(shortBy >= 1.5 - MILLIMETRE && shortBy <= 1.8 + MILLIMETRE, "short by " + shortBy);
                    // The replay side on ends with them still short, or they'd look in
                    MomentScript.CameraShot sideOn = script.shots().getLast();
                    assertEquals(MomentScript.CameraKind.SIDE_ON, sideOn.kind());
                    Keyframe replayed = at(script, nonStrikerOut ? "nonStriker" : "striker", sideOn.toMs());
                    assertTrue(8.84 - replayed.z() * end > 0.5, "short by " + (8.84 - replayed.z() * end) + " at the end");
                    assertEquals(strikersEnd ? "squareLegUmpire" : "umpire", cue(script, CueKind.FINGER).actor());
                    assertTrue(cue(script, CueKind.CELEBRATE).t() > cue(script, CueKind.FINGER).t());
                    // The fielder has the ball where they gathered it until they throw it
                    Cue thrown = cue(script, CueKind.THROW);
                    assertEquals("MIDWICKET", thrown.actor());
                    assertTrue(thrown.t() < stumps.t());
                    assertEquals("MIDWICKET", cue(script, CueKind.GATHER).actor());
                    assertTrue(cue(script, CueKind.GATHER).t() < thrown.t());
                    Keyframe fielder = last(script, "MIDWICKET");
                    assertTrue(fielder.t() < thrown.t());
                    assertEquals(0.4, Math.hypot(fielder.x() - ballAt(script, CueKind.THROW).x(),
                            fielder.z() - ballAt(script, CueKind.THROW).z()), MILLIMETRE);
                    if (stumps.actor() == null) {
                        assertTrue(last(script, "ball").t() > stumps.t(), "a direct hit runs on off the stumps");
                    } else {
                        assertEquals(strikersEnd ? "keeper" : "bowler", stumps.actor());
                        assertEquals(end * STUMPS_Z, last(script, stumps.actor()).z(), 0.7);
                        assertEquals(stumps.t(), last(script, "ball").t(), "it stays in the hand");
                    }
                    assertEquals(List.of(CameraKind.BEHIND_ARM, CameraKind.WIDE, CameraKind.UMPIRE, CameraKind.SIDE_ON),
                            cameras(script).stream().distinct().toList());
                    assertBattersRunAsBattersCan(script);
                    // Whatever is cut out of the running, the throw and the wicket are seen as they happen
                    for (Cue seen : List.of(thrown, stumps)) {
                        assertTrue(script.shots().stream().anyMatch(shot -> !shot.replay()
                                && shot.fromMs() < seen.t() && shot.toMs() > seen.t()), seen.kind() + " isn't shown");
                    }
                }
            }
        }
    }

    private static void assertBattersRunAsBattersCan(MomentScript script) {
        for (String batter : List.of("striker", "nonStriker")) {
            List<Keyframe> keyframes = track(script, batter).keyframes();
            for (int i = 1; i < keyframes.size(); i++) {
                Keyframe a = keyframes.get(i - 1);
                Keyframe b = keyframes.get(i);
                double speed = Math.hypot(b.x() - a.x(), b.z() - a.z()) / (b.t() - a.t()) * 1_000;
                assertTrue(speed < 7, batter + " at " + speed + " metres a second");
            }
        }
    }

    @Test
    void runOutIsADirectHitOrBrokenByWhoeverIsAtThatEnd() {
        Player midwicket = FieldPlacement.of(FIELD, SIDE, QUICK).players().get(Position.MIDWICKET);
        List<String> breakers = new ArrayList<>();
        for (int over = 1; over <= 6; over++) {
            breakers.add(String.valueOf(cue(scriptInOver(runOut(0, false, midwicket), QUICK, over), CueKind.STUMPS)
                    .actor()));
        }
        assertTrue(breakers.contains("null") && breakers.contains("bowler"), breakers.toString());
        // A run out the scorecard gives to the keeper or the bowler was broken by them, at their end
        for (int over = 1; over <= 6; over++) {
            assertEquals("keeper", cue(scriptInOver(runOut(0, true, KEEPER), QUICK, over), CueKind.STUMPS).actor());
            assertEquals("bowler", cue(scriptInOver(runOut(0, false, QUICK), QUICK, over), CueKind.STUMPS).actor());
        }
    }

    @Test
    void runOutToADeepFielderHasBattersWhoHesitatedAndOneInTheRingBattersWhoDidnt() {
        BallResult deep = BallResult.runOut(0, RIGHT_HANDER, false).withTrajectory(CHANNEL)
                .withShot(new Shot(-140, 88, false, Position.LONG_LEG));
        MomentScript slow = script(deep, QUICK);
        MomentScript quick = script(runOut(0, false, null), QUICK);
        int waited = track(slow, "striker").keyframes().get(3).t() - cue(slow, CueKind.BAT).t();
        assertTrue(waited > 1_000, "they watched it go for " + waited + "ms");
        assertEquals(150, track(quick, "striker").keyframes().get(3).t() - cue(quick, CueKind.BAT).t());
        assertBattersRunAsBattersCan(slow);
        assertBattersRunAsBattersCan(quick);
        // A ball hit in the air to the fielder is thrown in the same way
        BallResult lofted = BallResult.runOut(1, RIGHT_HANDER, false).withTrajectory(CHANNEL)
                .withShot(new Shot(-140, 88, true, Position.LONG_LEG));
        assertEquals("LONG_LEG", cue(script(lofted, QUICK), CueKind.THROW).actor());
    }

    @Test
    void battersCrossForAnOddNumberOfRunsAndGetBackForAnEvenOne() {
        for (int runs = 0; runs <= 3; runs++) {
            MomentScript script = script(result(runs, null, null, CHANNEL, new Shot(60, 70, false, null)), QUICK);
            boolean crossed = runs % 2 == 1;
            assertEquals(crossed, last(script, "striker").z() < 0, runs + " runs");
            assertEquals(crossed, last(script, "nonStriker").z() > 0, runs + " runs");
            if (runs > 0) {
                // Each has made their ground: within a bat's length of the crease they ran to
                assertEquals(8.84, Math.abs(last(script, "striker").z()), 0.31);
                assertEquals(8.84, Math.abs(last(script, "nonStriker").z()), 0.31);
                assertTrue(last(script, "striker").t() <= script.durationMs());
                // They run on opposite sides of the pitch
                assertTrue(last(script, "striker").x() * last(script, "nonStriker").x() < 0);
                assertBattersRunAsBattersCan(script);
            }
        }
    }

    @Test
    void battingMilestoneIsSalutedOnceTheRunsAreRun() {
        MomentScript run = celebrated(single(), Moment.Celebration.BATTING_MILESTONE);
        Cue salute = cue(run, CueKind.CELEBRATE);
        assertEquals("striker", salute.actor());
        assertEquals("MILESTONE", salute.detail());
        assertTrue(salute.t() > last(script(single(), QUICK), "striker").t(), "after the single is run");
        assertEquals(salute.t() + Party.HOLD_MS, run.durationMs());
        assertEquals(CameraKind.CELEBRATION, run.shots().getLast().kind());
        assertEquals(run.durationMs(), run.shots().getLast().toMs());
        // The partner comes over, and is near enough to be in the picture with them
        Keyframe partner = last(run, "nonStriker");
        Keyframe striker = last(run, "striker");
        assertTrue(partner.t() > salute.t());
        assertTrue(Math.hypot(partner.x() - striker.x(), partner.z() - striker.z()) < 5);

        MomentScript four = celebrated(four(false), Moment.Celebration.BATTING_MILESTONE);
        assertTrue(cue(four, CueKind.CELEBRATE).t() > cue(four, CueKind.ROPE).t());
        assertEquals(List.of(CameraKind.BEHIND_ARM, CameraKind.WIDE, CameraKind.CELEBRATION), cameras(four));
    }

    @Test
    void bowlersFifthWicketBringsTheFieldInToThem() {
        MomentScript plain = script(bowled(CHANNEL), QUICK);
        MomentScript five = celebrated(bowled(CHANNEL), Moment.Celebration.BOWLING_MILESTONE);
        List<Cue> celebrations = five.cues().stream().filter(c -> c.kind() == CueKind.CELEBRATE).toList();
        assertEquals(1, celebrations.size());
        assertEquals("bowler", celebrations.getFirst().actor());
        assertEquals("MILESTONE", celebrations.getFirst().detail());
        assertEquals(cue(plain, CueKind.CELEBRATE).t(), celebrations.getFirst().t());
        assertTrue(five.durationMs() > plain.durationMs());
        Keyframe bowler = last(five, "bowler");
        for (String fielder : List.of("keeper", "MID_OFF", "MID_ON", "COVER")) {
            Keyframe before = last(plain, fielder);
            Keyframe after = last(five, fielder);
            assertTrue(Math.hypot(after.x() - bowler.x(), after.z() - bowler.z())
                    < Math.hypot(before.x() - bowler.x(), before.z() - bowler.z()) - 5, fielder);
            assertTrue(Math.hypot(after.x() - bowler.x(), after.z() - bowler.z()) > 1, "not on top of the bowler");
        }
        // Live until the celebration starts, the replay, and then back to the celebration
        assertEquals(List.of(CameraKind.BEHIND_ARM, CameraKind.STUMP, CameraKind.CELEBRATION), cameras(five));
        assertTrue(five.shots().get(1).replay());
        assertEquals(five.shots().getFirst().toMs(), five.shots().getLast().fromMs());
    }

    @Test
    void aBatterWhoIsOutWalksOffAwayFromTheCelebration() {
        for (BallResult wicket : List.of(bowled(CHANNEL), caughtAt(Position.COVER), hitWicket(), stumped(),
                result(0, WicketType.LBW, null, CHANNEL, Shot.NOWHERE))) {
            MomentScript script = celebrated(wicket, Moment.Celebration.FIELDING_WIN);
            assertWalksOff(script, "striker");
            // They've had time to see what happened
            Cue told = script.cues().stream().filter(c -> List.of(CueKind.FINGER, CueKind.CATCH, CueKind.STUMPS)
                    .contains(c.kind())).reduce((_, last) -> last).orElseThrow();
            assertTrue(cue(script, CueKind.WALK_OFF).t() > told.t() + 500);
        }
        // Whichever batter is run out, and only that one
        for (boolean nonStrikerOut : List.of(false, true)) {
            MomentScript script = celebrated(runOut(1, nonStrikerOut, null), Moment.Celebration.FIELDING_WIN);
            assertWalksOff(script, nonStrikerOut ? "nonStriker" : "striker");
            assertTrue(last(script, nonStrikerOut ? "striker" : "nonStriker").t() < script.durationMs());
        }
        MomentScript won = celebrated(single(), Moment.Celebration.BATTING_WIN);
        assertTrue(has(won, CueKind.CELEBRATE));
        assertFalse(has(won, CueKind.WALK_OFF), "nobody is out");
        assertFalse(has(script(stumped(), QUICK), CueKind.WALK_OFF), "it's over before they'd go");
    }

    /** At a walk, to the side they're already on, and further from the middle of the pitch. */
    private static void assertWalksOff(MomentScript script, String actor) {
        assertEquals(actor, cue(script, CueKind.WALK_OFF).actor());
        List<Keyframe> batter = track(script, actor).keyframes();
        Keyframe from = batter.get(batter.size() - 2);
        Keyframe to = batter.getLast();
        assertEquals(cue(script, CueKind.WALK_OFF).t(), from.t());
        assertEquals(script.durationMs(), to.t());
        double metres = Math.hypot(to.x() - from.x(), to.z() - from.z());
        assertEquals(1.4, metres / (to.t() - from.t()) * 1_000, 0.1);
        assertTrue(Math.abs(to.x()) > Math.abs(from.x()) && Math.signum(to.x()) == Math.signum(from.x()));
        assertTrue(Math.abs(to.z()) > Math.abs(from.z()));
    }

    @Test
    void nobodyRunsThroughABatterToCelebrate() {
        for (BallResult wicket : List.of(bowled(CHANNEL), caughtAt(Position.COVER), hitWicket(),
                result(0, WicketType.CAUGHT, KEEPER, CHANNEL, new Shot(172, 19, true, null)))) {
            MomentScript script = celebrated(wicket, Moment.Celebration.BOWLING_MILESTONE);
            int from = cue(script, CueKind.CELEBRATE).t();
            for (Track track : script.tracks()) {
                if (List.of("ball", "bowler", "striker", "nonStriker").contains(track.actor())) {
                    continue;
                }
                for (int ms = from; ms <= script.durationMs(); ms += 20) {
                    for (String batter : List.of("striker", "nonStriker")) {
                        double apart = apart(track.keyframes(), track(script, batter).keyframes(), ms);
                        assertTrue(apart > 0.75, track.actor() + " is " + apart + "m from " + batter + " at " + ms);
                    }
                }
            }
        }
    }

    private static double apart(List<Keyframe> one, List<Keyframe> other, int ms) {
        double[] a = place(one, ms);
        double[] b = place(other, ms);
        return Math.hypot(a[0] - b[0], a[1] - b[1]);
    }

    private static double[] place(List<Keyframe> track, int ms) {
        for (int i = 1; i < track.size(); i++) {
            Keyframe before = track.get(i - 1);
            Keyframe after = track.get(i);
            if (ms < after.t()) {
                double gone = (double) (ms - before.t()) / (after.t() - before.t());
                return new double[]{before.x() + (after.x() - before.x()) * gone,
                        before.z() + (after.z() - before.z()) * gone};
            }
        }
        return new double[]{track.getLast().x(), track.getLast().z()};
    }

    @Test
    void matchWonIsCelebratedCloseToTheSideThatWonIt() {
        MomentScript chased = celebrated(single(), Moment.Celebration.BATTING_WIN);
        assertEquals("striker", cue(chased, CueKind.CELEBRATE).actor());
        assertEquals("WIN", cue(chased, CueKind.CELEBRATE).detail());
        assertEquals(CameraKind.CELEBRATION, chased.shots().getLast().kind());
        // The batters run to each other
        Keyframe striker = last(chased, "striker");
        Keyframe partner = last(chased, "nonStriker");
        assertTrue(striker.t() > cue(chased, CueKind.CELEBRATE).t());
        assertTrue(Math.hypot(partner.x() - striker.x(), partner.z() - striker.z()) < 12);

        MomentScript bowledOut = celebrated(bowled(CHANNEL), Moment.Celebration.FIELDING_WIN);
        assertEquals("bowler", cue(bowledOut, CueKind.CELEBRATE).actor());
        assertEquals("WIN", cue(bowledOut, CueKind.CELEBRATE).detail());
        assertEquals(List.of(CameraKind.BEHIND_ARM, CameraKind.STUMP, CameraKind.CELEBRATION), cameras(bowledOut));

        // The overs ran out with the batting side short
        MomentScript defended = celebrated(result(0, null, null, CHANNEL, Shot.NOWHERE),
                Moment.Celebration.FIELDING_WIN);
        assertEquals("bowler", cue(defended, CueKind.CELEBRATE).actor());
        assertTrue(last(defended, "MID_OFF").t() > cue(defended, CueKind.CELEBRATE).t());
    }

    @Test
    void celebrationThatDoesntFitTheBallIsLeftOut() {
        // A batter run out on the run that brought up their partner's fifty: the wicket is what's shown
        MomentScript runOut = celebrated(runOut(1, true, null), Moment.Celebration.BATTING_MILESTONE);
        assertNull(cue(runOut, CueKind.CELEBRATE).actor());
        assertNull(cue(runOut, CueKind.CELEBRATE).detail());
        MomentScript won = celebrated(runOut(1, true, null), Moment.Celebration.BATTING_WIN);
        assertNull(cue(won, CueKind.CELEBRATE).actor());
        // A bowler's milestone is a wicket, and a ball with nothing to it has nothing to celebrate
        assertFalse(has(celebrated(single(), Moment.Celebration.BOWLING_MILESTONE), CueKind.CELEBRATE));
        assertFalse(has(celebrated(single(), Moment.Celebration.NONE), CueKind.CELEBRATE));
        assertEquals(script(single(), QUICK), celebrated(single(), Moment.Celebration.NONE));
    }

    @Test
    void celebrationsAreWatchedForLongerButNotForLong() {
        List<MomentScript> scripts = List.of(celebrated(single(), Moment.Celebration.BATTING_MILESTONE),
                celebrated(result(3, null, null, CHANNEL, new Shot(60, 90, false, null)),
                        Moment.Celebration.BATTING_WIN),
                celebrated(six(), Moment.Celebration.BATTING_WIN),
                celebrated(bowled(CHANNEL), Moment.Celebration.BOWLING_MILESTONE),
                celebrated(caughtAt(Position.COVER), Moment.Celebration.FIELDING_WIN),
                celebrated(runOut(2, false, null), Moment.Celebration.FIELDING_WIN));
        for (MomentScript script : scripts) {
            int watched = Cameras.watchedMs(script.shots());
            assertTrue(watched >= 4_000 && watched <= longestMs(script), "watched for " + watched + "ms");
            for (CameraShot shot : script.shots()) {
                assertTrue(shot.fromMs() >= 0 && shot.fromMs() < shot.toMs() && shot.toMs() <= script.durationMs());
            }
            for (Track track : script.tracks()) {
                List<Keyframe> keyframes = track.keyframes();
                for (int i = 1; i < keyframes.size(); i++) {
                    assertTrue(keyframes.get(i).t() > keyframes.get(i - 1).t(), track.actor() + " out of order");
                }
                assertTrue(keyframes.getLast().t() <= script.durationMs(), track.actor() + " runs over");
            }
            assertEquals(script.durationMs(), script.shots().getLast().toMs());
        }
    }

    @Test
    void ballWhoseShotCantBeItsResultHasNoScript() {
        List<BallResult> impossible = List.of(
                result(0, WicketType.BOWLED, null, CHANNEL, new Shot(20, 40, false, null)),
                result(0, WicketType.LBW, null, CHANNEL, new Shot(20, 40, false, null)),
                result(0, WicketType.CAUGHT, SIDE.players().getFirst(), CHANNEL, Shot.NOWHERE),
                result(6, null, null, CHANNEL, new Shot(20, 100, true, null)),
                result(6, null, null, CHANNEL, Shot.NOWHERE),
                result(4, null, null, CHANNEL, new Shot(20, 80, false, null)));
        for (BallResult result : impossible) {
            assertEquals(Optional.empty(), MomentDirector.script(ball(result, QUICK)), result.toString());
        }
    }

    @Test
    void groundSmallerThanAnyRealOneIsRefused() {
        MomentBall ball = ball(six(), QUICK);
        assertThrows(IllegalArgumentException.class, () -> new MomentBall(ball.result(), QUICK, KEEPER,
                ball.placement(), End.A, 20, 1, 1, 1, 1));
    }

    @Test
    void scriptIsWrittenWithTheContractsNames() {
        MomentScript script = script(caughtAt(Position.COVER), QUICK);
        JsonNode json = JsonMapper.builder().build().valueToTree(script);
        assertEquals(List.of("seed", "durationMs", "end", "ground", "cast", "tracks", "cues", "shots", "tracking"),
                List.copyOf(json.propertyNames()));
        assertEquals("A", json.get("end").asString());
        assertEquals(BOUNDARY_M, json.get("ground").get("boundaryM").asInt());
        assertEquals(List.of("strikerLeftHanded", "bowlerLeftArm", "bowlerPace", "batting", "fielding", "category",
                "ballRadiusM", "bowlerAction", "looks"), List.copyOf(json.get("cast").propertyNames()));
        assertEquals("FAST", json.get("cast").get("bowlerPace").asString());
        assertEquals(List.of("style", "armDeg", "openness", "leap", "frontArm", "flourish", "stoop"),
                List.copyOf(json.get("cast").get("bowlerAction").propertyNames()));
        assertEquals(List.of("skin", "hair", "height"),
                List.copyOf(json.get("cast").get("looks").get("striker").propertyNames()));
        JsonNode ball = json.get("tracks").get(0);
        assertEquals(List.of("actor", "keyframes"), List.copyOf(ball.propertyNames()));
        assertEquals("ball", ball.get("actor").asString());
        assertEquals(List.of("t", "x", "y", "z"), List.copyOf(ball.get("keyframes").get(0).propertyNames()));
        JsonNode bat = json.get("cues").get(2);
        assertEquals(List.of("t", "kind", "actor", "detail"), List.copyOf(bat.propertyNames()));
        assertEquals("BAT", bat.get("kind").asString());
        assertTrue(bat.get("actor").isNull());
        JsonNode caught = json.get("cues").get(3);
        assertEquals("CATCH", caught.get("kind").asString());
        assertEquals("COVER", caught.get("actor").asString());
        JsonNode replay = json.get("shots").get(2);
        assertEquals(List.of("kind", "fromMs", "toMs", "rate", "replay"), List.copyOf(replay.propertyNames()));
        assertEquals("CATCH", replay.get("kind").asString());
        assertEquals(0.3, replay.get("rate").asDouble());
        assertTrue(replay.get("replay").asBoolean());
        assertNull(script.cues().get(2).actor());
        // Places are rounded to the millimetre, so the payload stays small
        assertTrue(JsonMapper.builder().build().writeValueAsString(script).length() < 12_000);
    }

    @Test
    void concussionIsABlowOnTheHelmetWhateverBecameOfTheBall() {
        for (BallResult result : List.of(result(0, null, null, CHANNEL, Shot.NOWHERE), single(), four(false), six(),
                BallResult.extra(Extra.LEG_BYE, 1, RIGHT_HANDER).withTrajectory(CHANNEL).withShot(Shot.NOWHERE))) {
            for (Player bowler : List.of(QUICK, SPINNER)) {
                MomentScript script = script(hurting(RetiredHurt.Injury.CONCUSSION, result), bowler);
                assertEquals("HEAD", cue(script, CueKind.BLOW).detail());
                assertEquals("striker", cue(script, CueKind.BLOW).actor());
                assertEquals(cue(script, CueKind.BAT).t(), cue(script, CueKind.BLOW).t());
                assertEquals("FLINCH", cue(script, CueKind.BAT).detail());
                Keyframe ball = ballAt(script, CueKind.BLOW);
                Keyframe striker = at(script, "striker", cue(script, CueKind.BLOW).t());
                assertTrue(ball.y() > 1.25 && ball.y() < 1.55, "the ball is " + ball.y() + "m up");
                assertTrue(Math.hypot(ball.x() - striker.x(), ball.z() - striker.z()) < 0.5,
                        "it's where their head can be: " + ball + striker);
            }
        }
    }

    @Test
    void ballThatHurtsWithoutBeingHitHitsTheBodyAndDropsBesideThem() {
        MomentScript script = script(hurting(RetiredHurt.Injury.KNOCK, result(0, null, null, CHANNEL, Shot.NOWHERE)),
                QUICK);
        assertEquals("BODY", cue(script, CueKind.BLOW).detail());
        assertEquals("FLINCH", cue(script, CueKind.BAT).detail());
        Keyframe ball = ballAt(script, CueKind.BLOW);
        Keyframe striker = last(script, "striker");
        assertTrue(ball.y() > 0.9 && ball.y() < 1.25, "the ball is " + ball.y() + "m up");
        assertTrue(Math.hypot(ball.x() - striker.x(), ball.z() - striker.z()) < 0.3);
        Keyframe rest = last(script, "ball");
        assertTrue(Math.hypot(rest.x() - striker.x(), rest.z() - striker.z()) < 1.5, "it ends at " + rest);
        assertEquals(0, striker.z() - at(script, "striker", 0).z(), MILLIMETRE);
        // Off the helmet it goes further, away from the batter
        Keyframe looped = last(script(hurting(RetiredHurt.Injury.CONCUSSION,
                result(0, null, null, CHANNEL, Shot.NOWHERE)), QUICK), "ball");
        assertTrue(Math.hypot(looped.x() - striker.x(), looped.z() - striker.z()) > 1.5);
    }

    @Test
    void ballThatWasHitRapsTheGlovesAndGoesWhereItWent() {
        MomentScript script = script(hurting(RetiredHurt.Injury.SERIOUS, single()), QUICK);
        MomentScript unhurt = script(single(), QUICK);
        assertEquals("HAND", cue(script, CueKind.BLOW).detail());
        assertEquals(cue(unhurt, CueKind.BAT).detail(), cue(script, CueKind.BAT).detail());
        Keyframe ball = ballAt(script, CueKind.BLOW);
        assertTrue(ball.y() >= 0.8 - MILLIMETRE && ball.y() <= 1.2 + MILLIMETRE, "the ball is " + ball.y() + "m up");
        // The run is still run, and only then do they give in to it
        Keyframe striker = last(script, "striker");
        assertTrue(striker.z() < 0, "the striker ends at " + striker);
        assertTrue(track(script, "striker").keyframes().getLast().t() <= cue(script, CueKind.HURT).t());
        assertEquals(last(unhurt, "ball").x(), last(script, "ball").x(), 0.5);
        assertEquals(last(unhurt, "ball").z(), last(script, "ball").z(), 0.5);
        // However the ball was hit and whoever bowled it, it is at the height of the hands
        for (BallResult result : List.of(single(), four(false), four(true), six())) {
            for (Player bowler : List.of(QUICK, SPINNER)) {
                MomentScript hit = script(hurting(RetiredHurt.Injury.KNOCK, result), bowler);
                assertEquals("HAND", cue(hit, CueKind.BLOW).detail());
                double y = ballAt(hit, CueKind.BLOW).y();
                assertTrue(y >= 0.8 - MILLIMETRE && y <= 1.2 + MILLIMETRE, "the ball is " + y + "m up");
            }
        }
    }

    @Test
    void thoseNearComeOverToABatterWhoIsHurt() {
        for (BallResult result : List.of(result(0, null, null, CHANNEL, Shot.NOWHERE), single(),
                new BallResult(0, false, LEFT_HANDER, null, null, null).withTrajectory(CHANNEL)
                        .withShot(Shot.NOWHERE))) {
            MomentScript script = script(hurting(RetiredHurt.Injury.CONCUSSION, result), QUICK);
            int down = cue(script, CueKind.HURT).t();
            assertTrue(down > cue(script, CueKind.BLOW).t());
            assertTrue(script.durationMs() - down >= Hurt.HOLD_MS, "they are seen for " + (script.durationMs() - down));
            Keyframe striker = last(script, "striker");
            List<String> near = List.of("nonStriker", "keeper", "bowler");
            for (String actor : near) {
                Keyframe before = at(script, actor, down);
                Keyframe after = last(script, actor);
                double was = Math.hypot(before.x() - striker.x(), before.z() - striker.z());
                double is = Math.hypot(after.x() - striker.x(), after.z() - striker.z());
                assertTrue(is < was - 1, actor + " comes over, from " + was + "m to " + is + "m");
                assertTrue(is > 1, actor + " stops short of them, at " + is + "m");
                assertTrue(after.t() > down, actor + " sets off once they're down");
            }
            // Nobody who comes over gets between the batter and the camera, which is on the off side and nearer the
            // middle, on the way or once they're there
            int off = script.cast().strikerLeftHanded() ? -1 : 1;
            double filmedFrom = Math.atan2(off * 7.5, striker.z() < 0 ? 4.5 : -4.5);
            for (Track track : script.tracks()) {
                if (track.actor().equals("striker") || track.actor().equals("ball")
                        || track.keyframes().getLast().t() <= down) {
                    continue;
                }
                for (int t = down + 300; t <= script.durationMs(); t += 100) {
                    Keyframe place = at(script, track.actor(), t);
                    double away = Math.hypot(place.x() - striker.x(), place.z() - striker.z());
                    double bearing = Math.atan2(place.x() - striker.x(), place.z() - striker.z());
                    assertTrue(away > 8.5 || Math.abs(Math.IEEEremainder(bearing - filmedFrom, 2 * Math.PI)) > 0.3,
                            track.actor() + " is in the way, at " + place);
                }
            }
            // Nobody ends on top of anybody else
            List<Keyframe> ends = script.tracks().stream().filter(t -> !t.actor().equals("ball"))
                    .map(t -> t.keyframes().getLast()).toList();
            for (int i = 0; i < ends.size(); i++) {
                for (int j = i + 1; j < ends.size(); j++) {
                    assertTrue(Math.hypot(ends.get(i).x() - ends.get(j).x(), ends.get(i).z() - ends.get(j).z()) > 0.6,
                            ends.get(i) + " and " + ends.get(j));
                }
            }
        }
    }

    @Test
    void hurtBatterIsShownAgainAndThenCloseUp() {
        for (BallResult result : List.of(result(0, null, null, CHANNEL, Shot.NOWHERE), single(), four(false), six())) {
            MomentScript script = script(hurting(RetiredHurt.Injury.CONCUSSION, result), QUICK);
            List<CameraShot> shots = script.shots();
            assertEquals(CameraKind.STRIKER, shots.getLast().kind());
            assertEquals(script.durationMs(), shots.getLast().toMs());
            CameraShot again = shots.get(shots.size() - 2);
            int blow = cue(script, CueKind.BLOW).t();
            assertTrue(again.replay() && again.fromMs() < blow && again.toMs() > blow, "the blow is seen again");
            assertEquals(1, shots.stream().filter(CameraShot::replay).count());
            assertFalse(cameras(script).contains(CameraKind.UMPIRE));
            assertTrue(Cameras.watchedMs(shots) <= longestMs(script));
        }
    }

    @Test
    void hurtBatterCelebratesNothing() {
        MomentScript script = celebrated(hurting(RetiredHurt.Injury.KNOCK, four(false)),
                Moment.Celebration.BATTING_MILESTONE);
        assertFalse(has(script, CueKind.CELEBRATE));
        assertTrue(has(script, CueKind.HURT));
        assertTrue(has(celebrated(four(false), Moment.Celebration.BATTING_MILESTONE), CueKind.CELEBRATE));
    }

    @Test
    void chanceThatHurtTheBatterIsShownAsTheChance() {
        for (BallResult result : List.of(droppedAt(Position.COVER), missedStumping())) {
            MomentScript script = script(hurting(RetiredHurt.Injury.CONCUSSION, result), SPINNER);
            assertFalse(has(script, CueKind.BLOW), script.cues().toString());
            assertFalse(has(script, CueKind.HURT));
        }
        assertFalse(has(script(single(), QUICK), CueKind.BLOW));
    }

    @Test
    void legByeThatHurtIsScriptedThoughAnExtraIsNot() {
        BallResult legBye = BallResult.extra(Extra.LEG_BYE, 1, RIGHT_HANDER).withTrajectory(CHANNEL)
                .withShot(Shot.NOWHERE);
        assertTrue(MomentDirector.script(ball(legBye, QUICK)).isEmpty());
        assertEquals("BODY", cue(script(hurting(RetiredHurt.Injury.KNOCK, legBye), QUICK), CueKind.BLOW).detail());
    }
}
