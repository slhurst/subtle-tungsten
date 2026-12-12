package org.merrihurst.subtletungsten.simulate;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Cue;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.CameraKind;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.CueKind;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Judgement;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Keyframe;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Tracking;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Verdict;
import org.merrihurst.subtletungsten.engine.FieldPlacement;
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

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The risk {@code docs/3d-moments.md} names: a script fits what the engine didn't model to the result, which can strain
 * against what it did. This takes every dismissal and boundary of some seeded matches played in detail, as the app
 * plays them, and checks each can be scripted, that the script shows the result, and that few need the ball moved far
 * from where its saved swing and deviation took it.
 * <p>
 * It's in this package to reach {@link InningsSimulator#playMatch}.
 */
class SimulatedMomentsTest {

    /** A ball moved further across than this, to arrive where its result needs it, counts as strained. */
    private static final double SET_CORRECTION_CM = 15;

    /** How many of the scripted balls may be strained. When this was written, 22 of 596 were. */
    private static final double MOST_STRAINED = 0.1;

    private static final double MILLIMETRE = 0.0011;

    /** How many short matches are played for their reviews. When this was written they had 31, 11 of them for LBW. */
    private static final int REVIEWED_MATCHES = 30;

    /**
     * How many of the reviews for LBW must get ball-tracking, the rest being shown without it. When this was written
     * all 11 did.
     */
    private static final double LEAST_TRACKED = 0.8;

    private int scripted;
    private int strained;
    private int wickets;
    private int boundaries;
    private int reviews;
    private int lbwReviews;
    private int tracked;

    @Test
    void everyDismissalAndBoundaryOfSimulatedMatchesCanBeScripted() {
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
        assertTrue(strained <= scripted * MOST_STRAINED, strained + " of " + scripted + " scripts were strained");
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
                boolean wicket = ball.wicket() && (ball.wicketType() == WicketType.BOWLED
                        || ball.wicketType() == WicketType.LBW || ball.wicketType() == WicketType.CAUGHT);
                boolean offTheBat = ball.extra() == null || ball.extra() == Extra.NO_BALL;
                boolean boundary = !ball.wicket() && offTheBat && (ball.batterRuns() == 4 || ball.batterRuns() == 6);
                Appeal appeal = ball.appeal();
                if (appeal != null && (appeal.status() == Appeal.Status.UPHELD
                        || appeal.status() == Appeal.Status.OVERTURNED)) {
                    assertTrue(staged.isPresent(), "no script for a review");
                    checkReview(ball, staged.get().script());
                }
                if (wicket || boundary) {
                    assertTrue(staged.isPresent(), "no script for a ball of " + ball.runs() + " runs, " + ball.wicketType() + ", going " + ball.shot());
                    check(ball, staged.get().script());
                    wickets += wicket ? 1 : 0;
                    boundaries += boundary ? 1 : 0;
                    scripted++;
                    strained += staged.get().correctionCm() > SET_CORRECTION_CM ? 1 : 0;
                }
            }
            bowledBefore += balls.size();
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
                    assertEquals(WicketType.BOWLED, ball.wicketType());
                    assertTrue(Math.abs(at.orElseThrow().x()) <= PitchSpot.HALF_STUMPS_CM / 100);
                    assertTrue(at.orElseThrow().y() < 0.711);
                }
                case CATCH -> {
                    assertEquals(WicketType.CAUGHT, ball.wicketType());
                    Keyframe hands = script.tracks().stream().filter(t -> t.actor().equals(cue.actor())).findFirst()
                            .orElseThrow().keyframes().getLast();
                    assertEquals(cue.t(), hands.t());
                    assertEquals(hands.x(), at.orElseThrow().x(), MILLIMETRE);
                    assertEquals(hands.z(), at.orElseThrow().z(), MILLIMETRE);
                    assertTrue(at.orElseThrow().y() >= 0.2 && at.orElseThrow().y() <= 2.3);
                }
                case ROPE -> {
                    assertEquals(MomentBall.DEFAULT_BOUNDARY_M,
                            Math.hypot(at.orElseThrow().x(), at.orElseThrow().z()), 0.05);
                    double ends = Math.hypot(path.getLast().x(), path.getLast().z());
                    assertTrue(ends > MomentBall.DEFAULT_BOUNDARY_M + (ball.batterRuns() == 6 ? 5 : 1));
                }
                case FINGER -> assertTrue(ball.wicketType() == WicketType.LBW
                        || ball.appeal() != null && ball.appeal().givenOut());
                default -> {
                    // The rest are the same for every ball, and MomentDirectorTest checks them
                }
            }
        }
        for (int i = 1; i < path.size(); i++) {
            assertTrue(path.get(i).t() - path.get(i - 1).t() <= 40);
        }
        assertTrue(script.cues().stream().anyMatch(cue -> cue.kind() == CueKind.BAT));
    }
}
