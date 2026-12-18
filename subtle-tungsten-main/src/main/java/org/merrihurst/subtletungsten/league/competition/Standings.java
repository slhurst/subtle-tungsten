package org.merrihurst.subtletungsten.league.competition;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;

import org.merrihurst.subtletungsten.model.league.Classification;
import org.merrihurst.subtletungsten.model.league.Fixture;

/**
 * Entrants ordered by the points a {@link PointsRule} gives them from the events they were in, less any deducted, and
 * then by each {@link TieBreak} in turn, with lots drawn to settle what none of them can. It knows nothing of a sport:
 * cricket's {@link LeagueTable} is one, and a race series would keep two from the same results, one of drivers and one
 * of constructors.
 *
 * @param order  the entrants from the top down
 * @param points each entrant's points, after any deduction
 */
public record Standings(List<Integer> order, Map<Integer, Integer> points) {

    public Standings {
        order = List.copyOf(order);
        points = Map.copyOf(points);
    }

    /**
     * An event as a standing counts it: what it was and how its entrants finished.
     */
    public record Counted(Fixture event, Classification finish) {
    }

    /**
     * @param entrants   those the standings are of, who needn't be an event's own entrants (see {@link PointsRule})
     * @param events     the events that count, each in which the entrants took part
     * @param deductions points taken off entrants, by entrant
     * @param tieBreaks  tried in turn on those level on points
     * @param lots       decides what nothing else can. The entrants are shuffled before anything else is worked out,
     *                   so give it the same seed each time a season's standings are worked out, so that the order
     *                   doesn't change from one look to the next
     */
    public static Standings of(Collection<Integer> entrants, List<Counted> events, PointsRule rule,
                               Map<Integer, Integer> deductions, List<TieBreak> tieBreaks, RandomGenerator lots) {
        if (Set.copyOf(entrants).size() != entrants.size()) {
            throw new IllegalArgumentException("An entrant is listed twice: " + entrants);
        }
        List<Integer> drawn = new ArrayList<>(entrants.stream().sorted().toList());
        Collections.shuffle(drawn, lots);
        Map<Integer, Integer> lotOf = new HashMap<>();
        drawn.forEach(entrant -> lotOf.put(entrant, lotOf.size()));

        Map<Integer, Integer> points = pointsAmong(entrants, events, rule);
        deductions.forEach((entrant, deducted) -> points.computeIfPresent(entrant, (_, p) -> p - deducted));

        List<List<Integer>> groups = List.of(List.copyOf(entrants));
        groups = split(groups, _ -> Comparator.comparing(points::get, Comparator.reverseOrder()));
        for (TieBreak tieBreak : tieBreaks) {
            groups = split(groups, tieBreak);
        }
        List<Integer> order = new ArrayList<>();
        for (List<Integer> level : groups) {
            level.stream().sorted(Comparator.comparingInt(lotOf::get)).forEach(order::add);
        }
        return new Standings(order, points);
    }

    /**
     * @return the points each of the entrants takes from the events
     */
    public static Map<Integer, Integer> pointsAmong(Collection<Integer> entrants, List<Counted> events,
                                                    PointsRule rule) {
        Map<Integer, Integer> points = new LinkedHashMap<>();
        entrants.forEach(entrant -> points.put(entrant, 0));
        for (Counted counted : events) {
            points.replaceAll((entrant, p) -> p + rule.points(counted.event(), counted.finish(), entrant));
        }
        return points;
    }

    /**
     * @return a tie-break that goes by the points the level entrants took off each other alone, as a head to head.
     *         It counts only the events that no one else was in, so it's a rule for sports of two sides: in a race
     *         with a full field, no two drivers ever meet alone
     */
    public static TieBreak headToHead(List<Counted> events, PointsRule rule) {
        return level -> {
            List<Counted> between = events.stream()
                    .filter(counted -> level.containsAll(counted.finish().entrants()))
                    .toList();
            Map<Integer, Integer> points = pointsAmong(level, between, rule);
            return Comparator.comparing(points::get, Comparator.reverseOrder());
        };
    }

    /** Sorts each group, then splits it into the runs that the tie-break can't separate. */
    private static List<List<Integer>> split(List<List<Integer>> groups, TieBreak tieBreak) {
        List<List<Integer>> split = new ArrayList<>();
        for (List<Integer> group : groups) {
            if (group.size() == 1) {
                split.add(group);
                continue;
            }
            Comparator<Integer> order = tieBreak.among(group);
            List<Integer> run = null;
            for (int entrant : group.stream().sorted(order).toList()) {
                if (run == null || order.compare(run.getFirst(), entrant) != 0) {
                    run = new ArrayList<>();
                    split.add(run);
                }
                run.add(entrant);
            }
        }
        return split;
    }

    public int pointsOf(int entrant) {
        Integer of = points.get(entrant);
        if (of == null) {
            throw new IllegalArgumentException(entrant + " isn't in the standings");
        }
        return of;
    }
}
