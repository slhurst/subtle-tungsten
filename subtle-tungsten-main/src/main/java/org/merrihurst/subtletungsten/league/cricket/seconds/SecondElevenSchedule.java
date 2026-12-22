package org.merrihurst.subtletungsten.league.cricket.seconds;

import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The second elevens' fixtures: a one-day match against every other club of the first team's division, once a
 * fortnight. It draws nothing, so a season's fixtures can be worked out again from its divisions whenever they're
 * wanted, as the pre-season's pages do before they're kept.
 */
final class SecondElevenSchedule {

    /**
     * The weeks the rounds are played in, one a fortnight from the second week, enough for a division of twelve.
     */
    static final int[] WEEKS = {2, 4, 6, 8, 10, 12, 14, 16, 18, 20, 22};

    /**
     * The weeks a bigger division's further rounds are played in, the other fortnight, so that a division grown past
     * twelve still plays every round rather than stopping a career's season.
     */
    static final int[] MORE_WEEKS = {3, 5, 7, 9, 11, 13, 15, 17, 19, 21, 23};

    /**
     * The first second-eleven fixture's id, above every first-team fixture's and below every women's
     * ({@code Women.FIRST_FIXTURE_ID}), so that none shares an id, which seeds a fixture, with any other.
     */
    static final long FIRST_ID = 400_000_000L;

    /** Room for every fixture of a season, which at twelve clubs in each of six divisions is 396. */
    private static final int PER_SEASON = 10_000;

    private SecondElevenSchedule() {
    }

    /**
     * @param divisions each club's first-team division
     * @return the season's fixtures, by week and then id. Only the men's clubs of the pyramid have second elevens
     */
    static List<Fixture> of(int season, Map<Integer, Division> divisions) {
        Map<Division, List<Integer>> members = new TreeMap<>(Comparator.comparingInt(Division::tier)
                .thenComparing(Division::name));
        divisions.forEach((club, division) -> {
            if (division.category() == Category.MEN) {
                members.computeIfAbsent(division, _ -> new ArrayList<>()).add(club);
            }
        });
        List<Fixture> fixtures = new ArrayList<>();
        long id = FIRST_ID + (long) season * PER_SEASON;
        for (Map.Entry<Division, List<Integer>> division : members.entrySet()) {
            List<Integer> clubs = new ArrayList<>(division.getValue());
            clubs.sort(Comparator.naturalOrder());
            List<List<int[]>> rounds = circle(clubs);
            if (rounds.size() > WEEKS.length + MORE_WEEKS.length) {
                throw new IllegalArgumentException(division.getKey().label() + " has " + clubs.size()
                        + " clubs, more than a season's weeks can give a round each");
            }
            for (int round = 0; round < rounds.size(); round++) {
                for (int[] pair : rounds.get(round)) {
                    // Home and away swap from one season to the next, so neither club always travels
                    boolean swap = (season + round) % 2 != 0;
                    fixtures.add(new Fixture(id++, season, weekOf(round), CricketFormats.ONE_DAY,
                            division.getKey(), 0, swap ? pair[1] : pair[0], swap ? pair[0] : pair[1], false));
                }
            }
        }
        if (fixtures.size() > PER_SEASON) {
            throw new IllegalArgumentException(fixtures.size() + " 2nd XI fixtures won't fit a season's ids");
        }
        fixtures.sort(Comparator.comparingInt(Fixture::week).thenComparingLong(Fixture::id));
        return List.copyOf(fixtures);
    }

    private static int weekOf(int round) {
        return round < WEEKS.length ? WEEKS[round] : MORE_WEEKS[round - WEEKS.length];
    }

    /**
     * The circle method: one club stays put and the rest turn round it, so that each meets every other once. An odd
     * number of clubs gives each a week off in turn.
     */
    private static List<List<int[]>> circle(List<Integer> clubs) {
        List<Integer> ring = new ArrayList<>(clubs);
        if (ring.size() % 2 == 1) {
            ring.add(null);
        }
        int n = ring.size();
        List<List<int[]>> rounds = new ArrayList<>();
        for (int round = 0; round < n - 1; round++) {
            List<int[]> pairs = new ArrayList<>();
            for (int i = 0; i < n / 2; i++) {
                Integer a = ring.get(i);
                Integer b = ring.get(n - 1 - i);
                if (a != null && b != null) {
                    pairs.add(new int[]{a, b});
                }
            }
            rounds.add(pairs);
            ring.add(1, ring.removeLast());
        }
        return rounds;
    }
}
