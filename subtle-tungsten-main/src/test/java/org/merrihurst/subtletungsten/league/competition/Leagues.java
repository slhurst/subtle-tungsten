package org.merrihurst.subtletungsten.league.competition;

import org.merrihurst.subtletungsten.model.league.Division;

import java.util.*;
import java.util.stream.IntStream;

/**
 * A pyramid of numbered clubs: 1-12 in the County Championship, 13-24 in Division One and so on, then 11 in each
 * National League.
 */
public final class Leagues {

    private Leagues() {
    }

    public static List<Integer> ids(int from, int to) {
        return IntStream.rangeClosed(from, to).boxed().toList();
    }

    public static Map<Division, List<Integer>> pyramid() {
        Map<Division, List<Integer>> divisions = new EnumMap<>(Division.class);
        divisions.put(Division.ONE, ids(1, 12));
        divisions.put(Division.TWO, ids(13, 24));
        divisions.put(Division.THREE, ids(25, 36));
        divisions.put(Division.FOUR, ids(37, 48));
        divisions.put(Division.NATIONAL_NORTH, ids(49, 59));
        divisions.put(Division.NATIONAL_SOUTH, ids(60, 70));
        return divisions;
    }
}
