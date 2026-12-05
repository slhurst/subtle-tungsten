package org.merrihurst.subtletungsten.repository;

import com.google.common.base.Preconditions;
import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.match.MatchService;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.persistence.MatchMapper;
import org.merrihurst.subtletungsten.persistence.MatchStore;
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

    private record ClientMatches(AtomicLong idCreator, Map<Long, Match> matchesById, Map<UUID, Long> idsByForm,
                                 Map<Long, UUID> formsById) {
        ClientMatches() {
            this(new AtomicLong(), new ConcurrentHashMap<>(), new ConcurrentHashMap<>(), new ConcurrentHashMap<>());
        }
    }

    /**
     * Starts with the matches in the store. Saving later changes to them is up to the caller.
     */
    public MatchRepository(MatchStore store) {
        store.loadAll().forEach(this::load);
    }

    /**
     * Takes in a stored match, unless it can't be read, e.g. because it's damaged or a newer version of the app wrote
     * it. Such a row is left where it is, and its id isn't given to a new match, which would overwrite it.
     */
    private void load(MatchStore.StoredMatch stored) {
        try {
            ClientMatches clientMatches = forClient(UUID.fromString(stored.clientId()));
            // Before anything else that can fail, so that the id is reserved whatever is wrong with the rest
            clientMatches.idCreator().accumulateAndGet(stored.matchId(), Math::max);
            UUID formToken = stored.formToken() == null ? null : UUID.fromString(stored.formToken());
            Match match = MatchMapper.decode(stored.formatVersion(), stored.json());
            Preconditions.checkArgument(match.id() == stored.matchId(), "The row holds match %s", match.id());
            clientMatches.matchesById().put(match.id(), match);
            if (formToken != null) {
                // A form only has two matches if one couldn't be read when it was submitted again. The later is current
                clientMatches.idsByForm().merge(formToken, match.id(), Math::max);
                clientMatches.formsById().put(match.id(), formToken);
            }
        } catch (RuntimeException e) {
            logger.error("Skipping saved match {}, which can't be read. It's left in the store as it is",
                    stored.matchId(), e);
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
    public Match createMatchOnce(UUID clientId, UUID formToken, Team playerTeam, Team oppositionTeam, MatchType type) {
        ClientMatches clientMatches = forClient(clientId);
        // The new match can be seen before its form is recorded here, so a save made by another request in between would
        // leave the token out. The caller saves the match once this has returned, which puts it in
        long id = clientMatches.idsByForm().computeIfAbsent(formToken, token -> {
            long created = createMatch(clientId, playerTeam, oppositionTeam, type).id();
            clientMatches.formsById().put(created, token);
            return created;
        });
        return clientMatches.matchesById().get(id);
    }

    /**
     * @return the token of the form that started the match, or {@code null} if no form did
     */
    public UUID formToken(UUID clientId, long matchId) {
        ClientMatches clientMatches = matchesByClient.get(clientId);
        return clientMatches == null ? null : clientMatches.formsById().get(matchId);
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
