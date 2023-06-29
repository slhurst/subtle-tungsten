package org.merrihurst.subtletungsten.api.dto.toserver;

import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

import java.util.List;
import java.util.UUID;

public class MatchDto {
    public UUID clientId;

    public long matchId;
    public long playerTeamId;
    public long oppositionTeamId;
    public List<Innings> innings;
    public boolean complete;
    public MatchDto() {}

    private MatchDto(UUID clientId, long matchId, long playerTeamId, long oppositionTeamId, List<Innings> innings, boolean isComplete) {
        this.clientId = clientId;
        this.matchId = matchId;
        this.playerTeamId = playerTeamId;
        this.oppositionTeamId = oppositionTeamId;
        this.innings = innings;
        this.complete = isComplete;
    }

    public static MatchDto fromMatch(UUID clientId, Match match) {
        return new MatchDto(clientId, match.id(), match.playerTeam().id(), match.opposingTeam().id(), match.inningses(), match.isComplete());
    }
}
