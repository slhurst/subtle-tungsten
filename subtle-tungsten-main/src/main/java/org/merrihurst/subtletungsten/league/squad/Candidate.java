package org.merrihurst.subtletungsten.league.squad;

import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.Objects;

/**
 * A player on a club's roster, as selection sees them for one fixture.
 *
 * @param available whether they can turn out (in cricket, whether a part-timer gets the day off work)
 */
public record Candidate(LeaguePlayer player, PlayerCondition condition, boolean available) {
    public Candidate {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(condition, "condition");
    }
}
