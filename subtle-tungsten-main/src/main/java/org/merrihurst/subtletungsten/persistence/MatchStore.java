package org.merrihurst.subtletungsten.persistence;

import java.util.List;

/**
 * Where matches are kept between runs of the app, a row to each match.
 */
public interface MatchStore {

    /**
     * Keeps nothing, for when matches needn't outlast the process, e.g. in a test.
     */
    MatchStore NONE = new MatchStore() {
        @Override
        public List<StoredMatch> loadAll() {
            return List.of();
        }

        @Override
        public void write(StoredMatch match) {
        }
    };

    /**
     * A match's row. The values are as stored, unchecked, so that a damaged row can be told apart from the rest.
     *
     * @param clientId      the client whose match it is
     * @param matchId       the match's id, which is only unique for its client
     * @param formToken     identifies the form that started the match, or {@code null} if it wasn't started by one
     * @param formatVersion the version of the format {@code json} is in
     * @param json          the match, as {@link MatchMapper} encodes it
     */
    record StoredMatch(String clientId, long matchId, String formToken, int formatVersion, String json) {
    }

    /**
     * @return every match stored
     * @throws MatchStoreException if they can't be read
     */
    List<StoredMatch> loadAll();

    /**
     * Stores the match, replacing the client's match of the same id if there is one.
     *
     * @throws MatchStoreException if it can't be written
     */
    void write(StoredMatch match);

    /**
     * Thrown when the store can't be used.
     */
    final class MatchStoreException extends RuntimeException {
        public MatchStoreException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
