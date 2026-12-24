package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator;
import org.merrihurst.subtletungsten.engine.ball.SetUp;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.PlayingLight;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.Length;
import org.merrihurst.subtletungsten.model.pitch.Line;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.pitch.Variation;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;

/**
 * Bowls a ball: lands it around the target, more closely the more accurate the bowler, and draws its swing, its
 * movement off the pitch and its bounce.
 * <p>
 * Like {@link Fielding}, it draws from a generator of its own rather than the ball calculator's, so where a ball lands
 * doesn't change which numbers decide it. Every ball takes the same draws, whoever bowls it.
 */
public final class Delivering implements TrajectoryModel {

    /** The chance that the least accurate bowler lands the ball in the length and line they aimed for. */
    static final double HIT_AT_LEAST_ACCURATE = 0.35;

    /** How much more often the most accurate bowler does than the least. */
    static final double HIT_RANGE = 0.5;

    /** How far a new ball swings in cloudy weather for a bowler with all the movement there is. */
    static final double SWING_CM = 20;

    /** How many times as far a pink ball swings under the lights as by day. */
    static final double LIGHTS_SWING = 1.4;

    /** The typical movement off the seam for a bowler of 100 movement on a pitch of 100 seam movement. */
    static final double SEAM_CM = 15;

    /** The average turn for a spinner of 100 movement on a pitch of 100 spin. */
    static final double TURN_CM = 40;

    /** The chance of the ball keeping low or climbing, on a pitch of 100 uneven bounce. */
    static final double UNEVEN_CHANCE = 0.3;

    /** How much more often a ball landing on a low patch keeps low, or one on a high spot kicks. */
    static final double PATCH_CHANCE = 0.3;

    /** How much more a bowler wide of the crease spreads their line, as the angle is harder to bowl at. */
    static final double WIDE_LINE_SPREAD = 1.1;

    /**
     * How much of their usual turn a spinner gets on the one that goes straight on, whether the balls before it set it
     * up (see {@link SetUps}) or it's their arm ball or top-spinner.
     */
    static final double STRAIGHT_ON_TURN = 0.2;

    /** How far a googly turns the wrong way, as a share of how far the bowler's stock ball turns. */
    static final double GOOGLY_TURN = -0.85;

    /** How much of a seamer's usual swing the slower ball and the cutter get, as neither is held along the seam. */
    static final double SLOWER_BALL_SWING = 0.4;
    static final double CUTTER_SWING = 0.5;

    /** How far off the pitch a slower ball seams, as a share of the bowler's stock ball. */
    static final double SLOWER_BALL_SEAM = 0.6;

    /**
     * How far off the pitch a cutter moves, as a share of the typical movement of the bowler's stock ball. It nearly
     * always goes the way it's cut, where the stock ball goes either way.
     */
    static final double CUTTER_SEAM = 1.5;

    private final Supplier<RandomGenerator> random;

    /**
     * The last quantile found, as a bowler's accuracy on the day is the same for every ball of an over and finding
     * one takes forty steps. It's kept whole in one field that never changes once made, so that threads sharing this
     * can only ever see a pair that belongs together. Matches bowling at once through one of these each find the
     * other's quantile here and work their own out again, which is slower for them but never wrong.
     */
    private Quantile lastQuantile = new Quantile(Double.NaN, Double.NaN);

    private record Quantile(double probability, double deviations) {
    }

    private Delivering(Supplier<RandomGenerator> random) {
        this.random = random;
    }

    /**
     * For the app, which isn't seeded: each thread draws from its own {@link ThreadLocalRandom}.
     */
    public static Delivering unseeded() {
        return new Delivering(ThreadLocalRandom::current);
    }

    /**
     * For a seeded simulation. The generator isn't thread-safe, so it must only be used for one innings at a time.
     */
    public static Delivering seeded(RandomGenerator random) {
        Objects.requireNonNull(random, "random");
        return new Delivering(() -> random);
    }

    /**
     * The chance of landing the ball in the target's length and line, for a target in the middle of a good length and
     * of its line.
     *
     * @param accuracy the bowler's accuracy on the day, from 0 to 100
     */
    static double hitChance(double accuracy) {
        return HIT_AT_LEAST_ACCURATE + HIT_RANGE * Math.clamp(accuracy, 0, 100) / 100;
    }

    /**
     * The bowler allows for the swing they expect, so only the swing's variation takes the ball off its line. That
     * variation is part of the spread in line rather than added to it, so the chance of hitting the target is the same
     * however much the ball swings.
     */
    @Override
    public Trajectory bowl(BowlingSituation situation, BowlingPlan plan,
                           Surface pitch) {
        Player bowler = situation.bowler();
        BowlingAttributes bowling = bowler.bowlingAttributes();
        BattingHand hand = situation.batter().battingAttributes().hand();
        double onTheDay = bowler.form() - situation.fatigue();
        double movement = Math.clamp(bowling.movement() + onTheDay, 0, 100) / 100;
        // A seamer's swing and seam are each their movement unless they have detail of their own
        double swing = Math.clamp(bowling.swing() + onTheDay, 0, 100) / 100;
        double seam = Math.clamp(bowling.seam() + onTheDay, 0, 100) / 100;

        // Length and line are independent, so each is hit with the square root of the chance of hitting both
        double z = quantile(Math.sqrt(hitChance(bowling.accuracy() + onTheDay)));
        PitchSpot target = plan.target();
        int speed = bowling.speedInMph();
        // The same whatever the target: a full length is twice as long as a good one, which doesn't make a bowler aiming
        // for it twice as wild.
        double lengthSpread = Length.GOOD.halfWidthM(speed) / z;
        double lineSpread = Line.of(target, hand).halfWidthCm() / z * (plan.angle().wide() ? WIDE_LINE_SPREAD : 1);

        RandomGenerator random = this.random.get();
        double lengthDraw = random.nextGaussian();
        double lineDraw = random.nextGaussian();
        double swingDraw = random.nextGaussian();
        double deviationDraw = random.nextGaussian();
        double bounceDraw = random.nextDouble();

        // The one that swings the other way is held with the seam the other way, so the bowler expects that too
        double expectedSwing = expectedSwing(situation, swing)
                * (plan.setUp() == SetUp.Kind.THE_OTHER_WAY ? -1 : 1) * swingOf(plan.variation());
        double swingSpread = Math.min(Math.abs(expectedSwing) / 2, lineSpread / 2);
        double swingVariation = swingDraw * swingSpread;
        double lineMiss = lineDraw * Math.sqrt(lineSpread * lineSpread - swingSpread * swingSpread);
        PitchSpot landed = target.plus(lengthDraw * lengthSpread, lineMiss + swingVariation);

        PitchAttributes surface = pitch.at(landed);
        double deviation;
        if (bowling.style().isSpin()) {
            // Positive lines are towards a left-hander's off side
            int away = hand == BattingHand.LEFT ? 1 : -1;
            int direction = bowling.turnsAwayFrom(hand) ? away : -away;
            // Some balls turn more than others, and a few hardly at all or even go the other way
            double turn = plan.setUp() == SetUp.Kind.STRAIGHT_ON ? STRAIGHT_ON_TURN : turnOf(plan.variation());
            deviation = direction * TURN_CM * turn * movement * surface.spin() / 100 * (1 + deviationDraw / 2);
        } else {
            // A seamer can't tell which way the ball will go off the seam, unless they cut it
            deviation = SEAM_CM * seam * surface.seamMovement() / 100
                    * seamOf(plan.variation(), bowling.arm(), deviationDraw);
        }

        double uneven = UNEVEN_CHANCE * surface.unevenBounce() / 100;
        // A patch takes its share from the balls that would otherwise have bounced truly, using the same draw
        Bounce bounce = bounceDraw < uneven / 2 ? Bounce.KEPT_LOW
                : bounceDraw < uneven ? Bounce.STEEP
                : bounceDraw < uneven + PATCH_CHANCE ? pitch.bounceBias(landed)
                : Bounce.TRUE;
        return new Trajectory(plan.angle(), target, landed, expectedSwing + swingVariation, deviation, bounce);
    }

    private static double swingOf(Variation.Kind variation) {
        return switch (variation) {
            case SLOWER_BALL -> SLOWER_BALL_SWING;
            case CUTTER -> CUTTER_SWING;
            case STOCK, GOOGLY, TOP_SPINNER, ARM_BALL -> 1;
        };
    }

    private static double turnOf(Variation.Kind variation) {
        return switch (variation) {
            case GOOGLY -> GOOGLY_TURN;
            case TOP_SPINNER, ARM_BALL -> STRAIGHT_ON_TURN;
            case STOCK, SLOWER_BALL, CUTTER -> 1;
        };
    }

    /**
     * @param draw how far a stock ball would have gone, and which way, as a share of its typical movement
     * @return the same for this ball. An off-cutter goes the way a finger spinner with the same arm turns it, which for
     * a right-armer is to their right
     */
    private static double seamOf(Variation.Kind variation, BowlingArm arm, double draw) {
        return switch (variation) {
            case SLOWER_BALL -> SLOWER_BALL_SEAM * draw;
            case CUTTER -> CUTTER_SEAM * (arm == BowlingArm.RIGHT ? 1 : -1) * (1 + draw / 2);
            case STOCK, GOOGLY, TOP_SPINNER, ARM_BALL -> draw;
        };
    }

    /**
     * Only seamers swing the ball: a new one, or for the quickest an old one that reverses and so goes the other way.
     * Right-armers swing it towards their left, away from a right-hander, and left-armers towards their right.
     */
    private static double expectedSwing(BowlingSituation situation, double swing) {
        BowlingAttributes bowling = situation.bowler().bowlingAttributes();
        if (bowling.style().isSpin()) {
            return 0;
        }
        int age = situation.ballAge();
        PlayingLight light = situation.weather().light();
        // A pink ball's lacquer lasts, so it hardly ever roughens enough on one side to go the other way
        boolean reverses = !light.pinkBall()
                && (bowling.style() == BowlingStyle.FAST || bowling.style() == BowlingStyle.FAST_MEDIUM)
                && age > AttributeBasedBallCalculator.REVERSE_SWING_FROM;
        // Conventional swing fades more slowly than the calculator's help from the new ball, as an old ball still
        // moves a little
        double fromBall = reverses ? 0.5
                : Math.max(0, 1 - (double) age / (2 * AttributeBasedBallCalculator.NEW_BALL_OVERS));
        Weather weather = situation.weather();
        double fromSky = switch (weather.sky()) {
            case CLEAR -> 0.5;
            case CLOUDY -> 1;
            case OVERCAST -> 1.5;
        };
        int direction = (bowling.arm() == BowlingArm.RIGHT ? -1 : 1) * (reverses ? -1 : 1);
        // A ball wet from the dew is hard to keep shiny on one side
        double fromLight = light.underLights() ? LIGHTS_SWING : 1;
        return direction * SWING_CM * swing * fromBall * fromSky * (weather.dew() ? 0.5 : 1) * fromLight;
    }

    /**
     * @return {@link #twoSidedQuantile} of the probability, which is the last one found if it's asked for again
     */
    private double quantile(double probability) {
        Quantile last = lastQuantile;
        if (last.probability() != probability) {
            last = new Quantile(probability, twoSidedQuantile(probability));
            lastQuantile = last;
        }
        return last.deviations();
    }

    /**
     * @return how many standard deviations either side of its mean a normal draw falls within with this probability,
     * found by bisection as the JDK has no inverse of the normal distribution
     */
    static double twoSidedQuantile(double probability) {
        double low = 0;
        double high = 6;
        for (int i = 0; i < 40; i++) {
            double middle = (low + high) / 2;
            if (erf(middle / Math.sqrt(2)) < probability) {
                low = middle;
            } else {
                high = middle;
            }
        }
        return (low + high) / 2;
    }

    /** Abramowitz and Stegun's approximation 7.1.26, good to about 1e-7, for {@code x} of 0 or more. */
    private static double erf(double x) {
        double t = 1 / (1 + 0.3275911 * x);
        double sum = t * (0.254829592 + t * (-0.284496736 + t * (1.421413741 + t * (-1.453152027
                + t * 1.061405429))));
        return 1 - sum * Math.exp(-x * x);
    }
}
