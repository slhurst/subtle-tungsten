package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.model.league.Club;

import java.util.List;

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
}
