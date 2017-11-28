package org.merrihurst.gameengine.reporting;

import com.google.common.eventbus.Subscribe;
import com.mashape.unirest.http.HttpResponse;
import com.mashape.unirest.http.Unirest;
import com.mashape.unirest.http.exceptions.UnirestException;
import org.merrihurst.gameengine.Converters;
import org.merrihurst.gameengine.api.dto.toclient.InterfaceInnings;
import org.merrihurst.gameengine.api.dto.toclient.MatchStarted;
import org.merrihurst.gameengine.api.dto.toclient.InterfaceOver;
import org.merrihurst.gameengine.eventbased.event.InningsCompletedEvent;
import org.merrihurst.gameengine.eventbased.event.NewMatchCreatedEvent;
import org.merrihurst.gameengine.eventbased.event.OverCompletedEvent;
import org.merrihurst.gameengine.repository.ClientRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;

public class ScorePusher {

    private static final Logger logger = LoggerFactory.getLogger(ScorePusher.class);
    private final ClientRepository clientRepository;

    public ScorePusher(ClientRepository clientRepository) {
        this.clientRepository = clientRepository;
    }

    @Subscribe
    public void completedOver(OverCompletedEvent event) {
        logger.info("Completed an over {} for match {}", event.getOver(), event.getMatchId());

        InterfaceOver overCompleted = Converters.overCompleteConverter(event.getOver(), event.getMatchId());
        sendToClient(event.clientId, overCompleted, "/over-complete");
    }

    @Subscribe
    public void completedInnings(InningsCompletedEvent event) {
        logger.info("Completed an innings {} for match {} with client {}", event.innings, event.matchId, event.clientId);

        InterfaceInnings interfaceInnings = Converters.inningsCompleteConverter(event);
        sendToClient(event.clientId, interfaceInnings, "/innings-complete");
    }

    @Subscribe
    public void newMatch(NewMatchCreatedEvent event) {
        logger.info("Created match {} for client {}", event.matchId, event.clientId);
        MatchStarted payload = new MatchStarted(event.matchId, event.team1Id, event.team2Id);
        sendToClient(event.clientId, payload, "/match-created"); //TODO: don't hardcode these part-URLs
    }

    private void sendToClient(UUID clientId, Object payload, String endpoint) {
        String clientAddress = clientRepository.getAddress(clientId);
        if (clientAddress == null) {
            logger.warn("Client ID {} has not registered an address. Not pushing the score to it", clientId);
            return;
        }

        String destination = clientAddress + endpoint;

        try {
            HttpResponse<String> stringHttpResponse = Unirest.post(destination)
                    .header("Content-Type", "application/json")
                    .body(payload)
                    .asString();
            //TODO: handle non-200s
            logger.info("Informed client about new match, got response {}", stringHttpResponse.getBody());
        } catch (UnirestException e) {
            //TODO: proper error handling
            logger.error("Couldn't post to {}", destination, e);
        }
    }
}
