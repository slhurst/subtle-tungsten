package org.merrihurst.nimblezinc.messaging.stompwebsocket;

import kong.unirest.HttpResponse;
import kong.unirest.Unirest;
import org.merrihurst.subtletungsten.api.dto.toclient.InningsState;
import org.merrihurst.subtletungsten.api.dto.toserver.NextOver;
import org.merrihurst.subtletungsten.api.dto.toserver.PlayerDto;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.SendTo;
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

    @MessageMapping("/bowler")
    public void bowler(String bowlerName)  {
        if (clientId == null || matchId == null) {
            //TODO: BOOM
        }
        NextOver dto = new NextOver();
        dto.clientId = clientId;
        dto.matchId = matchId;
        dto.bowlerName = bowlerName;
        HttpResponse<InningsState> httpResponse = Unirest.post("http://localhost:5000/nextover")
                .header("Content-Type", "application/json")
                .body(dto)
                .asObject(InningsState.class);
        this.updateInnings(httpResponse.getBody());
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
            throw new UnsupportedOperationException("Innings that finish aren't supported yet");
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
