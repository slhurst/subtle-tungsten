package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Blow;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Cue;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.MomentCast;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.MomentGround;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Track;
import org.merrihurst.subtletungsten.engine.Strokeplay;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Scripts a ball for the page to play in 3D (see {@code docs/3d-moments.md}). The engine has decided the ball before
 * this is asked, and the script never shows anything else: it's a pure function of the saved ball, the field and the
 * ground, so it's the same every time and is never saved. It draws from none of the engine's generators.
 * <p>
 * The work is shared out: {@link Scene} says what kind of ending the ball had, {@link Flight} works out the ball's
 * path and timing, {@link Movement} the figures', {@link Cues} the events and {@link Cameras} how it's filmed. A
 * ball whose appeal was reviewed has the review added by {@link Reviewing}, with its {@link BallTracking}, and one
 * that hurt the batter is shown hitting them, as {@link Hurt} has it.
 */
public final class MomentDirector {

    private MomentDirector() {
    }

    /**
     * A script, and how hard it was to make fit.
     *
     * @param correctionCm how far across the ball had to be moved from where its saved swing and deviation took it, so
     *                     that it arrived where the result needs it. A big one means the picture strains against what
     *                     the engine modelled
     */
    public record Staged(MomentScript script, double correctionCm) {
    }

    /**
     * @return the ball's script, or empty if it can't be scripted: it's of a kind that has none (a wide, a bye or a
     * leg bye, or a dismissal that isn't about the ball), or where it went can't be squared with what happened
     */
    public static Optional<MomentScript> script(MomentBall ball) {
        return stage(ball).map(Staged::script);
    }

    /**
     * {@link #script} with how far the ball had to be corrected. It's public for the test that counts strained scripts
     * over simulated matches, which has to live in the simulator's package.
     */
    public static Optional<Staged> stage(MomentBall ball) {
        BallResult result = ball.result();
        BattingHand hand = result.batter().battingAttributes().hand();
        BowlingAttributes bowling = ball.bowler().bowlingAttributes();
        // A catch behind that a review overturns was placed as the catch the umpire gave, which would show a ball
        // the batter never touched as one hit on to the grass. Like an appeal turned down, it went past the edge.
        // Otherwise the shot is made up from the trajectory as saved, even if that's none, as the ground picture's is
        Shot shot = result.appeal() != null && !result.wicket() ? Shot.NOWHERE
                : result.shot() != null ? result.shot()
                : Strokeplay.madeUp(ball.matchId(), ball.innings(), ball.over(), ball.delivery(), result,
                        ball.bowler(), ball.keeper(), result.trajectory(), ball.placement());
        Trajectory trajectory = result.trajectory() != null ? result.trajectory() : MadeUpTrajectory.of(ball);

        Outfield outfield = new Outfield(ball.boundary(), ball.end(), hand);
        BowlingAction action = BowlingAction.of(bowling, trajectory.angle(), ball.bowler().name(), ball.category());
        // A keeper who stumps the striker, or misses the chance to, was up at the stumps whoever was bowling
        boolean standingUp = result.wicketType() == WicketType.STUMPED
                || (result.missed() != null && result.missed().type() == WicketType.STUMPED);
        Cast cast = Cast.of(ball.placement().field(), outfield, action, standingUp);
        Optional<Reviewing> review = Reviewing.of(ball, shot, trajectory, action);
        // A review's ball-tracking says where the ball struck the pad; any other ball is shown as its result has it
        Optional<Scene> staged = review.flatMap(reviewing -> reviewing.scene(outfield.offSign()))
                .or(() -> Scene.of(ball, shot, cast, outfield));
        Optional<Blow> blow = Hurt.blow(result, shot);
        return staged.map(scene -> {
            Flight flight = Flight.of(trajectory, bowling.speedInMph(), result.appeal() != null, action, scene, shot,
                    outfield, cast, blow);
            Optional<Hurt> hurt = blow.map(where -> Hurt.of(where, flight, outfield.offSign()));
            // A review ends on its verdict, which is occasion enough: nothing more is made of a milestone it brings.
            // Nor does a batter who has been hurt salute one
            Optional<Party> party = review.isPresent() || hurt.isPresent() ? Optional.empty()
                    : Party.of(ball.celebration(), flight, Cues.wicketCelebratedMs(scene, flight.timeline()));
            List<Cue> live = Cues.of(scene, flight, party, result.extra() == Extra.NO_BALL, hurt);
            Optional<Reviewing.Staged> reviewed = review.map(reviewing -> reviewing.stage(flight.timeline(), live));
            List<Cue> cues = reviewed.map(Reviewing.Staged::cues).orElse(live);
            int endMs = reviewed.map(Reviewing.Staged::endMs)
                    .orElse(party.map(Party::endMs)
                            .orElse(hurt.map(Hurt::endMs).orElse(flight.timeline().endMs())));
            // A batter whose dismissal is reviewed stays for the verdict
            int toldMs = review.isPresent() ? -1 : Cues.batterToldMs(scene, flight.timeline());
            Movement.Moves moves = Movement.of(cast, action, scene, flight, shot, party, toldMs, hurt);
            List<Cue> told = Cues.with(cues, moves.walkOff());
            List<Track> tracks = new ArrayList<>();
            tracks.add(new Track(Cast.BALL, flight.path().keyframes(told.stream().map(Cue::t).toList())));
            tracks.addAll(moves.tracks());
            MomentScript script = new MomentScript(seed(ball), endMs, ball.end(),
                    new MomentGround(ball.boundaryM()).shaped(MomentGround.shapeOf(ball.boundary())),
                    new MomentCast(hand == BattingHand.LEFT, bowling.arm() == BowlingArm.LEFT, action.pace())
                            .withCategory(ball.category()).withBowlerAction(action.look())
                            .withLooks(Looks.of(ball)),
                    tracks, told, reviewed.map(Reviewing.Staged::shots)
                    .orElseGet(() -> Cameras.shots(scene, flight, !shot.nowhere(), party, hurt)),
                    reviewed.map(Reviewing.Staged::tracking).orElse(null));
            return new Staged(script, flight.correctionCm());
        });
    }

    /**
     * @return a number the page can take its variety from, small enough for JavaScript to hold exactly
     */
    private static int seed(MomentBall ball) {
        long numbers = ball.numbers();
        return ((int) (numbers ^ (numbers >>> 32))) & Integer.MAX_VALUE;
    }
}
