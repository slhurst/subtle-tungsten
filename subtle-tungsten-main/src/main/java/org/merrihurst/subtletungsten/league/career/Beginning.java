package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.finance.Popularity;
import org.merrihurst.subtletungsten.league.history.History;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Ground;

import java.util.List;
import java.util.Optional;
import java.util.Map;

/**
 * How the league stands when a career starts, which a pre-history works out and a simple start just reads from the
 * static data.
 *
 * @param firstSeason     the season the career begins in
 * @param divisions       each club's division
 * @param openingBalances by club, its bank balance. A club without one gets a share of its wage bill
 * @param popularity      by club. A club without one is ordinary
 * @param grounds       by club, its ground as the career starts with it. A club without one has the static data's
 * @param honours         the past seasons' honours, oldest first
 */
public record Beginning(int firstSeason, Map<Integer, Division> divisions, Map<Integer, Long> openingBalances,
                        Map<Integer, Popularity> popularity, Map<Integer, Ground> grounds, List<Honour> honours,
                        Optional<History> history) {

    public Beginning {
        divisions = Map.copyOf(divisions);
        openingBalances = Map.copyOf(openingBalances);
        popularity = Map.copyOf(popularity);
        grounds = Map.copyOf(grounds);
        honours = List.copyOf(honours);
        history = history == null ? Optional.empty() : history;
    }
}
