package org.merrihurst.career.motorsport;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;

import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.model.PlayerPerformance;
import org.merrihurst.career.squad.Conditioning;
import org.merrihurst.career.squad.InjuryRisk;
import org.merrihurst.career.squad.PlayerCondition;

/**
 * What racing does to a driver: a good finish lifts their form and a bad one dents it, and a crash can put them out for
 * a few weeks.
 */
final class Fitness implements Conditioning {

    static final Fitness INSTANCE = new Fitness();

    private static final double CRASH_INJURES = 0.3;

    @Override
    public PlayerCondition atStartOfSeason(RandomGenerator random) {
        return new PlayerCondition(random.nextInt(-2, 3), 0, 0, 0, 0);
    }

    @Override
    public int matchForm(PlayerCondition condition, RandomGenerator random, double lift) {
        return (int) Math.clamp(Math.round(condition.form() + lift + random.nextGaussian()), -PlayerCondition.FORM_LIMIT,
                PlayerCondition.FORM_LIMIT);
    }

    @Override
    public Map<Integer, PlayerCondition> afterFixture(Map<Integer, PlayerCondition> conditions,
                                                      Map<Integer, LeaguePlayer> players, Fixture fixture,
                                                      FixtureResult result, Map<Integer, Double> medicalShares) {
        Map<Integer, PlayerCondition> after = new HashMap<>();
        int field = result.performances().size();
        for (PlayerPerformance p : result.performances()) {
            RaceFigures figures = (RaceFigures) p.figures();
            // A driver signed since the season began has no condition yet, and starts from fresh
            PlayerCondition before = conditions.getOrDefault(p.playerId(), new PlayerCondition(0, 0, 0, 0, 0));
            double swing = figures.finished() ? (field / 2.0 - figures.place()) / field * 4 : -1;
            after.put(p.playerId(), new PlayerCondition(
                    Math.clamp(before.form() * 0.8 + swing, -PlayerCondition.FORM_LIMIT, PlayerCondition.FORM_LIMIT),
                    before.load(), before.asOfDay(), before.fitFromDay(), before.appearances() + 1,
                    before.captained()));
        }
        return after;
    }

    @Override
    public Map<Integer, PlayerCondition> injuries(Map<Integer, PlayerCondition> conditions,
                                                  Map<Integer, LeaguePlayer> players, FixtureResult result,
                                                  Set<Integer> injuredInMatch, Map<Integer, Long> medicalSpending,
                                                  RandomGenerator random) {
        Map<Integer, PlayerCondition> after = new HashMap<>();
        for (PlayerPerformance p : result.performances()) {
            PlayerCondition condition = conditions.get(p.playerId());
            if (((RaceFigures) p.figures()).crashed() && random.nextDouble() < CRASH_INJURES && condition != null) {
                after.put(p.playerId(), condition.injuredFor(1 + random.nextInt(3)));
            }
        }
        return after;
    }

    @Override
    public InjuryRisk risk(LeaguePlayer player, double load) {
        return InjuryRisk.of(Race.CRASH_CHANCE * CRASH_INJURES);
    }
}
