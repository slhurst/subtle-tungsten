package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Judgement;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Keyframe;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Tracking;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Verdict;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.pitch.Line;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.BattingHand;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What ball-tracking shows when an appeal for LBW is reviewed. The engine records what the umpire gave and whether
 * the batter really was out, and nothing of why: not where the ball struck the pad, nor where it was going. So those
 * are chosen here, to tell a story that ends in the review's verdict and strains least against what was saved.
 * <p>
 * Where the ball pitched is shown as it was. The pad is struck somewhere near where the saved deviation takes the
 * ball, at a height near the one its length and bounce give it, and from there the ball is carried on as it was
 * going, without a bend. The three things the law asks (where it pitched, where it struck, whether it would have hit)
 * are then read off that picture, never asserted apart from it, so the panel can't disagree with the path. A story
 * the saved facts rule out is never told: a ball that pitched in line isn't said to have pitched outside leg. If no
 * story within reach gives the verdict, there's no tracking, and the review is shown without it.
 * <p>
 * The engine has no umpire's call: a review either finds the umpire right or wrong. One that finds them right, when
 * the side that asked was {@linkplain #CLOSE_DOUBT very sure} they were wrong, is shown as that close.
 *
 * @param impact       where the ball struck the pad
 * @param landing      the place it pitched, or {@code null} for a full toss
 * @param projected    where it would have gone, from the impact on, one of them in the plane of the stumps
 * @param pitching     what the law makes of where it pitched, or {@code null} for a full toss
 * @param impactJudged what it makes of where the pad was struck
 * @param wickets      what it makes of where the ball was going
 * @param acrossCm     how far across the impact is from where the saved deviation alone took the ball
 */
record BallTracking(Vec impact, Vec landing, List<Vec> projected, Judgement pitching, Judgement impactJudged,
                    Judgement wickets, double acrossCm) {

    /** From the middle stump to the off or leg stump, which is as far as the engine counts a ball as on the stumps. */
    static final double HALF_STUMPS_M = PitchSpot.HALF_STUMPS_CM / 100;

    static final double STUMPS_HIGH_M = 0.711;

    /**
     * How doubtful the side that asked must have been for a review that went against them to be shown as umpire's
     * call. A computer captain needs 60 to ask at all, and a decision that was right seldom leaves more.
     */
    static final int CLOSE_DOUBT = 70;

    /** How long the projected path takes to reach the stumps in the script, which is far slower than the ball. */
    static final int PROJECTED_MS = 240;

    /** The furthest across the impact may be moved from where the saved deviation took the ball. */
    private static final int MOST_ACROSS_CM = 30;

    /** How much the height at impact may differ from what the length and bounce give, which nothing saved fixes. */
    private static final int MOST_UP_OR_DOWN_CM = 30;
    private static final int HEIGHT_STEP_CM = 2;

    /** A centimetre of height strains a quarter as much as one across, because no height was saved. */
    private static final double HEIGHT_STRAIN = 0.25;

    /** A pad is between the ankle and the top of the thigh, and within a stride of the stumps' line. */
    private static final double LOWEST_PAD_M = 0.1;
    private static final double HIGHEST_PAD_M = 0.85;
    private static final double PAD_REACH_M = 0.45;

    /** A judgement this close to changing isn't shown, as a place rounded to the millimetre might show the other. */
    private static final double CLEAR_BY_M = 0.002;

    /**
     * A review that isn't umpire's call is better shown plainly, so a picture in which a judgement is nearer than
     * this to being another strains as much as moving the ball a few centimetres would.
     */
    private static final double PLAIN_BY_M = 0.025;
    private static final double NEAR_THING_STRAIN = 4;

    /**
     * More than every other strain together can come to, so that a story as close as the review was is always taken
     * before one that isn't, however little the other moves the ball.
     */
    private static final double WRONG_CLOSENESS_STRAIN = 1_000;

    /** A ball that misses is followed this far past the stumps, in this many steps. */
    private static final double PAST_STUMPS_M = 0.7;
    private static final int STEPS = 8;
    private static final int STEPS_PAST = 4;

    /**
     * How far in front of the stumps the pad is struck, which the engine doesn't model. The first is the usual one,
     * on the crease, and the others are tried at a cost for a batter caught back or well forward.
     */
    private enum Stride {
        CREASE(0.95, 0), BACK(0.7, 1), FORWARD(1.25, 1), WELL_FORWARD(1.6, 2.5), DOWN_THE_PITCH(2, 4);

        private final double fromStumpsM;
        private final double strain;

        Stride(double fromStumpsM, double strain) {
            this.fromStumpsM = fromStumpsM;
            this.strain = strain;
        }
    }

    BallTracking {
        projected = List.copyOf(projected);
    }

    /**
     * @param appeal an appeal for LBW that was reviewed
     * @return the tracking that gives the review's verdict with the least strain, or empty if none within reach does
     */
    static Optional<BallTracking> of(Trajectory trajectory, int speedInMph, BowlingAction action, BattingHand hand,
                                     Appeal appeal) {
        double speed = speedInMph * trajectory.variation().kind().pace() * Flight.MPH_TO_METRES_A_SECOND;
        int off = hand == BattingHand.LEFT ? -1 : 1;
        Vec release = action.release();
        // As Flight has them, so that the path it makes is the one judged here
        Vec landing = new Vec(-trajectory.landed().lineCm() / 100, Vec.BALL_RADIUS,
                Vec.STUMPS_Z - trajectory.landed().fromStumpsM());
        double swing = -trajectory.swingCm() / 100;
        Verdict decision = verdict(appeal.givenOut());
        Verdict verdict = verdict(appeal.out());
        boolean close = decision == verdict && appeal.doubt() >= CLOSE_DOUBT;

        BallTracking best = null;
        double least = Double.MAX_VALUE;
        for (Stride stride : Stride.values()) {
            double z = Vec.STUMPS_Z - stride.fromStumpsM;
            boolean bounced = trajectory.landed().fromStumpsM() > 0 && landing.z() < z - Flight.ROOM_TO_BOUNCE_M;
            double naturalX = bounced ? landing.x() - trajectory.deviationCm() / 100 : landing.x();
            double naturalY = Math.clamp(bounced
                    ? Vec.BALL_RADIUS + Flight.rise(speedInMph, trajectory.bounce()) * (z - landing.z())
                    : Flight.onTheFull(release, landing, z, speed), LOWEST_PAD_M, HIGHEST_PAD_M);
            Judgement pitching = bounced ? pitching(trajectory.landed(), hand) : null;
            for (int across = -MOST_ACROSS_CM; across <= MOST_ACROSS_CM; across++) {
                for (int up = -MOST_UP_OR_DOWN_CM; up <= MOST_UP_OR_DOWN_CM; up += HEIGHT_STEP_CM) {
                    Vec impact = new Vec(naturalX + across / 100.0, naturalY + up / 100.0, z);
                    if (Math.abs(impact.x()) > PAD_REACH_M || impact.y() < LOWEST_PAD_M
                            || impact.y() > HIGHEST_PAD_M) {
                        continue;
                    }
                    // The same leg Flight will make of it, which fixes how the ball is going when it strikes
                    Leg incoming = bounced
                            ? Leg.flight(0, Flight.ms((z - landing.z()) / (speed * Flight.KEPT_OFF_PITCH)), landing,
                            impact)
                            : new Leg(Leg.Kind.FLIGHT, 0, Flight.ms((z - release.z()) / speed), release, impact,
                            swing);
                    Vec velocity = incoming.velocityAtEnd();
                    Vec atStumps = carriedOn(impact, velocity, stride.fromStumpsM / velocity.z());
                    Judgement struck = steady(impact.x() * off, impact.y(), false, CLEAR_BY_M);
                    Judgement wickets = steady(atStumps.x() * off, atStumps.y(), true, CLEAR_BY_M);
                    if (struck == null || wickets == null
                            || verdict(pitching, struck, wickets, decision) != verdict) {
                        continue;
                    }
                    boolean called = umpiresCall(pitching, struck, wickets);
                    boolean plain = steady(impact.x() * off, impact.y(), false, PLAIN_BY_M) != null
                            && steady(atStumps.x() * off, atStumps.y(), true, PLAIN_BY_M) != null;
                    double strain = Math.abs(across) + HEIGHT_STRAIN * Math.abs(up) + stride.strain
                            + (plain || called ? 0 : NEAR_THING_STRAIN)
                            // A close one is umpire's call if any story within reach makes it so, and no other is
                            + (close == called ? 0 : WRONG_CLOSENESS_STRAIN);
                    if (strain < least) {
                        least = strain;
                        best = new BallTracking(impact, bounced ? landing : null,
                                projected(impact, velocity, stride.fromStumpsM, wickets == Judgement.MISSING),
                                pitching, struck, wickets, Math.abs(across));
                    }
                }
            }
        }
        return Optional.ofNullable(best);
    }

    private static Verdict verdict(boolean out) {
        return out ? Verdict.OUT : Verdict.NOT_OUT;
    }

    /**
     * The law, as a review applies it: not out if the ball pitched outside leg stump, struck the pad outside the line
     * of the stumps, or was missing them. The engine's batters always offer a stroke to a ball that's appealed for,
     * so being struck outside off saves them. Where the technology can't be sure, the umpire's decision stands.
     *
     * @param pitching {@code null} for a full toss, which the law asks nothing of
     */
    static Verdict verdict(Judgement pitching, Judgement impact, Judgement wickets, Verdict decision) {
        if (pitching == Judgement.OUTSIDE_LEG || impact == Judgement.OUTSIDE_OFF || impact == Judgement.OUTSIDE_LEG
                || wickets == Judgement.MISSING) {
            return Verdict.NOT_OUT;
        }
        return impact == Judgement.UMPIRES_CALL || wickets == Judgement.UMPIRES_CALL ? decision : Verdict.OUT;
    }

    /**
     * @return whether the verdict depends on what the umpire gave
     */
    static boolean umpiresCall(Judgement pitching, Judgement impact, Judgement wickets) {
        return verdict(pitching, impact, wickets, Verdict.OUT) != verdict(pitching, impact, wickets, Verdict.NOT_OUT);
    }

    /**
     * Where it pitched, by the lines the engine itself judges a ball by: nobody is given out LBW by it to a ball that
     * pitched on {@link Line#LEG} or wider.
     */
    private static Judgement pitching(PitchSpot landed, BattingHand hand) {
        return switch (Line.of(landed, hand)) {
            case WIDE_DOWN_LEG, LEG -> Judgement.OUTSIDE_LEG;
            case STUMPS -> Judgement.IN_LINE;
            case OFF_CHANNEL, WIDE_OUTSIDE_OFF -> Judgement.OUTSIDE_OFF;
        };
    }

    /**
     * @param offM   how far the middle of the ball is towards the off side of middle stump
     * @param stumps  whether this is the ball at the stumps, rather than at the pad
     * @param clearBy how far the ball could be moved, any way, without the judgement changing
     * @return the judgement of a ball there, or {@code null} if it's nearer than that to being another one
     */
    private static Judgement steady(double offM, double y, boolean stumps, double clearBy) {
        Judgement judged = stumps ? wickets(offM, y) : impact(offM);
        for (double across : new double[]{-clearBy, clearBy}) {
            for (double up : new double[]{-clearBy, clearBy}) {
                if ((stumps ? wickets(offM + across, y + up) : impact(offM + across)) != judged) {
                    return null;
                }
            }
        }
        return judged;
    }

    /**
     * Where the pad was struck: in line if the middle of the ball was between the off and leg stumps, and umpire's
     * call if only less than half of it was.
     */
    static Judgement impact(double offM) {
        double outside = Math.abs(offM) - HALF_STUMPS_M;
        if (outside <= 0) {
            return Judgement.IN_LINE;
        }
        if (outside <= Vec.BALL_RADIUS) {
            return Judgement.UMPIRES_CALL;
        }
        return offM > 0 ? Judgement.OUTSIDE_OFF : Judgement.OUTSIDE_LEG;
    }

    /**
     * Whether a ball there, in the plane of the stumps, was hitting them: it was if its middle was no wider than the
     * off and leg stumps and no higher than their top, and it's umpire's call if it would only have clipped them with
     * less than half its width.
     */
    static Judgement wickets(double offM, double y) {
        double outside = Math.hypot(Math.max(0, Math.abs(offM) - HALF_STUMPS_M), Math.max(0, y - STUMPS_HIGH_M));
        if (outside <= 0) {
            return Judgement.HITTING;
        }
        return outside <= Vec.BALL_RADIUS ? Judgement.UMPIRES_CALL : Judgement.MISSING;
    }

    /** A ball carried on, which rolls if it comes down before it gets there. */
    private static Vec carriedOn(Vec from, Vec velocity, double seconds) {
        Vec there = Leg.carriedOn(from, velocity, seconds);
        return there.atHeight(Math.max(there.y(), Vec.BALL_RADIUS));
    }

    private static List<Vec> projected(Vec impact, Vec velocity, double toStumpsM, boolean past) {
        List<Vec> projected = new ArrayList<>();
        int steps = STEPS + (past ? STEPS_PAST : 0);
        for (int i = 0; i <= steps; i++) {
            double metres = i <= STEPS ? toStumpsM * i / STEPS
                    : toStumpsM + PAST_STUMPS_M * (i - STEPS) / STEPS_PAST;
            Vec there = carriedOn(impact, velocity, metres / velocity.z());
            // Exactly in the plane of the stumps, whatever the sums leave
            projected.add(i == STEPS ? new Vec(there.x(), there.y(), Vec.STUMPS_Z) : there);
        }
        return projected;
    }

    /**
     * @return when the last of the projected path is shown
     */
    int projectedUntilMs(int impactMs) {
        return projectedMs(impactMs, projected.getLast());
    }

    private int projectedMs(int impactMs, Vec there) {
        return impactMs + (int) Math.round(PROJECTED_MS * (there.z() - impact.z()) / (Vec.STUMPS_Z - impact.z()));
    }

    /**
     * @param timeline when the script's ball pitches and strikes the pad
     * @return the tracking for the page, at the script's times
     */
    Tracking tracking(Flight.Timeline timeline, Appeal appeal) {
        int impactMs = timeline.batMs();
        List<Keyframe> keyframes = projected.stream()
                .map(there -> Keyframe.at(projectedMs(impactMs, there), there.x(), there.y(), there.z())).toList();
        return new Tracking(landing == null ? null : Keyframe.at(timeline.pitchMs(), landing.x(), landing.y(),
                landing.z()), keyframes.getFirst(), keyframes, pitching, impactJudged, wickets,
                verdict(appeal.givenOut()), verdict(appeal.out()), umpiresCall(pitching, impactJudged, wickets));
    }
}
