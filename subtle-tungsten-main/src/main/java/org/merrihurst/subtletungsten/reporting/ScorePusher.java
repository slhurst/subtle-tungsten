package org.merrihurst.subtletungsten.reporting;

import kong.unirest.HttpResponse;
import kong.unirest.Unirest;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchStarted;
import org.merrihurst.subtletungsten.eventbased.event.InningsCompletedEvent;
import org.merrihurst.subtletungsten.eventbased.event.OverCompletedEvent;
import org.merrihurst.subtletungsten.repository.ClientRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class ScorePusher {

    private static final Logger logger = LoggerFactory.getLogger(ScorePusher.class);
    private final ClientRepository clientRepository;

    public ScorePusher(ClientRepository clientRepository) {
        this.clientRepository = clientRepository;
    }

    public void overCompleted(OverCompletedEvent event) {
        logger.info("Completed an over {} for match {}", event.getOver(), event.getMatchId());
        String endpoint = clientRepository.getEndpoint(event.getClientId());
        String destination = endpoint+"/overCompleted";
        MatchStarted payload     = new MatchStarted();
        payload.matchId = 12345;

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


        //TODO: UniRest post somewhere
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
