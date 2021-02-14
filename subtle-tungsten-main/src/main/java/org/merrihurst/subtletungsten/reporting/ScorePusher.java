package org.merrihurst.subtletungsten.reporting;

import kong.unirest.HttpResponse;
import kong.unirest.Unirest;
import org.merrihurst.subtletungsten.api.dto.toclient.InningsState;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchStarted;
import org.merrihurst.subtletungsten.eventbased.event.InningsCompletedEvent;
import org.merrihurst.subtletungsten.eventbased.event.OverCompletedEvent;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.repository.ClientRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

@Component
public class ScorePusher {

    private static final Logger logger = LoggerFactory.getLogger(ScorePusher.class);
    private final ClientRepository clientRepository;

    public ScorePusher(ClientRepository clientRepository) {
        this.clientRepository = clientRepository;
    }

    public void overCompleted(UUID clientId, long matchId, Innings innings, Player striker, Player nonStriker, Player bowler) {
        logger.info("Updating client {} for match {}, innings state {}", clientId, matchId, innings);
        String endpoint = clientRepository.getEndpoint(clientId);
        String destination = endpoint+"/updatedInnings";
        InningsState payload = new InningsState(innings, striker, nonStriker, bowler, false);

        try {
            HttpResponse<String> stringHttpResponse = Unirest.post(destination)
                    .header("Content-Type", "application/json")
                    .body(payload)
                    .asString();
            //TODO: handle non-200s
            logger.info("Informed client about completed over, got response {}", stringHttpResponse.getStatus());
        } catch (Exception e) {
            //TODO: proper error handling
            logger.error("Couldn't post to {}", destination, e);
        }

    }

    public void completedInnings(InningsCompletedEvent event) {
        logger.info("Completed an innings {} for match {}", event.innings, event.matchId);
        //TODO: UniRest post somewhere
    }

    public void newMatch(UUID clientId, long matchId) {
        logger.info("Completed match {} for client {}", matchId, clientId);
        String endpoint = clientRepository.getEndpoint(clientId);
        String destination = endpoint+"/newmatch";
        MatchStarted payload     = new MatchStarted();
        payload.matchId = matchId;

        try {
            HttpResponse<String> stringHttpResponse = Unirest.post(destination)
                    .header("Content-Type", "application/json")
                    .body(payload)
                    .asString();
            //TODO: handle non-200s
            logger.info("Informed client about new match, got response {}", stringHttpResponse.getBody());
        } catch (Exception e) {
            //TODO: proper error handling
            logger.error("Couldn't post to {}", destination, e);
        }

    }
}
