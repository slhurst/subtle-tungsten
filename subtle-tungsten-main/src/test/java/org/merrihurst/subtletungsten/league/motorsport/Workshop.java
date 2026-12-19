package org.merrihurst.subtletungsten.league.motorsport;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Purpose;
import org.merrihurst.subtletungsten.league.career.Streams;
import org.merrihurst.subtletungsten.league.career.WeeklyStep;
import org.merrihurst.subtletungsten.league.finance.Cash;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;

/**
 * The car's development as one of the sport's weekly steps: each team in the series spends its budget on its car, which
 * the garage turns into a better car, and the bill goes on the team's ledger on the sport's own line. A team with no
 * budget set spends {@link #STANDARD_BUDGET}, so every car is developed.
 */
final class Workshop implements WeeklyStep {

    static final long STANDARD_BUDGET = 20_000;

    @Override
    public Career apply(Career career, Week week) {
        Garage garage = career.extension(Garage.SLOT);
        for (int team : career.competition().divisions().keySet().stream().sorted().toList()) {
            if (!garage.budgets().containsKey(team)) {
                garage = garage.withBudget(team, STANDARD_BUDGET);
            }
        }
        Garage.Week developed = garage.develop(Streams.of(career.seed(), Purpose.DEVELOPMENT, week.season(),
                week.week(), 1));
        Map<Integer, ClubFinances> finances = new HashMap<>(career.money().finances());
        for (Map.Entry<Integer, List<Cash>> bill : developed.costs().entrySet()) {
            finances.computeIfPresent(bill.getKey(), (_, f) -> f.withLedger(f.ledger().post(week.season(),
                    week.week(), bill.getValue())));
        }
        return career.withExtension(Garage.SLOT, developed.garage())
                .withMoney(career.money().withFinances(finances));
    }
}
