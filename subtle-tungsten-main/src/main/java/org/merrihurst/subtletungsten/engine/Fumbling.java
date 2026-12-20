package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Fumble;
import org.merrihurst.subtletungsten.model.field.Depth;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.SplittableRandom;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;

/**
 * Decides whether a fielder fumbles a ball that was played into the field: a misfield that lets the batters take one
 * more than they would have, or a shy at the stumps that misses and gives away overthrows. Worse fielders misfield more
 * often, worse arms throw more overthrows, and tired fielders do both more (see {@link InTheField#errors}).
 * <p>
 * The ball calculators' odds were fitted to real scoring, misfields and all, so these runs come on top of theirs. They
 * add under a run to a T20 innings and two or three to a 50-over or Test one, which is within what the calibration
 * allows.
 * <p>
 * It draws from a generator of its own rather than the ball calculator's or {@link Fielding}'s, as {@link Knocks}
 * does, so a fumble never changes which numbers decide the balls or who takes the catches. When fielders aren't to
 * fumble, as in the simulator's neutral mode, it draws nothing at all.
 */
public final class Fumbling {

    /**
     * The chance that an average fielder misfields a ball that comes to them along the ground, giving away a run: about
     * two in a Test innings and one in a 50-over one.
     */
    static final double MISFIELD = 0.01;

    /**
     * The chance, for a fielder with an average arm, that a ball the batters run on ends in overthrows: a shy at the
     * stumps that misses with nobody backing up. About one in two innings of any length.
     */
    static final double OVERTHROW = 0.004;

    /**
     * Of the overthrows off a single, the share that run away to the rope for four more rather than one. Off a two
     * there's no time for that, so a ball never comes to six by overthrows and a six is always a six.
     */
    static final double TO_THE_ROPE = 0.3;

    /** Mixed into a match's seed to give its fumbles a stream of their own (see {@link #forMatch}). */
    private static final long SALT = 0x46554D424C4553L;

    /** Where the draws come from, or {@code null} for fielders who {@linkplain #never() never fumble}. */
    private final Supplier<RandomGenerator> random;

    private Fumbling(Supplier<RandomGenerator> random) {
        this.random = random;
    }

    /**
     * Fielders who never fumble, and so draw nothing, whatever the over's conditions say: for a caller who hasn't
     * chosen how fielders fumble, such as a test that counts every run.
     */
    public static Fumbling never() {
        return new Fumbling(null);
    }

    /**
     * For the app, which isn't seeded: each thread draws from its own {@link ThreadLocalRandom}.
     */
    public static Fumbling unseeded() {
        return new Fumbling(ThreadLocalRandom::current);
    }

    /**
     * For a seeded simulation. The generator isn't thread-safe, so it must only be used for one innings at a time.
     */
    public static Fumbling seeded(RandomGenerator random) {
        Objects.requireNonNull(random, "random");
        return new Fumbling(() -> random);
    }

    /**
     * For a seeded match: a generator worked out from the match's seed alone, rather than split off its form's, so that
     * the simulator and a career's fixture, which split different generators off theirs, fumble alike in the same
     * match. It's salted, so it draws apart from every generator split off the form's.
     */
    public static Fumbling forMatch(long seed) {
        return seeded(new SplittableRandom(seed ^ SALT));
    }

    /**
     * @param ball        the ball once fielded, and placed if it was
     * @param bowlingTeam who fields it; if {@code null}, the ball is left as it is
     * @param placement   who stands where, or {@code null} if where shots go isn't modelled
     * @param errors      how many times as often as fresh fielders these ones fumble (see {@link InTheField#errors})
     * @return the ball, with the runs a fumble gave away. Only a ball played into the field off the bat for no more
     * than two can be fumbled, and nothing is drawn for any other
     */
    BallResult fumble(BallResult ball, Team bowlingTeam, Player bowler, FieldPlacement placement, double errors) {
        Shot shot = ball.shot();
        if (random == null || bowlingTeam == null || ball.wicket() || ball.appeal() != null || ball.missed() != null
                || ball.extra() != null || ball.runs() > 2 || (shot != null && shot.nowhere())) {
            return ball;
        }
        // Without a shot to say so, a ball not run on may have been left alone, so nobody could have fumbled it
        if (shot == null && ball.runs() == 0) {
            return ball;
        }
        RandomGenerator generator = random.get();
        Player fielder = shot != null && shot.fielder() != null && placement != null
                ? placement.players().get(shot.fielder()) : outfielder(generator, bowlingTeam, bowler, placement);
        if (fielder == null) {
            return ball;
        }
        // Only a ball that went along the ground to a fielder is misfielded, and only one off which they'd have run
        // no more than a single, as a ball they run two off has beaten the field already
        boolean groundFielded = shot == null || (shot.fielder() != null && !shot.aerial());
        double misfield = ball.runs() <= 1 && groundFielded
                ? Fielding.missChance(MISFIELD, fielder.fielding().fielding()) * errors : 0;
        double overthrow = ball.runs() >= 1
                ? Fielding.missChance(OVERTHROW, fielder.fielding().throwing()) * errors : 0;
        double draw = generator.nextDouble();
        if (draw < misfield) {
            return ball.withFumble(new Fumble(Fumble.Kind.MISFIELD, fielder, 1));
        }
        if (draw < misfield + overthrow) {
            boolean rope = ball.runs() == 1 && generator.nextDouble() < TO_THE_ROPE;
            return ball.withFumble(new Fumble(Fumble.Kind.OVERTHROW, fielder, rope ? 4 : 1));
        }
        return ball;
    }

    /**
     * @return a fielder who could have chased the ball: anyone but the keeper and the bowler, and with a field set,
     * anyone not standing close to the bat. {@code null} if there's nobody
     * <p>
     * It's asked on every ball of a simulated match, so it counts by hand, where streams over the side and the field
     * made it one of the larger costs of a simulated ball. The candidates are in the order of the side either way.
     */
    private static Player outfielder(RandomGenerator random, Team bowlingTeam, Player bowler,
                                     FieldPlacement placement) {
        Player keeper = bowlingTeam.wicketkeeper();
        List<Player> side = bowlingTeam.players();
        // The placement is read once, where going through its map again for each of the side was most of the cost
        // of this
        Placed placed = placement == null ? null : Placed.of(placement);
        Player[] candidates = new Player[side.size()];
        int count = 0;
        for (int i = 0; i < side.size(); i++) {
            Player player = side.get(i);
            if (!player.equals(keeper) && !player.equals(bowler)
                    && (placed == null || placed.isOutfield(player))) {
                candidates[count++] = player;
            }
        }
        return count == 0 ? null : candidates[random.nextInt(count)];
    }

    /**
     * @return whether the player stands in the field away from the bat, as {@link FieldPlacement#positionOf} would
     * find them, at the first of the field's positions they're at
     */
    static boolean isOutfield(FieldPlacement placement, Player player) {
        return Placed.of(placement).isOutfield(player);
    }

    /**
     * A placement read into arrays, in the order of its positions.
     *
     * @param players who stands at each position
     * @param close   whether each position is close to the bat
     */
    private record Placed(Player[] players, boolean[] close) {
        static Placed of(FieldPlacement placement) {
            Map<Position, Player> at = placement.players();
            Player[] players = new Player[at.size()];
            boolean[] close = new boolean[at.size()];
            int i = 0;
            for (Map.Entry<Position, Player> entry : at.entrySet()) {
                players[i] = entry.getValue();
                close[i++] = entry.getKey().depth() == Depth.CLOSE;
            }
            return new Placed(players, close);
        }

        boolean isOutfield(Player player) {
            for (int i = 0; i < players.length; i++) {
                if (players[i].equals(player)) {
                    return !close[i];
                }
            }
            return false;
        }
    }
}
