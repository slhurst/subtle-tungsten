package org.merrihurst.gameengine.eventbased.event;

import org.merrihurst.gameengine.model.players.Team;

public class NewInningsEvent {
    private final long matchId;
    private final Team bowlingTeam;
    private final Team battingTeam;

    public NewInningsEvent(long matchId, Team bowlingTeam, Team battingTeam) {
        this.matchId = matchId;
        this.bowlingTeam = bowlingTeam;
        this.battingTeam = battingTeam;
    }

    public long getMatchId() {
        return matchId;
    }

    public Team getBowlingTeam() {
        return bowlingTeam;
    }

    public Team getBattingTeam() {
        return battingTeam;
    }
}
