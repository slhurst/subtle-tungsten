package org.merrihurst.subtletungsten.repository;

import com.google.common.base.Preconditions;
import com.google.common.collect.ImmutableList;
import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.match.MatchService;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.SuperOvers;
import org.merrihurst.subtletungsten.model.MatchFitness;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Reserves;
import org.merrihurst.subtletungsten.model.Toss;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.persistence.MatchMapper;
import org.merrihurst.subtletungsten.persistence.MatchStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.UnaryOperator;

/**
 * Each client's matches, kept in memory while the client is using them. A client's matches are loaded from the store
 * the first time the client is seen, rather than everyone's at startup, and dropped again once it has been idle for a
 * while (see {@link #evictIfIdle}), so memory and startup time follow the clients playing now, not every match ever
 * saved.
 */
@Component
public class MatchRepository {
    private static final Logger logger = LoggerFactory.getLogger(MatchRepository.class);

    private final MatchStore store;
    private final Clock clock;
    private final Map<UUID, ClientMatches> matchesByClient = new ConcurrentHashMap<>();

    private static final class ClientMatches {
        private final AtomicLong idCreator = new AtomicLong();
        private final Map<Long, Match> matchesById = new ConcurrentHashMap<>();
        private final Map<UUID, Long> idsByForm = new ConcurrentHashMap<>();
        private final Map<Long, UUID> formsById = new ConcurrentHashMap<>();
        // Which way the coin will land, for matches whose toss is already decided. Not saved: after a restart the toss
        // is a fair flip again
        private final Map<Long, Toss.Coin> coinsById = new ConcurrentHashMap<>();
        // Set once the client's stored matches have been taken in. Until then nothing else may be read or changed, as
        // a new match could be given the id of one still to be loaded
        private volatile boolean loaded;
        // Only changed while holding the client's slot in the map
        private volatile Instant lastUsed;
    }

    /**
     * Loads nothing yet. Saving changes to the matches is up to the caller.
     */
    @Autowired
    public MatchRepository(MatchStore store) {
        this(store, Clock.systemUTC());
    }

    /**
     * @param clock tells how long a client has been idle
     */
    public MatchRepository(MatchStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    /**
     * @return the client's matches, loading them first if need be, and marks the client as just used
     * @throws MatchStore.MatchStoreException if they have to be loaded and can't be. The client is forgotten, so the
     *                                        next call tries again
     */
    private ClientMatches forClient(UUID clientId) {
        while (true) {
            ClientMatches clientMatches = matchesByClient.compute(clientId, (_, existing) -> {
                ClientMatches used = existing == null ? new ClientMatches() : existing;
                used.lastUsed = clock.instant();
                return used;
            });
            if (clientMatches.loaded) {
                return clientMatches;
            }
            // Loaded outside the map's lock, which mustn't be held while waiting on the store, but under the client's,
            // so it's loaded once however many requests arrive together
            synchronized (clientMatches) {
                // A request that waited here while a load failed would otherwise load into, and play on, matches that
                // are no longer in the map, so nothing it did would be saved
                if (matchesByClient.get(clientId) != clientMatches) {
                    continue;
                }
                if (!clientMatches.loaded) {
                    try {
                        store.load(clientId.toString()).forEach(stored -> load(clientMatches, stored));
                    } catch (RuntimeException e) {
                        matchesByClient.remove(clientId, clientMatches);
                        throw e;
                    }
                    clientMatches.loaded = true;
                }
            }
            return clientMatches;
        }
    }

    /**
     * Takes in a stored match, unless it can't be read, e.g. because it's damaged or a newer version of the app wrote
     * it. Such a row is left where it is, and its id isn't given to a new match, which would overwrite it. A match
     * saved in a format too old to read is skipped the same way (see {@link MatchMapper#reads}).
     */
    private static void load(ClientMatches clientMatches, MatchStore.StoredMatch stored) {
        // Before anything else that can fail, so that the id is reserved whatever is wrong with the rest
        clientMatches.idCreator.accumulateAndGet(stored.matchId(), Math::max);
        if (!MatchMapper.reads(stored.formatVersion())) {
            logger.warn("Skipping client {}'s saved match {}, which is in format {}, which can't be read (the newest is {}). "
                    + "It's left in the store", stored.clientId(), stored.matchId(), stored.formatVersion(),
                    MatchMapper.FORMAT_VERSION);
            return;
        }
        try {
            UUID formToken = stored.formToken() == null ? null : UUID.fromString(stored.formToken());
            Match match = MatchMapper.decode(stored);
            Preconditions.checkArgument(match.id() == stored.matchId(), "The row holds match %s", match.id());
            clientMatches.matchesById.put(match.id(), match);
            if (formToken != null) {
                // A form only has two matches if one couldn't be read when it was submitted again. The later is current
                clientMatches.idsByForm.merge(formToken, match.id(), Math::max);
                clientMatches.formsById.put(match.id(), formToken);
            }
        } catch (RuntimeException e) {
            logger.error("Skipping saved match {}, which can't be read. It's left in the store as it is",
                    stored.matchId(), e);
        }
    }

    /**
     * @return the clients that haven't been used for at least {@code idle}, which {@link #evictIfIdle} may drop
     */
    public List<UUID> idleClients(Duration idle) {
        Instant cutoff = clock.instant().minus(idle);
        return matchesByClient.entrySet().stream()
                .filter(entry -> !entry.getValue().lastUsed.isAfter(cutoff))
                .map(Map.Entry::getKey)
                .toList();
    }

    /**
     * Drops the client's matches from memory if it still hasn't been used for at least {@code idle}, so they're loaded
     * from the store again when it's next seen. The caller must make sure they've all been saved first, or the play
     * since their last save is lost.
     * <p>
     * A request uses the client's matches for far less time than {@code idle}, and marks the client as used when it
     * starts, so none is still using them when they're dropped. One that took longer, which nothing does, would carry
     * on with matches that are no longer kept, and what it changed wouldn't be saved.
     *
     * @return whether they were dropped
     */
    public boolean evictIfIdle(UUID clientId, Duration idle) {
        Instant cutoff = clock.instant().minus(idle);
        boolean[] evicted = {false};
        matchesByClient.computeIfPresent(clientId, (_, clientMatches) -> {
            if (clientMatches.lastUsed.isAfter(cutoff)) {
                return clientMatches;
            }
            evicted[0] = true;
            return null;
        });
        return evicted[0];
    }

    /**
     * Takes in a match from elsewhere, e.g. a career file, under an id of the client's that nothing else has, so that
     * it never takes the place of one of theirs. Saving it is up to the caller.
     *
     * @param token identifies what the match is to the client, as a form's does, or {@code null} if nothing need
     * @return the match as the client now has it
     */
    public Match adopt(UUID clientId, Match match, UUID token) {
        ClientMatches clientMatches = forClient(clientId);
        Match adopted = match.withId(clientMatches.idCreator.incrementAndGet());
        if (token != null) {
            clientMatches.formsById.put(adopted.id(), token);
            clientMatches.idsByForm.put(token, adopted.id());
        }
        clientMatches.matchesById.put(adopted.id(), adopted);
        return adopted;
    }

    /**
     * Forgets a match, if the client has it. Deleting it from the store is up to the caller.
     */
    public void remove(UUID clientId, long matchId) {
        ClientMatches clientMatches = forClient(clientId);
        clientMatches.matchesById.remove(matchId);
        clientMatches.coinsById.remove(matchId);
        UUID token = clientMatches.formsById.remove(matchId);
        if (token != null) {
            clientMatches.idsByForm.remove(token, matchId);
        }
    }

    /**
     * Creates a match in {@link MatchWeather#NEUTRAL} weather.
     */
    public Match createMatch(UUID clientId, Team playerTeam, Team oppositionTeam, MatchType type) {
        return createMatch(clientId, playerTeam, oppositionTeam, type, MatchWeather.NEUTRAL);
    }

    public Match createMatch(UUID clientId, Team playerTeam, Team oppositionTeam, MatchType type,
                             MatchWeather weather) {
        return createMatch(clientId, playerTeam, oppositionTeam, type, weather, PitchSurface.NEUTRAL);
    }

    public Match createMatch(UUID clientId, Team playerTeam, Team oppositionTeam, MatchType type,
                             MatchWeather weather, PitchSurface surface) {
        return createMatch(clientId, playerTeam, oppositionTeam, type, weather, surface, MatchFitness.NONE);
    }

    public Match createMatch(UUID clientId, Team playerTeam, Team oppositionTeam, MatchType type,
                             MatchWeather weather, PitchSurface surface, MatchFitness fitness) {
        return createMatch(clientId, playerTeam, oppositionTeam, type, weather, surface, fitness, MatchGround.NEUTRAL);
    }

    /**
     * @param fitness what the players bring into the match, as a league's do
     * @param ground  where it's played
     */
    public Match createMatch(UUID clientId, Team playerTeam, Team oppositionTeam, MatchType type,
                             MatchWeather weather, PitchSurface surface, MatchFitness fitness, MatchGround ground) {
        return createMatch(clientId, playerTeam, oppositionTeam, type, weather, surface, fitness, ground,
                Category.MEN);
    }

    /**
     * @param category whose game it is
     */
    public Match createMatch(UUID clientId, Team playerTeam, Team oppositionTeam, MatchType type,
                             MatchWeather weather, PitchSurface surface, MatchFitness fitness, MatchGround ground,
                             Category category) {
        return createMatch(clientId, playerTeam, oppositionTeam, type, weather, surface, fitness, ground, category,
                Reserves.NONE);
    }

    /**
     * @param reserves who each side can bring on for a concussed batter
     */
    public Match createMatch(UUID clientId, Team playerTeam, Team oppositionTeam, MatchType type,
                             MatchWeather weather, PitchSurface surface, MatchFitness fitness, MatchGround ground,
                             Category category, Reserves reserves) {
        ClientMatches clientMatches = forClient(clientId);
        long id = clientMatches.idCreator.incrementAndGet();
        Match match = new Match(id, ImmutableList.of(), playerTeam, oppositionTeam, type, null, weather, surface,
                fitness, ground, category, reserves);
        clientMatches.matchesById.put(id, match);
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
        return createMatchOnce(clientId, formToken, playerTeam, oppositionTeam, type, MatchWeather.NEUTRAL,
                PitchSurface.NEUTRAL);
    }

    /**
     * @param weather the weather for the match, if this creates it
     * @param surface its pitch, likewise
     */
    public Match createMatchOnce(UUID clientId, UUID formToken, Team playerTeam, Team oppositionTeam, MatchType type,
                                 MatchWeather weather, PitchSurface surface) {
        return createMatchOnce(clientId, formToken, playerTeam, oppositionTeam, type, weather, surface,
                MatchFitness.NONE);
    }

    public Match createMatchOnce(UUID clientId, UUID formToken, Team playerTeam, Team oppositionTeam, MatchType type,
                                 MatchWeather weather, PitchSurface surface, MatchFitness fitness) {
        return createMatchOnce(clientId, formToken, playerTeam, oppositionTeam, type, weather, surface, fitness,
                MatchGround.NEUTRAL);
    }

    /**
     * @param fitness what the players bring into the match, likewise
     * @param ground  where it's played, likewise
     */
    public Match createMatchOnce(UUID clientId, UUID formToken, Team playerTeam, Team oppositionTeam, MatchType type,
                                 MatchWeather weather, PitchSurface surface, MatchFitness fitness,
                                 MatchGround ground) {
        return createMatchOnce(clientId, formToken, playerTeam, oppositionTeam, type, weather, surface, fitness, ground,
                Category.MEN);
    }

    /**
     * @param category whose game it is, likewise
     */
    public Match createMatchOnce(UUID clientId, UUID formToken, Team playerTeam, Team oppositionTeam, MatchType type,
                                 MatchWeather weather, PitchSurface surface, MatchFitness fitness,
                                 MatchGround ground, Category category) {
        return createMatchOnce(clientId, formToken, playerTeam, oppositionTeam, type, weather, surface, fitness, ground,
                category, Reserves.NONE);
    }

    /**
     * @param reserves who each side can bring on for a concussed batter, likewise
     */
    public Match createMatchOnce(UUID clientId, UUID formToken, Team playerTeam, Team oppositionTeam, MatchType type,
                                 MatchWeather weather, PitchSurface surface, MatchFitness fitness,
                                 MatchGround ground, Category category, Reserves reserves) {
        ClientMatches clientMatches = forClient(clientId);
        // The new match can be seen before its form is recorded here, so a save made by another request in between would
        // leave the token out. The caller saves the match once this has returned, which puts it in
        long id = clientMatches.idsByForm.computeIfAbsent(formToken, token -> {
            long created = createMatch(clientId, playerTeam, oppositionTeam, type, weather, surface, fitness, ground,
                    category, reserves).id();
            clientMatches.formsById.put(created, token);
            return created;
        });
        return clientMatches.matchesById.get(id);
    }

    /**
     * Creates the next super over of a tied match, or finds the one that's under way, so that asking twice starts one.
     *
     * @throws MatchNotFoundException if there's no such match
     * @throws IllegalStateException  if there's no super over to play in it
     */
    public Match createSuperOver(UUID clientId, long matchId) {
        ClientMatches clientMatches = forClient(clientId);
        // Not in the match's slot of the map, as this reads the client's other matches and adds one
        synchronized (clientMatches) {
            Match match = clientMatches.matchesById.get(matchId);
            if (match == null) {
                throw new MatchNotFoundException(matchId);
            }
            SuperOvers superOvers = SuperOvers.of(match, clientMatches.matchesById.values());
            return superOvers.underWay().orElseGet(() -> {
                if (!superOvers.due()) {
                    throw new IllegalStateException("There's no super over to play in match " + matchId);
                }
                Match superOver = superOvers.next(clientMatches.idCreator.incrementAndGet());
                clientMatches.matchesById.put(superOver.id(), superOver);
                logger.info("Created super over {} of match {}", superOver.id(), matchId);
                return superOver;
            });
        }
    }

    /**
     * Decides which way the coin will land when the match is tossed.
     */
    public void fixCoin(UUID clientId, long matchId, Toss.Coin landing) {
        forClient(clientId).coinsById.put(matchId, landing);
    }

    /**
     * Forgets the decision, once the coin has been tossed.
     */
    public void clearCoin(UUID clientId, long matchId) {
        forClient(clientId).coinsById.remove(matchId);
    }

    /**
     * @return which way the coin will land, if {@link #fixCoin} decided
     */
    public Optional<Toss.Coin> fixedCoin(UUID clientId, long matchId) {
        return Optional.ofNullable(forClient(clientId).coinsById.get(matchId));
    }

    /**
     * @return the token of the form that started the match, or {@code null} if no form did
     */
    public UUID formToken(UUID clientId, long matchId) {
        return forClient(clientId).formsById.get(matchId);
    }

    public Match getMatch(UUID clientId, long id) {
        return forClient(clientId).matchesById.get(id);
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
        Match updated = forClient(clientId).matchesById.computeIfPresent(matchId, (id, match) -> update.apply(match));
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
        return List.copyOf(forClient(clientId).matchesById.values());
    }
}
