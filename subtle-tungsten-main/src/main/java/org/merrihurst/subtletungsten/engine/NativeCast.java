package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.engine.ball.NativeRow;
import org.merrihurst.subtletungsten.model.Dismissals;
import org.merrihurst.subtletungsten.model.HeadToHead;
import org.merrihurst.subtletungsten.model.MatchFitness;
import org.merrihurst.subtletungsten.model.players.BattingPreference;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * How the players of a match cross to the Rust port, for {@code cast} in {@code ffi/fixtures.rs} to read: each in turn,
 * and then who of them has got whom out. What the port calls a player is their place among them.
 */
public final class NativeCast {

    /** At least how many numbers a player is without their name, and a bowler's record against a batter. */
    private static final int PLAYER_FIELDS = 48;
    private static final int HISTORY_FIELDS = 4;
    private static final int NONE = -1;

    private NativeCast() {
    }

    /**
     * @return at least as many numbers as the players and their history take, counting a name's as its UTF-16 units,
     * which is how it's written
     */
    public static int mostFields(List<Player> cast, HeadToHead history) {
        long names = cast.stream().mapToLong(player -> player.name().length()).sum();
        long records = history.byBatter().values().stream().mapToLong(Map::size).sum();
        return Math.toIntExact((long) PLAYER_FIELDS * cast.size() + names + HISTORY_FIELDS * records + 1);
    }

    /**
     * @param overRisk how likely an over is to hurt them, or 0 where nobody is hurt bowling
     */
    public static void write(NativeRow row, Player player, double overRisk, MatchFitness fitness) {
        String name = player.name();
        row.put(player.battingAttributes());
        row.put(player.bowlingAttributes());
        row.put(player.bowlingAttributes().variation());
        FieldingAttributes fielding = player.fielding();
        row.put(fielding.fielding());
        row.put(fielding.keeping());
        row.put(fielding.speed());
        row.put(fielding.closeCatching());
        row.put(fielding.throwing());
        row.put(player.form());
        row.put(player.wicketkeeper());
        BattingPreference preference = player.preference();
        row.put(preference.none() ? NONE : switch (preference.role()) {
            case OPENER -> 0;
            case TOP_ORDER -> 1;
            case MIDDLE_ORDER -> 2;
            case LOWER_ORDER -> 3;
        });
        row.put(preference.strength());
        row.put(player.captaincy().management());
        row.put(player.captaincy().tactics());
        row.put(fitness.carried().getOrDefault(name, 0.0));
        row.put(overRisk);
        row.put(fitness.nerves().getOrDefault(name, 0.0));
        row.put(fitness.confidence().getOrDefault(name, 0.0));
        row.put(name.length());
        name.chars().forEach(row::put);
    }

    /**
     * Who of those here has got whom of them out, in the order of the cast, as a map's own order differs from one run of
     * the app to the next. Nobody else's record is asked for.
     */
    public static void write(NativeRow row, List<Player> cast, HeadToHead history) {
        List<Runnable> known = new ArrayList<>();
        for (int i = 0; i < cast.size(); i++) {
            Map<String, Dismissals> bowlers = history.byBatter().getOrDefault(cast.get(i).name(), Map.of());
            for (int j = 0; j < cast.size() && !bowlers.isEmpty(); j++) {
                Dismissals dismissals = bowlers.get(cast.get(j).name());
                if (dismissals != null) {
                    int batter = i;
                    int bowler = j;
                    known.add(() -> {
                        row.put(batter);
                        row.put(bowler);
                        row.put(dismissals.times());
                        row.put(dismissals.atStumps());
                    });
                }
            }
        }
        row.put(known.size());
        known.forEach(Runnable::run);
    }
}
