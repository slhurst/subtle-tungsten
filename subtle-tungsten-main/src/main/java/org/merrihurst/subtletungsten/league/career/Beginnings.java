package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.model.league.Club;
import org.merrihurst.subtletungsten.model.league.Division;

import java.util.List;
import java.util.Map;

/**
 * Where a new career's world begins. This is the seam the pre-history plugs into: it replaces the one bean that
 * implements this with one that plays out the League's history, and nothing else changes.
 */
public interface Beginnings {

    /**
     * @param clubs the pyramid's clubs, which a beginning mustn't add to or take from, as their ids are stable
     * @param seed  the career's, for a beginning that draws (see {@link Purpose#WORLD})
     */
    Beginning begin(List<Club> clubs, long seed);

    /**
     * Plays out the women's pyramid's history, which places its sides, so it's no cheaper than {@link #begin}.
     *
     * @param seed        the career's, as for {@link #begin}
     * @param firstSeason the career's first season, the one after the women's pyramid's history ends
     * @return where the women's pyramid's history leaves its sides
     */
    Women women(long seed, int firstSeason);

    /**
     * Where the women's pyramid's history leaves it.
     *
     * @param startingDivisions where each of the pyramid's sides starts the career, by side id
     * @param honours           the seasons before the career's, as the pyramid's honours board shows them
     */
    record Women(Map<Integer, Division> startingDivisions, List<Honour> honours) {
        public Women {
            startingDivisions = Map.copyOf(startingDivisions);
            honours = List.copyOf(honours);
        }
    }
}
