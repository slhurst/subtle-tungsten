package org.merrihurst.career.store;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Where careers are kept between runs of the app, a few to each client. Each is listed for its client ({@link StoredCareer}), and
 * kept as snapshots of the whole world, of which the latest is the truth and the few before it are for going back after
 * a mistake, and as the history of every fixture played, which is only ever added to and never replayed to rebuild the
 * world. The snapshots and the history are found by the career's {@link StoredCareer#key()}.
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
        public List<StoredCareer> careers(String clientId) {
            return List.of();
        }

        @Override
        public void opened(String clientId, UUID careerId, long lastPlayed) {
        }

        @Override
        public Optional<StoredSnapshot> latest(String key) {
            return Optional.empty();
        }

        @Override
        public void save(String clientId, StoredCareer career, StoredSnapshot snapshot, List<StoredResult> results) {
        }

        @Override
        public List<StoredResult> results(String key, int season) {
            return List.of();
        }

        @Override
        public List<StoredResult> allResults(String key) {
            return List.of();
        }

        @Override
        public List<Long> fixtures(String key) {
            return List.of();
        }

        @Override
        public Optional<StoredResult> result(String key, long fixtureId) {
            return Optional.empty();
        }

        @Override
        public void delete(String clientId, StoredCareer career) {
        }
    };

    /**
     * A career as its client's list has it: enough to tell it from the others without reading its world.
     *
     * @param id            the career's own id, which its pages name it by
     * @param key           what its snapshots and results are kept under. It's the id, but for a career from before a
     *                      client could have several, whose rows are under the client's id. That is the client's only
     *                      credential, so a key is never shown to anyone
     * @param manager       the user's name, or {@code null} if the save is of another version, which can't be read
     * @param club          the side the user manages, or {@code null} if they're without one
     * @param lastPlayed    when it was last opened or changed, in milliseconds since 1970, or 0 if that isn't known.
     *                      The client's current career is the latest, so no two of a client's are the same but at 0
     * @param formatVersion the version of the format its latest snapshot is in
     * @param matches       the ids of the client's matches that its fixtures of the week are being played in
     */
    record StoredCareer(UUID id, String key, String manager, Integer club, long lastPlayed, int season, int week,
                        int formatVersion, List<Long> matches) {
        public StoredCareer {
            matches = List.copyOf(matches);
        }

        /**
         * @return the same career, opened at this time
         */
        public StoredCareer openedAt(long time) {
            return new StoredCareer(id, key, manager, club, time, season, week, formatVersion, matches);
        }
    }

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
     * @return the client's careers, in no particular order. One from before careers were listed is listed now
     * @throws CareerStoreException if they can't be read
     */
    List<StoredCareer> careers(String clientId);

    /**
     * Records that the career was opened, which makes it the client's latest.
     *
     * @throws CareerStoreException if it can't be written
     */
    void opened(String clientId, UUID careerId, long lastPlayed);

    /**
     * @return the career's latest snapshot, if it has one
     * @throws CareerStoreException if it can't be read
     */
    Optional<StoredSnapshot> latest(String key);

    /**
     * Stores the career's place in the client's list, a snapshot and the fixtures played since the last one, in one
     * transaction, then drops the snapshots that are no longer kept. A fixture already stored is left as it was.
     *
     * @throws CareerStoreException if it can't be written, in which case none of it is
     */
    void save(String clientId, StoredCareer career, StoredSnapshot snapshot, List<StoredResult> results);

    /**
     * @return the season's fixtures, in the order they were stored
     */
    List<StoredResult> results(String key, int season);

    /**
     * @return every fixture stored for the career, in the order they were stored
     */
    List<StoredResult> allResults(String key);

    /**
     * @return the ids of every fixture stored for the career, without reading the results
     */
    List<Long> fixtures(String key);

    /**
     * @return the fixture's result, if it has been stored
     */
    Optional<StoredResult> result(String key, long fixtureId);

    /**
     * Forgets one of the client's careers and everything kept of it, leaving the others alone.
     */
    void delete(String clientId, StoredCareer career);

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
