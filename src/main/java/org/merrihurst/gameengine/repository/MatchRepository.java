package org.merrihurst.gameengine.repository;

import com.google.common.base.Preconditions;
import com.google.common.collect.HashBasedTable;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.Table;
import com.google.common.eventbus.EventBus;
import com.google.common.eventbus.Subscribe;
import org.merrihurst.gameengine.eventbased.event.NewMatchCreatedEvent;
import org.merrihurst.gameengine.eventbased.event.NewMatchRequestEvent;
import org.merrihurst.gameengine.model.Match;
import org.merrihurst.gameengine.model.scorekeeping.Innings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class MatchRepository {
    private final Table<UUID, Long, Match> matchesByClient;
    private final Map<UUID, AtomicLong> idCreators;
    private static final Logger logger = LoggerFactory.getLogger(MatchRepository.class);
    private final EventBus eventBus;

    public MatchRepository(EventBus eventBus) {
        this.eventBus = eventBus;
        matchesByClient = HashBasedTable.create();
        idCreators = new HashMap<>();
    }

    @Subscribe
    public Match createMatch(NewMatchRequestEvent event) {
        long id = getNextMatchIdForClient(event.getClientID());
        Match match = new Match(id, ImmutableList.of(), event.getTeam1(), event.getTeam2());
        matchesByClient.put(event.getClientID(), id, match);
        logger.info("Created new match {}", match);
        if (eventBus != null) {
            eventBus.post(new NewMatchCreatedEvent(event.getClientID(), id));
        }
        return match;
    }

    private long getNextMatchIdForClient(UUID clientID) {
        AtomicLong idCreator = idCreators.get(clientID);
        if (idCreator == null) {
            idCreator = new AtomicLong();
            idCreators.put(clientID, idCreator);
        }
        return idCreator.incrementAndGet();
    }

    public Match getMatch(UUID clientId, long id) {
        return matchesByClient.get(clientId, id);
    }

    // Creates new immutable match with same id and added innings. Replaces in the map
    public Match addInnings(UUID clientId, long matchId, Innings innings) {
        Match match = matchesByClient.get(clientId, matchId);
        Preconditions.checkArgument(match != null, "Can't add innings to a match that doesn't exist");
        Match newMatch = match.withInnings(innings);
        matchesByClient.put(clientId, matchId, newMatch);
        return newMatch;
    }
}
