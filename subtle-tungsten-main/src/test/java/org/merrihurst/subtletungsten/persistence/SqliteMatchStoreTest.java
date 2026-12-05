package org.merrihurst.subtletungsten.persistence;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.merrihurst.subtletungsten.persistence.MatchStore.MatchStoreException;
import org.merrihurst.subtletungsten.persistence.MatchStore.StoredMatch;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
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

        assertEquals(List.of(), store(file).loadAll());
        assertTrue(Files.exists(file));
    }

    @Test
    void keepsMatchesForTheNextRun() {
        Path file = directory.resolve("matches.db");
        StoredMatch first = new StoredMatch("alice", 1, "form", 1, "{\"a\":1}");
        StoredMatch second = new StoredMatch("bob", 1, null, 1, "{}");
        SqliteMatchStore store = store(file);
        store.write(first);
        store.write(second);

        assertEquals(Set.of(first, second), Set.copyOf(store(file).loadAll()));
    }

    @Test
    void writingAMatchAgainReplacesIt() {
        SqliteMatchStore store = store(directory.resolve("matches.db"));
        store.write(new StoredMatch("alice", 1, null, 1, "before"));
        StoredMatch after = new StoredMatch("alice", 1, "form", 2, "after");
        store.write(after);

        assertEquals(List.of(after), store.loadAll());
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

        assertThrows(MatchStoreException.class, store::loadAll);
        assertThrows(MatchStoreException.class, () -> store.write(new StoredMatch("alice", 1, null, 1, "{}")));
    }

    @Test
    void writesAheadToALog() throws SQLException {
        Path file = directory.resolve("matches.db");
        store(file).write(new StoredMatch("alice", 1, null, 1, "{}"));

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
        store.write(new StoredMatch("alice", 1, null, 1, "{}"));
        store.write(new StoredMatch("alice", 2, null, 1, "{}"));
        store.loadAll();

        assertEquals(1, connections.opened.size());
    }

    @Test
    void opensANewConnectionAfterAFailure() throws SQLException {
        Connections connections = new Connections();
        SqliteMatchStore store = store(directory.resolve("matches.db"), connections);
        Connection broken = connections.latest();
        broken.close();
        StoredMatch match = new StoredMatch("alice", 1, null, 1, "{}");

        assertThrows(MatchStoreException.class, () -> store.write(match));
        store.write(match);

        assertEquals(List.of(match), store.loadAll());
        assertEquals(2, connections.opened.size());
        assertNotSame(broken, connections.latest());
    }

    @Test
    void closingFoldsTheLogIntoTheFile() {
        Path file = directory.resolve("matches.db");
        SqliteMatchStore store = store(file);
        StoredMatch match = new StoredMatch("alice", 1, null, 1, "{}");
        store.write(match);
        assertTrue(Files.exists(log(file)));

        store.close();

        assertFalse(Files.exists(log(file)));
        assertEquals(List.of(match), store(file).loadAll());
    }

    @Test
    void carriesOnAfterBeingClosed() {
        SqliteMatchStore store = store(directory.resolve("matches.db"));
        store.close();
        StoredMatch match = new StoredMatch("alice", 1, null, 1, "{}");
        store.write(match);

        assertEquals(List.of(match), store.loadAll());
    }

    @Test
    void letsGoOfAConnectionThatWontClose() {
        Connections connections = new Connections();
        SqliteMatchStore store = store(directory.resolve("matches.db"), url -> wontClose(connections.open(url)));

        assertDoesNotThrow(store::close);
        StoredMatch match = new StoredMatch("alice", 1, null, 1, "{}");
        store.write(match);
        assertEquals(List.of(match), store.loadAll());
        assertEquals(2, connections.opened.size());
    }

    @Test
    void carriesOnWhereTheLogCantBeUsed() {
        // An in-memory database can't have a write-ahead log, as a file on a network filesystem can't
        SqliteMatchStore store = store(directory.resolve("matches.db"),
                _ -> DriverManager.getConnection("jdbc:sqlite::memory:"));
        StoredMatch match = new StoredMatch("alice", 1, null, 1, "{}");
        store.write(match);

        assertEquals(List.of(match), store.loadAll());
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
