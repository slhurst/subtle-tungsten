package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.model.PlayerPerformance;
import org.merrihurst.career.squad.ById;
import org.merrihurst.career.squad.Medical;
import org.merrihurst.career.squad.PlayerCondition;
import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.league.cricket.SeasonDays;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;

import java.util.HashMap;
import java.util.Map;

/**
 * Carries a played cricket fixture into everyone's condition: their form, tiredness and appearances, and who
 * captained. A bowler's tiredness is their overs' effort, less what the club's medical staff help them shake off
 * ({@link Medical#loadKept}).
 */
public final class AfterFixture {
    private AfterFixture() {
    }

    /**
     * Injuries aren't drawn here; see {@link Injuries#afterFixture}, which comes next.
     *
     * @param conditions each player's condition, by player id
     * @param players    the players who took part, by id, and any others
     * @return the conditions, with those who played updated. Someone with no condition yet is taken to have been fresh
     */
    public static Map<Integer, PlayerCondition> conditions(Map<Integer, PlayerCondition> conditions,
                                                           Map<Integer, LeaguePlayer> players, Fixture fixture,
                                                           FixtureResult result) {
        return conditions(conditions, players, fixture, result, Map.of());
    }

    /**
     * @param medicalShares each club's medical spending against its division's standard, by club id; a club not
     *                      listed spends the standard
     */
    public static Map<Integer, PlayerCondition> conditions(Map<Integer, PlayerCondition> conditions,
                                                           Map<Integer, LeaguePlayer> players, Fixture fixture,
                                                           FixtureResult result, Map<Integer, Double> medicalShares) {
        Map<Integer, PlayerCondition> updated = new HashMap<>(conditions);
        updated.putAll(changes(conditions, players, fixture, result, medicalShares));
        return ById.copyOf(updated);
    }

    /**
     * As {@link #conditions}, but only of those who played, which is what a career asks for
     * ({@code Conditioning.afterFixture}): it has every player in the world's, and a copy of them all for each of a
     * week's fixtures took longer than its other rules together.
     *
     * @return the conditions of those who played, as they now are
     */
    public static Map<Integer, PlayerCondition> changes(Map<Integer, PlayerCondition> conditions,
                                                        Map<Integer, LeaguePlayer> players, Fixture fixture,
                                                        FixtureResult result, Map<Integer, Double> medicalShares) {
        int start = SeasonDays.start(fixture);
        int end = SeasonDays.end(fixture, result.daysPlayed());
        Map<Integer, PlayerCondition> updated = new HashMap<>();
        for (PlayerPerformance performance : result.performances()) {
            LeaguePlayer player = players.get(performance.playerId());
            if (player == null) {
                throw new IllegalArgumentException("No player " + performance.playerId());
            }
            PlayerCondition known = updated.containsKey(performance.playerId()) ? updated.get(performance.playerId())
                    : conditions.get(performance.playerId());
            PlayerCondition before = (known == null ? new PlayerCondition(0, 0, start, 0, 0) : known).restedTo(start);
            double form = RollingForm.after(before.form(), Cricketer.player(player), fixture.format(), performance);
            BowlingStyle style = Cricketer.player(player).bowlingAttributes().style();
            double load = before.load() + CricketFigures.of(performance).ballsBowled() / 6.0 * Workload.effort(style)
                    * Medical.loadKept(medicalShares.getOrDefault(performance.clubId(), 1.0));
            updated.put(performance.playerId(), new PlayerCondition(form, load, Math.max(before.asOfDay(), end),
                    before.fitFromDay(), before.appearances() + 1,
                    before.captained() + (performance.captain() ? 1 : 0)));
        }
        return updated;
    }
}
