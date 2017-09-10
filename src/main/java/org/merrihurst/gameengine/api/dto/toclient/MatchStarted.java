package org.merrihurst.gameengine.api.dto.toclient;

public class MatchStarted {
    public long matchId;
    public long team1Id;
    public long team2Id;

    public MatchStarted() {}

    public MatchStarted(long matchId, long team1Id, long team2Id) {
        this.matchId = matchId;
        this.team1Id = team1Id;
        this.team2Id = team2Id;
    }
}
