package org.merrihurst.subtletungsten.persistence;

import org.merrihurst.career.store.CareerStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Keeps careers in a SQLite file of their own, beside the matches' and likewise outside the jar. A career is saved
 * after each Continue, not after every change, so a connection is opened for each call rather than kept: saves are
 * a few a minute, and nothing here is left in a state a failed call could leave broken.
 * <p>
 * The file is in write-ahead-log mode, as the matches' is, and each call is one transaction.
 */
@Component
public class SqliteCareerStore implements CareerStore {

    static final int BUSY_TIMEOUT_MILLIS = 5_000;

    private static final Logger logger = LoggerFactory.getLogger(SqliteCareerStore.class);

    private final String url;
    private final Path file;

    /**
     * Creates the file, and the directory it's in, if they aren't there yet.
     *
     * @throws CareerStoreException if that can't be done, which stops the app starting
     */
    public SqliteCareerStore(@Value("${subtletungsten.careers-db}") String file) {
        this.file = Path.of(file).toAbsolutePath();
        this.url = "jdbc:sqlite:" + this.file;
        Path directory = this.file.getParent();
        try {
            if (directory != null) {
                Files.createDirectories(directory);
            }
        } catch (IOException e) {
            throw new CareerStoreException("Can't create the directory for the careers database " + this.file, e);
        }
        try (Connection connection = open(); Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS career_snapshot (
                        client_id TEXT NOT NULL,
                        seq INTEGER NOT NULL,
                        season INTEGER NOT NULL,
                        week INTEGER NOT NULL,
                        season_start INTEGER NOT NULL,
                        format_version INTEGER NOT NULL,
                        data TEXT NOT NULL,
                        PRIMARY KEY (client_id, seq)
                    )""");
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS career_result (
                        client_id TEXT NOT NULL,
                        fixture_id INTEGER NOT NULL,
                        season INTEGER NOT NULL,
                        week INTEGER NOT NULL,
                        format_version INTEGER NOT NULL,
                        json TEXT NOT NULL,
                        PRIMARY KEY (client_id, fixture_id)
                    )""");
            statement.execute("CREATE INDEX IF NOT EXISTS career_snapshot_season ON career_snapshot (client_id, season)");
            // The two prune queries pick a client's snapshots of one kind by seq, so this gives them the order for free
            statement.execute("CREATE INDEX IF NOT EXISTS career_snapshot_kind ON career_snapshot "
                    + "(client_id, season_start, seq)");
            statement.execute("CREATE INDEX IF NOT EXISTS career_result_season ON career_result (client_id, season)");
        } catch (SQLException e) {
            throw new CareerStoreException("Can't open the careers database " + this.file, e);
        }
    }

    private Connection open() throws SQLException {
        Connection connection = DriverManager.getConnection(url);
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA busy_timeout = " + BUSY_TIMEOUT_MILLIS);
            try (ResultSet mode = statement.executeQuery("PRAGMA journal_mode = WAL")) {
                String journalMode = mode.getString(1);
                if (!"wal".equalsIgnoreCase(journalMode)) {
                    logger.warn("The careers database {} can't use a write-ahead log, so it's in {} mode", file,
                            journalMode);
                }
            }
            statement.execute("PRAGMA synchronous = NORMAL");
            return connection;
        } catch (SQLException e) {
            connection.close();
            throw e;
        }
    }

    @Override
    public Optional<StoredSnapshot> latest(String clientId) {
        try (Connection connection = open(); PreparedStatement statement = connection.prepareStatement("""
                SELECT season, week, season_start, format_version, data FROM career_snapshot
                WHERE client_id = ? ORDER BY seq DESC LIMIT 1""")) {
            statement.setString(1, clientId);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next()
                        ? Optional.of(new StoredSnapshot(rows.getInt(1), rows.getInt(2), rows.getInt(3) != 0,
                        rows.getInt(4), rows.getString(5)))
                        : Optional.empty();
            }
        } catch (SQLException e) {
            throw new CareerStoreException("Can't read the careers database " + file, e);
        }
    }

    @Override
    public void save(String clientId, StoredSnapshot snapshot, List<StoredResult> results) {
        try (Connection connection = open()) {
            inTransaction(connection, () -> insert(connection, clientId, snapshot, results));
        } catch (SQLException e) {
            throw new CareerStoreException("Can't write to the careers database " + file, e);
        }
    }

    private static void insert(Connection connection, String clientId, StoredSnapshot snapshot,
                               List<StoredResult> results) throws SQLException {
        int seq;
        try (PreparedStatement next = connection.prepareStatement(
                "SELECT COALESCE(MAX(seq), 0) + 1 FROM career_snapshot WHERE client_id = ?")) {
            next.setString(1, clientId);
            try (ResultSet rows = next.executeQuery()) {
                rows.next();
                seq = rows.getInt(1);
            }
        }
        try (PreparedStatement insert = connection.prepareStatement("""
                INSERT INTO career_snapshot (client_id, seq, season, week, season_start, format_version, data)
                VALUES (?, ?, ?, ?, ?, ?, ?)""")) {
            insert.setString(1, clientId);
            insert.setInt(2, seq);
            insert.setInt(3, snapshot.season());
            insert.setInt(4, snapshot.week());
            insert.setInt(5, snapshot.seasonStart() ? 1 : 0);
            insert.setInt(6, snapshot.formatVersion());
            insert.setString(7, snapshot.data());
            insert.executeUpdate();
        }
        try (PreparedStatement insert = connection.prepareStatement("""
                INSERT OR IGNORE INTO career_result (client_id, fixture_id, season, week, format_version, json)
                VALUES (?, ?, ?, ?, ?, ?)""")) {
            for (StoredResult result : results) {
                insert.setString(1, clientId);
                insert.setLong(2, result.fixtureId());
                insert.setInt(3, result.season());
                insert.setInt(4, result.week());
                insert.setInt(5, result.formatVersion());
                insert.setString(6, result.json());
                insert.executeUpdate();
            }
        }
        try (PreparedStatement prune = connection.prepareStatement("""
                DELETE FROM career_snapshot WHERE client_id = ? AND season_start = 0 AND seq NOT IN (
                    SELECT seq FROM career_snapshot WHERE client_id = ? AND season_start = 0
                    ORDER BY seq DESC LIMIT ?)""")) {
            prune.setString(1, clientId);
            prune.setString(2, clientId);
            prune.setInt(3, RECENT_SNAPSHOTS);
            prune.executeUpdate();
        }
        try (PreparedStatement prune = connection.prepareStatement("""
                DELETE FROM career_snapshot WHERE client_id = ? AND season_start = 1 AND seq NOT IN (
                    SELECT seq FROM career_snapshot WHERE client_id = ? AND season_start = 1
                    ORDER BY seq DESC LIMIT ?)""")) {
            prune.setString(1, clientId);
            prune.setString(2, clientId);
            prune.setInt(3, SEASON_STARTS);
            prune.executeUpdate();
        }
    }

    @Override
    public List<StoredResult> results(String clientId, int season) {
        return results(clientId, OptionalInt.of(season));
    }

    @Override
    public List<StoredResult> allResults(String clientId) {
        return results(clientId, OptionalInt.empty());
    }

    private List<StoredResult> results(String clientId, OptionalInt season) {
        // A condition of its own rather than an optional one, so that a season's results are found by its index
        String ofSeason = season.isPresent() ? " AND season = ?" : "";
        try (Connection connection = open(); PreparedStatement statement = connection.prepareStatement(
                "SELECT fixture_id, season, week, format_version, json FROM career_result WHERE client_id = ?"
                        + ofSeason + " ORDER BY rowid")) {
            statement.setString(1, clientId);
            if (season.isPresent()) {
                statement.setInt(2, season.getAsInt());
            }
            try (ResultSet rows = statement.executeQuery()) {
                List<StoredResult> results = new ArrayList<>();
                while (rows.next()) {
                    results.add(new StoredResult(rows.getLong(1), rows.getInt(2), rows.getInt(3), rows.getInt(4),
                            rows.getString(5)));
                }
                return results;
            }
        } catch (SQLException e) {
            throw new CareerStoreException("Can't read the careers database " + file, e);
        }
    }

    @Override
    public Optional<StoredResult> result(String clientId, long fixtureId) {
        try (Connection connection = open(); PreparedStatement statement = connection.prepareStatement("""
                SELECT fixture_id, season, week, format_version, json FROM career_result
                WHERE client_id = ? AND fixture_id = ?""")) {
            statement.setString(1, clientId);
            statement.setLong(2, fixtureId);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next() ? Optional.of(new StoredResult(rows.getLong(1), rows.getInt(2), rows.getInt(3),
                        rows.getInt(4), rows.getString(5))) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new CareerStoreException("Can't read the careers database " + file, e);
        }
    }

    @Override
    public void delete(String clientId) {
        try (Connection connection = open()) {
            inTransaction(connection, () -> {
                for (String table : List.of("career_snapshot", "career_result")) {
                    try (PreparedStatement delete = connection.prepareStatement(
                            "DELETE FROM " + table + " WHERE client_id = ?")) {
                        delete.setString(1, clientId);
                        delete.executeUpdate();
                    }
                }
            });
        } catch (SQLException e) {
            throw new CareerStoreException("Can't write to the careers database " + file, e);
        }
    }

    private interface Work {
        void run() throws SQLException;
    }

    /**
     * Runs the work as one transaction. The write lock is taken up front: a transaction that reads first and writes
     * later fails at once, without waiting for the busy timeout, if another client's save got in between.
     */
    private static void inTransaction(Connection connection, Work work) throws SQLException {
        connection.setAutoCommit(true);
        try (Statement begin = connection.createStatement()) {
            begin.execute("BEGIN IMMEDIATE");
        }
        try {
            work.run();
            try (Statement commit = connection.createStatement()) {
                commit.execute("COMMIT");
            }
        } catch (SQLException | RuntimeException e) {
            try (Statement rollback = connection.createStatement()) {
                rollback.execute("ROLLBACK");
            } catch (SQLException failed) {
                e.addSuppressed(failed);
            }
            throw e;
        }
    }
}
