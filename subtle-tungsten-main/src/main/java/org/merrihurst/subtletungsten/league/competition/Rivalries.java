package org.merrihurst.subtletungsten.league.competition;

import org.merrihurst.subtletungsten.model.league.Rivalry;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A career's rivalries, as its seasons have made them. Every career starts from geography, the static data's
 * rivalries, and each season's competition adds heat to a pair of clubs or lets it cool (how is the sport's,
 * {@link CompetitionStructure#afterSeason}; cricket's is the versus layer's {@code RivalryHeat}): a race for a
 * title, promotion or survival, close finishes between them and meetings in the cup's later rounds warm it, and the warmth fades over a
 * few seasons unless it's kept up. Neighbours who end up far apart in the pyramid drift apart too, though never by more
 * than half of what geography gave them. Only the change from geography is kept, so a career saved before rivalries
 * changed reads as geography alone.
 *
 * @param heat each pair's change from its geographic strength, positive or negative; a pair not listed is as geography
 *             has it
 */
public record Rivalries(List<Heat> heat) {

    /**
     * A career's rivalries before it has played a season: geography's.
     */
    public static final Rivalries GEOGRAPHIC = new Rivalries(List.of());

    /** The fiercest a rivalry can be, as the static data counts it. */
    public static final int FIERCEST = 10;

    /**
     * One pair's change from geography.
     *
     * @param clubId      the smaller id of the two
     * @param otherClubId the larger
     */
    public record Heat(int clubId, int otherClubId, double amount) {
        public Heat {
            if (clubId >= otherClubId) {
                throw new IllegalArgumentException("A pair's smaller id comes first, and a club has no rivalry with"
                        + " itself");
            }
        }
    }

    public Rivalries {
        heat = heat == null ? List.of() : List.copyOf(heat);
    }

    /**
     * @param geography the static data's rivalries
     * @return how strong the clubs' rivalry is now, from 0 (none) to {@value #FIERCEST}, in either order
     */
    public int strength(int clubId, int otherClubId, List<Rivalry> geography) {
        if (clubId == otherClubId) {
            return 0;
        }
        int low = Math.min(clubId, otherClubId);
        int high = Math.max(clubId, otherClubId);
        double change = heat.stream().filter(h -> h.clubId() == low && h.otherClubId() == high)
                .mapToDouble(Heat::amount).findFirst().orElse(0);
        return strength(geographic(low, high, geography), change);
    }

    /**
     * @return every rivalry there is now, smaller id first in each, in order of the pairs
     */
    public List<Rivalry> all(List<Rivalry> geography) {
        Map<Pair, Double> base = new HashMap<>();
        geography.forEach(r -> base.put(Pair.of(r.clubId(), r.otherClubId()), (double) r.strength()));
        Map<Pair, Double> changes = new HashMap<>();
        heat.forEach(h -> changes.put(new Pair(h.clubId(), h.otherClubId()), h.amount()));
        List<Pair> pairs = new ArrayList<>(base.keySet());
        changes.keySet().stream().filter(p -> !base.containsKey(p)).forEach(pairs::add);
        pairs.sort(Pair.ORDER);
        List<Rivalry> all = new ArrayList<>();
        for (Pair pair : pairs) {
            int strength = strength(base.getOrDefault(pair, 0.0).intValue(), changes.getOrDefault(pair, 0.0));
            if (strength > 0) {
                all.add(new Rivalry(pair.low(), pair.high(), strength));
            }
        }
        return all;
    }

    /**
     * @return a club's rivals now, fiercest first
     */
    public List<Rivalry> of(int clubId, List<Rivalry> geography) {
        return all(geography).stream().filter(r -> r.clubId() == clubId || r.otherClubId() == clubId)
                .sorted(Comparator.comparingInt(Rivalry::strength).reversed()
                        .thenComparingInt(r -> r.clubId() == clubId ? r.otherClubId() : r.clubId()))
                .toList();
    }

    /**
     * @return a rivalry of this strength in words, for the pages: {@code null} for none
     */
    public static String describe(int strength) {
        if (strength <= 0) {
            return null;
        }
        return strength <= 3 ? "Neighbours" : strength <= 6 ? "Rivals" : strength <= 8 ? "Fierce rivals"
                : "Bitter rivals";
    }

    /**
     * @return whether a fixture between clubs whose rivalry is this strong is a derby, which the pages flag and a
     * crowd turns out for: neighbours' meetings are only a little more than ordinary. A derby always has a
     * {@link #describe description}, which the pages rely on
     */
    public static boolean derby(int strength) {
        return strength > 3;
    }

    private static int geographic(int low, int high, List<Rivalry> geography) {
        return geography.stream().filter(r -> r.between(low, high)).mapToInt(Rivalry::strength).findFirst()
                .orElse(0);
    }

    private static int strength(int geographic, double change) {
        return (int) Math.clamp(Math.round(geographic + change), 0, FIERCEST);
    }

    private record Pair(int low, int high) {
        static final Comparator<Pair> ORDER = Comparator.comparingInt(Pair::low).thenComparingInt(Pair::high);

        static Pair of(int one, int other) {
            return new Pair(Math.min(one, other), Math.max(one, other));
        }
    }
}
