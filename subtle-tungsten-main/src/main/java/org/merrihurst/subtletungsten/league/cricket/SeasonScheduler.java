package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.Rivalry;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;

import java.util.*;
import java.util.function.ToIntFunction;
import java.util.random.RandomGenerator;

/**
 * Draws up a season's league fixtures: in each division every pair of clubs meets once in each format, unless the
 * League has cut a format's rounds.
 * <p>
 * Between a pair, the home side alternates between formats (the four-day and T20 matches are at one ground, the 50-over
 * match at the other) and from one season to the next. Each club's home matches are balanced too, which comes first when
 * the two can't both be had, as can happen after promotion and relegation change a division.
 */
public class SeasonScheduler {
    /** The most clubs a division can hold, since the calendar has eleven weeks for each format. */
    private static final int MAX_CLUBS = 12;
    private static final int BYE = -1;

    private record Pair(int first, int second) {
        static Pair of(int a, int b) {
            return new Pair(Math.min(a, b), Math.max(a, b));
        }
    }

    private record Draft(int week, CompetitionFormat format, Division division, int home, int away) {
    }

    /**
     * @param divisions      the clubs in each division
     * @param rivalries      the derbies to put on holiday weekends where the calendar allows
     * @param previousSeason last season's fixtures, or an empty list in a career's first season
     * @param firstFixtureId the id of the first fixture; the rest count up from it
     * @return the league fixtures in the order of their weeks
     */
    public List<Fixture> schedule(int season, Map<Division, List<Integer>> divisions, List<Rivalry> rivalries,
                                  List<Fixture> previousSeason, long firstFixtureId, RandomGenerator random) {
        return schedule(season, divisions, rivalries, previousSeason, firstFixtureId, random, _ -> Integer.MAX_VALUE);
    }

    /**
     * As {@link #schedule(int, Map, List, List, long, RandomGenerator)}, playing no more than so many rounds of each
     * format, as the League may rule ({@code docs/rule-changes.md}). The rounds are drawn up and given their weeks as
     * they would be in full, and those past the limit left out, so a limit no smaller than a division's rounds changes
     * nothing, and each format's derbies keep their holiday weekends.
     *
     * @param rounds the most rounds of each format a division plays
     */
    public List<Fixture> schedule(int season, Map<Division, List<Integer>> divisions, List<Rivalry> rivalries,
                                  List<Fixture> previousSeason, long firstFixtureId, RandomGenerator random,
                                  ToIntFunction<CompetitionFormat> rounds) {
        // The four-day match's home side last season, which the other formats' follow from.
        Map<Pair, Integer> lastHome = new HashMap<>();
        for (Fixture fixture : previousSeason) {
            if (!fixture.isCup() && CricketFormats.FOUR_DAY.equals(fixture.format())) {
                lastHome.put(Pair.of(Sides.home(fixture), Sides.away(fixture)), Sides.home(fixture));
            }
        }

        List<Draft> drafts = new ArrayList<>();
        // The divisions given, in their order: the men's or the women's, as a category's season is scheduled on its
        // own. A division with nobody in it draws nothing, so it makes no difference whether it's given
        for (Division division : CountyPyramid.PYRAMID.divisions()) {
            if (!divisions.containsKey(division)) {
                continue;
            }
            List<Integer> clubs = divisions.get(division).stream().sorted().toList();
            if (clubs.size() > MAX_CLUBS) {
                throw new IllegalArgumentException(division.inSentence() + " has too many clubs: " + clubs.size());
            }
            Map<Pair, Integer> homes = balancedHomes(clubs, lastHome, random);
            for (CompetitionFormat format : CricketFormats.ALL) {
                drafts.addAll(rounds(division, format, clubs, homes, rivalries, random, rounds.applyAsInt(format)));
            }
        }

        drafts.sort(Comparator.comparingInt(Draft::week).thenComparing(Draft::format).thenComparing(Draft::division));
        List<Fixture> fixtures = new ArrayList<>(drafts.size());
        for (Draft draft : drafts) {
            fixtures.add(new Fixture(firstFixtureId + fixtures.size(), season, draft.week(), draft.format(),
                    draft.division(), 0, draft.home(), draft.away(), false));
        }
        return List.copyOf(fixtures);
    }

    private static List<Draft> rounds(Division division, CompetitionFormat format, List<Integer> clubs,
                                      Map<Pair, Integer> homes, List<Rivalry> rivalries, RandomGenerator random,
                                      int most) {
        List<List<Pair>> rounds = circle(shuffled(clubs, random));
        Collections.shuffle(rounds, random);
        List<Integer> weeks = CricketCalendar.leagueWeeks(format, division.professional());
        List<Integer> holidays = weeks.stream().filter(CricketCalendar.holidayWeeks()::contains).toList();

        // The sort is stable, so rounds with equal derbies stay in their shuffled order.
        rounds.sort(Comparator.comparingInt((List<Pair> round) -> derbies(round, rivalries)).reversed());
        int onHolidays = Math.min(holidays.size(), rounds.size());
        List<List<Pair>> rest = new ArrayList<>(rounds.subList(onHolidays, rounds.size()));
        Collections.shuffle(rest, random);
        List<Integer> otherWeeks = weeks.stream().filter(week -> !holidays.contains(week)).toList();

        List<Draft> drafts = new ArrayList<>();
        for (int i = 0; i < Math.min(rounds.size(), most); i++) {
            boolean holiday = i < onHolidays;
            List<Pair> round = holiday ? rounds.get(i) : rest.get(i - onHolidays);
            int week = holiday ? holidays.get(i) : otherWeeks.get(i - onHolidays);
            for (Pair pair : round) {
                int home = homes.get(pair);
                int away = home == pair.first() ? pair.second() : pair.first();
                boolean reversed = CricketFormats.ONE_DAY.equals(format);
                drafts.add(new Draft(week, format, division, reversed ? away : home, reversed ? home : away));
            }
        }
        return drafts;
    }

    private static int derbies(List<Pair> round, List<Rivalry> rivalries) {
        return round.stream()
                .mapToInt(pair -> rivalries.stream()
                        .filter(rivalry -> rivalry.between(pair.first(), pair.second()))
                        .mapToInt(Rivalry::strength)
                        .sum())
                .sum();
    }

    /**
     * The circle method: one club stays put while the rest rotate round it. With an odd number of clubs, whoever meets
     * the empty place has the round off.
     */
    private static List<List<Pair>> circle(List<Integer> clubs) {
        List<Integer> places = new ArrayList<>(clubs);
        if (places.size() % 2 != 0) {
            places.add(BYE);
        }
        List<List<Pair>> rounds = new ArrayList<>();
        for (int round = 0; round < places.size() - 1; round++) {
            List<Pair> pairs = new ArrayList<>();
            for (int i = 0; i < places.size() / 2; i++) {
                int first = places.get(i);
                int second = places.get(places.size() - 1 - i);
                if (first != BYE && second != BYE) {
                    pairs.add(Pair.of(first, second));
                }
            }
            rounds.add(pairs);
            places.add(1, places.removeLast());
        }
        return rounds;
    }

    private static List<Integer> shuffled(List<Integer> clubs, RandomGenerator random) {
        List<Integer> copy = new ArrayList<>(clubs);
        Collections.shuffle(copy, random);
        return copy;
    }

    /**
     * Chooses each pair's four-day home side. Pairs who met last season swap; the others are tossed for. Then, while one
     * club has two more home matches than another, a chain of pairs from the one to the other is turned round, which
     * evens those two up and leaves the clubs in between as they were. The chain breaks as few of last season's
     * alternations as it can.
     */
    private static Map<Pair, Integer> balancedHomes(List<Integer> clubs, Map<Pair, Integer> lastHome,
                                                    RandomGenerator random) {
        Map<Pair, Integer> homes = new HashMap<>();
        Set<Pair> alternating = new HashSet<>();
        Map<Integer, Integer> count = new HashMap<>();
        clubs.forEach(club -> count.put(club, 0));
        for (int i = 0; i < clubs.size(); i++) {
            for (int j = i + 1; j < clubs.size(); j++) {
                Pair pair = new Pair(clubs.get(i), clubs.get(j));
                Integer last = lastHome.get(pair);
                int home;
                if (last == null) {
                    home = random.nextBoolean() ? pair.first() : pair.second();
                } else {
                    home = last == pair.first() ? pair.second() : pair.first();
                    alternating.add(pair);
                }
                homes.put(pair, home);
                count.merge(home, 1, Integer::sum);
            }
        }

        while (!clubs.isEmpty()) {
            int most = Collections.max(count.values());
            if (most - Collections.min(count.values()) <= 1) {
                break;
            }
            int from = clubs.stream().filter(club -> count.get(club) == most).findFirst().orElseThrow();
            turnRound(from, most - 2, clubs, homes, alternating, count);
        }
        return homes;
    }

    /**
     * Finds the cheapest chain from a club to one with no more than {@code atMost} home matches, each club in it at home
     * to the next, and turns it round. There is always one: if every club reachable from {@code from} had more, they
     * would have more home matches between them than there are matches to be had.
     */
    private static void turnRound(int from, int atMost, List<Integer> clubs, Map<Pair, Integer> homes,
                                  Set<Pair> alternating, Map<Integer, Integer> count) {
        Map<Integer, Integer> cost = new HashMap<>(Map.of(from, 0));
        Map<Integer, Integer> previous = new HashMap<>();
        Deque<Integer> queue = new ArrayDeque<>(List.of(from));
        Set<Integer> done = new HashSet<>();
        while (!queue.isEmpty()) {
            int club = queue.removeFirst();
            if (!done.add(club)) {
                continue;
            }
            if (count.get(club) <= atMost) {
                for (int end = club; end != from; end = previous.get(end)) {
                    homes.put(Pair.of(previous.get(end), end), end);
                }
                count.merge(from, -1, Integer::sum);
                count.merge(club, 1, Integer::sum);
                return;
            }
            for (int other : clubs) {
                if (other == club) {
                    continue;
                }
                Pair pair = Pair.of(club, other);
                if (homes.get(pair) != club) {
                    continue;
                }
                int step = alternating.contains(pair) ? 1 : 0;
                int total = cost.get(club) + step;
                if (total < cost.getOrDefault(other, Integer.MAX_VALUE)) {
                    cost.put(other, total);
                    previous.put(other, club);
                    if (step == 0) {
                        queue.addFirst(other);
                    } else {
                        queue.addLast(other);
                    }
                }
            }
        }
        throw new IllegalStateException("No club to turn " + from + "'s home matches towards");
    }
}
