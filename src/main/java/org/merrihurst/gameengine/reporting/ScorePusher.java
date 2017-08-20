package org.merrihurst.gameengine.reporting;

import com.google.common.eventbus.Subscribe;
import com.mashape.unirest.http.HttpResponse;
import com.mashape.unirest.http.Unirest;
import com.mashape.unirest.http.exceptions.UnirestException;
import org.merrihurst.gameengine.api.dto.toclient.MatchStarted;
import org.merrihurst.gameengine.eventbased.event.InningsCompletedEvent;
import org.merrihurst.gameengine.eventbased.event.NewMatchCreatedEvent;
import org.merrihurst.gameengine.eventbased.event.OverCompletedEvent;
import org.merrihurst.gameengine.repository.ClientRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ScorePusher {

    private static final Logger logger = LoggerFactory.getLogger(ScorePusher.class);
    private final ClientRepository clientRepository;

    public ScorePusher(ClientRepository clientRepository) {
        this.clientRepository = clientRepository;
    }

    @Subscribe
    public void completedOver(OverCompletedEvent event) {
        logger.info("Completed an over {} for match {}", event.getOver(), event.getMatchId());


        //TODO: UniRest post somewhere
    }

    @Subscribe
    public void completedOver(InningsCompletedEvent event) {
        logger.info("Completed an innings {} for match {}", event.innings, event.matchId);
        //TODO: UniRest post somewhere
    }

    @Subscribe
    public void newMatch(NewMatchCreatedEvent event) {
        logger.info("Completed match {} for client {}", event.matchId, event.clientId);
        String endpoint = clientRepository.getEndpoint(event.clientId);
        String destination = endpoint+"/newmatch";
        MatchStarted payload     = new MatchStarted();
        payload.matchId = event.matchId;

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
