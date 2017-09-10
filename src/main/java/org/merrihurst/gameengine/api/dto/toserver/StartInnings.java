
package org.merrihurst.gameengine.api.dto.toserver;

import java.util.UUID;

public class StartInnings {
    public UUID clientId;
    public long matchId;
    public long battingTeamId;
    public long bowlingTeamId;

    public StartInnings() {}

    public StartInnings(UUID clientId, long matchId, long battingTeamId, long bowlingTeamId) {
        this.clientId = clientId;
        this.matchId = matchId;
        this.battingTeamId = battingTeamId;
        this.bowlingTeamId = bowlingTeamId;
    }
}
