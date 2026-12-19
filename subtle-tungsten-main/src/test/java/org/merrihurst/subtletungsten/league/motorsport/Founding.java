package org.merrihurst.subtletungsten.league.motorsport;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.merrihurst.subtletungsten.league.career.Beginning;
import org.merrihurst.subtletungsten.league.career.Beginnings;
import org.merrihurst.subtletungsten.model.league.Club;

/**
 * How a motorsport career begins: every team in the series the paddock puts it in, each with the same money, and no
 * seasons played before, so no honours and no women's ladder.
 */
final class Founding implements Beginnings {

    static final int FIRST_SEASON = 2030;
    static final long OPENING_BALANCE = 2_000_000;

    @Override
    public Beginning begin(List<Club> clubs, long seed) {
        Map<Integer, Long> balances = new HashMap<>();
        clubs.forEach(c -> balances.put(c.id(), OPENING_BALANCE));
        return new Beginning(FIRST_SEASON, Paddock.INSTANCE.startingDivisions(), balances, Map.of(), Map.of(),
                List.of(), Optional.empty());
    }

    @Override
    public Women women(long seed, int firstSeason) {
        return new Women(Map.of(), List.of());
    }
}
