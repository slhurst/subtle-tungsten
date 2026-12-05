package org.merrihurst.subtletungsten.repository;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.match.MatchService;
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
import java.util.function.UnaryOperator;

@Component
public class MatchRepository {
    private static final Logger logger = LoggerFactory.getLogger(MatchRepository.class);

    private final Map<UUID, ClientMatches> matchesByClient = new ConcurrentHashMap<>();

    private record ClientMatches(AtomicLong idCreator, Map<Long, Match> matchesById, Map<String, Long> idsByForm) {
        ClientMatches() {
            this(new AtomicLong(), new ConcurrentHashMap<>(), new ConcurrentHashMap<>());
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

    /**
     * Creates a match for a form that can only start one. If the form has started a match already, e.g. because it was
     * submitted twice, nothing is created. It's atomic, so that holds for submissions that arrive together too.
     *
     * @param formToken identifies the form
     * @return the match the form started, which if it did so earlier needn't be between these teams
     */
    public Match createMatchOnce(UUID clientId, String formToken, Team playerTeam, Team oppositionTeam, MatchType type) {
        ClientMatches clientMatches = forClient(clientId);
        long id = clientMatches.idsByForm().computeIfAbsent(formToken,
                token -> createMatch(clientId, playerTeam, oppositionTeam, type).id());
        return clientMatches.matchesById().get(id);
    }

    public Match getMatch(UUID clientId, long id) {
        ClientMatches clientMatches = matchesByClient.get(clientId);
        return clientMatches == null ? null : clientMatches.matchesById().get(id);
    }

    /**
     * Replaces the match with what {@code update} makes of it. Matches are immutable, so this is how one changes, e.g.
     * with {@link Match#withInnings}. It's atomic: no other update to the same match runs at the same time, so
     * {@code update} can check the match and change it without another request getting in between. If
     * {@code update} throws, the match is left as it was.
     * <p>
     * {@code update} runs while the match's slot in the map is locked, so it must be quick, must not block on
     * anything slow, and must not call back into this repository. The one exception is taking the latest innings'
     * lock briefly to check it, as {@code MatchService.startInnings} does. That's safe because the locks are always
     * taken in the same order: the match's, then the innings'. So nothing that holds an innings' lock may update a
     * match.
     *
     * @return the match as updated
     * @throws MatchNotFoundException if there's no such match
     */
    public Match update(UUID clientId, long matchId, UnaryOperator<Match> update) {
        Match updated = forClient(clientId).matchesById().computeIfPresent(matchId, (id, match) -> update.apply(match));
        if (updated == null) {
            throw new MatchNotFoundException(matchId);
        }
        return updated;
    }

    /**
     * Thrown when asked to update a match that doesn't exist.
     */
    public static final class MatchNotFoundException extends RuntimeException {
        public MatchNotFoundException(long matchId) {
            super("Can't update match " + matchId + ", which doesn't exist");
        }
    }

    public List<Match> getMatches(UUID clientId) {
        ClientMatches clientMatches = matchesByClient.get(clientId);
        return clientMatches == null ? List.of() : List.copyOf(clientMatches.matchesById().values());
    }
}
