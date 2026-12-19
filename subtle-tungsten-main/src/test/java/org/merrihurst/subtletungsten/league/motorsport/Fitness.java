package org.merrihurst.subtletungsten.league.motorsport;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;

import org.merrihurst.subtletungsten.league.squad.Conditioning;
import org.merrihurst.subtletungsten.league.squad.InjuryRisk;
import org.merrihurst.subtletungsten.league.squad.PlayerCondition;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.league.PlayerPerformance;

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
        Map<Integer, PlayerCondition> after = new HashMap<>(conditions);
        int field = result.performances().size();
        for (PlayerPerformance p : result.performances()) {
            RaceFigures figures = (RaceFigures) p.figures();
            // A driver signed since the season began has no condition yet, and starts from fresh
            PlayerCondition before = after.getOrDefault(p.playerId(), new PlayerCondition(0, 0, 0, 0, 0));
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
        Map<Integer, PlayerCondition> after = new HashMap<>(conditions);
        for (PlayerPerformance p : result.performances()) {
            if (((RaceFigures) p.figures()).crashed() && random.nextDouble() < CRASH_INJURES) {
                after.computeIfPresent(p.playerId(), (_, c) -> c.injuredFor(1 + random.nextInt(3)));
            }
        }
        return after;
    }

    @Override
    public InjuryRisk risk(LeaguePlayer player, double load) {
        return InjuryRisk.of(Race.CRASH_CHANCE * CRASH_INJURES);
    }
}
