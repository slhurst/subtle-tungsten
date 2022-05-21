package org.merrihurst.subtletungsten.eventbased.event;

import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

import java.util.UUID;

public class NextOverEvent {
    private final UUID clientId;
    private final long matchId;
    private final Innings innings;
    private final Player bowler;

    public NextOverEvent(UUID clientId, long matchId, Innings innings, Player bowler) {
        this.clientId = clientId;
        this.matchId = matchId;
        this.innings = innings;
        this.bowler = bowler;
    }

    public UUID getClientId() {
        return clientId;
    }

    public long getMatchId() {
        return matchId;
    }

    public Innings getInnings() {
        return innings;
    }

    public Player getBowler() {
        return bowler;
    }
}
