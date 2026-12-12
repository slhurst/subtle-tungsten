package org.merrihurst.subtletungsten.simulate;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Cue;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.CueKind;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Keyframe;
import org.merrihurst.subtletungsten.engine.FieldPlacement;
import org.merrihurst.subtletungsten.engine.moment.MomentBall;
import org.merrihurst.subtletungsten.engine.moment.MomentDirector;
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

    private int scripted;
    private int strained;
    private int wickets;
    private int boundaries;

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
                case FINGER -> assertEquals(WicketType.LBW, ball.wicketType());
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
