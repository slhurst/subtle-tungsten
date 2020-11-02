package org.merrihurst.subtletungsten.eventbased.event;

import org.merrihurst.subtletungsten.model.players.Player;

import java.util.UUID;

public class ChooseBowlerEvent {
    private final UUID clientId;
    private final Player bowler;

    public ChooseBowlerEvent(UUID clientId, Player bowler) {
        this.clientId = clientId;
        this.bowler = bowler;
    }

    public Player getBowler() {
        return bowler;
    }
}
