package org.merrihurst.subtletungsten.persistence;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Keeps matches in a SQLite file of their own, outside the jar, so the static data can stay read-only and rebuildable.
 * A match has a row in {@code stored_match}, each of its inningses one in {@code stored_innings} and each of their
 * overs one in {@code stored_over}.
 * <p>
 * It uses plain JDBC and isn't exposed as a {@code DataSource}, which would get in the way of Spring Boot setting up
 * the static data's. Every match is saved after every change, so it keeps one connection open rather than opening one,
 * and reading the schema, for each save. If a call fails, that connection is closed and the next call opens a
 * new one, so a broken connection is never used twice. Calls take turns, as SQLite only lets one write at a time and
 * a JDBC connection isn't meant to be shared by threads at once.
 * <p>
 * The file is in write-ahead-log mode with {@code synchronous=NORMAL}, so a save appends to the log instead of
 * rewriting pages in place, and waits for the disk only at checkpoints rather than at every commit. A crash of the app
 * loses nothing; a power cut can lose the last few saves, but never corrupts the file. Each save is one transaction,
 * so a match comes back as it was after one of its saves, just perhaps not the last. SQLite can't use the log on a network
 * filesystem, so the file belongs on a local disk; elsewhere it falls back to its usual journal, and a warning is logged.
 * <p>
 * As the connection stays open, the file must not be deleted or replaced while the app is running: the store would
 * carry on writing to the file it opened, and what it wrote would be lost.
 */
@Component
public class SqliteMatchStore implements MatchStore, AutoCloseable {

    /**
     * How long a call waits for the file to be unlocked, e.g. by a tool reading it, before giving up.
     */
    static final int BUSY_TIMEOUT_MILLIS = 5_000;

    private static final Logger logger = LoggerFactory.getLogger(SqliteMatchStore.class);

    /**
     * Opens a connection to the file. It's only replaced in tests, which need to break a connection.
     */
    @FunctionalInterface
    interface Opener {
        Connection open(String url) throws SQLException;
    }

    private final Path file;
    private final Opener opener;
    // Guarded by this. Null when no connection is open, e.g. after a failure, until the next call opens one
    private Connection connection;

    /**
     * Creates the file, and the directory it's in, if they aren't there yet.
     *
     * @throws MatchStoreException if that can't be done, or the file isn't a database. That stops the app starting:
     *                             carrying on without the matches already saved would give new ones their ids, and
     *                             overwrite them
     */
    @Autowired
    public SqliteMatchStore(@Value("${subtletungsten.matches-db}") String file) {
        this(file, DriverManager::getConnection);
    }

    SqliteMatchStore(String file, Opener opener) {
        this.file = Path.of(file).toAbsolutePath();
        this.opener = opener;
        // A root path has no parent directory to create, and then the file is at the top of the filesystem already
        Path directory = this.file.getParent();
        try {
            if (directory != null) {
                Files.createDirectories(directory);
            }
        } catch (IOException e) {
            throw new MatchStoreException("Can't create the directory for the matches database " + this.file, e);
        }
        try {
            run(connection -> inTransaction(connection, () -> {
                createTables(connection);
                upgradeVersion1(connection);
                return null;
            }));
        } catch (SQLException e) {
            throw new MatchStoreException("Can't open the matches database " + this.file, e);
        }
    }

    private static void createTables(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS stored_match (
                        client_id TEXT NOT NULL,
                        match_id INTEGER NOT NULL,
                        form_token TEXT,
                        format_version INTEGER NOT NULL,
                        json TEXT NOT NULL,
                        PRIMARY KEY (client_id, match_id)
                    )""");
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS stored_innings (
                        client_id TEXT NOT NULL,
                        match_id INTEGER NOT NULL,
                        innings_index INTEGER NOT NULL,
                        json TEXT NOT NULL,
                        PRIMARY KEY (client_id, match_id, innings_index)
                    )""");
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS stored_over (
                        client_id TEXT NOT NULL,
                        match_id INTEGER NOT NULL,
                        innings_index INTEGER NOT NULL,
                        over_index INTEGER NOT NULL,
                        json TEXT NOT NULL,
                        PRIMARY KEY (client_id, match_id, innings_index, over_index)
                    )""");
        }
    }

    /**
     * Moves the matches saved in version 1, a row each in {@code saved_match}, into the current tables. A match that
     * can't be moved, because it can't be read, is left where it is and tried again at the next start, and the old
     * table goes once it's empty. {@link #load} still returns what's left, so that its ids stay taken. To give up
     * on such a match, delete its row from {@code saved_match} while the app is stopped.
     */
    private void upgradeVersion1(Connection connection) throws SQLException {
        if (!hasVersion1Table(connection)) {
            return;
        }
        List<StoredMatch> old = loadVersion1(connection);
        int moved = 0;
        for (StoredMatch match : old) {
            StoredMatch upgraded;
            try {
                upgraded = MatchMapper.upgrade(match);
            } catch (RuntimeException e) {
                logger.error("Can't move saved match {} to the current format, so it's left as it is",
                        match.matchId(), e);
                continue;
            }
            insert(connection, upgraded);
            try (PreparedStatement delete = connection.prepareStatement(
                    "DELETE FROM saved_match WHERE client_id = ? AND match_id = ?")) {
                delete.setString(1, match.clientId());
                delete.setLong(2, match.matchId());
                delete.executeUpdate();
            }
            moved++;
        }
        if (moved == old.size()) {
            try (Statement statement = connection.createStatement()) {
                statement.execute("DROP TABLE saved_match");
            }
        }
        logger.info("Moved {} of {} saved matches to the current format", moved, old.size());
    }

    private static boolean hasVersion1Table(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement(); ResultSet rows = statement.executeQuery(
                "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'saved_match'")) {
            return rows.next();
        }
    }

    private static List<StoredMatch> loadVersion1(Connection connection) throws SQLException {
        return loadVersion1(connection, null);
    }

    /**
     * @param clientId {@code null} for every client's matches
     */
    private static List<StoredMatch> loadVersion1(Connection connection, String clientId) throws SQLException {
        String sql = "SELECT client_id, match_id, form_token, format_version, json FROM saved_match"
                + (clientId == null ? "" : " WHERE client_id = ?");
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            if (clientId != null) {
                statement.setString(1, clientId);
            }
            try (ResultSet rows = statement.executeQuery()) {
                List<StoredMatch> matches = new ArrayList<>();
                while (rows.next()) {
                    matches.add(new StoredMatch(rows.getString(1), rows.getLong(2), rows.getString(3),
                            rows.getInt(4), rows.getString(5), List.of()));
                }
                return matches;
            }
        }
    }

    @Override
    public List<StoredMatch> load(String clientId) {
        try {
            // One transaction, so the three tables are read as they were at one moment
            return run(connection -> inTransaction(connection, () -> load(connection, clientId)));
        } catch (SQLException e) {
            throw new MatchStoreException("Can't read the matches database " + file, e);
        }
    }

    /**
     * An innings being put together from its rows. Its JSON is {@code null} if there are overs but no innings row,
     * which the mapper refuses.
     */
    private static final class LoadedInnings {
        private final int index;
        private String json;
        private final List<StoredOver> overs = new ArrayList<>();

        LoadedInnings(int index) {
            this.index = index;
        }

        StoredInnings stored() {
            return new StoredInnings(index, json, overs);
        }
    }

    private static List<StoredMatch> load(Connection connection, String clientId) throws SQLException {
        Map<Long, StoredMatch> matches = new LinkedHashMap<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT match_id, form_token, format_version, json FROM stored_match WHERE client_id = ?")) {
            statement.setString(1, clientId);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    matches.put(rows.getLong(1), new StoredMatch(clientId, rows.getLong(1), rows.getString(2),
                            rows.getInt(3), rows.getString(4), List.of()));
                }
            }
        }
        // Kept in index order, so a match's inningses, and an innings' overs, are listed in the order played
        Map<Long, SortedMap<Integer, LoadedInnings>> inningses = new HashMap<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT match_id, innings_index, json FROM stored_innings WHERE client_id = ?")) {
            statement.setString(1, clientId);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    innings(inningses, rows).json = rows.getString(3);
                }
            }
        }
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT match_id, innings_index, over_index, json FROM stored_over WHERE client_id = ?
                ORDER BY match_id, innings_index, over_index""")) {
            statement.setString(1, clientId);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    innings(inningses, rows).overs.add(new StoredOver(rows.getInt(3), rows.getString(4)));
                }
            }
        }
        List<StoredMatch> loaded = new ArrayList<>();
        matches.forEach((id, match) -> loaded.add(new StoredMatch(clientId, id, match.formToken(),
                match.formatVersion(), match.json(),
                inningses.getOrDefault(id, new TreeMap<>()).values().stream().map(LoadedInnings::stored).toList())));
        if (hasVersion1Table(connection)) {
            loaded.addAll(loadVersion1(connection, clientId));
        }
        return loaded;
    }

    /**
     * @param rows at a row whose first two columns are the match id and innings index
     */
    private static LoadedInnings innings(Map<Long, SortedMap<Integer, LoadedInnings>> inningses, ResultSet rows)
            throws SQLException {
        return inningses.computeIfAbsent(rows.getLong(1), _ -> new TreeMap<>())
                .computeIfAbsent(rows.getInt(2), LoadedInnings::new);
    }

    @Override
    public void write(StoredMatch match) {
        try {
            run(connection -> inTransaction(connection, () -> {
                insert(connection, match);
                return null;
            }));
        } catch (SQLException e) {
            throw new MatchStoreException("Can't write to the matches database " + file, e);
        }
    }

    private static void insert(Connection connection, StoredMatch match) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO stored_match (client_id, match_id, form_token, format_version, json) VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (client_id, match_id) DO UPDATE SET form_token = excluded.form_token,
                    format_version = excluded.format_version, json = excluded.json""")) {
            statement.setString(1, match.clientId());
            statement.setLong(2, match.matchId());
            statement.setString(3, match.formToken());
            statement.setInt(4, match.formatVersion());
            statement.setString(5, match.json());
            statement.executeUpdate();
        }
        try (PreparedStatement inningses = connection.prepareStatement("""
                INSERT INTO stored_innings (client_id, match_id, innings_index, json) VALUES (?, ?, ?, ?)
                ON CONFLICT (client_id, match_id, innings_index) DO UPDATE SET json = excluded.json""");
             PreparedStatement overs = connection.prepareStatement("""
                     INSERT INTO stored_over (client_id, match_id, innings_index, over_index, json)
                     VALUES (?, ?, ?, ?, ?)
                     ON CONFLICT (client_id, match_id, innings_index, over_index) DO UPDATE SET json = excluded.json""")) {
            for (StoredInnings innings : match.inningses()) {
                inningses.setString(1, match.clientId());
                inningses.setLong(2, match.matchId());
                inningses.setInt(3, innings.index());
                inningses.setString(4, innings.json());
                inningses.executeUpdate();
                for (StoredOver over : innings.overs()) {
                    overs.setString(1, match.clientId());
                    overs.setLong(2, match.matchId());
                    overs.setInt(3, innings.index());
                    overs.setInt(4, over.index());
                    overs.setString(5, over.json());
                    overs.executeUpdate();
                }
            }
        }
    }

    @FunctionalInterface
    private interface Step<T> {
        T run() throws SQLException;
    }

    /**
     * Runs {@code step} as one transaction. If it fails, it's rolled back here rather than left to {@link #run} closing
     * the connection, so the connection is left as it was found either way.
     */
    private static <T> T inTransaction(Connection connection, Step<T> step) throws SQLException {
        connection.setAutoCommit(false);
        try {
            T result = step.run();
            connection.commit();
            return result;
        } catch (SQLException | RuntimeException e) {
            try {
                connection.rollback();
            } catch (SQLException rollback) {
                e.addSuppressed(rollback);
            }
            throw e;
        } finally {
            connection.setAutoCommit(true);
        }
    }

    /**
     * Closes the connection, which Spring does when the app stops. The last connection to close also folds the log back
     * into the file and deletes it, so the file can normally be copied on its own. If something else has the file open
     * then, the log stays, which is harmless: SQLite folds it in the next time the file is opened. A call after this
     * opens a new connection.
     */
    @Override
    public synchronized void close() {
        discard();
    }

    @FunctionalInterface
    private interface Work<T> {
        T on(Connection connection) throws SQLException;
    }

    /**
     * Does {@code work} on the open connection, opening one first if need be. If anything fails the connection is
     * closed, as there's no telling what state it has been left in. That includes a timeout waiting for a lock, which
     * leaves the connection healthy, but telling the failures apart isn't worth it when reopening costs so little.
     */
    private synchronized <T> T run(Work<T> work) throws SQLException {
        try {
            if (connection == null) {
                connection = open();
            }
            return work.on(connection);
        } catch (SQLException e) {
            discard();
            throw e;
        }
    }

    private Connection open() throws SQLException {
        Connection opened = opener.open("jdbc:sqlite:" + file);
        try (Statement statement = opened.createStatement()) {
            // The busy timeout comes first, so that the others wait for a lock too
            statement.execute("PRAGMA busy_timeout = " + BUSY_TIMEOUT_MILLIS);
            // Kept in the file, so this only changes it the first time. It's also the first statement that reads the
            // file, so it's what fails if the file isn't a database, before anything has been written to it.
            //
            // SQLite answers with the mode it ended up in rather than failing when it can't use the log, so that's
            // checked, as saves would carry on but be slower
            try (ResultSet mode = statement.executeQuery("PRAGMA journal_mode = WAL")) {
                String journalMode = mode.getString(1);
                if (!"wal".equalsIgnoreCase(journalMode)) {
                    logger.warn("The matches database {} can't use a write-ahead log, so it's in {} mode", file,
                            journalMode);
                }
            }
            // Applies to this connection only, so it's set every time one is opened
            statement.execute("PRAGMA synchronous = NORMAL");
            return opened;
        } catch (SQLException e) {
            closeQuietly(opened);
            throw e;
        }
    }

    private void discard() {
        if (connection != null) {
            closeQuietly(connection);
            connection = null;
        }
    }

    private void closeQuietly(Connection toClose) {
        try {
            toClose.close();
        } catch (SQLException e) {
            // There's nothing more to do with a connection that won't close, and whatever was being done has already
            // failed or finished
            logger.warn("Couldn't close a connection to the matches database {}", file, e);
        }
    }
}
