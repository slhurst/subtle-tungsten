package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.versus.Sides;
import org.merrihurst.subtletungsten.league.competition.LeagueTable;
import org.merrihurst.subtletungsten.league.competition.Rivalries;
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
 * How a season of two-sided cricket heats a career's {@link Rivalries} or lets them cool: a race between two clubs for
 * a title, promotion or survival, close finishes between them and meetings in the cup's later rounds warm a rivalry,
 * the warmth fades over a few seasons unless it's kept up, and neighbours who end up far apart in the pyramid drift
 * apart too, though never by more than half of what geography gave them.
 */
public final class RivalryHeat {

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
     * What a season did to the rivalries.
     *
     * @param before    the rivalries the season began with
     * @param geography the static data's rivalries
     * @param tables    the season's final tables
     * @param fixtures  its fixtures, league and cup
     * @param results   their results
     * @param next      each club's division next season, which says how far apart neighbours now are. Only the
     *                  pyramid's clubs are in it, so the cup's amateurs make no lasting rivals
     * @return the rivalries for the next season
     */
    public static Rivalries afterSeason(Rivalries before, List<Rivalry> geography, Collection<LeagueTable> tables,
                                        List<Fixture> fixtures, Collection<FixtureResult> results,
                                        Map<Integer, Division> next) {
        Map<Pair, Double> changes = new HashMap<>();
        before.heat().forEach(h -> changes.put(new Pair(h.clubId(), h.otherClubId()), h.amount() * KEPT));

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
        List<Rivalries.Heat> kept = new ArrayList<>();
        changes.entrySet().stream().sorted(Map.Entry.comparingByKey(Pair.ORDER)).forEach(entry -> {
            Pair pair = entry.getKey();
            if (!next.containsKey(pair.low()) || !next.containsKey(pair.high())) {
                return;
            }
            int geographic = base.getOrDefault(pair, 0);
            // Heat beyond the fiercest would only take seasons longer to cool without showing
            double amount = Math.clamp(entry.getValue(), -geographic * FLOOR, Rivalries.FIERCEST - geographic);
            if (Math.abs(amount) >= FORGOTTEN) {
                kept.add(new Rivalries.Heat(pair.low(), pair.high(), amount));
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

    private record Pair(int low, int high) {
        static final Comparator<Pair> ORDER = Comparator.comparingInt(Pair::low).thenComparingInt(Pair::high);

        static Pair of(int one, int other) {
            return new Pair(Math.min(one, other), Math.max(one, other));
        }
    }

    private RivalryHeat() {
    }
}
