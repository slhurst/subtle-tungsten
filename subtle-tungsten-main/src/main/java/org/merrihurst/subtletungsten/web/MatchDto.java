package org.merrihurst.subtletungsten.web;

import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchResult;
import org.merrihurst.subtletungsten.model.Toss;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

import java.util.List;
import java.util.UUID;

public class MatchDto {
    public UUID clientId;

    public long matchId;
    public long playerTeamId;
    public long oppositionTeamId;
    public String playerTeamName;
    public String oppositionTeamName;
    public List<Innings> innings;
    public boolean complete;
    /**
     * The format, e.g. {@code T20}.
     */
    public String format;
    /**
     * How far the match has got, e.g. {@code 2nd innings}.
     */
    public String progress;
    /**
     * The result, e.g. {@code England won by 3 wickets}, or {@code null} while the match is in progress.
     */
    public String outcome;
    public MatchDto() {}

    private MatchDto(UUID clientId, long matchId, long playerTeamId, long oppositionTeamId, String playerTeamName, String oppositionTeamName, List<Innings> innings, boolean isComplete, String format, Toss toss) {
        this.clientId = clientId;
        this.matchId = matchId;
        this.playerTeamId = playerTeamId;
        this.oppositionTeamId = oppositionTeamId;
        this.playerTeamName = playerTeamName;
        this.oppositionTeamName = oppositionTeamName;
        this.innings = innings;
        this.complete = isComplete;
        this.format = format;
        this.progress = progress(innings.size(), toss);
    }

    /**
     * @param toss the match's toss, or {@code null} if the coin hasn't been tossed
     * @return how far a match has got from how many innings have started: {@code Toss to come} or the toss if none.
     * A match has at most four innings (two each in a Test), so the general case only needs to cover the 4th.
     */
    static String progress(int inningsStarted, Toss toss) {
        return switch (inningsStarted) {
            case 0 -> toss == null ? "Toss to come" : toss.summary();
            case 1 -> "1st innings";
            case 2 -> "2nd innings";
            case 3 -> "3rd innings";
            default -> inningsStarted + "th innings";
        };
    }

    public static MatchDto fromMatch(UUID clientId, Match match) {
        MatchDto dto = new MatchDto(clientId, match.id(), match.playerTeam().id(), match.opposingTeam().id(),
                match.playerTeam().name(), match.opposingTeam().name(), match.inningses(), match.isComplete(),
                match.type().getLabel(), match.toss());
        MatchResult result = match.result();
        dto.outcome = result == null ? null : result.summary();
        return dto;
    }
}
