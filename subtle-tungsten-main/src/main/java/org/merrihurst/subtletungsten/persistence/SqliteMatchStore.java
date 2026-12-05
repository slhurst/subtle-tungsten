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
import java.util.List;

/**
 * Keeps matches in a SQLite file of their own, outside the jar, so the static data can stay read-only and rebuildable.
 * <p>
 * It uses plain JDBC and isn't exposed as a {@code DataSource}, which would get in the way of Spring Boot setting up
 * the static data's. Every match is saved after every change, so it keeps one connection open rather than opening one,
 * and reading the schema, for each save. If a call fails, that connection is closed and the next call opens a
 * new one, so a broken connection is never used twice. Calls take turns, as SQLite only lets one write at a time and
 * a JDBC connection isn't meant to be shared by threads at once.
 * <p>
 * The file is in write-ahead-log mode with {@code synchronous=NORMAL}, so a save appends to the log instead of
 * rewriting pages in place, and waits for the disk only at checkpoints rather than at every commit. A crash of the app
 * loses nothing; a power cut can lose the last few saves, but never corrupts the file. That's a fair trade, as a save
 * that's lost is replaced by the next one, which writes the whole match. SQLite can't use the log on a network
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
        try {
            Files.createDirectories(this.file.getParent());
        } catch (IOException e) {
            throw new MatchStoreException("Can't create the directory for the matches database " + this.file, e);
        }
        try {
            run(connection -> {
                try (Statement statement = connection.createStatement()) {
                    statement.execute("""
                            CREATE TABLE IF NOT EXISTS saved_match (
                                client_id TEXT NOT NULL,
                                match_id INTEGER NOT NULL,
                                form_token TEXT,
                                format_version INTEGER NOT NULL,
                                json TEXT NOT NULL,
                                PRIMARY KEY (client_id, match_id)
                            )""");
                }
                return null;
            });
        } catch (SQLException e) {
            throw new MatchStoreException("Can't open the matches database " + this.file, e);
        }
    }

    @Override
    public List<StoredMatch> loadAll() {
        try {
            return run(connection -> {
                try (Statement statement = connection.createStatement(); ResultSet rows = statement.executeQuery(
                        "SELECT client_id, match_id, form_token, format_version, json FROM saved_match")) {
                    List<StoredMatch> matches = new ArrayList<>();
                    while (rows.next()) {
                        matches.add(new StoredMatch(rows.getString(1), rows.getLong(2), rows.getString(3),
                                rows.getInt(4), rows.getString(5)));
                    }
                    return matches;
                }
            });
        } catch (SQLException e) {
            throw new MatchStoreException("Can't read the matches database " + file, e);
        }
    }

    @Override
    public void write(StoredMatch match) {
        try {
            run(connection -> {
                try (PreparedStatement statement = connection.prepareStatement("""
                        INSERT INTO saved_match (client_id, match_id, form_token, format_version, json)
                        VALUES (?, ?, ?, ?, ?)
                        ON CONFLICT (client_id, match_id) DO UPDATE SET form_token = excluded.form_token,
                            format_version = excluded.format_version, json = excluded.json""")) {
                    statement.setString(1, match.clientId());
                    statement.setLong(2, match.matchId());
                    statement.setString(3, match.formToken());
                    statement.setInt(4, match.formatVersion());
                    statement.setString(5, match.json());
                    statement.executeUpdate();
                }
                return null;
            });
        } catch (SQLException e) {
            throw new MatchStoreException("Can't write to the matches database " + file, e);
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
