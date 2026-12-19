package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.cricket.Matchmaking;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.finance.ComputerClubPolicy;
import org.merrihurst.subtletungsten.league.finance.Stadium;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The work the clubs start on their grounds.
 */
final class PreSeasonBuilding implements PreSeasonStep {

    private final Matchmaking.ClubChoicesFor choices;

    PreSeasonBuilding(Matchmaking.ClubChoicesFor choices) {
        this.choices = choices;
    }

    /**
     * Starts the building each club decides on, if any, paying for it from cash or a bank loan. A club with money to
     * spare may start more than one work, each paid in cash.
     */
    @Override
    public Career apply(Career career, List<NewsItem> news) {
        Career current = career;
        for (int clubId : career.competition().divisions().keySet().stream().sorted().toList()) {
            for (int started = 0; started < Rollover.MOST_WORKS_STARTED; started++) {
                var plan = choices.of(clubId).building(current, clubId);
                if (plan.isEmpty()) {
                    break;
                }
                Money money = current.money();
                var built = ComputerClubPolicy.build(plan.get(), money.stadiums().get(clubId),
                        money.finances().get(clubId), current.competition().divisions().get(clubId), current.season(),
                        current.week());
                Map<Integer, Stadium> stadiums = new HashMap<>(money.stadiums());
                stadiums.put(clubId, built.stadium());
                Map<Integer, ClubFinances> finances = new HashMap<>(money.finances());
                finances.put(clubId, built.finances());
                current = current.withMoney(money.withStadiums(stadiums).withFinances(finances));
            }
        }
        return current;
    }
}
