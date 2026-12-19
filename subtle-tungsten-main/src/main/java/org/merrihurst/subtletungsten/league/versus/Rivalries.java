package org.merrihurst.subtletungsten.league.versus;

import org.merrihurst.subtletungsten.league.competition.LeagueTable;
import org.merrihurst.subtletungsten.league.competition.Standing;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.InningsScore;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.Rivalry;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A career's rivalries, as its seasons have made them. Every career starts from geography, the static data's
 * rivalries, and each season's competition adds heat to a pair of clubs or lets it cool: a race for a title, promotion
 * or survival, close finishes between them and meetings in the cup's later rounds warm it, and the warmth fades over a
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

    /** The share of a pair's heat that lasts into the next season, so a rivalry built in one race fades in a few. */
    static final double KEPT = 0.75;

    /**
     * What a season's race between two clubs adds: finishing within two places of each other at the top of a division,
     * fighting for the title or promotion, or at its bottom, fighting to stay up. Kept up every season, it settles at
     * six points of heat, a strong rivalry by itself.
     */
    static final double RACE = 1.5;

    /** What a league meeting adds that was won narrowly or tied (see {@link #close}). */
    static final double CLOSE_FINISH = 0.5;

    /** What a cup tie adds, and a semi-final or final more. */
    static final double CUP_TIE = 0.4;
    static final double LATE_CUP_TIE = 1.0;

    /**
     * What a season costs a geographic rivalry whose clubs are two or more tiers apart next season, down to
     * {@link #FLOOR} of what geography gave it: they stop meeting, but neighbours don't forget.
     */
    static final double DRIFT = 0.5;
    static final double FLOOR = 0.5;

    /** Heat smaller than this is forgotten, so the list doesn't keep every pair that ever met. */
    static final double FORGOTTEN = 0.05;

    /** Wickets in hand, or runs in a limited-overs match, within which a win was close. */
    static final int CLOSE_WICKETS = 2;
    static final int CLOSE_RUNS = 15;
    /** Runs within which a four-day win was close, for its longer scores. */
    static final int CLOSE_FOUR_DAY_RUNS = 30;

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

    /**
     * What a season did to the rivalries.
     *
     * @param geography the static data's rivalries
     * @param tables    the season's final tables
     * @param fixtures  its fixtures, league and cup
     * @param results   their results
     * @param next      each club's division next season, which says how far apart neighbours now are. Only the
     *                  pyramid's clubs are in it, so the cup's amateurs make no lasting rivals
     * @return the rivalries for the next season
     */
    public Rivalries afterSeason(List<Rivalry> geography, Collection<LeagueTable> tables, List<Fixture> fixtures,
                                 Collection<FixtureResult> results, Map<Integer, Division> next) {
        Map<Pair, Double> changes = new HashMap<>();
        heat.forEach(h -> changes.put(new Pair(h.clubId(), h.otherClubId()), h.amount() * KEPT));

        for (LeagueTable table : tables) {
            List<Standing> standings = table.standings();
            int size = standings.size();
            for (int i = 0; i < size; i++) {
                for (int j = i + 1; j < size && j <= i + 2; j++) {
                    int high = standings.get(i).position();
                    int low = standings.get(j).position();
                    boolean top = low <= 3;
                    boolean bottom = high > size - 3;
                    if (top || bottom) {
                        changes.merge(Pair.of(standings.get(i).clubId(), standings.get(j).clubId()), RACE,
                                Double::sum);
                    }
                }
            }
        }

        Map<Long, FixtureResult> played = new HashMap<>();
        results.forEach(r -> played.put(r.fixtureId(), r));
        for (Fixture fixture : fixtures) {
            FixtureResult result = played.get(fixture.id());
            if (result == null || Sides.home(fixture) == Sides.away(fixture)) {
                continue;
            }
            Pair pair = Pair.of(Sides.home(fixture), Sides.away(fixture));
            if (fixture.isCup()) {
                boolean late = fixture.cupRound() >= CupRound.SEMI_FINAL.number();
                changes.merge(pair, late ? LATE_CUP_TIE : CUP_TIE, Double::sum);
            } else if (close(fixture, result)) {
                changes.merge(pair, CLOSE_FINISH, Double::sum);
            }
        }

        for (Rivalry rivalry : geography) {
            Division one = next.get(rivalry.clubId());
            Division other = next.get(rivalry.otherClubId());
            if (one != null && other != null && Math.abs(one.tier() - other.tier()) >= 2) {
                changes.merge(Pair.of(rivalry.clubId(), rivalry.otherClubId()), -DRIFT, Double::sum);
            }
        }

        Map<Pair, Integer> base = new HashMap<>();
        geography.forEach(r -> base.put(Pair.of(r.clubId(), r.otherClubId()), r.strength()));
        List<Heat> kept = new ArrayList<>();
        changes.entrySet().stream().sorted(Map.Entry.comparingByKey(Pair.ORDER)).forEach(entry -> {
            Pair pair = entry.getKey();
            if (!next.containsKey(pair.low()) || !next.containsKey(pair.high())) {
                return;
            }
            int geographic = base.getOrDefault(pair, 0);
            // Heat beyond the fiercest would only take seasons longer to cool without showing
            double amount = Math.clamp(entry.getValue(), -geographic * FLOOR, FIERCEST - geographic);
            if (Math.abs(amount) >= FORGOTTEN) {
                kept.add(new Heat(pair.low(), pair.high(), amount));
            }
        });
        return new Rivalries(kept);
    }

    /**
     * @return whether a fixture was won narrowly or tied: by the side batting last with {@value #CLOSE_WICKETS} or
     * fewer wickets in hand, or by the other within {@value #CLOSE_RUNS} runs ({@value #CLOSE_FOUR_DAY_RUNS} in a
     * four-day match). A result kept without its innings can't say, so isn't close
     */
    static boolean close(Fixture fixture, FixtureResult result) {
        if (result.classification().tied()) {
            return true;
        }
        ScoreSummary card = ScoreSummary.of(result);
        if (!result.classification().decided() || card.innings().isEmpty()) {
            return false;
        }
        int winner = result.classification().winner().getAsInt();
        InningsScore last = card.innings().getLast();
        if (last.clubId() == winner) {
            return last.wickets() >= 10 - CLOSE_WICKETS;
        }
        int margin = Math.abs(card.home().runs() - card.away().runs());
        return margin <= (CricketFormats.FOUR_DAY.equals(fixture.format()) ? CLOSE_FOUR_DAY_RUNS : CLOSE_RUNS);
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
