package org.merrihurst.subtletungsten.persistence;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.merrihurst.subtletungsten.persistence.MatchStore.MatchStoreException;
import org.merrihurst.subtletungsten.persistence.MatchStore.StoredInnings;
import org.merrihurst.subtletungsten.persistence.MatchStore.StoredMatch;
import org.merrihurst.subtletungsten.persistence.MatchStore.StoredOver;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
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
import java.util.Objects;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SqliteMatchStoreTest {

    @TempDir
    Path directory;

    // Closed after each test, so no connection holds on to a file the temporary directory is about to delete
    private final List<SqliteMatchStore> stores = new ArrayList<>();

    @AfterEach
    void closeStores() {
        stores.forEach(SqliteMatchStore::close);
    }

    private SqliteMatchStore store(Path file) {
        return store(file, DriverManager::getConnection);
    }

    private SqliteMatchStore store(Path file, SqliteMatchStore.Opener opener) {
        SqliteMatchStore store = new SqliteMatchStore(file.toString(), opener);
        stores.add(store);
        return store;
    }

    @Test
    void createsTheFileAndItsDirectory() {
        Path file = directory.resolve("not/there/yet/matches.db");

        assertEquals(List.of(), store(file).load("alice"));
        assertTrue(Files.exists(file));
    }

    @Test
    void keepsMatchesForTheNextRun() {
        Path file = directory.resolve("matches.db");
        StoredMatch first = new StoredMatch("alice", 1, "form", 1, "{\"a\":1}", List.of());
        StoredMatch second = new StoredMatch("bob", 1, null, 1, "{}", List.of());
        SqliteMatchStore store = store(file);
        store.write(first);
        store.write(second);

        SqliteMatchStore restarted = store(file);
        assertEquals(List.of(first), restarted.load("alice"));
        assertEquals(List.of(second), restarted.load("bob"));
        assertEquals(List.of(), restarted.load("carol"));
    }

    @Test
    void writingAMatchAgainReplacesIt() {
        SqliteMatchStore store = store(directory.resolve("matches.db"));
        store.write(new StoredMatch("alice", 1, null, 1, "before", List.of()));
        StoredMatch after = new StoredMatch("alice", 1, "form", 2, "after", List.of());
        store.write(after);

        assertEquals(List.of(after), store.load("alice"));
    }

    @Test
    void keepsInningsesAndOversAndOnlyReplacesThoseWritten() {
        Path file = directory.resolve("matches.db");
        SqliteMatchStore store = store(file);
        store.write(new StoredMatch("alice", 1, null, 2, "started", List.of(
                new StoredInnings(0, "first", List.of(new StoredOver(0, "over 1"), new StoredOver(1, "over 2"))))));
        store.write(new StoredMatch("alice", 1, "form", 2, "later", List.of(
                new StoredInnings(0, "first, done", List.of(new StoredOver(2, "over 3"))),
                new StoredInnings(1, "second", List.of()))));
        StoredMatch bobs = new StoredMatch("bob", 1, null, 2, "bob's", List.of(
                new StoredInnings(0, "bob's first", List.of(new StoredOver(0, "bob's over")))));
        store.write(bobs);

        StoredMatch alices = new StoredMatch("alice", 1, "form", 2, "later", List.of(
                new StoredInnings(0, "first, done", List.of(new StoredOver(0, "over 1"), new StoredOver(1, "over 2"),
                        new StoredOver(2, "over 3"))),
                new StoredInnings(1, "second", List.of())));
        SqliteMatchStore restarted = store(file);
        assertEquals(List.of(alices), restarted.load("alice"));
        assertEquals(List.of(bobs), restarted.load("bob"));
    }

    @Test
    void aWriteThatFailsStoresNoneOfIt() {
        SqliteMatchStore store = store(directory.resolve("matches.db"));
        StoredMatch before = new StoredMatch("alice", 1, null, 2, "before", List.of());
        store.write(before);
        // The innings breaks a constraint once the match's own row has been written
        StoredMatch broken = new StoredMatch("alice", 1, null, 2, "after", List.of(new StoredInnings(0, null,
                List.of())));

        assertThrows(MatchStoreException.class, () -> store.write(broken));
        assertEquals(List.of(before), store.load("alice"));
    }

    @Test
    void oversWhoseInningsHasNoRowAreLoadedWithoutOne() throws SQLException {
        Path file = directory.resolve("matches.db");
        store(file).write(new StoredMatch("alice", 1, null, 2, "match", List.of()));
        execute(file, "INSERT INTO stored_over VALUES ('alice', 1, 0, 0, 'stray')");

        assertEquals(List.of(new StoredMatch("alice", 1, null, 2, "match", List.of(
                new StoredInnings(0, null, List.of(new StoredOver(0, "stray")))))), store(file).load("alice"));
    }

    @Test
    void movesMatchesSavedInVersion1IntoRows() throws IOException, SQLException {
        Path file = directory.resolve("matches.db");
        String sample = sampleOfVersion1();
        execute(file, "CREATE TABLE saved_match (client_id TEXT NOT NULL, match_id INTEGER NOT NULL, form_token TEXT, "
                + "format_version INTEGER NOT NULL, json TEXT NOT NULL, PRIMARY KEY (client_id, match_id))");
        execute(file, "INSERT INTO saved_match VALUES ('alice', 4, 'form', 1, ?)", sample);
        execute(file, "INSERT INTO saved_match VALUES ('alice', 5, NULL, 1, 'not JSON')");
        execute(file, "INSERT INTO saved_match VALUES ('bob', 7, NULL, 1, 'not JSON either')");
        StoredMatch moved = MatchMapper.upgrade(new StoredMatch("alice", 4, "form", 1, sample, List.of()));
        StoredMatch stuck = new StoredMatch("alice", 5, null, 1, "not JSON", List.of());

        assertEquals(Set.of(moved, stuck), Set.copyOf(store(file).load("alice")),
                "what can't be moved is still loaded, so its id stays taken");
        assertEquals(List.of(new StoredMatch("bob", 7, null, 1, "not JSON either", List.of())),
                store(file).load("bob"));
        assertTrue(hasVersion1Table(file));

        execute(file, "DELETE FROM saved_match");
        assertEquals(List.of(moved), store(file).load("alice"));
        assertFalse(hasVersion1Table(file), "the old table goes once it's empty");
    }

    private static String sampleOfVersion1() throws IOException {
        try (InputStream in = SqliteMatchStoreTest.class.getResourceAsStream("/persistence/match-format-v1.json")) {
            return new String(Objects.requireNonNull(in).readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void execute(Path file, String sql, String... parameters) throws SQLException {
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < parameters.length; i++) {
                statement.setString(i + 1, parameters[i]);
            }
            statement.executeUpdate();
        }
    }

    private static boolean hasVersion1Table(Path file) throws SQLException {
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file);
             Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery(
                     "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'saved_match'")) {
            return rows.next();
        }
    }

    @Test
    void refusesAPathWhoseDirectoryCantBeMade() throws IOException {
        Path inTheWay = Files.writeString(directory.resolve("file"), "");

        assertThrows(MatchStoreException.class, () -> store(inTheWay.resolve("matches.db")));
    }

    @Test
    void refusesAFileThatIsntADatabaseAndLeavesItAlone() throws IOException {
        String contents = "Something else entirely, long enough not to pass for an empty database. ".repeat(10);
        Path file = Files.writeString(directory.resolve("matches.db"), contents);

        assertThrows(MatchStoreException.class, () -> store(file));
        assertEquals(contents, Files.readString(file));
    }

    @Test
    void saysWhenItCanNoLongerBeReadOrWritten() throws IOException, SQLException {
        Path file = directory.resolve("matches.db");
        Connections connections = new Connections();
        SqliteMatchStore store = store(file, connections);
        // The open connection would carry on with the deleted file, so it's broken too, as a failing disk might
        connections.latest().close();
        deleteWithItsLog(file);
        Files.createDirectory(file);

        assertThrows(MatchStoreException.class, () -> store.load("alice"));
        assertThrows(MatchStoreException.class, () -> store.write(new StoredMatch("alice", 1, null, 1, "{}", List.of())));
    }

    @Test
    void writesAheadToALog() throws SQLException {
        Path file = directory.resolve("matches.db");
        store(file).write(new StoredMatch("alice", 1, null, 1, "{}", List.of()));

        try (Connection other = DriverManager.getConnection("jdbc:sqlite:" + file);
             Statement statement = other.createStatement();
             ResultSet mode = statement.executeQuery("PRAGMA journal_mode")) {
            assertEquals("wal", mode.getString(1));
        }
    }

    @Test
    void waitsForTheDiskOnlyAtCheckpointsAndWaitsForLocks() throws SQLException {
        Connections connections = new Connections();
        store(directory.resolve("matches.db"), connections);

        try (Statement statement = connections.latest().createStatement()) {
            try (ResultSet synchronous = statement.executeQuery("PRAGMA synchronous")) {
                assertEquals(1, synchronous.getInt(1), "NORMAL");
            }
            try (ResultSet timeout = statement.executeQuery("PRAGMA busy_timeout")) {
                assertEquals(SqliteMatchStore.BUSY_TIMEOUT_MILLIS, timeout.getInt(1));
            }
        }
    }

    @Test
    void keepsOneConnectionOpen() {
        Connections connections = new Connections();
        SqliteMatchStore store = store(directory.resolve("matches.db"), connections);
        store.write(new StoredMatch("alice", 1, null, 1, "{}", List.of()));
        store.write(new StoredMatch("alice", 2, null, 1, "{}", List.of()));
        store.load("alice");

        assertEquals(1, connections.opened.size());
    }

    @Test
    void opensANewConnectionAfterAFailure() throws SQLException {
        Connections connections = new Connections();
        SqliteMatchStore store = store(directory.resolve("matches.db"), connections);
        Connection broken = connections.latest();
        broken.close();
        StoredMatch match = new StoredMatch("alice", 1, null, 1, "{}", List.of());

        assertThrows(MatchStoreException.class, () -> store.write(match));
        store.write(match);

        assertEquals(List.of(match), store.load("alice"));
        assertEquals(2, connections.opened.size());
        assertNotSame(broken, connections.latest());
    }

    @Test
    void closingFoldsTheLogIntoTheFile() {
        Path file = directory.resolve("matches.db");
        SqliteMatchStore store = store(file);
        StoredMatch match = new StoredMatch("alice", 1, null, 1, "{}", List.of());
        store.write(match);
        assertTrue(Files.exists(log(file)));

        store.close();

        assertFalse(Files.exists(log(file)));
        assertEquals(List.of(match), store(file).load("alice"));
    }

    @Test
    void carriesOnAfterBeingClosed() {
        SqliteMatchStore store = store(directory.resolve("matches.db"));
        store.close();
        StoredMatch match = new StoredMatch("alice", 1, null, 1, "{}", List.of());
        store.write(match);

        assertEquals(List.of(match), store.load("alice"));
    }

    @Test
    void letsGoOfAConnectionThatWontClose() {
        Connections connections = new Connections();
        SqliteMatchStore store = store(directory.resolve("matches.db"), url -> wontClose(connections.open(url)));

        assertDoesNotThrow(store::close);
        StoredMatch match = new StoredMatch("alice", 1, null, 1, "{}", List.of());
        store.write(match);
        assertEquals(List.of(match), store.load("alice"));
        assertEquals(2, connections.opened.size());
    }

    @Test
    void carriesOnWhereTheLogCantBeUsed() {
        // An in-memory database can't have a write-ahead log, as a file on a network filesystem can't
        SqliteMatchStore store = store(directory.resolve("matches.db"),
                _ -> DriverManager.getConnection("jdbc:sqlite::memory:"));
        StoredMatch match = new StoredMatch("alice", 1, null, 1, "{}", List.of());
        store.write(match);

        assertEquals(List.of(match), store.load("alice"));
    }

    private static Path log(Path file) {
        return file.resolveSibling(file.getFileName() + "-wal");
    }

    private static void deleteWithItsLog(Path file) throws IOException {
        Files.delete(file);
        Files.deleteIfExists(log(file));
        Files.deleteIfExists(file.resolveSibling(file.getFileName() + "-shm"));
    }

    /**
     * Opens real connections, and keeps them so a test can look at them or break them.
     */
    private static final class Connections implements SqliteMatchStore.Opener {
        final List<Connection> opened = new ArrayList<>();

        @Override
        public Connection open(String url) throws SQLException {
            Connection connection = DriverManager.getConnection(url);
            opened.add(connection);
            return connection;
        }

        Connection latest() {
            return opened.getLast();
        }
    }

    /**
     * @return {@code connection}, except that closing it closes it and then fails
     */
    private static Connection wontClose(Connection connection) {
        return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(), new Class<?>[]{Connection.class},
                (_, method, arguments) -> {
                    try {
                        Object result = method.invoke(connection, arguments);
                        if (method.getName().equals("close")) {
                            throw new SQLException("Won't close");
                        }
                        return result;
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }
}
