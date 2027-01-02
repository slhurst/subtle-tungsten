package org.merrihurst.subtletungsten.persistence;

import org.merrihurst.career.Career;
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
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Keeps careers in a SQLite file of their own, beside the matches' and likewise outside the jar. A career is saved
 * after each Continue, not after every change, so a connection is opened for each call rather than kept: saves are
 * a few a minute, and nothing here is left in a state a failed call could leave broken.
 * <p>
 * The file is in write-ahead-log mode, as the matches' is, and each call is one transaction.
 * <p>
 * The {@code career} table lists each client's careers. The snapshots and results are older than it, from when a client
 * had one career, and their {@code client_id} column now holds the career's key ({@link StoredCareer#key()}): the
 * client's id for a career from then, whose rows stay as they are, and the career's own for any since. So bringing an
 * old file up to date is only a matter of listing what's in it, which is done as each client is first seen
 * ({@link #careers}).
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
                    CREATE TABLE IF NOT EXISTS career (
                        client_id TEXT NOT NULL,
                        id TEXT NOT NULL,
                        career_key TEXT NOT NULL UNIQUE,
                        manager TEXT,
                        club INTEGER,
                        last_played INTEGER NOT NULL,
                        season INTEGER NOT NULL,
                        week INTEGER NOT NULL,
                        format_version INTEGER NOT NULL,
                        matches TEXT NOT NULL,
                        PRIMARY KEY (client_id, id)
                    )""");
            // In both of these client_id is the career's key, as the class describes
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
    public List<StoredCareer> careers(String clientId) {
        try (Connection connection = open()) {
            List<StoredCareer> listed = listed(connection, clientId);
            if (listed.stream().anyMatch(c -> c.key().equals(clientId))) {
                return listed;
            }
            Optional<StoredSnapshot> unlisted = latest(connection, clientId);
            if (unlisted.isEmpty()) {
                return listed;
            }
            StoredCareer first = describe(clientId, unlisted.get());
            inTransaction(connection, () -> list(connection, clientId, first));
            return listed(connection, clientId);
        } catch (SQLException e) {
            throw new CareerStoreException("Can't read the careers database " + file, e);
        }
    }

    private static List<StoredCareer> listed(Connection connection, String clientId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT id, career_key, manager, club, last_played, season, week, format_version, matches FROM career
                WHERE client_id = ?""")) {
            statement.setString(1, clientId);
            try (ResultSet rows = statement.executeQuery()) {
                List<StoredCareer> careers = new ArrayList<>();
                while (rows.next()) {
                    int club = rows.getInt(4);
                    Integer managed = rows.wasNull() ? null : club;
                    careers.add(new StoredCareer(UUID.fromString(rows.getString(1)), rows.getString(2),
                            rows.getString(3), managed, rows.getLong(5), rows.getInt(6), rows.getInt(7),
                            rows.getInt(8), ids(rows.getString(9))));
                }
                return careers;
            }
        }
    }

    private static List<Long> ids(String text) {
        return text.isEmpty() ? List.of() : Arrays.stream(text.split(" ")).map(Long::valueOf).toList();
    }

    /**
     * @return a career from before careers were listed, as the list will have it. One that can't be read, as an older
     * version saved it or it's damaged, is listed all the same, so that the user is told and can delete it
     */
    private static StoredCareer describe(String key, StoredSnapshot snapshot) {
        try {
            Career career = CareerMapper.decode(snapshot);
            return CareerMapper.describe(career, career.id() == null ? UUID.randomUUID() : career.id(), key, 0);
        } catch (CareerStoreException e) {
            logger.info("Listing a career that can't be read: {}", e.getMessage());
            return new StoredCareer(UUID.randomUUID(), key, null, null, 0, snapshot.season(), snapshot.week(),
                    snapshot.formatVersion(), List.of());
        }
    }

    private static void list(Connection connection, String clientId, StoredCareer career) throws SQLException {
        try (PreparedStatement insert = connection.prepareStatement("""
                INSERT INTO career (client_id, id, career_key, manager, club, last_played, season, week, format_version,
                    matches)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (client_id, id) DO UPDATE SET manager = excluded.manager, club = excluded.club,
                    last_played = excluded.last_played, season = excluded.season, week = excluded.week,
                    format_version = excluded.format_version, matches = excluded.matches""")) {
            insert.setString(1, clientId);
            insert.setString(2, career.id().toString());
            insert.setString(3, career.key());
            insert.setString(4, career.manager());
            insert.setObject(5, career.club());
            insert.setLong(6, career.lastPlayed());
            insert.setInt(7, career.season());
            insert.setInt(8, career.week());
            insert.setInt(9, career.formatVersion());
            insert.setString(10, career.matches().stream().map(String::valueOf).collect(Collectors.joining(" ")));
            insert.executeUpdate();
        }
    }

    @Override
    public void opened(String clientId, UUID careerId, long lastPlayed) {
        try (Connection connection = open(); PreparedStatement update = connection.prepareStatement(
                "UPDATE career SET last_played = ? WHERE client_id = ? AND id = ?")) {
            update.setLong(1, lastPlayed);
            update.setString(2, clientId);
            update.setString(3, careerId.toString());
            update.executeUpdate();
        } catch (SQLException e) {
            throw new CareerStoreException("Can't write to the careers database " + file, e);
        }
    }

    @Override
    public Optional<StoredSnapshot> latest(String key) {
        try (Connection connection = open()) {
            return latest(connection, key);
        } catch (SQLException e) {
            throw new CareerStoreException("Can't read the careers database " + file, e);
        }
    }

    private static Optional<StoredSnapshot> latest(Connection connection, String key) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT season, week, season_start, format_version, data FROM career_snapshot
                WHERE client_id = ? ORDER BY seq DESC LIMIT 1""")) {
            statement.setString(1, key);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next()
                        ? Optional.of(new StoredSnapshot(rows.getInt(1), rows.getInt(2), rows.getInt(3) != 0,
                        rows.getInt(4), rows.getString(5)))
                        : Optional.empty();
            }
        }
    }

    @Override
    public void save(String clientId, StoredCareer career, StoredSnapshot snapshot, List<StoredResult> results) {
        try (Connection connection = open()) {
            inTransaction(connection, () -> {
                list(connection, clientId, career);
                insert(connection, career.key(), snapshot, results);
            });
        } catch (SQLException e) {
            throw new CareerStoreException("Can't write to the careers database " + file, e);
        }
    }

    private static void insert(Connection connection, String key, StoredSnapshot snapshot,
                               List<StoredResult> results) throws SQLException {
        int seq;
        try (PreparedStatement next = connection.prepareStatement(
                "SELECT COALESCE(MAX(seq), 0) + 1 FROM career_snapshot WHERE client_id = ?")) {
            next.setString(1, key);
            try (ResultSet rows = next.executeQuery()) {
                rows.next();
                seq = rows.getInt(1);
            }
        }
        try (PreparedStatement insert = connection.prepareStatement("""
                INSERT INTO career_snapshot (client_id, seq, season, week, season_start, format_version, data)
                VALUES (?, ?, ?, ?, ?, ?, ?)""")) {
            insert.setString(1, key);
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
                insert.setString(1, key);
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
            prune.setString(1, key);
            prune.setString(2, key);
            prune.setInt(3, RECENT_SNAPSHOTS);
            prune.executeUpdate();
        }
        try (PreparedStatement prune = connection.prepareStatement("""
                DELETE FROM career_snapshot WHERE client_id = ? AND season_start = 1 AND seq NOT IN (
                    SELECT seq FROM career_snapshot WHERE client_id = ? AND season_start = 1
                    ORDER BY seq DESC LIMIT ?)""")) {
            prune.setString(1, key);
            prune.setString(2, key);
            prune.setInt(3, SEASON_STARTS);
            prune.executeUpdate();
        }
    }

    @Override
    public List<StoredResult> results(String key, int season) {
        return results(key, OptionalInt.of(season));
    }

    @Override
    public List<StoredResult> allResults(String key) {
        return results(key, OptionalInt.empty());
    }

    private List<StoredResult> results(String key, OptionalInt season) {
        // A condition of its own rather than an optional one, so that a season's results are found by its index
        String ofSeason = season.isPresent() ? " AND season = ?" : "";
        try (Connection connection = open(); PreparedStatement statement = connection.prepareStatement(
                "SELECT fixture_id, season, week, format_version, json FROM career_result WHERE client_id = ?"
                        + ofSeason + " ORDER BY rowid")) {
            statement.setString(1, key);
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
    public List<Long> fixtures(String key) {
        try (Connection connection = open(); PreparedStatement statement = connection.prepareStatement(
                "SELECT fixture_id FROM career_result WHERE client_id = ?")) {
            statement.setString(1, key);
            try (ResultSet rows = statement.executeQuery()) {
                List<Long> fixtures = new ArrayList<>();
                while (rows.next()) {
                    fixtures.add(rows.getLong(1));
                }
                return fixtures;
            }
        } catch (SQLException e) {
            throw new CareerStoreException("Can't read the careers database " + file, e);
        }
    }

    @Override
    public Optional<StoredResult> result(String key, long fixtureId) {
        try (Connection connection = open(); PreparedStatement statement = connection.prepareStatement("""
                SELECT fixture_id, season, week, format_version, json FROM career_result
                WHERE client_id = ? AND fixture_id = ?""")) {
            statement.setString(1, key);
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
    public void delete(String clientId, StoredCareer career) {
        try (Connection connection = open()) {
            inTransaction(connection, () -> {
                for (String table : List.of("career_snapshot", "career_result")) {
                    try (PreparedStatement delete = connection.prepareStatement(
                            "DELETE FROM " + table + " WHERE client_id = ?")) {
                        delete.setString(1, career.key());
                        delete.executeUpdate();
                    }
                }
                try (PreparedStatement delete = connection.prepareStatement(
                        "DELETE FROM career WHERE client_id = ? AND id = ?")) {
                    delete.setString(1, clientId);
                    delete.setString(2, career.id().toString());
                    delete.executeUpdate();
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
