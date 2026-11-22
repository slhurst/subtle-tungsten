package org.merrihurst.subtletungsten.repository;

import com.google.common.base.Preconditions;
import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class MatchRepository {
    private static final Logger logger = LoggerFactory.getLogger(MatchRepository.class);

    private final Map<UUID, ClientMatches> matchesByClient = new ConcurrentHashMap<>();

    private record ClientMatches(AtomicLong idCreator, Map<Long, Match> matchesById) {
        ClientMatches() {
            this(new AtomicLong(), new ConcurrentHashMap<>());
        }
    }

    private ClientMatches forClient(UUID clientId) {
        return matchesByClient.computeIfAbsent(clientId, id -> new ClientMatches());
    }

    public Match createMatch(UUID clientId, Team playerTeam, Team oppositionTeam, MatchType type) {
        ClientMatches clientMatches = forClient(clientId);
        long id = clientMatches.idCreator().incrementAndGet();
        Match match = new Match(id, ImmutableList.of(), playerTeam, oppositionTeam, type);
        clientMatches.matchesById().put(id, match);
        logger.info("Created new match {}", match);
        return match;
    }

    public Match getMatch(UUID clientId, long id) {
        ClientMatches clientMatches = matchesByClient.get(clientId);
        return clientMatches == null ? null : clientMatches.matchesById().get(id);
    }

    // Creates new immutable match with same id and added innings. Replaces in the map
    public void addInnings(UUID clientId, long matchId, Innings innings) {
        //TODO check that a new innings is allowed
        Match updated = forClient(clientId).matchesById().computeIfPresent(matchId, (id, match) -> match.withInnings(innings));
        Preconditions.checkArgument(updated != null, "Can't add innings to a match that doesn't exist");
    }

    public List<Match> getMatches(UUID clientId) {
        ClientMatches clientMatches = matchesByClient.get(clientId);
        return clientMatches == null ? List.of() : List.copyOf(clientMatches.matchesById().values());
    }
}
