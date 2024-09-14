package org.merrihurst.subtletungsten.web.stompwebsocket;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.InningsCalculator;
import org.merrihurst.subtletungsten.api.dto.toclient.InningsState;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.repository.MatchRepository;
import org.merrihurst.subtletungsten.repository.PlayerRepository;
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

    private final PlayerRepository playerRepository;
    private final MatchRepository matchRepository;
    private final InningsCalculator inningsCalculator;

    public MatchStateController(PlayerRepository playerRepository, MatchRepository matchRepository, InningsCalculator inningsCalculator) {
        this.playerRepository = playerRepository;
        this.matchRepository = matchRepository;
        this.inningsCalculator = inningsCalculator;
    }

    @MessageMapping("/bowler")
    public void bowler(String bowlerName)  {
        if (clientId == null || matchId == null) {
            throw new UnsupportedOperationException("Cannot handle missing clientId or matchId");
        }

        Player bowler = playerRepository.getPlayerByName(bowlerName);
        Match match = matchRepository.getMatch(clientId, matchId);

        Innings latestInnings = match.getLatestInnings();
        InningsState inningsState;
        if (latestInnings == null) {
            inningsState = new InningsState(null, null, null, null, false, null); //TODO: return error
        } else {
            inningsState = this.inningsCalculator.calculateNextOver(latestInnings, bowler);
        }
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
            matchState.setDefaultBowler(calculateDefaultBowler(inningsState.getInnings().getOvers()));
        }
        webSocket.convertAndSend("/topic/state", matchState);
    }

    //TODO: This feels like it's in the wrong place (leaking the whole innings :O)
    private String calculateDefaultBowler(ImmutableList<Over> overs) {
        int numberOfOvers = overs.size();
        if (numberOfOvers < 2) {
            return null;
        } else {
            return overs.get(numberOfOvers - 2).getBowler().getName();
        }
    }
}
