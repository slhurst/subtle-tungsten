package org.merrihurst.subtletungsten.league.competition;

import java.util.Comparator;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * One way of separating entrants level on points, each tried in turn among those the last left level. Cricket goes by
 * wins, then four-day wins, then head to head, then net run rate; a race series would count back through places.
 */
@FunctionalInterface
public interface TieBreak {

    /**
     * @param level the entrants still level, in no particular order
     * @return the order to put them in, the better first; those it can't separate compare as equal
     */
    Comparator<Integer> among(List<Integer> level);

    /**
     * A tie-break that goes by a figure of each entrant's alone, the more the better.
     */
    static TieBreak byMost(ToIntFunction<Integer> figure) {
        return _ -> Comparator.comparingInt(figure).reversed();
    }
}
