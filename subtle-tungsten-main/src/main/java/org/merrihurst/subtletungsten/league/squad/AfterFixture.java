package org.merrihurst.subtletungsten.league.squad;

import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.league.PlayerPerformance;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;

import java.util.HashMap;
import java.util.Map;

/**
 * Carries a played fixture into everyone's condition: their form, tiredness and appearances.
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
        int start = SeasonDays.start(fixture);
        int end = SeasonDays.end(fixture, result.daysPlayed());
        Map<Integer, PlayerCondition> updated = new HashMap<>(conditions);
        for (PlayerPerformance performance : result.performances()) {
            LeaguePlayer player = players.get(performance.playerId());
            if (player == null) {
                throw new IllegalArgumentException("No player " + performance.playerId());
            }
            PlayerCondition before = updated.getOrDefault(performance.playerId(),
                    new PlayerCondition(0, 0, start, 0, 0)).restedTo(start);
            double form = RollingForm.after(before.form(), player.player(), fixture.format(), performance);
            BowlingStyle style = player.player().bowlingAttributes().style();
            double load = before.load() + performance.ballsBowled() / 6.0 * Workload.effort(style);
            updated.put(performance.playerId(), new PlayerCondition(form, load, Math.max(before.asOfDay(), end),
                    before.fitFromDay(), before.appearances() + 1));
        }
        return Map.copyOf(updated);
    }
}
