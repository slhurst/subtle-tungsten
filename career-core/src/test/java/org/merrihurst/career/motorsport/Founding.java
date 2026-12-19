package org.merrihurst.career.motorsport;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.merrihurst.career.Beginning;
import org.merrihurst.career.Beginnings;
import org.merrihurst.career.model.Club;
import org.merrihurst.career.model.Division;

/**
 * How a motorsport career begins: every team in the series the paddock puts it in, each with its series' money, and no
 * seasons played before, so no honours and no women's ladder.
 */
final class Founding implements Beginnings {

    static final int FIRST_SEASON = 2030;
    /**
     * What each series' teams have in the bank, from the top: a team takes no gate and earns little from its races,
     * so it's its owner's money that pays for its handful of drivers, and the board's wage budget spends a share of it
     * each season ({@code WageBudgetTest}). The top series' teams are the richest, as their drivers are the dearest.
     */
    static final long[] OPENING_BALANCES = {15_000_000, 5_000_000, 2_500_000};

    @Override
    public Beginning begin(List<Club> clubs, long seed) {
        Map<Integer, Long> balances = new HashMap<>();
        Map<Integer, Division> series = Paddock.INSTANCE.startingDivisions();
        clubs.forEach(c -> balances.put(c.id(), OPENING_BALANCES[series.get(c.id()).tier() - 1]));
        return new Beginning(FIRST_SEASON, series, balances, Map.of(), Map.of(),
                List.of(), Optional.empty());
    }

    @Override
    public Women women(long seed, int firstSeason) {
        return new Women(Map.of(), List.of());
    }
}
