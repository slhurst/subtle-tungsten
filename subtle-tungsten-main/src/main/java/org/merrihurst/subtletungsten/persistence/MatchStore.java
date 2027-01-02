package org.merrihurst.subtletungsten.persistence;

import java.util.List;
import java.util.Objects;

/**
 * Where matches are kept between runs of the app. A match is kept as a row of its own, a row for each innings and a
 * row for each completed over, so that saving a change only writes what's new: the match, its latest inningses and
 * their latest overs. The rest of a long match is left as it was.
 */
public interface MatchStore {

    /**
     * Keeps nothing, for when matches needn't outlast the process, e.g. in a test.
     */
    MatchStore NONE = new MatchStore() {
        @Override
        public List<StoredMatch> load(String clientId) {
            return List.of();
        }

        @Override
        public void write(StoredMatch match) {
        }

        @Override
        public void delete(String clientId, long matchId) {
        }
    };

    /**
     * A match's rows, or some of them. The values are as stored, unchecked, so that a damaged match can be told apart
     * from the rest.
     *
     * @param clientId      the client whose match it is
     * @param matchId       the match's id, which is only unique for its client
     * @param formToken     identifies the form that started the match, or {@code null} if it wasn't started by one
     * @param formatVersion the version of the format the JSON is in
     * @param json          the match without its inningses, as {@link MatchMapper} encodes it
     * @param inningses     in the order played. When loaded, all of them; when written, only those that may have
     *                      changed, as the rest are left as they are
     */
    record StoredMatch(String clientId, long matchId, String formToken, int formatVersion, String json,
                       List<StoredInnings> inningses) {
        public StoredMatch {
            inningses = List.copyOf(inningses);
        }

        /**
         * @param before how much of the match was stored before this was written
         * @return how much of the match is stored once this has been
         */
        public Progress after(Progress before) {
            if (inningses.isEmpty()) {
                return before;
            }
            StoredInnings last = inningses.getLast();
            if (!last.overs().isEmpty()) {
                return new Progress(last.index(), last.overs().getLast().index() + 1);
            }
            // No new overs, so the latest innings has as many as were stored before, or none if it's new
            return new Progress(last.index(), last.index() == before.innings() ? before.overs() : 0);
        }
    }

    /**
     * An innings' row, and some or all of its overs.
     *
     * @param index from 0, in the order played
     * @param json  the innings without its overs, as {@link MatchMapper} encodes it
     * @param overs in the order bowled. When loaded, all of them; when written, only those not stored yet
     */
    record StoredInnings(int index, String json, List<StoredOver> overs) {
        public StoredInnings {
            overs = List.copyOf(overs);
        }
    }

    /**
     * A completed over's row. An over doesn't change once it's complete, so it's only written once, unless a save
     * fails.
     *
     * @param index from 0 within its innings, in the order bowled
     */
    record StoredOver(int index, String json) {
        public StoredOver {
            Objects.requireNonNull(json, "json");
        }
    }

    /**
     * How much of a match is stored: every innings before {@code innings} in full, and the first {@code overs} overs
     * of that innings. A match only ever grows, by adding overs to its latest innings and adding inningses, so that's
     * enough to know which rows a save must write.
     */
    record Progress(int innings, int overs) {

        /**
         * Nothing is stored, so the whole match must be written.
         */
        public static final Progress NOTHING = new Progress(0, 0);
    }

    /**
     * @return every match stored for the client
     * @throws MatchStoreException if they can't be read
     */
    List<StoredMatch> load(String clientId);

    /**
     * Stores the match's row, and the rows of the inningses and overs given, replacing any already stored with the
     * same ids. Rows not given are left as they are. It's all or nothing: if it fails, none of it is stored.
     *
     * @throws MatchStoreException if it can't be written
     */
    void write(StoredMatch match);

    /**
     * Forgets the match, its inningses and its overs, if it's stored.
     *
     * @throws MatchStoreException if it can't be written, in which case all of it is kept
     */
    void delete(String clientId, long matchId);

    /**
     * Thrown when the store can't be used.
     */
    final class MatchStoreException extends RuntimeException {
        public MatchStoreException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
