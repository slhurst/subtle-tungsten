package org.merrihurst.subtletungsten.persistence;

import java.util.List;
import java.util.Optional;

/**
 * Where careers are kept between runs of the app, keyed by client like matches are. A client has one career. It's kept
 * as snapshots of the whole world, of which the latest is the truth and the few before it are for going back after a
 * mistake, and as the history of every fixture played, which is only ever added to and never replayed to rebuild the
 * world.
 */
public interface CareerStore {

    /**
     * How many weeks' snapshots are kept, besides the first of each season.
     */
    int RECENT_SNAPSHOTS = 4;

    /**
     * How many seasons' starting snapshots are kept, the latest ones. Each is the whole world, so a long career would
     * otherwise grow the file for ever.
     */
    int SEASON_STARTS = 10;

    /**
     * Keeps nothing, for when careers needn't outlast the process, e.g. in a test.
     */
    CareerStore NONE = new CareerStore() {
        @Override
        public Optional<StoredSnapshot> latest(String clientId) {
            return Optional.empty();
        }

        @Override
        public void save(String clientId, StoredSnapshot snapshot, List<StoredResult> results) {
        }

        @Override
        public List<StoredResult> results(String clientId, int season) {
            return List.of();
        }

        @Override
        public List<StoredResult> allResults(String clientId) {
            return List.of();
        }

        @Override
        public Optional<StoredResult> result(String clientId, long fixtureId) {
            return Optional.empty();
        }

        @Override
        public void delete(String clientId) {
        }
    };

    /**
     * @param seasonStart whether it's the first of its season, which is kept for good
     * @param data        the world, as {@code CareerMapper} encodes it
     */
    record StoredSnapshot(int season, int week, boolean seasonStart, int formatVersion, String data) {
    }

    /**
     * A fixture's summary.
     *
     * @param json the result with every player's figures, as {@code CareerMapper} encodes it
     */
    record StoredResult(long fixtureId, int season, int week, int formatVersion, String json) {
    }

    /**
     * @return the career's latest snapshot, if it has one
     * @throws CareerStoreException if it can't be read
     */
    Optional<StoredSnapshot> latest(String clientId);

    /**
     * Stores a snapshot and the fixtures played since the last one, in one transaction, then drops the snapshots that
     * are no longer kept. A fixture already stored is left as it was.
     *
     * @throws CareerStoreException if it can't be written, in which case none of it is
     */
    void save(String clientId, StoredSnapshot snapshot, List<StoredResult> results);

    /**
     * @return the season's fixtures, in the order they were stored
     */
    List<StoredResult> results(String clientId, int season);

    /**
     * @return every fixture stored for the client's career, in the order they were stored
     */
    List<StoredResult> allResults(String clientId);

    /**
     * @return the fixture's result, if it has been stored
     */
    Optional<StoredResult> result(String clientId, long fixtureId);

    /**
     * Forgets the client's career, which starting another does.
     */
    void delete(String clientId);

    /**
     * Thrown when the store can't be used.
     */
    final class CareerStoreException extends RuntimeException {
        public CareerStoreException(String message, Throwable cause) {
            super(message, cause);
        }

        public CareerStoreException(String message) {
            super(message);
        }
    }
}
