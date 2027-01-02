package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.squad.Candidate;
import org.merrihurst.subtletungsten.model.players.BattingPreference;
import org.merrihurst.subtletungsten.model.players.BattingRole;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleFunction;

/**
 * Arranges an XI's batting order so that its batters bat where they prefer to ({@link BattingPreference}), as far as
 * their batting allows. The seven best batters always fill the first seven places, and the rest follow as they bat, so
 * no tail-ender goes up the order, nor a leading batter down among the tail, to please anybody. Of the ways to share
 * the seven out between the opening pair, the top order and the middle order, it finds the best: there are at most 210,
 * so it tries them all. It draws nothing.
 */
final class PreferredOrder {

    /** How many of the best batters are shared out: the places down to the last that any batter prefers. */
    private static final int BATTERS = 7;

    /**
     * How many rating points better than another a batter may be and still go in behind them, in a lower role. Beyond
     * it neither's preference counts. By the balls each place faces, a wider gap would cost a side more in the shorter
     * formats than its batters' fit gains.
     */
    static final double MOST_GAP = 12;

    /**
     * What a point of batting is worth in each role beside an opener's, so that sending a better batter in lower down
     * costs something. By the balls each role faces it would fall faster, to about 0.7 in the middle order of a
     * four-day match; the selectors give way to a batter's wishes a little more readily than that.
     */
    private static final double[] WORTH = {1, 0.95, 0.85};

    /** The least an order must be better by to be chosen over one nearer to best batter first, beyond rounding. */
    private static final double MIN_GAIN = 1e-9;

    private final double[] batting;
    /** What each batter is worth in each role: their batting there, and how well it suits them. */
    private final double[][] value;
    private final int[] room = new int[WORTH.length];
    private final int[] roles;
    private int[] bestRoles;
    private double best = Double.NEGATIVE_INFINITY;

    private PreferredOrder(List<Candidate> order, ToDoubleFunction<Candidate> rating) {
        int count = Math.min(BATTERS, order.size());
        batting = new double[count];
        value = new double[count][WORTH.length];
        roles = new int[count];
        for (int i = 0; i < count; i++) {
            BattingPreference preference = Cricketer.player(order.get(i).player()).preference();
            batting[i] = rating.applyAsDouble(order.get(i));
            for (int place = 1; place <= BATTERS; place++) {
                int role = BattingRole.at(place).ordinal();
                value[i][role] = WORTH[role] * batting[i] + preference.ratingPoints(place);
            }
            // A side too short to fill every place has fewer in its lowest roles
            room[BattingRole.at(i + 1).ordinal()]++;
        }
    }

    /**
     * @param order  the XI, best batter first
     * @param rating how well each bats, as the order was sorted by
     * @return the XI in batting order, those who share a role in the order they were given. A side nobody of which
     * minds where they bat keeps the order it was given
     */
    static List<Candidate> of(List<Candidate> order, ToDoubleFunction<Candidate> rating) {
        PreferredOrder search = new PreferredOrder(order, rating);
        search.place(0, 0);
        List<Candidate> placed = new ArrayList<>(order.size());
        for (int role = 0; role < WORTH.length; role++) {
            for (int i = 0; i < search.bestRoles.length; i++) {
                if (search.bestRoles[i] == role) {
                    placed.add(order.get(i));
                }
            }
        }
        placed.addAll(order.subList(search.bestRoles.length, order.size()));
        return placed;
    }

    /**
     * Tries the batter in every role with room, and those after them in what's left. The order as given is tried
     * first, so it stands unless another is better.
     *
     * @param total what those already placed are worth where they are
     */
    private void place(int batter, double total) {
        if (batter == roles.length) {
            if (total > best + MIN_GAIN) {
                best = total;
                bestRoles = roles.clone();
            }
            return;
        }
        for (int role = 0; role < room.length; role++) {
            if (room[role] > 0 && !aheadOfFarBetter(batter, role)) {
                roles[batter] = role;
                room[role]--;
                place(batter + 1, total + value[batter][role]);
                room[role]++;
            }
        }
    }

    private boolean aheadOfFarBetter(int batter, int role) {
        for (int better = 0; better < batter; better++) {
            if (roles[better] > role && batting[better] - batting[batter] > MOST_GAP) {
                return true;
            }
        }
        return false;
    }
}
