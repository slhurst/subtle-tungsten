package org.merrihurst.gameengine;

import com.google.common.eventbus.EventBus;
import com.google.gson.Gson;
import org.merrihurst.gameengine.api.dto.toserver.StartMatch;
import org.merrihurst.gameengine.eventbased.event.NewMatchRequestEvent;
import org.merrihurst.gameengine.model.players.Team;
import org.merrihurst.gameengine.repository.TeamRepository;
import spark.Request;

class StartMatchHandler {
    private final Gson gson;
    private final TeamRepository teamRepository;
    private final EventBus controlBus;

    public StartMatchHandler(Gson gson, TeamRepository teamRepository, EventBus controlBus) {
        this.gson = gson;
        this.teamRepository = teamRepository;
        this.controlBus = controlBus;
    }

    public Object handle(Request req) {
        StartMatch startMatch = gson.fromJson(req.body(), StartMatch.class);
        Team playerTeam = teamRepository.getTeamById(startMatch.playerTeamId);
        Team oppositionTeam = teamRepository.getTeamById(startMatch.oppositionTeamId);
        //TODO: somewhere, validate that the client exists - document imagined handshake contract with clients
        controlBus.post(new NewMatchRequestEvent(startMatch.clientId, playerTeam, oppositionTeam));
        return "Received new match request";
    }
}
