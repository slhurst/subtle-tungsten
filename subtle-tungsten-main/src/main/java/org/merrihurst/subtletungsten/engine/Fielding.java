package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.engine.ball.CatchingWeights;
import org.merrihurst.subtletungsten.engine.ball.FieldEffect;
import org.merrihurst.subtletungsten.engine.ball.GroundEffect;
import org.merrihurst.subtletungsten.engine.ball.ShotZones;
import org.merrihurst.subtletungsten.engine.ball.UnorthodoxOdds;
import org.merrihurst.subtletungsten.engine.ball.WindOdds;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MissedChance;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.Wind;
import org.merrihurst.subtletungsten.model.field.Depth;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import java.util.function.ToDoubleFunction;
import java.util.function.ToIntFunction;
import java.util.random.RandomGenerator;

/**
 * Decides who fields a dismissal and whether they hold on to it. The ball calculator decides that a catch, stumping or
 * run out has come; this picks the fielder, better fielders more often, and lets a catch be dropped or a stumping
 * missed, worse fielders more often.
 * <p>
 * When a field has been set, a catch goes to a position first, by how often shots go there and how close it is, and
 * then to whoever the captain has there. When the shot was aimed at a zone (see {@link Strokeplay}), the catches and
 * run outs that aren't the close catchers' go to the fielders in that zone, if there are any. Without a field, the
 * fielder is picked by rating alone, drawing the same numbers as before fields existed.
 * <p>
 * It draws from a generator of its own rather than the ball calculator's, so whether a chance is taken doesn't change
 * which numbers decide the balls. A seeded simulation gives it its own seeded generator, so it stays reproducible.
 */
public final class Fielding {
    /**
     * The chance that an {@link FieldingAttributes#AVERAGE_RATING average} fielder drops a catch. Fielders in
     * international cricket are commonly reckoned to put down around one chance in six or seven, half-chances
     * included.
     */
    static final double CATCH_DROPPED = 0.12;

    /**
     * The chance that an average keeper misses a stumping. Stumpings are over in a flash, so they're missed a little
     * more often than catches are dropped.
     */
    static final double STUMPING_MISSED = 0.15;

    private final Supplier<RandomGenerator> random;

    private Fielding(Supplier<RandomGenerator> random) {
        this.random = random;
    }

    /**
     * For the app, which isn't seeded: each thread draws from its own {@link ThreadLocalRandom}.
     */
    public static Fielding unseeded() {
        return new Fielding(ThreadLocalRandom::current);
    }

    /**
     * For a seeded simulation. The generator isn't thread-safe, so it must only be used for one innings at a time.
     */
    public static Fielding seeded(RandomGenerator random) {
        Objects.requireNonNull(random, "random");
        return new Fielding(() -> random);
    }

    /**
     * The chance that a fielder of this rating misses a chance that an average one misses with {@code averageChance}.
     * It falls evenly to nothing for a flawless fielder, and rises at the same rate below average.
     */
    static double missChance(double averageChance, int rating) {
        return averageChance * (100.0 - Math.clamp(rating, 0, 100)) / (100 - FieldingAttributes.AVERAGE_RATING);
    }

    /**
     * How often a fielder is picked for a catch or run out, relative to their team-mates. Captains put their best
     * catchers where the ball goes most, in the slips and the ring, so it grows with the square of the rating. The one
     * keeps even a 0-rated fielder in the game.
     */
    static double weight(int fielding) {
        return 1 + (double) fielding * fielding;
    }

    /**
     * @param bowlingTeam where the fielder comes from; if {@code null}, the ball is left as it is
     * @return the ball with its fielder, or, if the chance went down, a dot ball with the batter not out, which records
     * the {@linkplain BallResult#missed() chance missed}
     */
    BallResult field(BallResult ball, Team bowlingTeam, Player bowler) {
        return field(ball, bowlingTeam, bowler, FieldEffect.STANDARD, null, null, GroundEffect.NEUTRAL);
    }

    /**
     * As {@link #field(BallResult, Team, Player)}, to the field the ball was bowled to, at the ground it was played
     * at. A short boundary leaves the fielders in the deep fewer catches, and a long one more (see
     * {@link CatchingWeights}), but only with a field set, as otherwise nobody is known to be in the deep.
     *
     * @param trajectory the ball's path, or {@code null} if it wasn't modelled
     * @param towards    the zone the shot was aimed at, or {@code null} if it wasn't modelled
     */
    BallResult field(BallResult ball, Team bowlingTeam, Player bowler, FieldEffect effect, Trajectory trajectory,
                     Zone towards, GroundEffect ground) {
        return field(ball, bowlingTeam, bowler, effect, trajectory, towards, ground, 1);
    }

    /**
     * As {@link #field(BallResult, Team, Player, FieldEffect, Trajectory, Zone, GroundEffect)}, by fielders who may
     * have tired, in a calm.
     *
     * @param errors how many times as often as fresh fielders these ones drop a catch or miss a stumping (see
     *               {@link InTheField#errors}). At 1 a chance is taken exactly as it was before fielders tired
     */
    BallResult field(BallResult ball, Team bowlingTeam, Player bowler, FieldEffect effect, Trajectory trajectory,
                     Zone towards, GroundEffect ground, double errors) {
        return field(ball, bowlingTeam, bowler, effect, trajectory, towards, ShotKind.ORTHODOX, ground, errors,
                Wind.CALM);
    }

    /**
     * As {@link #field(BallResult, Team, Player, FieldEffect, Trajectory, Zone, GroundEffect, double)}, off a shot that
     * may not be an orthodox one and in a wind, which gives the fielders in the deep more catches from shots into it and
     * fewer from those with it, and makes theirs a little harder to hold (see {@link WindOdds}). A calm changes nothing.
     *
     * @param shot the shot the batter played, as a mistimed ramp or reverse sweep doesn't go where the ball's line and
     *             length would send it
     */
    BallResult field(BallResult ball, Team bowlingTeam, Player bowler, FieldEffect effect, Trajectory trajectory,
                     Zone towards, ShotKind shot, GroundEffect ground, double errors, Wind wind) {
        if (bowlingTeam == null || !ball.wicket() || ball.wicketType() == null || !ball.wicketType().fielderRequired) {
            return ball;
        }
        RandomGenerator random = this.random.get();
        WicketType type = ball.wicketType();
        Player keeper = bowlingTeam.wicketkeeper();
        boolean keeperTakes = keeper != null
                && (type == WicketType.STUMPED || (type == WicketType.CAUGHT && random.nextInt(CatchingWeights.KEEPER_CATCHES_ONE_IN) == 0));
        Player fielder;
        int rating;
        double swirl = 1;
        if (keeperTakes) {
            fielder = keeper;
            // Behind the stumps, with gloves on, it's keeping that counts, even for a catch
            rating = keeper.fielding().keeping();
        } else if (effect instanceof FieldEffect.Placed(Field field)) {
            FieldPlacement placement = FieldPlacement.of(field, bowlingTeam, bowler);
            fielder = inTheField(random, ball, placement, bowlingTeam, bowler, trajectory, towards, shot,
                    deepCatches(ground, wind, ball));
            rating = catching(placement, fielder);
            if (placement.positionOf(fielder).map(at -> at.depth() == Depth.DEEP).orElse(false)) {
                swirl = WindOdds.dropped(wind);
            }
        } else {
            // The bowler can catch (caught and bowled) but not stump; the keeper's catches were decided above
            List<Player> candidates = bowlingTeam.players().stream()
                    .filter(p -> type != WicketType.STUMPED || !p.equals(bowler))
                    .filter(p -> type != WicketType.CAUGHT || keeper == null || !p.equals(keeper))
                    .toList();
            fielder = pick(random, candidates, p -> p.fielding().fielding());
            rating = fielder.fielding().fielding();
        }
        double averageMiss = switch (type) {
            case CAUGHT -> CATCH_DROPPED;
            case STUMPED -> STUMPING_MISSED;
            // A run out is either made or not attempted, so it's never missed
            default -> 0;
        };
        if (averageMiss > 0 && random.nextDouble() < missChance(averageMiss, rating) * errors * swirl) {
            return BallResult.missedChance(ball.batter(), new MissedChance(type, fielder));
        }
        return ball.withFielder(fielder);
    }

    /**
     * @return how safely the fielder catches where they stand: their close catching if they're in a close position,
     * and their catching anywhere else, the bowler's own included
     */
    static int catching(FieldPlacement placement, Player fielder) {
        boolean close = placement.positionOf(fielder).map(at -> at.depth() == Depth.CLOSE).orElse(false);
        return close ? fielder.fielding().closeCatching() : fielder.fielding().fielding();
    }

    /**
     * @return what the ground and the wind do to the catches each deep fielder takes, by the rope's distance and how
     * far the ball carries in their zone
     */
    private static ToDoubleFunction<Zone> deepCatches(GroundEffect ground, Wind wind, BallResult ball) {
        BattingHand hand = ball.batter().battingAttributes().hand();
        return zone -> ground.deepCatchFactor(zone, hand) * WindOdds.deepCatchFactor(wind, ground, zone, hand);
    }

    /**
     * @return who takes the catch or makes the run out, with a field set. The keeper's catches are decided already
     */
    private static Player inTheField(RandomGenerator random, BallResult ball, FieldPlacement placement,
                                     Team bowlingTeam, Player bowler, Trajectory trajectory, Zone towards,
                                     ShotKind shot, ToDoubleFunction<Zone> deepCatches) {
        if (ball.wicketType() != WicketType.CAUGHT) {
            // Whoever stands in the ring or the deep where it was hit, as close catchers are left out either way
            List<Player> there = towards == null ? List.of() : Strokeplay.in(placement, towards).stream()
                    .filter(at -> at.depth() != Depth.CLOSE).map(placement.players()::get).toList();
            if (!there.isEmpty()) {
                return pick(random, there, p -> p.fielding().speed());
            }
            // A close catcher is rarely the one to run anybody out, and the quickest get to the ball first
            return pick(random, bowlingTeam.players().stream()
                    .filter(p -> placement.positionOf(p).map(at -> at.depth() != Depth.CLOSE).orElse(true))
                    .toList(), p -> p.fielding().speed());
        }
        if (random.nextInt(CatchingWeights.CAUGHT_AND_BOWLED_ONE_IN) == 0) {
            return bowler;
        }
        int[] shots = shot != ShotKind.ORTHODOX ? UnorthodoxOdds.mishits(shot)
                : ShotZones.shots(trajectory, ball.batter().battingAttributes().hand(),
                bowler.bowlingAttributes().speedInMph());
        List<Position> positions = List.copyOf(placement.players().keySet());
        // With nobody but close catchers where it was aimed, it's caught as if it hadn't been aimed
        double[] weights = CatchingWeights.of(positions, shots, towards, deepCatches);
        double draw = random.nextDouble() * Arrays.stream(weights).sum();
        int i = 0;
        while (i < weights.length - 1 && draw >= weights[i]) {
            draw -= weights[i];
            i++;
        }
        return placement.players().get(positions.get(i));
    }

    /**
     * @param rating what makes a fielder likelier to be picked: their catching, or with a field set, their speed for a
     *               run out
     */
    private static Player pick(RandomGenerator random, List<Player> candidates, ToIntFunction<Player> rating) {
        double total = candidates.stream().mapToDouble(p -> weight(rating.applyAsInt(p))).sum();
        double draw = random.nextDouble() * total;
        for (Player candidate : candidates) {
            draw -= weight(rating.applyAsInt(candidate));
            if (draw < 0) {
                return candidate;
            }
        }
        // Only reached if rounding leaves a sliver at the end
        return candidates.getLast();
    }
}
