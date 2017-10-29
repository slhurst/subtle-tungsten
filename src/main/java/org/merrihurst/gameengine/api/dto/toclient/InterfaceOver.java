package org.merrihurst.gameengine.api.dto.toclient;

import org.merrihurst.gameengine.model.BallResult;
import org.merrihurst.gameengine.model.players.Player;
import org.merrihurst.gameengine.model.scorekeeping.Over;

import java.util.List;

public class InterfaceOver {
    public long matchId;
    public List<BallResult> ballResults;
    public List<Player> playersAtEndOfOver;

    public InterfaceOver() {}

    public InterfaceOver(long matchId, List<BallResult> ballResults, List<Player> playersAtEndOfOver) {
        this.matchId = matchId;
        this.ballResults = ballResults;
        this.playersAtEndOfOver = playersAtEndOfOver;
    }

}
