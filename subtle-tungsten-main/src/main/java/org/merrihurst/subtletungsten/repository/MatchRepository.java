package org.merrihurst.subtletungsten.repository;

import com.google.common.base.Preconditions;
import com.google.common.collect.HashBasedTable;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.Table;
import com.google.common.eventbus.Subscribe;
import org.merrihurst.subtletungsten.eventbased.event.NewInningsEvent;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.reporting.ScorePusher;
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
    private final ScorePusher scorePusher;

    public MatchRepository(ScorePusher scorePusher) {
        this.scorePusher = scorePusher;
        matchesByClient = HashBasedTable.create();
        idCreators = new HashMap<>();
    }

    public Match createMatch(UUID clientId, Team playerTeam, Team oppositionTeam) {
        long id = getNextMatchIdForClient(clientId);
        Match match = new Match(id, ImmutableList.of(), playerTeam, oppositionTeam);
        matchesByClient.put(clientId, id, match);
        logger.info("Created new match {}", match);
        return match;
    }

    @Subscribe
    public void createNewInnings(NewInningsEvent newInningsEvent) {
        Innings innings = new Innings(ImmutableList.of(), newInningsEvent.getBowlingTeam(), newInningsEvent.getBattingTeam());
        UUID clientId = newInningsEvent.getClientId();
        long matchId = newInningsEvent.getMatchId();
        addInnings(clientId, matchId, innings);
        scorePusher.newInnings(clientId, matchId, innings);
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
        //TODO check that a new innings is allowed
        Match match = matchesByClient.get(clientId, matchId);
        Preconditions.checkArgument(match != null, "Can't add innings to a match that doesn't exist");
        Match newMatch = match.withInnings(innings);
        matchesByClient.put(clientId, matchId, newMatch);
        return newMatch;
    }
}
