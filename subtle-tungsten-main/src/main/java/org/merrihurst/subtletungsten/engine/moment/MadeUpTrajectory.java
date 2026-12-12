package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.Length;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;

import java.util.SplittableRandom;

/**
 * A path for a ball that was saved without one: an old save, or a ball from a calculator that doesn't land them. It's
 * drawn from the ball's numbers, as a made-up shot is, so it's the same every time and no engine generator is drawn
 * from. It only says where the ball pitched, somewhere its result is likely from; it claims no swing or movement.
 */
final class MadeUpTrajectory {

    /** Keeps these draws apart from the made-up shot's, which starts from the same numbers. */
    private static final long SALT = 0x6D6F6D656E74L;

    private static final Length[] LENGTHS = {Length.FULL, Length.GOOD, Length.GOOD, Length.BACK_OF_LENGTH};

    private MadeUpTrajectory() {
    }

    static Trajectory of(MomentBall ball) {
        SplittableRandom random = new SplittableRandom(ball.numbers() ^ SALT);
        BallResult result = ball.result();
        int speed = ball.bowler().bowlingAttributes().speedInMph();
        boolean atTheStumps = result.wicketType() == WicketType.BOWLED || result.wicketType() == WicketType.LBW;
        Length length;
        double offsideCm;
        if (atTheStumps) {
            length = random.nextBoolean() ? Length.FULL : Length.GOOD;
            offsideCm = random.nextDouble(-6, 8);
        } else {
            // Sixes come off balls pitched up
            length = result.batterRuns() >= 6 ? Length.FULL : LENGTHS[random.nextInt(LENGTHS.length)];
            offsideCm = random.nextDouble(-8, 35);
        }
        double fromStumpsM = length.middleM(speed) + random.nextDouble(-0.8, 0.8) * length.halfWidthM(speed);
        PitchSpot landed = PitchSpot.forBatter(fromStumpsM, offsideCm, result.batter().battingAttributes().hand());
        return new Trajectory(Angle.OVER_THE_WICKET, landed, landed, 0, 0, Bounce.TRUE);
    }
}
