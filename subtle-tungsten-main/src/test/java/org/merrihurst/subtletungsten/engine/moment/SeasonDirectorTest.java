package org.merrihurst.subtletungsten.engine.moment;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.CameraKind;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.CameraShot;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Crowd;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Cue;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.CueKind;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Floodlights;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Keyframe;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Kit;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Light;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.MomentGround;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.MomentStand;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Sky;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.StandState;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Track;
import org.merrihurst.subtletungsten.model.pitch.End;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SeasonDirectorTest {

    private static final int ROPE = 66;
    private static final Kit KIT = new Kit("#7b1e3a", "#7b1e3a", "#e8c15a");

    /** A ground whose second stand is by far its biggest, centred square of the pitch. */
    private static final List<MomentStand> STANDS = List.of(
            new MomentStand("Small", -20, 20, 10, StandState.OPEN, 1),
            new MomentStand("Big", 50, 130, 34, StandState.OPEN, 1),
            new MomentStand("Going up", 150, 300, 60, StandState.BUILDING, 0));

    private static MomentGround ground(List<MomentStand> stands) {
        return new MomentGround(ROPE, stands, Floodlights.OFF, new Crowd("#7b1e3a", "#e8c15a", 1), Sky.CLEAR,
                Light.DAY);
    }

    private static MomentScript script(SeasonScene.Kind kind, int seed) {
        return SeasonDirector.script(new SeasonScene(kind, seed, ground(STANDS), KIT));
    }

    private static Keyframe last(Track track) {
        return track.keyframes().getLast();
    }

    private static double bearingOf(Keyframe key) {
        return (Math.toDegrees(Math.atan2(key.x(), key.z())) + 360) % 360;
    }

    private static double radiusOf(Keyframe key) {
        return Math.hypot(key.x(), key.z());
    }

    @ParameterizedTest
    @EnumSource(SeasonScene.Kind.class)
    void theClubsSideAreTheOnlyActors(SeasonScene.Kind kind) {
        MomentScript script = script(kind, 1987);

        assertEquals(IntStream.rangeClosed(1, 11).mapToObj(i -> "squad" + i).toList(),
                script.tracks().stream().map(Track::actor).toList());
        assertEquals(SeasonDirector.SQUAD, script.tracks().size());
        assertSame(KIT, script.cast().batting());
        assertNull(script.tracking());
        assertEquals(End.A, script.end());
        assertEquals(STANDS, script.ground().stands());
        assertEquals(Light.DAY, script.ground().light());
    }

    @ParameterizedTest
    @EnumSource(SeasonScene.Kind.class)
    void everyoneStaysOnTheGroundInsideTheRopeAndMovesNoFasterThanARun(SeasonScene.Kind kind) {
        for (int seed = 0; seed < 40; seed++) {
            for (Track track : script(kind, seed).tracks()) {
                List<Keyframe> keys = track.keyframes();
                for (int i = 0; i < keys.size(); i++) {
                    Keyframe key = keys.get(i);
                    assertEquals(0, key.y());
                    assertTrue(radiusOf(key) < ROPE, track.actor() + " is over the rope");
                    if (i > 0) {
                        Keyframe before = keys.get(i - 1);
                        assertTrue(key.t() >= before.t());
                        double metres = Math.hypot(key.x() - before.x(), key.z() - before.z());
                        assertTrue(key.t() > before.t() ? metres / (key.t() - before.t()) * 1_000 < 6 : metres == 0,
                                track.actor() + " sprints");
                    }
                }
            }
        }
    }

    @ParameterizedTest
    @EnumSource(value = SeasonScene.Kind.class, names = {"LEAGUE", "CUP"})
    void theCaptainLiftsTheTrophyOnceTheSideHasGatheredRoundThem(SeasonScene.Kind kind) {
        MomentScript script = script(kind, 1987);

        Cue lift = script.cues().getFirst();
        assertEquals(new Cue(SeasonDirector.LIFT_MS, CueKind.TROPHY, "squad1", kind.name()), lift);
        assertEquals(new Cue(SeasonDirector.LIFT_MS, CueKind.CELEBRATE, "squad1", "SEASON"), script.cues().get(1));
        assertEquals(2, script.cues().size());
        Keyframe captain = last(script.tracks().getFirst());
        for (Track track : script.tracks()) {
            Keyframe stands = last(track);
            assertTrue(stands.t() < lift.t(), track.actor() + " is still coming when the trophy goes up");
            assertTrue(Math.hypot(stands.x() - captain.x(), stands.z() - captain.z()) < 4.5,
                    track.actor() + " is apart from the side");
            // The captain is in front, which is nearer the middle, where the cameras are
            assertTrue(radiusOf(stands) >= radiusOf(captain));
        }
        // Nobody stands on anybody else
        for (int i = 0; i < script.tracks().size(); i++) {
            for (int j = i + 1; j < script.tracks().size(); j++) {
                Keyframe a = last(script.tracks().get(i));
                Keyframe b = last(script.tracks().get(j));
                assertTrue(Math.hypot(a.x() - b.x(), a.z() - b.z()) > 0.7, i + " and " + j + " are on top of each other");
            }
        }
    }

    @Test
    void theSideLooksLikeItsPlayersAndIsMadeUpToEleven() {
        MomentScript script = SeasonDirector.script(new SeasonScene(SeasonScene.Kind.CUP, 7, ground(STANDS), KIT,
                List.of("Skipper", "Opener")));
        assertEquals(SeasonDirector.SQUAD, script.cast().looks().size());
        assertEquals(Looks.of("Skipper"), script.cast().looks().get("squad1"));
        assertEquals(Looks.of("Opener"), script.cast().looks().get("squad2"));
        assertEquals(script, SeasonDirector.script(new SeasonScene(SeasonScene.Kind.CUP, 7, ground(STANDS), KIT,
                List.of("Skipper", "Opener"))));
    }

    @Test
    void promotionHasNoTrophyButALapOfHonourAlongTheRope() {
        MomentScript script = script(SeasonScene.Kind.PROMOTION, 1987);

        assertEquals(List.of(new Cue(SeasonDirector.LAP_ENDS_MS, CueKind.CELEBRATE, "squad1", "SEASON")),
                script.cues());
        assertFalse(SeasonScene.Kind.PROMOTION.trophy());
        for (Track track : script.tracks()) {
            Keyframe first = track.keyframes().getFirst();
            Keyframe stops = last(track);
            assertEquals(SeasonDirector.LAP_ENDS_MS, stops.t());
            assertTrue(Math.hypot(stops.x() - first.x(), stops.z() - first.z()) > 8, track.actor() + " hardly moves");
            for (Keyframe key : track.keyframes()) {
                assertEquals(ROPE - SeasonDirector.LAP_INSIDE_ROPE_M, radiusOf(key), 2);
            }
        }
        // The captain leads them to the middle of the biggest stand
        assertEquals(90, bearingOf(last(script.tracks().getFirst())), 0.1);
    }

    @Test
    void aLapOfHonourThatEndsNearASightScreenIsRunTowardsItAndNotPastIt() {
        List<MomentStand> behindTheArm = List.of(new MomentStand("A", -30, 30, 20, StandState.OPEN, 1));
        boolean eitherSide = false;
        boolean otherSide = false;
        for (int seed = 0; seed < 30; seed++) {
            Track captain = SeasonDirector.script(new SeasonScene(SeasonScene.Kind.PROMOTION, seed,
                    ground(behindTheArm), KIT)).tracks().getFirst();
            // Bearings either side of the screen at 0, as so far clockwise of it or so far the other way
            double starts = (bearingOf(captain.keyframes().getFirst()) + 180) % 360 - 180;
            double stops = (bearingOf(last(captain)) + 180) % 360 - 180;
            assertEquals(12, Math.abs(stops), 0.1);
            assertTrue(Math.abs(starts) > 20, "the lap starts at the screen");
            assertEquals(Math.signum(stops), Math.signum(starts), "the lap crosses in front of the screen");
            eitherSide |= stops > 0;
            otherSide |= stops < 0;
        }
        assertTrue(eitherSide && otherSide, "the seed chooses the side of the screen");
    }

    @Test
    void aLapOfHonourFarFromTheScreensGoesTheWayItsSeedSays() {
        boolean clockwise = false;
        boolean anticlockwise = false;
        for (int seed = 0; seed < 30; seed++) {
            Track captain = script(SeasonScene.Kind.PROMOTION, seed).tracks().getFirst();
            double starts = bearingOf(captain.keyframes().getFirst());
            clockwise |= starts < 90;
            anticlockwise |= starts > 90;
        }
        assertTrue(clockwise && anticlockwise);
    }

    @ParameterizedTest
    @EnumSource(SeasonScene.Kind.class)
    void itIsFilmedWideAndThenCloseForAFewSeconds(SeasonScene.Kind kind) {
        MomentScript script = script(kind, 1987);

        List<CameraShot> shots = script.shots();
        assertEquals(List.of(CameraKind.WIDE, CameraKind.CELEBRATION), shots.stream().map(CameraShot::kind).toList());
        assertEquals(0, shots.getFirst().fromMs());
        assertEquals(shots.getFirst().toMs(), shots.getLast().fromMs());
        assertEquals(script.durationMs(), shots.getLast().toMs());
        int party = script.cues().getLast().t();
        assertTrue(shots.getLast().fromMs() < party, "the camera is close before the celebration starts");
        double watched = shots.stream().mapToDouble(shot -> (shot.toMs() - shot.fromMs()) / shot.rate()).sum();
        assertTrue(watched >= 4_000 && watched <= 8_000, "watched for " + watched);
        assertTrue(shots.stream().noneMatch(CameraShot::replay));
    }

    @Test
    void theSideCelebratesInFrontOfTheBiggestStandThatIsOpen() {
        Keyframe captain = last(script(SeasonScene.Kind.LEAGUE, 3).tracks().getFirst());

        assertEquals(90, bearingOf(captain), 1);
        assertEquals(ROPE - SeasonDirector.GATHER_INSIDE_ROPE_M, radiusOf(captain), 2);
    }

    @Test
    void aStandBehindTheBowlersArmIsCelebratedInFrontOfToOneSideOfTheSightScreen() {
        assertEquals(12, SeasonDirector.bearing(List.of(new MomentStand("A", -30, 30, 20, StandState.OPEN, 1)), true));
        assertEquals(348, SeasonDirector.bearing(List.of(new MomentStand("A", -30, 30, 20, StandState.OPEN, 1)), false));
        assertEquals(192, SeasonDirector.bearing(List.of(new MomentStand("B", 150, 216, 20, StandState.OPEN, 1)), false));
        assertEquals(168, SeasonDirector.bearing(List.of(new MomentStand("B", 150, 200, 20, StandState.OPEN, 1)), true));
        assertEquals(348, SeasonDirector.bearing(List.of(new MomentStand("C", 330, 370, 20, StandState.OPEN, 1)), true));
        assertEquals(40, SeasonDirector.bearing(List.of(new MomentStand("D", 380, 420, 20, StandState.OPEN, 1)), true));
    }

    @Test
    void aGroundWithNoStandOpenIsCelebratedAtSquareOfThePitch() {
        assertEquals(90, SeasonDirector.bearing(List.of(), true));
        assertEquals(90, SeasonDirector.bearing(null, true));
        assertEquals(90, SeasonDirector.bearing(List.of(new MomentStand("Shut", 0, 50, 30, StandState.CLOSED, 0)),
                true));
        MomentScript bare = SeasonDirector.script(new SeasonScene(SeasonScene.Kind.CUP, 5,
                new MomentGround(ROPE), KIT));
        assertEquals(90, bearingOf(last(bare.tracks().getFirst())), 1);
    }

    @Test
    void aGroundTooSmallToScriptIsPlayedAsTheSmallestThatCanBe() {
        MomentScript script = SeasonDirector.script(new SeasonScene(SeasonScene.Kind.PROMOTION, 5,
                new MomentGround(20), KIT));

        assertEquals(MomentBall.MIN_BOUNDARY_M, script.ground().boundaryM());
        assertEquals(MomentBall.MIN_BOUNDARY_M - SeasonDirector.LAP_INSIDE_ROPE_M,
                radiusOf(last(script.tracks().getFirst())), 0.01);
    }

    @ParameterizedTest
    @EnumSource(SeasonScene.Kind.class)
    void theSameSeedGivesTheSameScriptAndAnotherSeedAnother(SeasonScene.Kind kind) {
        assertEquals(script(kind, 1987), script(kind, 1987));
        assertNotEquals(script(kind, 1987).tracks(), script(kind, 1988).tracks());
        assertEquals(1987, script(kind, 1987).seed());
    }

    @Test
    void aSceneNeedsItsKindGroundAndKit() {
        assertThrows(NullPointerException.class, () -> new SeasonScene(null, 1, ground(STANDS), KIT));
        assertThrows(NullPointerException.class, () -> new SeasonScene(SeasonScene.Kind.CUP, 1, null, KIT));
        assertThrows(NullPointerException.class, () -> new SeasonScene(SeasonScene.Kind.CUP, 1, ground(STANDS), null));
        assertTrue(SeasonScene.Kind.LEAGUE.trophy() && SeasonScene.Kind.CUP.trophy());
        assertEquals("squad3", SeasonDirector.actor(3));
    }
}
