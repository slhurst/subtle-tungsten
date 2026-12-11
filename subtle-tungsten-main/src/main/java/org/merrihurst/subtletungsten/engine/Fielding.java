package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.engine.ball.FieldEffect;
import org.merrihurst.subtletungsten.engine.ball.ShotZones;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MissedChance;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.Depth;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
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

    /**
     * Who takes a catch when the side has a keeper: they stand behind the edge, so take about a quarter of them.
     */
    private static final int KEEPER_CATCHES_ONE_IN = 4;

    /**
     * With a field set, how often a catch the keeper doesn't take is the bowler's own.
     */
    private static final int CAUGHT_AND_BOWLED_ONE_IN = 20;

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
        return field(ball, bowlingTeam, bowler, FieldEffect.STANDARD, null, null);
    }

    /**
     * As {@link #field(BallResult, Team, Player)}, to the field the ball was bowled to.
     *
     * @param trajectory the ball's path, or {@code null} if it wasn't modelled
     * @param towards    the zone the shot was aimed at, or {@code null} if it wasn't modelled
     */
    BallResult field(BallResult ball, Team bowlingTeam, Player bowler, FieldEffect effect, Trajectory trajectory,
                     Zone towards) {
        if (bowlingTeam == null || !ball.wicket() || ball.wicketType() == null || !ball.wicketType().fielderRequired) {
            return ball;
        }
        RandomGenerator random = this.random.get();
        WicketType type = ball.wicketType();
        Player keeper = bowlingTeam.wicketkeeper();
        boolean keeperTakes = keeper != null
                && (type == WicketType.STUMPED || (type == WicketType.CAUGHT && random.nextInt(KEEPER_CATCHES_ONE_IN) == 0));
        Player fielder;
        int rating;
        if (keeperTakes) {
            fielder = keeper;
            // Behind the stumps, with gloves on, it's keeping that counts, even for a catch
            rating = keeper.fielding().keeping();
        } else if (effect instanceof FieldEffect.Placed(Field field)) {
            fielder = inTheField(random, ball, FieldPlacement.of(field, bowlingTeam, bowler), bowlingTeam, bowler,
                    trajectory, towards);
            rating = fielder.fielding().fielding();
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
        if (averageMiss > 0 && random.nextDouble() < missChance(averageMiss, rating)) {
            return BallResult.missedChance(ball.batter(), new MissedChance(type, fielder));
        }
        return ball.withFielder(fielder);
    }

    /**
     * @return who takes the catch or makes the run out, with a field set. The keeper's catches are decided already
     */
    private static Player inTheField(RandomGenerator random, BallResult ball, FieldPlacement placement,
                                     Team bowlingTeam, Player bowler, Trajectory trajectory, Zone towards) {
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
        if (random.nextInt(CAUGHT_AND_BOWLED_ONE_IN) == 0) {
            return bowler;
        }
        int[] shots = ShotZones.shots(trajectory, ball.batter().battingAttributes().hand(),
                bowler.bowlingAttributes().speedInMph());
        List<Position> positions = List.copyOf(placement.players().keySet());
        double[] weights = positions.stream()
                .mapToDouble(at -> shots[at.zone().ordinal()] * catchingWeight(at.depth()))
                .toArray();
        // With nobody but close catchers where it was aimed, it's caught as if it hadn't been aimed
        if (towards != null && positions.stream().anyMatch(at -> at.depth() != Depth.CLOSE && at.zone() == towards)) {
            weights = aimed(positions, shots, towards);
        }
        double draw = random.nextDouble() * Arrays.stream(weights).sum();
        int i = 0;
        while (i < weights.length - 1 && draw >= weights[i]) {
            draw -= weights[i];
            i++;
        }
        return placement.players().get(positions.get(i));
    }

    /**
     * The catching weights when the shot was aimed at a zone. The close catchers keep theirs, as edges go where they
     * go. The zone's other fielders are each weighted by every shot rather than by their zone's share, so that over
     * the zones a shot is aimed at, each takes about the share of the catches they did without a direction. That's
     * per fielder, so a zone with two of them takes twice the catches from the close catchers that a zone with one
     * does, as two fielders there would.
     */
    private static double[] aimed(List<Position> positions, int[] shots, Zone towards) {
        double total = Arrays.stream(shots).sum();
        return positions.stream()
                .mapToDouble(at -> at.depth() == Depth.CLOSE ? shots[at.zone().ordinal()] * catchingWeight(at.depth())
                        : at.zone() == towards ? total : 0)
                .toArray();
    }

    /**
     * How many more catches come to a fielder this close than to one in the same direction further out: edges and
     * bat-pad chances go to the close catchers.
     */
    private static int catchingWeight(Depth depth) {
        return depth == Depth.CLOSE ? 4 : 1;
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
