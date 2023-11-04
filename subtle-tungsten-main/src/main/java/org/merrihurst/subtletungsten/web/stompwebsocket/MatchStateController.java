package org.merrihurst.subtletungsten.web.stompwebsocket;

import kong.unirest.HttpResponse;
import kong.unirest.Unirest;
import org.merrihurst.subtletungsten.ControllerForwarder;
import org.merrihurst.subtletungsten.api.dto.toclient.InningsState;
import org.merrihurst.subtletungsten.api.dto.toserver.NextOver;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

@RestController
public class MatchStateController {

    private UUID clientId;
    private Long matchId;

    @Autowired
    private SimpMessagingTemplate webSocket;

    private final ControllerForwarder controllerForwarder;

    public MatchStateController(ControllerForwarder controllerForwarder) {
        this.controllerForwarder = controllerForwarder;
    }

    @MessageMapping("/bowler")
    public void bowler(String bowlerName)  {
        if (clientId == null || matchId == null) {
            throw new UnsupportedOperationException("Cannot handle missing clientId or matchId");
        }
        NextOver dto = new NextOver();
        dto.clientId = clientId;
        dto.matchId = matchId;
        dto.bowlerName = bowlerName;
        InningsState inningsState = controllerForwarder.nextOver(dto);
        this.updateInnings(inningsState);
    }

    @PostMapping("/updatedInnings")
    public String updatedInnings(@RequestBody InningsState inningsState) {
        if (!inningsState.isInningsComplete()) {
            this.updateInnings(inningsState);
        } else {
            throw new UnsupportedOperationException("Innings that finish aren't supported yet");
        }
        return "Huzzah";
    }

    public void setClientId(UUID clientId) {
        this.clientId = clientId;
    }

    public void setMatchId(Long matchId) {
        this.matchId = matchId;
    }

    public void updateInnings(InningsState inningsState) {
        if (inningsState.isInningsComplete()) {
            webSocket.convertAndSend("/topic/afterInnings", matchId);
            return;
        }
        MatchState matchState = new MatchState();
        matchState.setError(inningsState.getError());
        if (inningsState.getError() == null) {
            String striker = inningsState.getStriker().getName();
            matchState.setStriker(striker);
            Map<String, Integer> playerToScore = inningsState.getPlayerToScore();
            matchState.setStrikerScore(playerToScore.get(striker));
            String nonStriker = inningsState.getNonStriker().getName();
            matchState.setNonStriker(nonStriker);
            matchState.setNonStrikerScore(playerToScore.get(nonStriker));
            matchState.setRuns(inningsState.getInnings().getRuns());
            matchState.setWickets(inningsState.getInnings().getWickets());
            matchState.setOvers(inningsState.getInnings().getOvers().size());
        }
        webSocket.convertAndSend("/topic/state", matchState);
    }
}
