package org.merrihurst.subtletungsten.simulate;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.CameraKind;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Cue;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.CueKind;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Judgement;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Keyframe;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Track;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Tracking;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Verdict;
import org.merrihurst.subtletungsten.engine.FieldPlacement;
import org.merrihurst.subtletungsten.engine.moment.Moment;
import org.merrihurst.subtletungsten.engine.moment.MomentBall;
import org.merrihurst.subtletungsten.engine.moment.MomentDirector;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The risk {@code docs/3d-moments.md} names: a script fits what the engine didn't model to the result, which can strain
 * against what it did. This takes every dismissal, missed chance and boundary of some seeded matches played in detail,
 * as the app plays them, and checks each can be scripted, that the script shows the result, and that few need the ball
 * moved far from where its saved swing and deviation took it. The only dismissals without a script are those on
 * {@link #UNSCRIPTED}.
 * <p>
 * It's in this package to reach {@link InningsSimulator#playMatch}.
 */
class SimulatedMomentsTest {

    /** A ball moved further across than this, to arrive where its result needs it, counts as strained. */
    private static final double SET_CORRECTION_CM = 15;

    /** How many of the scripted balls may be strained. When this was written, 23 of 613 were. */
    private static final double MOST_STRAINED = 0.1;

    private static final double MILLIMETRE = 0.0011;
    private static final double CREASE_Z = PitchSpot.PITCH_LENGTH_M / 2 - 1.22;

    /** The dismissals that aren't about the ball, which keep the flourish. */
    private static final Set<WicketType> UNSCRIPTED = EnumSet.of(WicketType.OBSTRUCTING_THE_FIELD,
            WicketType.HIT_THE_BALL_TWICE, WicketType.RETIRED_OUT, WicketType.TIMED_OUT);

    private final Map<WicketType, Integer> dismissals = new EnumMap<>(WicketType.class);
    private int chances;

    /** How many short matches are played for their reviews. When this was written they had 31, 11 of them for LBW. */
    private static final int REVIEWED_MATCHES = 30;

    /**
     * How many of the reviews for LBW must get ball-tracking, the rest being shown without it. When this was written
     * all 11 did.
     */
    private static final double LEAST_TRACKED = 0.8;

    /** How many balls were shown picked up, and how many of those thrown in or kept. */
    private int gathered;
    private int thrownIn;
    private int kept;

    private int scripted;
    private int strained;
    private int wickets;
    private int boundaries;
    private int reviews;
    private int lbwReviews;
    private int tracked;

    @Test
    void everyDismissalChanceAndBoundaryOfSimulatedMatchesCanBeScripted() {
        for (MatchType matchType : List.of(MatchType.TWENTY_OVER, MatchType.FIFTY_OVER, MatchType.TEST)) {
            for (int seed = 1; seed <= 2; seed++) {
                List<Innings> match = InningsSimulator.playMatch(InningsSimulatorDeterminismTest.SOUTH_AFRICA,
                        InningsSimulatorDeterminismTest.ENGLAND, seed, matchType);
                for (int i = 0; i < match.size(); i++) {
                    script(match.get(i), seed, i + 1);
                }
            }
        }
        assertTrue(wickets > 100 && boundaries > 300, wickets + " wickets and " + boundaries + " boundaries");
        // The matches have to have had the kinds this is here to check
        for (WicketType type : List.of(WicketType.BOWLED, WicketType.LBW, WicketType.CAUGHT, WicketType.RUN_OUT,
                WicketType.STUMPED)) {
            assertTrue(dismissals.getOrDefault(type, 0) > 0, "no " + type + " among " + dismissals);
        }
        assertTrue(chances > 0, "no chance went down");
        // And the fielding of a ball that was only played: thrown in after a run, and kept when there was none
        assertTrue(thrownIn > 100 && kept > 100, gathered + " balls were picked up, " + thrownIn + " thrown in and "
                + kept + " kept");
        assertTrue(strained <= scripted * MOST_STRAINED, strained + " of " + scripted + " scripts were strained; " + dismissals + ", " + chances + " chances");
    }

    /**
     * Reviews are rare, so this takes more matches than the test above, and only the short ones: every reviewed appeal
     * gets a script that shows the review, and few of the LBWs have to do without ball-tracking.
     */
    @Test
    void everyReviewOfSimulatedMatchesIsShownAsOne() {
        for (int seed = 1; seed <= REVIEWED_MATCHES; seed++) {
            List<Innings> match = InningsSimulator.playMatch(InningsSimulatorDeterminismTest.SOUTH_AFRICA,
                    InningsSimulatorDeterminismTest.ENGLAND, seed,
                    seed % 2 == 0 ? MatchType.TWENTY_OVER : MatchType.FIFTY_OVER);
            for (int i = 0; i < match.size(); i++) {
                script(match.get(i), seed, i + 1);
            }
        }
        assertTrue(reviews >= 20 && lbwReviews >= 8, reviews + " reviews, " + lbwReviews + " of them for LBW");
        assertTrue(tracked >= lbwReviews * LEAST_TRACKED, tracked + " of " + lbwReviews + " LBW reviews were tracked");
    }

    private void script(Innings innings, int matchId, int inningsNumber) {
        int bowledBefore = 0;
        List<Over> overs = innings.getOvers();
        for (int over = 0; over < overs.size(); over++) {
            Player bowler = overs.get(over).bowler();
            List<BallResult> balls = overs.get(over).ballResults();
            for (int i = 0; i < balls.size(); i++) {
                BallResult ball = balls.get(i);
                assertNotNull(ball.trajectory(), "detailed matches land every ball");
                Field field = innings.fieldAt(bowledBefore + i).map(FieldSetting::field)
                        .orElse(FieldPreset.STANDARD.field(
                                InningsPhase.of(innings.getMatchType(), innings.getMaxOvers(), over),
                                bowler.bowlingAttributes().style()));
                MomentBall moment = new MomentBall(ball, bowler, innings.getBowlingTeam().wicketkeeper(),
                        FieldPlacement.of(field, innings.getBowlingTeam(), bowler), End.of(over).opposite(),
                        MomentBall.DEFAULT_BOUNDARY_M, matchId, inningsNumber, over + 1, i + 1);
                Optional<MomentDirector.Staged> staged = MomentDirector.stage(moment);
                checkWatched(moment);
                staged.ifPresent(it -> checkFielding(it.script()));
                boolean wicket = ball.wicket() && !UNSCRIPTED.contains(ball.wicketType());
                if (ball.wicket() && !wicket) {
                    assertTrue(staged.isEmpty(), ball.wicketType() + " has no script");
                }
                boolean chance = ball.missed() != null;
                boolean offTheBat = ball.extra() == null || ball.extra() == Extra.NO_BALL;
                boolean boundary = !ball.wicket() && offTheBat && (ball.batterRuns() == 4 || ball.batterRuns() == 6);
                Appeal appeal = ball.appeal();
                if (appeal != null && (appeal.status() == Appeal.Status.UPHELD
                        || appeal.status() == Appeal.Status.OVERTURNED)) {
                    assertTrue(staged.isPresent(), "no script for a review");
                    checkReview(ball, staged.get().script());
                }
                if (wicket || chance || boundary) {
                    assertTrue(staged.isPresent(), "no script for a ball of " + ball.runs() + " runs, "
                            + ball.wicketType() + ", " + ball.missed() + ", going " + ball.shot());
                    check(ball, staged.get().script());
                    wickets += wicket ? 1 : 0;
                    chances += chance ? 1 : 0;
                    if (wicket) {
                        dismissals.merge(ball.wicketType(), 1, Integer::sum);
                    }
                    boundaries += boundary ? 1 : 0;
                    scripted++;
                    strained += staged.get().correctionCm() > SET_CORRECTION_CM ? 1 : 0;
                }
            }
            bowledBefore += balls.size();
        }
    }

    /**
     * Whatever a ball is the occasion for, it takes four to nine seconds to watch if anything is made of it, and never
     * more, but for a review, which may take twelve, and for the batters' running, which is watched without a cut
     * however long it, and what an umpire makes of it, take beyond four.
     */
    private static void checkWatched(MomentBall ball) {
        for (Moment.Celebration celebration : Moment.Celebration.values()) {
            MomentDirector.script(ball.withMoment(new Moment(Moment.Kind.RESULT, Moment.MAX_WEIGHT, celebration)))
                    .ifPresent(script -> {
                        double watched = script.shots().stream()
                                .mapToDouble(shot -> (shot.toMs() - shot.fromMs()) / shot.rate()).sum();
                        boolean review = script.cues().stream().anyMatch(cue -> cue.kind() == CueKind.REVIEW);
                        boolean ran = script.tracks().stream().filter(track -> track.actor().equals("striker"))
                                .flatMap(track -> track.keyframes().stream()).anyMatch(key -> key.z() < -1);
                        int running = !ran ? 0 : script.shots().stream()
                                .filter(shot -> shot.kind() == CameraKind.WIDE || shot.kind() == CameraKind.UMPIRE)
                                .mapToInt(shot -> shot.toMs() - shot.fromMs()).sum();
                        // Up to a quarter of a second may have been taken off the end of the running, and a rounding
                        // error over is no longer to anybody watching
                        assertTrue(watched <= (review ? 12_001 : 9_001) + Math.max(0, running + 250 - 4_000), () -> "watched for " + watched + "ms, "
                                + celebration + " " + script.shots());
                        boolean more = script.shots().stream().anyMatch(shot -> shot.replay()
                                || shot.kind() == CameraKind.CELEBRATION);
                        assertTrue(!more || watched >= 4_000, () -> "watched for only " + watched + "ms, "
                                + celebration + " " + script.shots());
                    });
        }
    }

    /**
     * A review is shown as one, with the verdict the engine gave, and an LBW's ball-tracking leads to that verdict
     * from where the ball really pitched.
     */
    private void checkReview(BallResult ball, MomentScript script) {
        Appeal appeal = ball.appeal();
        reviews++;
        Cue asked = script.cues().stream().filter(cue -> cue.kind() == CueKind.REVIEW).findFirst().orElseThrow();
        assertEquals(appeal.reviewer() == Appeal.Side.BATTING ? "striker" : "bowler", asked.actor());
        Cue verdict = script.cues().stream().filter(cue -> cue.kind() == CueKind.VERDICT).findFirst().orElseThrow();
        assertEquals(appeal.out() ? "OUT" : "NOT_OUT", verdict.detail());
        assertEquals(appeal.givenOut(), script.cues().stream().anyMatch(cue -> cue.kind() == CueKind.FINGER));
        if (appeal.type() != WicketType.LBW) {
            assertNull(script.tracking());
            return;
        }
        lbwReviews++;
        Tracking tracking = script.tracking();
        if (tracking == null) {
            return;
        }
        tracked++;
        assertEquals(appeal.out() ? Verdict.OUT : Verdict.NOT_OUT, tracking.verdict());
        assertEquals(appeal.givenOut() ? Verdict.OUT : Verdict.NOT_OUT, tracking.decision());
        boolean saved = tracking.pitching() == Judgement.OUTSIDE_LEG || tracking.impact() == Judgement.OUTSIDE_OFF
                || tracking.impact() == Judgement.OUTSIDE_LEG || tracking.wickets() == Judgement.MISSING;
        boolean called = tracking.impact() == Judgement.UMPIRES_CALL || tracking.wickets() == Judgement.UMPIRES_CALL;
        assertEquals(appeal.out(), !saved && (!called || appeal.givenOut()));
        if (tracking.pitchedAt() != null) {
            assertEquals(-ball.trajectory().landed().lineCm() / 100, tracking.pitchedAt().x(), MILLIMETRE);
            assertEquals(PitchSpot.PITCH_LENGTH_M / 2 - ball.trajectory().landed().fromStumpsM(),
                    tracking.pitchedAt().z(), MILLIMETRE);
        }
        assertTrue(script.shots().stream().anyMatch(shot -> shot.kind() == CameraKind.TRACKING));
    }

    /** The script shows what happened, whatever had to be fitted. */
    private static void check(BallResult ball, MomentScript script) {
        List<Keyframe> path = script.tracks().getFirst().keyframes();
        for (Cue cue : script.cues()) {
            Optional<Keyframe> at = path.stream().filter(k -> k.t() == cue.t()).findFirst();
            switch (cue.kind()) {
                case PITCH -> {
                    assertEquals(-ball.trajectory().landed().lineCm() / 100, at.orElseThrow().x(), MILLIMETRE);
                    assertEquals(PitchSpot.PITCH_LENGTH_M / 2 - ball.trajectory().landed().fromStumpsM(),
                            at.orElseThrow().z(), MILLIMETRE);
                }
                case STUMPS -> {
                    Set<WicketType> atTheStumps = EnumSet.of(WicketType.BOWLED, WicketType.STUMPED,
                            WicketType.RUN_OUT, WicketType.HIT_WICKET);
                    assertTrue(atTheStumps.contains(ball.wicketType()), "the stumps broken for " + ball.wicketType());
                    // Only the ball has to be on the stumps: a batter who treads on them isn't where the ball is
                    if (ball.wicketType() != WicketType.HIT_WICKET) {
                        assertTrue(Math.abs(at.orElseThrow().x()) <= PitchSpot.HALF_STUMPS_CM / 100);
                        assertTrue(at.orElseThrow().y() < 0.711);
                        assertEquals(PitchSpot.PITCH_LENGTH_M / 2, Math.abs(at.orElseThrow().z()), 0.05);
                    }
                    if (ball.wicketType() == WicketType.RUN_OUT) {
                        checkRunOut(ball, script, cue);
                    } else {
                        // Only the ball that bowls a batter breaks the wicket by itself
                        assertEquals(ball.wicketType() == WicketType.BOWLED, cue.actor() == null);
                    }
                    if (ball.wicketType() == WicketType.STUMPED) {
                        assertTrue(placeAt(script, "striker", cue.t()).z() < CREASE_Z, "the striker is out of the crease");
                    }
                }
                case CATCH, DROP -> {
                    boolean dropped = cue.kind() == CueKind.DROP;
                    assertEquals(dropped, ball.missed() != null);
                    if (dropped && ball.missed().type() == WicketType.STUMPED) {
                        assertEquals("keeper", cue.actor());
                        break;
                    }
                    assertEquals(WicketType.CAUGHT, dropped ? ball.missed().type() : ball.wicketType());
                    Keyframe hands = script.tracks().stream().filter(t -> t.actor().equals(cue.actor())).findFirst()
                            .orElseThrow().keyframes().getLast();
                    assertEquals(cue.t(), hands.t());
                    assertEquals(hands.x(), at.orElseThrow().x(), MILLIMETRE);
                    assertEquals(hands.z(), at.orElseThrow().z(), MILLIMETRE);
                    assertTrue(at.orElseThrow().y() >= 0.2 && at.orElseThrow().y() <= 2.3);
                    // A catch stays caught, and a chance put down ends on the grass
                    assertEquals(dropped, path.getLast().t() > cue.t());
                    assertTrue(!dropped || path.getLast().y() < 0.04);
                }
                case ROPE -> {
                    assertEquals(MomentBall.DEFAULT_BOUNDARY_M,
                            Math.hypot(at.orElseThrow().x(), at.orElseThrow().z()), 0.05);
                    double ends = Math.hypot(path.getLast().x(), path.getLast().z());
                    assertTrue(ends > MomentBall.DEFAULT_BOUNDARY_M + (ball.batterRuns() == 6 ? 5 : 1));
                }
                case FINGER -> assertTrue(EnumSet.of(WicketType.LBW, WicketType.STUMPED, WicketType.RUN_OUT)
                        .contains(ball.wicketType()) || ball.appeal() != null && ball.appeal().givenOut());
                case CELEBRATE -> assertTrue(ball.wicket(), "nothing to celebrate");
                default -> {
                    // The rest are the same for every ball, and MomentDirectorTest checks them
                }
            }
        }
        for (int i = 1; i < path.size(); i++) {
            assertTrue(path.get(i).t() - path.get(i - 1).t() <= 40);
        }
        assertTrue(script.cues().stream().anyMatch(cue -> cue.kind() == CueKind.BAT));
        if (ball.wicket()) {
            assertTrue(script.cues().stream().anyMatch(cue -> cue.kind() == CueKind.CELEBRATE));
        }
    }

    /**
     * Whatever the ball, nobody's track goes back in time, and a ball that is picked up is picked up where it is by
     * somebody who is there, thrown only after that, and taken at the stumps by somebody who is there, all before the
     * script ends.
     */
    private void checkFielding(MomentScript script) {
        for (Track track : script.tracks()) {
            List<Keyframe> keys = track.keyframes();
            for (int i = 1; i < keys.size(); i++) {
                assertTrue(keys.get(i).t() > keys.get(i - 1).t(), track.actor() + " goes from " + keys.get(i - 1)
                        + " to " + keys.get(i));
            }
        }
        int endMs = script.shots().stream().mapToInt(shot -> shot.toMs()).max().orElseThrow();
        List<Keyframe> path = script.tracks().getFirst().keyframes();
        Optional<Cue> gather = cue(script, CueKind.GATHER);
        Optional<Cue> thrown = cue(script, CueKind.THROW);
        Optional<Cue> taken = cue(script, CueKind.TAKE);
        assertTrue(gather.isPresent() || thrown.isEmpty(), "thrown without being picked up");
        assertTrue(thrown.isPresent() || taken.isEmpty(), "taken without being thrown");
        if (gather.isEmpty()) {
            return;
        }
        gathered++;
        Cue picked = gather.get();
        assertTrue(picked.t() <= endMs, "picked up at " + picked.t() + " of " + endMs);
        Keyframe ball = path.stream().filter(k -> k.t() >= picked.t()).findFirst().orElseThrow();
        assertTrue(ball.y() < 0.1, "picked up from " + ball);
        Keyframe fielder = placeAt(script, picked.actor(), picked.t());
        assertTrue(Math.hypot(fielder.x() - ball.x(), fielder.z() - ball.z()) < 0.6, picked.actor() + " at " + fielder
                + " picks the ball up from " + ball);
        if (thrown.isEmpty()) {
            // A run out is thrown in, so one that's kept is a ball that was only played
            kept++;
            assertTrue(path.getLast().t() <= picked.t(), "a ball that's kept goes nowhere after " + picked.t());
            return;
        }
        assertEquals(picked.actor(), thrown.get().actor());
        assertTrue(thrown.get().t() > picked.t() && thrown.get().t() <= endMs, "picked up at " + picked.t()
                + " and thrown at " + thrown.get().t() + " of " + endMs);
        if (taken.isEmpty()) {
            return;
        }
        thrownIn++;
        Cue take = taken.get();
        assertTrue(take.t() > thrown.get().t() && take.t() <= endMs, "thrown at " + thrown.get().t()
                + " and taken at " + take.t() + " of " + endMs);
        assertEquals(take.t(), path.getLast().t(), "the ball is the keeper's from then on");
        Keyframe keeper = placeAt(script, take.actor(), take.t());
        assertTrue(Math.hypot(keeper.x() - path.getLast().x(), keeper.z() - path.getLast().z()) < 0.6,
                take.actor() + " at " + keeper + " takes the ball at " + path.getLast());
        // Nobody was run out, so the batters were home first
        Keyframe striker = placeAt(script, "striker", take.t());
        assertTrue(Math.abs(striker.z()) >= CREASE_Z - 0.35, "the striker is at " + striker + " as it's taken");
    }

    private static Optional<Cue> cue(MomentScript script, CueKind kind) {
        return script.cues().stream().filter(cue -> cue.kind() == kind).findFirst();
    }

    /** The wicket broken is the one the batter out was running to, and they're short of its crease. */
    private static void checkRunOut(BallResult ball, MomentScript script, Cue stumps) {
        boolean strikersEnd = (ball.runs() % 2 == 1) != ball.nonStrikerOut();
        int end = strikersEnd ? 1 : -1;
        Keyframe broken = script.tracks().getFirst().keyframes().stream().filter(k -> k.t() == stumps.t())
                .findFirst().orElseThrow();
        assertEquals(end, (int) Math.signum(broken.z()));
        Keyframe out = placeAt(script, ball.nonStrikerOut() ? "nonStriker" : "striker", stumps.t());
        assertTrue(out.z() * end < CREASE_Z - 0.5 && out.z() * end > CREASE_Z - 2.5, "short of the crease at "
                + out.z());
        assertTrue(script.cues().stream().anyMatch(cue -> cue.kind() == CueKind.THROW && cue.t() < stumps.t()));
    }

    /** Where an actor is at a time, between its keyframes as the page has it. */
    private static Keyframe placeAt(MomentScript script, String actor, int t) {
        List<Keyframe> keyframes = script.tracks().stream().filter(track -> track.actor().equals(actor)).findFirst()
                .orElseThrow().keyframes();
        Keyframe before = keyframes.getFirst();
        for (Keyframe after : keyframes) {
            if (after.t() >= t && after.t() > before.t()) {
                double u = Math.clamp((t - before.t()) / (double) (after.t() - before.t()), 0, 1);
                return new Keyframe(t, before.x() + (after.x() - before.x()) * u, 0,
                        before.z() + (after.z() - before.z()) * u);
            }
            before = after;
        }
        return before;
    }
}
