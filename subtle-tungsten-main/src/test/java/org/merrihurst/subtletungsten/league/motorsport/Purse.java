package org.merrihurst.subtletungsten.league.motorsport;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.IncomeSource;
import org.merrihurst.subtletungsten.league.career.NewsItem;
import org.merrihurst.subtletungsten.league.career.Takings;
import org.merrihurst.subtletungsten.league.finance.Cash;
import org.merrihurst.subtletungsten.league.finance.LedgerCategory;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.PlayerPerformance;

/**
 * What a team earns from a week's races: prize money for each point its cars score. A race has no gate of a team's,
 * since the circuit isn't theirs, and no travel worth paying for in a test kit.
 */
final class Purse implements IncomeSource {

    static final long PRIZE_PER_POINT = 5_000;

    @Override
    public Map<Integer, Takings> takings(Career career, Clubs clubs, List<Fixture> fixtures,
                                         Map<Long, FixtureResult> results, List<NewsItem> news) {
        Map<Integer, Takings> takings = new HashMap<>();
        for (Fixture race : fixtures) {
            FixtureResult result = results.get(race.id());
            if (result == null) {
                continue;
            }
            Map<Integer, Integer> points = new HashMap<>();
            for (PlayerPerformance p : result.performances()) {
                if (p.figures() instanceof RaceFigures figures) {
                    points.merge(p.clubId(), figures.points(), Integer::sum);
                }
            }
            points.forEach((team, scored) -> {
                if (scored > 0) {
                    takings.computeIfAbsent(team, _ -> new Takings()).other()
                            .add(new Cash(LedgerCategory.PRIZE, scored * PRIZE_PER_POINT, "Prize money"));
                }
            });
        }
        return takings;
    }

    @Override
    public Map<Integer, Takings> womensTakings(Career career, Map<Integer, Takings> clubs, List<Fixture> mens) {
        return Map.of();
    }
}
