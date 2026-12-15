package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.RetiredHurt;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;

/**
 * Decides whether a ball hurts the batter badly enough to retire, and how badly. Quick bowlers hurt batters far more
 * often than slow ones, and a batter who plays the short ball well is hit less.
 * <p>
 * It draws from a generator of its own rather than the ball calculator's, as {@link Fielding} does, so a knock never
 * changes which numbers decide the balls. With no chance of a knock, as in every match outside a career, it draws
 * nothing at all.
 */
public final class Knocks {

    /**
     * The speed at which a ball is as likely to hurt as {@code MatchFitness.knockRisk} says. Faster balls hurt more
     * often, by the {@value #SPEED_POWER}th power of their speed.
     */
    public static final double REFERENCE_MPH = 80;

    /**
     * How steeply the chance of a knock rises with the bowler's speed: a 90mph bowler hurts batters about 60% more
     * often than an 80mph one, and a 50mph spinner about a sixth as often.
     */
    static final double SPEED_POWER = 4;

    /**
     * The chance per ball, at the reference speed, of a knock in a career's matches: a batter retires hurt about once in
     * eight four-day matches, as one does in first-class cricket, and seldom in a T20.
     */
    public static final double CAREER_RISK = 0.00009;

    /**
     * Of the batters who retire hurt, the share who can't come back in the innings, and then the share of those who
     * are concussed. The rest have a knock and come back once they've recovered.
     */
    static final double SERIOUS = 0.45;
    static final double CONCUSSED = 0.4;

    private final Supplier<RandomGenerator> random;

    private Knocks(Supplier<RandomGenerator> random) {
        this.random = random;
    }

    /**
     * For the app, which isn't seeded: each thread draws from its own {@link ThreadLocalRandom}.
     */
    public static Knocks unseeded() {
        return new Knocks(ThreadLocalRandom::current);
    }

    /**
     * For a seeded simulation. The generator isn't thread-safe, so it must only be used for one innings at a time.
     */
    public static Knocks seeded(RandomGenerator random) {
        Objects.requireNonNull(random, "random");
        return new Knocks(() -> random);
    }

    /**
     * @param ball    the ball as bowled, hurting nobody yet
     * @param risk    the match's chance of a knock at the reference speed (see {@code MatchFitness.knockRisk})
     * @param bowler  who bowled it, whose speed makes a knock likelier
     * @param wins    whether the ball wins the match, after which nobody need retire
     * @return the ball, with the batter retiring hurt if it hurt them. A wicket, an appeal or a wide never does, and
     * nothing is drawn for one, nor at all when there's no risk
     */
    BallResult strike(BallResult ball, double risk, Player bowler, boolean wins) {
        if (risk <= 0 || ball.wicket() || ball.appeal() != null || !ball.faced() || wins) {
            return ball;
        }
        RandomGenerator generator = random.get();
        if (generator.nextDouble() >= chance(risk, bowler, ball.batter())) {
            return ball;
        }
        double how = generator.nextDouble();
        RetiredHurt.Injury injury = how >= SERIOUS ? RetiredHurt.Injury.KNOCK
                : how < SERIOUS * CONCUSSED ? RetiredHurt.Injury.CONCUSSION : RetiredHurt.Injury.SERIOUS;
        return ball.withRetired(new RetiredHurt(injury));
    }

    /**
     * @return the chance that a ball from this bowler hurts this batter: higher the faster the bowler, and from half
     * as likely again for a batter who can't play the short ball to half as likely for one who plays it perfectly
     */
    static double chance(double risk, Player bowler, Player batter) {
        double speed = Math.pow(bowler.bowlingAttributes().speedInMph() / REFERENCE_MPH, SPEED_POWER);
        double exposed = 1.5 - batter.battingAttributes().shortBallAbility() / 100.0;
        return risk * speed * exposed;
    }
}
