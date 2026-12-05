package org.merrihurst.subtletungsten.match;

import com.google.common.base.Preconditions;
import org.merrihurst.subtletungsten.persistence.MatchStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Writes matches to the {@link MatchStore}, and counts each match's failed saves in a row, so the user can be warned
 * about a match that isn't being saved. A failure doesn't stop play: the next save that succeeds writes the whole match.
 * That is after the next change, or a retry when the user looks at the match, which a finished one depends on.
 */
@Component
public class MatchSaver {

    static final String NOT_SAVED = "This match isn't being saved, so recent play will be lost if the app restarts";

    private static final Logger logger = LoggerFactory.getLogger(MatchSaver.class);

    private final MatchStore store;
    private final int alertThreshold;
    private final Map<Key, Saves> saves = new ConcurrentHashMap<>();

    private record Key(UUID clientId, long matchId) {
    }

    /**
     * One match's saves. Its monitor is the match's save lock.
     */
    private static final class Saves {
        // Only changed while holding the lock, but read without it, so that showing a saved match never waits for a
        // write. Above zero, the latest save failed
        private volatile int failuresInARow;
    }

    /**
     * @param alertThreshold how many saves of a match must fail in a row before the user is warned
     */
    public MatchSaver(MatchStore store,
                      @Value("${subtletungsten.save-failure-alert-threshold:10}") int alertThreshold) {
        Preconditions.checkArgument(alertThreshold >= 1,
                "subtletungsten.save-failure-alert-threshold must be at least 1, not %s", alertThreshold);
        this.store = store;
        this.alertThreshold = alertThreshold;
    }

    /**
     * Saves the match as {@code snapshot} describes it. The snapshot is taken while holding the match's save lock, and
     * the lock is kept until it has been written, so an older snapshot can't overwrite a newer one. A caller mustn't
     * hold the match's or an innings' lock, as {@code snapshot} may take the innings'.
     */
    void save(UUID clientId, long matchId, Supplier<MatchStore.StoredMatch> snapshot) {
        Saves match = saves.computeIfAbsent(new Key(clientId, matchId), _ -> new Saves());
        synchronized (match) {
            write(match, matchId, snapshot);
        }
    }

    /**
     * Saves the match again if its last save failed, and otherwise does nothing. A retry is a save like any other, so
     * one that fails adds to the failures in a row. The same rules about locks apply as for {@link #save}.
     */
    void retry(UUID clientId, long matchId, Supplier<MatchStore.StoredMatch> snapshot) {
        Saves match = saves.get(new Key(clientId, matchId));
        // Checked before taking the lock too, so that looking at a saved match never waits for a write
        if (match == null || match.failuresInARow == 0) {
            return;
        }
        synchronized (match) {
            // Another save may have succeeded while this one waited for the lock
            if (match.failuresInARow > 0) {
                write(match, matchId, snapshot);
            }
        }
    }

    /**
     * Call it while holding the match's save lock.
     */
    private void write(Saves match, long matchId, Supplier<MatchStore.StoredMatch> snapshot) {
        try {
            store.write(snapshot.get());
            match.failuresInARow = 0;
        } catch (RuntimeException e) {
            match.failuresInARow++;
            logger.warn("Couldn't save match {}; failed saves in a row: {}", matchId, match.failuresInARow, e);
        }
    }

    /**
     * @return what to tell the user if enough of the match's saves have failed in a row, otherwise {@code null}
     */
    String warning(UUID clientId, long matchId) {
        Saves match = saves.get(new Key(clientId, matchId));
        return match != null && match.failuresInARow >= alertThreshold ? NOT_SAVED : null;
    }
}
