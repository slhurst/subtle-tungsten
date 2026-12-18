package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.squad.CareerLine;
import org.merrihurst.subtletungsten.league.squad.CareerRecord;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.Category;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/**
 * The players' figures for the season being played, added up from their career records: those of a squad or a
 * competition, and who leads it in each discipline.
 */
public final class SeasonStats {

    /**
     * The most that's asked of a player before an average or a rate of theirs is ranked.
     */
    private static final int MOST_QUALIFICATION = 5;

    public static final int BALLS_FACED_PER_STEP = 20;
    public static final int BALLS_BOWLED_PER_STEP = 30;
    public static final int WICKETS_PER_STEP = 2;

    private SeasonStats() {
    }

    /**
     * One player's figures.
     *
     * @param clubId the club they played most of these matches for
     */
    public record Player(int playerId, int clubId, CareerLine line) {
    }

    /**
     * A table of leaders, in the order the page shows them.
     */
    public enum Board {
        RUNS("Most runs", best(CareerLine::runs), l -> l.runs() > 0),
        BATTING_AVERAGE("Batting average", best(CareerLine::battingAverage), l -> l.battingAverage() != null,
                (l, q) -> l.innings() >= q),
        STRIKE_RATE("Strike rate", best(CareerLine::strikeRate), l -> l.strikeRate() != null,
                (l, q) -> l.ballsFaced() >= q * BALLS_FACED_PER_STEP),
        HIGH_SCORE("Highest score", best(CareerLine::highScore), l -> l.highScore() > 0),
        WICKETS("Most wickets", best(CareerLine::wickets).thenComparingInt(p -> p.line().runsConceded()),
                l -> l.wickets() > 0),
        BOWLING_AVERAGE("Bowling average", least(CareerLine::bowlingAverage), l -> l.bowlingAverage() != null,
                (l, q) -> l.wickets() >= q * WICKETS_PER_STEP),
        ECONOMY("Economy", least(CareerLine::economy), l -> l.economy() != null,
                (l, q) -> l.ballsBowled() >= q * BALLS_BOWLED_PER_STEP),
        BEST_FIGURES("Best figures", best(CareerLine::bestWickets)
                .thenComparingInt(p -> p.line().bestRuns() == null ? Integer.MAX_VALUE : p.line().bestRuns()),
                l -> l.bestWickets() > 0),
        DISMISSALS("Catches and stumpings", best(l -> l.catches() + l.stumpings()),
                l -> l.catches() + l.stumpings() > 0);

        private final String label;
        private final Comparator<Player> order;
        private final Predicate<CareerLine> ranked;
        private final BiPredicate<CareerLine, Integer> qualified;

        Board(String label, Comparator<Player> order, Predicate<CareerLine> ranked) {
            this(label, order, ranked, (_, _) -> true);
        }

        Board(String label, Comparator<Player> order, Predicate<CareerLine> ranked,
              BiPredicate<CareerLine, Integer> qualified) {
            this.label = label;
            this.order = order;
            this.ranked = ranked;
            this.qualified = qualified;
        }

        public String label() {
            return label;
        }

        /**
         * @param qualification from {@link SeasonStats#qualification}
         * @return the first {@code size} of the players who have something to rank and have done enough for it to mean
         * something, best first
         */
        public List<Player> leaders(List<Player> players, int qualification, int size) {
            return players.stream()
                    .filter(p -> ranked.test(p.line()) && qualified.test(p.line(), qualification))
                    .sorted(order.thenComparingInt(Player::playerId)).limit(size).toList();
        }
    }

    /**
     * Only for figures that everyone being compared has.
     */
    private static Comparator<Player> least(Function<CareerLine, Number> figure) {
        ToDoubleFunction<Player> value = p -> figure.apply(p.line()).doubleValue();
        return Comparator.comparingDouble(value);
    }

    private static Comparator<Player> best(Function<CareerLine, Number> figure) {
        return least(figure).reversed();
    }

    /**
     * How much has to have been done for an average or rate to be ranked, which grows with the matches played so that
     * the boards aren't empty in the first weeks nor led by a single good day later.
     *
     * @return half the matches of whoever has played the most, from 1 to {@link #MOST_QUALIFICATION}
     */
    public static int qualification(List<Player> players) {
        int most = players.stream().mapToInt(p -> p.line().matches()).max().orElse(0);
        return Math.clamp((most + 1) / 2, 1, MOST_QUALIFICATION);
    }

    /**
     * @return the figures of everyone who has played in an entry wanted this season, in player id order, added up over
     * those entries alone
     */
    public static List<Player> of(Career career, Predicate<CareerRecord.Entry> wanted) {
        return of(career, Category.MEN, wanted);
    }

    /**
     * As {@link #of(Career, Predicate)}, in the category's game alone, as players' records are kept together.
     */
    public static List<Player> of(Career career, Category category, Predicate<CareerRecord.Entry> wanted) {
        Predicate<CareerRecord.Entry> theirs = e -> ClubIds.categoryOf(e.clubId()) == category;
        return played(career, theirs.and(wanted));
    }

    private static List<Player> played(Career career, Predicate<CareerRecord.Entry> wanted) {
        List<Player> players = new ArrayList<>();
        career.squads().records().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(record -> {
            Map<Integer, Integer> clubs = new LinkedHashMap<>();
            CareerLine line = CareerLine.NONE;
            for (CareerRecord.Entry entry : record.getValue().of(career.season())) {
                if (wanted.test(entry)) {
                    clubs.merge(entry.clubId(), entry.line().matches(), Integer::sum);
                    line = line.plus(entry.line());
                }
            }
            if (!clubs.isEmpty()) {
                int club = clubs.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey();
                players.add(new Player(record.getKey(), club, line));
            }
        });
        return players;
    }
}
