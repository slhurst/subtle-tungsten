package org.merrihurst.career;

import org.merrihurst.career.finance.Stadium;

import java.util.HashMap;
import java.util.Map;

/**
 * Moves every ground's building works on a week.
 */
final class WeeklyStadiums implements WeeklyStep {

    @Override
    public Career apply(Career career, Week week) {
        Map<Integer, Stadium> stadiums = new HashMap<>();
        career.money().stadiums().forEach((club, stadium) -> stadiums.put(club, stadium.weekPasses()));
        return career.withMoney(career.money().withStadiums(stadiums));
    }
}
