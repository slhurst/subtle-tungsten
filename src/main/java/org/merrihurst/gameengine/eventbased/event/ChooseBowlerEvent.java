package org.merrihurst.gameengine.eventbased.event;

import org.merrihurst.gameengine.model.players.Player;

public class ChooseBowlerEvent {
    private final Player bowler;

    public ChooseBowlerEvent(Player bowler) {
        this.bowler = bowler;
    }

    public Player getBowler() {
        return bowler;
    }
}
