package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.engine.Form;
import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.league.squad.Conditioning;
import org.merrihurst.subtletungsten.league.squad.InjuryRisk;
import org.merrihurst.subtletungsten.league.squad.PlayerCondition;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * Cricket's {@link Conditioning}: form drawn as the engine's {@link Form}, a fixture carried by {@link AfterFixture}
 * (a bowler's overs tire them, an innings or a spell moves form) and injuries by {@link Injuries}. It holds nothing, so
 * one serves every career.
 */
@Component
public final class CricketConditioning implements Conditioning {

    /** For tests and for callers outside Spring, which has its own; it holds nothing, so either serves. */
    public static final CricketConditioning INSTANCE = new CricketConditioning();

    /** The part of a match's drawn form that is luck on the day rather than carried. */
    private static final double DAY_SHARE = 1.0 / 3;

    @Override
    public PlayerCondition atStartOfSeason(RandomGenerator random) {
        return new PlayerCondition(Form.draw(random), 0, 0, 0, 0);
    }

    @Override
    public int matchForm(PlayerCondition condition, RandomGenerator random, double lift) {
        return Math.clamp(Math.round(condition.form() + Form.draw(random) * DAY_SHARE + lift),
                -PlayerCondition.FORM_LIMIT, PlayerCondition.FORM_LIMIT);
    }

    @Override
    public Map<Integer, PlayerCondition> afterFixture(Map<Integer, PlayerCondition> conditions,
                                                      Map<Integer, LeaguePlayer> players, Fixture fixture,
                                                      FixtureResult result, Map<Integer, Double> medicalShares) {
        return AfterFixture.conditions(conditions, players, fixture, result, medicalShares);
    }

    @Override
    public Map<Integer, PlayerCondition> injuries(Map<Integer, PlayerCondition> conditions,
                                                  Map<Integer, LeaguePlayer> players, FixtureResult result,
                                                  Set<Integer> injuredInMatch, Map<Integer, Long> medicalSpending,
                                                  RandomGenerator random) {
        return Injuries.ON.afterFixture(conditions, players, result, injuredInMatch, medicalSpending, random);
    }

    @Override
    public InjuryRisk risk(LeaguePlayer player, double load) {
        return Injuries.ON.risk(player, load);
    }

    /**
     * @return the tiredness a player starts a match with, for {@code Workload.of(match, atStart)}: their carried load,
     * which is in overs of a fast bowler's effort
     */
    public static Workload.Tiredness tiredness(PlayerCondition condition) {
        return new Workload.Tiredness(0, condition.load());
    }
}
