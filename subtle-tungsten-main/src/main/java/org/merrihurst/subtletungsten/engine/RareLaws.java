package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.RareCall;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.Objects;
import java.util.SplittableRandom;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;

/**
 * Decides whether the umpires call something rare on a ball: a run short, or five penalty runs. The rates are meant to
 * be true to life, so most matches see none of it, and it's worth nothing to anybody's average.
 * {@code docs/rare-laws.md} has the design.
 * <p>
 * It draws from a generator of its own, as {@link Fumbling} does, so a call never changes which numbers decide the
 * balls. When nothing rare is to be called, as in the batch simulator, it draws nothing at all.
 */
public final class RareLaws {

    /**
     * The chance that a run is short when the batters run two or three, which comes to about one four-day match in
     * eight, and one one-day match in seventeen.
     */
    static final double SHORT_RUN = 0.0015;

    /** The chance that the batters are judged to have run short on purpose, which happens once in many seasons. */
    static final double DELIBERATE_SHORT_RUN = 0.00002;

    /**
     * The chance that a spinner's ball which beats the bat hits a helmet behind the keeper. Spin is when a helmet lies
     * there, for the short leg to put on, and it comes to about one four-day match in sixty.
     */
    static final double HELMET = 0.0001;

    /** The chance on any dot ball that a fielder already warned for running on the pitch does it again. */
    static final double FIELDER_ON_PITCH = 0.000003;

    /** The chance on any dot ball that a batter already warned for running on the pitch does it again. */
    static final double BATTER_ON_PITCH = 0.00001;

    /** Mixed into a match's seed to give its rare calls a stream of their own (see {@link #forMatch}). */
    private static final long SALT = 0x524152454C415753L;

    /** Where the draws come from, or {@code null} if {@linkplain #never() nothing rare is called}. */
    private final Supplier<RandomGenerator> random;
    /** How many times as often as in life each thing is called, which only a test makes anything but 1. */
    private final double often;

    private RareLaws(Supplier<RandomGenerator> random, double often) {
        this.random = random;
        this.often = often;
    }

    /**
     * Umpires with nothing rare to call, who draw nothing, for a caller who hasn't chosen otherwise, such as a test
     * that counts every run.
     */
    public static RareLaws never() {
        return new RareLaws(null, 0);
    }

    /**
     * For the app, which isn't seeded: each thread draws from its own {@link ThreadLocalRandom}.
     */
    public static RareLaws unseeded() {
        return new RareLaws(ThreadLocalRandom::current, 1);
    }

    /**
     * For a seeded match: a generator worked out from the match's seed alone, salted as {@link Fumbling#forMatch} is,
     * so that nothing else drawn for the match moves.
     */
    public static RareLaws forMatch(long seed) {
        return seeded(new SplittableRandom(seed ^ SALT), 1);
    }

    /**
     * @param often how many times as often as in life each thing is called, for a test to see them all
     */
    static RareLaws seeded(RandomGenerator random, double often) {
        Objects.requireNonNull(random, "random");
        return new RareLaws(() -> random, often);
    }

    /**
     * @param ball             the ball once fielded, placed and perhaps fumbled
     * @param fieldersYetToBat whether the fielding side has yet to bat in the match. Penalty runs given to it then open
     *                         its innings; later they'd go back onto an innings already finished, and could move a
     *                         target already set, so none are given
     * @return the ball as anything rare called on it leaves it
     */
    BallResult call(BallResult ball, Player bowler, boolean fieldersYetToBat) {
        if (random == null || ball.wicket() || ball.appeal() != null || ball.missed() != null || ball.extra() != null
                || ball.fumble() != null) {
            return ball;
        }
        int runs = ball.runs();
        boolean dot = runs == 0;
        // Only a two or a three has a turn in it to fall short at, and neither is ever a boundary
        if (!dot && runs != 2 && runs != 3) {
            return ball;
        }
        double draw = random.get().nextDouble();
        double deliberate = fieldersYetToBat ? often * (dot ? BATTER_ON_PITCH : DELIBERATE_SHORT_RUN) : 0;
        if (draw < deliberate) {
            return ball.withRareCall(dot ? RareCall.BATTER_ON_PITCH : RareCall.DELIBERATE_SHORT_RUN);
        }
        draw -= deliberate;
        if (!dot) {
            return draw < often * SHORT_RUN ? ball.withRareCall(RareCall.SHORT_RUN) : ball;
        }
        if (draw < often * FIELDER_ON_PITCH) {
            return ball.withRareCall(RareCall.FIELDER_ON_PITCH);
        }
        draw -= often * FIELDER_ON_PITCH;
        boolean pastTheBat = ball.shot() != null && ball.shot().nowhere();
        return pastTheBat && bowler.bowlingAttributes().style().isSpin() && draw < often * HELMET
                ? ball.withRareCall(RareCall.HELMET_STRUCK) : ball;
    }
}
