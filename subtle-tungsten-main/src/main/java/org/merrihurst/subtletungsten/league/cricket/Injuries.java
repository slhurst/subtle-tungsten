package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.model.PlayerPerformance;
import org.merrihurst.career.squad.ById;
import org.merrihurst.career.squad.InjuryRisk;
import org.merrihurst.career.squad.Medical;
import org.merrihurst.career.squad.PlayerCondition;
import org.merrihurst.subtletungsten.engine.Knocks;
import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * Who gets hurt. Injuries draw from the generator they're given, which should be theirs alone, and draw nothing from it
 * when they're {@link #OFF}.
 */
public final class Injuries {
    public static final Injuries ON = new Injuries(true, 1, 1);
    public static final Injuries OFF = new Injuries(false, 1, 1);

    /** The chance that a fresh young batter is hurt in or after a fixture. */
    static final double BASE_CHANCE = 0.008;

    /** The chance that an over injures a fresh young batter bowling it. */
    static final double BASE_CHANCE_PER_OVER = 0.0002;

    /** Carried load that costs nothing; each further {@link #LOAD_DOUBLING} adds the base chance again. */
    static final double SAFE_LOAD = 20;
    static final double LOAD_DOUBLING = 20;

    /** Tiredness in a match that adds no risk: less than a bowler feels before it costs any skill. */
    static final double SAFE_TIREDNESS = 1.5;
    static final double PER_TIREDNESS = 0.5;

    static final int AGEING_FROM = 30;
    static final double PER_YEAR = 0.08;

    /** The mean weeks out beyond the first, and the longest lay-off. */
    static final double MEAN_EXTRA_WEEKS = 2.5;
    static final int MAX_WEEKS = 16;

    /** The fewest fit bowlers, keeper aside, a side is left with by injuries. */
    public static final int FEWEST_FIT_BOWLERS = 6;

    private final boolean enabled;
    private final double overRiskScale;
    private final double knockRiskScale;

    private Injuries(boolean enabled, double overRiskScale, double knockRiskScale) {
        this.enabled = enabled;
        this.overRiskScale = overRiskScale;
        this.knockRiskScale = knockRiskScale;
    }

    /**
     * @param scale how many times likelier than usual bowling an over is to injure someone: more than 1 for a test of
     *              what an injury does, or to make them common
     */
    public static Injuries withOverRiskTimes(double scale) {
        if (!(scale >= 0)) {
            throw new IllegalArgumentException("The risk can't be scaled by " + scale);
        }
        return new Injuries(true, scale, 1);
    }

    /**
     * @param scale how many times likelier than usual a ball is to hurt the batter, for a test of what a batter
     *              retiring hurt does
     */
    public static Injuries withKnockRiskTimes(double scale) {
        if (!(scale >= 0) || Knocks.CAREER_RISK * scale >= 1) {
            throw new IllegalArgumentException("The risk of a knock can't be scaled by " + scale);
        }
        return new Injuries(true, 1, scale);
    }

    /**
     * @return the chance of a knock at the reference speed (see {@link Knocks}), or 0 if injuries are off
     */
    public double knockRisk() {
        return enabled ? Knocks.CAREER_RISK * knockRiskScale : 0;
    }

    public boolean enabled() {
        return enabled;
    }

    /**
     * @param load the player's carried tiredness
     * @return the chance that playing a fixture in this state injures them
     */
    public double chance(LeaguePlayer player, double load) {
        if (!enabled) {
            return 0;
        }
        double tiredness = 1 + Math.max(0, load - SAFE_LOAD) / LOAD_DOUBLING;
        return Math.min(1, BASE_CHANCE * frailty(player) * tiredness);
    }

    public InjuryRisk risk(LeaguePlayer player, double load) {
        return InjuryRisk.of(chance(player, load));
    }

    /**
     * @param tiredness how tired the bowler is in the match, as {@code Workload.Tiredness.total}
     * @return whether bowling this over injures them. They may bat, but mustn't bowl again in the match; how long
     * they're then out is {@link #weeksOut}
     */
    public boolean injuredBowling(LeaguePlayer bowler, Workload.Tiredness tiredness, RandomGenerator random) {
        return enabled && injuredBowling(overRisk(bowler), tiredness, random);
    }

    /**
     * @return the chance that bowling an over injures the bowler when fresh, or 0 if injuries are off. A match the user
     * plays holds it ({@code MatchFitness.overRisk}), as it has no {@link LeaguePlayer}
     */
    public double overRisk(LeaguePlayer bowler) {
        return enabled ? BASE_CHANCE_PER_OVER * overRiskScale * frailty(bowler) : 0;
    }

    /**
     * As {@link #injuredBowling(LeaguePlayer, Workload.Tiredness, RandomGenerator)}, for a bowler whose
     * {@link #overRisk} is known. It always draws once.
     */
    public static boolean injuredBowling(double overRisk, Workload.Tiredness tiredness, RandomGenerator random) {
        double tired = 1 + Math.max(0, tiredness.total() - SAFE_TIREDNESS) * PER_TIREDNESS;
        return random.nextDouble() < overRisk * tired;
    }

    /**
     * An injury doesn't stop a side's bowler once it's down to {@link #FEWEST_FIT_BOWLERS}, so that it can always
     * finish an innings.
     *
     * @param unfit those already hurt
     * @return whether the side can lose another bowler to injury
     */
    public static boolean canSpareABowler(Team bowling, Set<Player> unfit) {
        long fit = bowling.players().stream()
                .filter(p -> !p.equals(bowling.wicketkeeper()) && !unfit.contains(p))
                .count();
        return fit > FEWEST_FIT_BOWLERS;
    }

    private static double frailty(LeaguePlayer player) {
        double type = switch (PlayerType.of(Cricketer.player(player))) {
            case QUICK -> 1.6;
            case MEDIUM_PACER -> 1.25;
            case SPINNER, BATTER -> 1;
        };
        return type * (1 + Math.max(0, player.age() - AGEING_FROM) * PER_YEAR);
    }

    /**
     * @param medicalSpending the club's spending on its medical staff this season, in pounds
     * @return how many weeks a new injury lasts, at least 1
     */
    public int weeksOut(long medicalSpending, RandomGenerator random) {
        if (!enabled) {
            return 0;
        }
        double weeks = 1 - Math.log(1 - random.nextDouble()) * MEAN_EXTRA_WEEKS;
        return Math.clamp(Math.round(Math.min(weeks, MAX_WEEKS) * (1 - Medical.layOffSaving(medicalSpending))), 1, MAX_WEEKS);
    }

    /**
     * Draws the injuries picked up in a fixture, once {@link AfterFixture#conditions} has added what it took out of
     * everyone. Players are drawn for in the result's order.
     *
     * @param players         the players who took part, by id, and any others
     * @param medicalSpending each club's, by club id; a club not listed spends nothing
     * @return the conditions, with anyone hurt out of action
     */
    public Map<Integer, PlayerCondition> afterFixture(Map<Integer, PlayerCondition> conditions,
                                                      Map<Integer, LeaguePlayer> players, FixtureResult result,
                                                      Map<Integer, Long> medicalSpending, RandomGenerator random) {
        return afterFixture(conditions, players, result, Set.of(), medicalSpending, random);
    }

    /**
     * As {@link #afterFixture(Map, Map, FixtureResult, Map, RandomGenerator)}, for a fixture some of whose players were
     * hurt in the match itself ({@code PlayedFixture.injured}). They're out for a spell like anyone else hurt, and
     * aren't drawn for again.
     *
     * @param injuredInMatch the ids of those the match injured
     */
    public Map<Integer, PlayerCondition> afterFixture(Map<Integer, PlayerCondition> conditions,
                                                      Map<Integer, LeaguePlayer> players, FixtureResult result,
                                                      Set<Integer> injuredInMatch, Map<Integer, Long> medicalSpending,
                                                      RandomGenerator random) {
        if (!enabled) {
            return conditions;
        }
        Map<Integer, PlayerCondition> updated = new HashMap<>(conditions);
        updated.putAll(hurt(conditions, players, result, injuredInMatch, medicalSpending, random));
        return ById.copyOf(updated);
    }

    /**
     * As {@link #afterFixture(Map, Map, FixtureResult, Set, Map, RandomGenerator)}, but only of those hurt, which is
     * what a career asks for ({@code Conditioning.injuries}), rather than a copy of every player's for each fixture.
     *
     * @return the conditions of those hurt, now out of action
     */
    public Map<Integer, PlayerCondition> hurt(Map<Integer, PlayerCondition> conditions,
                                              Map<Integer, LeaguePlayer> players, FixtureResult result,
                                              Set<Integer> injuredInMatch, Map<Integer, Long> medicalSpending,
                                              RandomGenerator random) {
        if (!enabled) {
            return Map.of();
        }
        Map<Integer, PlayerCondition> updated = new HashMap<>();
        for (PlayerPerformance performance : result.performances()) {
            PlayerCondition condition = updated.containsKey(performance.playerId())
                    ? updated.get(performance.playerId()) : conditions.get(performance.playerId());
            if (condition == null || !players.containsKey(performance.playerId())) {
                throw new IllegalArgumentException("No condition or player for " + performance.playerId()
                        + "; run AfterFixture.conditions first");
            }
            boolean hurt = injuredInMatch.contains(performance.playerId())
                    || random.nextDouble() < chance(players.get(performance.playerId()), condition.load());
            if (hurt) {
                int weeks = weeksOut(medicalSpending.getOrDefault(performance.clubId(), 0L), random);
                updated.put(performance.playerId(), condition.injuredFor(weeks));
            }
        }
        return updated;
    }
}
