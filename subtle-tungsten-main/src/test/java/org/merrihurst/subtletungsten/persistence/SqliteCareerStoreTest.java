package org.merrihurst.subtletungsten.persistence;

import org.merrihurst.career.Career;
import org.merrihurst.career.Worlds;
import org.merrihurst.career.store.CareerStore;
import org.merrihurst.career.store.CareerStore.StoredCareer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.merrihurst.career.store.CareerStore.CareerStoreException;
import org.merrihurst.career.store.CareerStore.StoredResult;
import org.merrihurst.career.store.CareerStore.StoredSnapshot;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SqliteCareerStoreTest {

    @TempDir
    Path directory;

    private SqliteCareerStore store() {
        return new SqliteCareerStore(directory.resolve("nested").resolve("careers.db").toString());
    }

    private static StoredSnapshot snapshot(int season, int week) {
        return new StoredSnapshot(season, week, week == 0, 1, "data " + season + "/" + week);
    }

    private static StoredResult result(long id, int season) {
        return new StoredResult(id, season, 1, 1, "{\"fixtureId\":" + id + "}");
    }

    /**
     * @return a career listed for the client, whose key is its own name here to keep the tests short
     */
    private static StoredCareer listed(String key) {
        return listed(key, 1);
    }

    private static StoredCareer listed(String key, long lastPlayed) {
        return new StoredCareer(UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)), key, "Sam", 18,
                lastPlayed, 2027, 1, CareerMapper.FORMAT_VERSION, List.of(4L, 5L));
    }

    private int count(String table, String clientId) throws Exception {
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + directory.resolve("nested")
                .resolve("careers.db")); Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("SELECT COUNT(*) FROM " + table + " WHERE client_id = '"
                     + clientId + "'")) {
            rows.next();
            return rows.getInt(1);
        }
    }

    @Test
    void aClientWithoutACareerHasNoSnapshot() {
        assertTrue(store().latest("a").isEmpty());
        assertEquals(List.of(), store().results("a", 2027));
    }

    @Test
    void oneFixturesResultIsReadBackByItsId() {
        SqliteCareerStore store = store();
        store.save("a", listed("a"), snapshot(2027, 1), List.of(result(5, 2027), result(6, 2027)));
        assertEquals(result(6, 2027), store.result("a", 6).orElseThrow());
        assertTrue(store.result("a", 7).isEmpty());
        assertTrue(store.result("b", 6).isEmpty(), "another client's are its own");
        assertTrue(CareerStore.NONE.result("a", 6).isEmpty());
    }

    @Test
    void theLatestSnapshotIsTheOneSavedLast() {
        SqliteCareerStore store = store();
        store.save("a", listed("a"), snapshot(2027, 0), List.of());
        store.save("a", listed("a"), snapshot(2027, 3), List.of());
        assertEquals(snapshot(2027, 3), store.latest("a").orElseThrow());
        assertTrue(store.latest("b").isEmpty());
    }

    @Test
    void onlyTheLastFourWeeksAreKeptAndTheFirstOfEachSeason() throws Exception {
        SqliteCareerStore store = store();
        store.save("a", listed("a"), snapshot(2027, 0), List.of());
        for (int week = 1; week <= 10; week++) {
            store.save("a", listed("a"), snapshot(2027, week), List.of());
        }
        store.save("a", listed("a"), snapshot(2028, 0), List.of());
        // The two seasons' first, and the four before and including the last that isn't one
        assertEquals(2 + CareerStore.RECENT_SNAPSHOTS, count("career_snapshot", "a"));
        assertEquals(snapshot(2028, 0), store.latest("a").orElseThrow());
        store.save("b", listed("b"), snapshot(2027, 1), List.of());
        assertEquals(1, count("career_snapshot", "b"), "another client's are its own");
    }

    @Test
    void onlyTheLatestSeasonStartsAreKept() throws Exception {
        SqliteCareerStore store = store();
        int seasons = CareerStore.SEASON_STARTS + 3;
        for (int season = 2027; season < 2027 + seasons; season++) {
            store.save("a", listed("a"), snapshot(season, 0), List.of());
        }
        assertEquals(CareerStore.SEASON_STARTS, count("career_snapshot", "a"));
        assertEquals(snapshot(2027 + seasons - 1, 0), store.latest("a").orElseThrow());
    }

    @Test
    void snapshotsAndResultsAreIndexedByClientAndSeason() throws Exception {
        store();
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + directory.resolve("nested")
                .resolve("careers.db")); Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("SELECT COUNT(*) FROM sqlite_master WHERE type = 'index' "
                     + "AND name IN ('career_snapshot_season', 'career_result_season')")) {
            rows.next();
            assertEquals(2, rows.getInt(1));
        }
    }

    @Test
    void fixturesAreOnlyEverAddedTo() throws Exception {
        SqliteCareerStore store = store();
        store.save("a", listed("a"), snapshot(2027, 1), List.of(result(1, 2027), result(2, 2027)));
        store.save("a", listed("a"), snapshot(2027, 2), List.of(new StoredResult(2, 2027, 2, 1, "changed"), result(3, 2028)));
        assertEquals(List.of(result(1, 2027), result(2, 2027)), store.results("a", 2027));
        assertEquals(List.of(result(3, 2028)), store.results("a", 2028));
        assertEquals(3, count("career_result", "a"));
    }

    @Test
    void aFailedSaveStoresNothing() throws Exception {
        SqliteCareerStore store = store();
        store.save("a", listed("a"), snapshot(2027, 1), List.of(result(1, 2027)));
        StoredSnapshot bad = new StoredSnapshot(2027, 2, false, 1, null);
        assertThrows(CareerStoreException.class, () -> store.save("a", listed("a"), bad, List.of(result(2, 2027))));
        assertEquals(1, count("career_snapshot", "a"));
        assertEquals(1, count("career_result", "a"));
    }

    @Test
    void clientsSavingAtOnceAllSucceed() throws Exception {
        SqliteCareerStore store = store();
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(8);
        try {
            List<java.util.concurrent.Future<?>> saves = new java.util.ArrayList<>();
            for (int client = 0; client < 8; client++) {
                String id = "client" + client;
                saves.add(pool.submit(() -> {
                    for (int week = 1; week <= 10; week++) {
                        store.save(id, listed(id), snapshot(2027, week), List.of(result(week, 2027)));
                    }
                }));
            }
            for (java.util.concurrent.Future<?> save : saves) {
                save.get();
            }
        } finally {
            pool.shutdown();
        }
        for (int client = 0; client < 8; client++) {
            assertEquals(snapshot(2027, 10), store.latest("client" + client).orElseThrow());
        }
    }

    @Test
    void deletingForgetsTheCareer() throws Exception {
        SqliteCareerStore store = store();
        store.save("a", listed("a"), snapshot(2027, 1), List.of(result(1, 2027)));
        store.save("b", listed("b"), snapshot(2027, 1), List.of(result(2, 2027)));
        store.delete("a", listed("a"));
        assertTrue(store.latest("a").isEmpty());
        assertEquals(List.of(), store.results("a", 2027));
        assertTrue(store.latest("b").isPresent());
    }

    @Test
    void aClientsCareersAreListedAndKeptApart() {
        SqliteCareerStore store = store();
        StoredCareer first = listed("one", 1);
        StoredCareer second = new StoredCareer(UUID.randomUUID(), "two", "Alex", null, 2, 2028, 0,
                CareerMapper.FORMAT_VERSION, List.of());
        store.save("a", first, snapshot(2027, 1), List.of(result(1, 2027)));
        store.save("a", second, snapshot(2028, 0), List.of(result(1, 2028)));
        store.save("b", listed("three"), snapshot(2027, 1), List.of());

        assertEquals(Set.of(first, second), Set.copyOf(store.careers("a")));
        assertEquals(snapshot(2027, 1), store.latest("one").orElseThrow());
        assertEquals(result(1, 2028), store.result("two", 1).orElseThrow(), "each has its own fixture of the same id");
        assertEquals(List.of(1L), store.fixtures("one"));

        store.opened("a", first.id(), 9);
        assertTrue(store.careers("a").contains(first.openedAt(9)));
        store.delete("a", second);
        assertEquals(List.of(first.openedAt(9)), store.careers("a"));
        assertTrue(store.latest("one").isPresent());
        assertEquals(1, store.careers("b").size());
        assertEquals(List.of(), CareerStore.NONE.careers("a"));
        assertEquals(List.of(), CareerStore.NONE.fixtures("a"));
    }

    /**
     * Makes the file as the app did when a client had one career, with a career for client {@code a}.
     */
    private void oldFile(StoredSnapshot saved) throws Exception {
        Files.createDirectories(directory.resolve("nested"));
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + directory.resolve("nested")
                .resolve("careers.db")); Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE career_snapshot (client_id TEXT NOT NULL, seq INTEGER NOT NULL,"
                    + " season INTEGER NOT NULL, week INTEGER NOT NULL, season_start INTEGER NOT NULL,"
                    + " format_version INTEGER NOT NULL, data TEXT NOT NULL, PRIMARY KEY (client_id, seq))");
            statement.execute("CREATE TABLE career_result (client_id TEXT NOT NULL, fixture_id INTEGER NOT NULL,"
                    + " season INTEGER NOT NULL, week INTEGER NOT NULL, format_version INTEGER NOT NULL,"
                    + " json TEXT NOT NULL, PRIMARY KEY (client_id, fixture_id))");
            statement.execute("INSERT INTO career_result VALUES ('a', 6, 2027, 1, 1, '{}')");
            try (PreparedStatement insert = connection.prepareStatement(
                    "INSERT INTO career_snapshot VALUES ('a', 3, ?, ?, 1, ?, ?)")) {
                insert.setInt(1, saved.season());
                insert.setInt(2, saved.week());
                insert.setInt(3, saved.formatVersion());
                insert.setString(4, saved.data());
                insert.executeUpdate();
            }
        }
    }

    @Test
    void aCareerFromWhenThereWasOneEachIsTheFirstInItsClientsList() throws Exception {
        Career career = Worlds.founded().withId(UUID.randomUUID());
        StoredSnapshot saved = CareerMapper.encode(career);
        oldFile(saved);

        List<StoredCareer> careers = store().careers("a");

        assertEquals(1, careers.size());
        StoredCareer first = careers.getFirst();
        assertEquals(career.id(), first.id());
        assertEquals(career.userName(), first.manager());
        assertEquals(career.userClub().getAsInt(), first.club());
        assertEquals(0, first.lastPlayed());
        SqliteCareerStore again = store();
        assertEquals(careers, again.careers("a"), "it's listed once");
        assertEquals(saved, again.latest(first.key()).orElseThrow());
        assertEquals(List.of(6L), again.fixtures(first.key()));
        assertEquals(List.of(), again.careers("b"));

        // A second career joins it, and deleting the first doesn't bring it back
        again.save("a", listed("two"), snapshot(2027, 1), List.of());
        assertEquals(2, again.careers("a").size());
        again.delete("a", first);
        assertEquals(List.of(listed("two")), store().careers("a"));
    }

    @Test
    void anOldCareerThatCantBeReadIsListedAllTheSame() throws Exception {
        oldFile(new StoredSnapshot(2030, 4, false, CareerMapper.FORMAT_VERSION - 1, "anything"));
        StoredCareer only = store().careers("a").getFirst();
        assertNull(only.manager());
        assertEquals(2030, only.season());
        assertEquals(CareerMapper.FORMAT_VERSION - 1, only.formatVersion());
        assertEquals(only, store().careers("a").getFirst(), "under the same id each time");
    }

    @Test
    void anOldCareerWithoutAnIdIsKnownByTheOneItsListedWith() throws Exception {
        oldFile(CareerMapper.encode(Worlds.founded().withId(null)));
        UUID client = UUID.randomUUID();
        StoredCareer listed = store().careers("a").getFirst();
        assertNotNull(listed.id());
        assertEquals(listed, store().careers("a").getFirst());
        assertTrue(store().careers(client.toString()).isEmpty());
    }

    @Test
    void aFileThatIsntADatabaseStopsTheApp() throws IOException {
        Path file = directory.resolve("not-a-database.db");
        Files.writeString(file, "this is not a SQLite file, and is long enough to be read as a header of one");
        assertThrows(CareerStoreException.class, () -> new SqliteCareerStore(file.toString()));
    }

    @Test
    void aDirectoryThatCantBeMadeStopsTheApp() throws IOException {
        Path file = directory.resolve("plain");
        Files.writeString(file, "a file where a directory should go");
        assertThrows(CareerStoreException.class, () -> new SqliteCareerStore(file.resolve("careers.db").toString()));
    }

    @Test
    void aStoreThatLosesItsFileFailsCleanly() throws IOException {
        SqliteCareerStore store = store();
        Path file = directory.resolve("nested").resolve("careers.db");
        for (Path path : List.of(file, Path.of(file + "-wal"), Path.of(file + "-shm"))) {
            Files.deleteIfExists(path);
        }
        Files.createDirectory(file);
        assertThrows(CareerStoreException.class, () -> store.latest("a"));
        assertThrows(CareerStoreException.class, () -> store.results("a", 2027));
        assertThrows(CareerStoreException.class, () -> store.careers("a"));
        assertThrows(CareerStoreException.class, () -> store.fixtures("a"));
        assertThrows(CareerStoreException.class, () -> store.opened("a", UUID.randomUUID(), 1));
        assertThrows(CareerStoreException.class, () -> store.save("a", listed("a"), snapshot(2027, 1), List.of()));
        assertThrows(CareerStoreException.class, () -> store.delete("a", listed("a")));
    }

    @Test
    void theNoneStoreKeepsNothing() {
        CareerStore.NONE.save("a", listed("a"), snapshot(2027, 1), List.of(result(1, 2027)));
        assertTrue(CareerStore.NONE.latest("a").isEmpty());
        assertEquals(List.of(), CareerStore.NONE.results("a", 2027));
        CareerStore.NONE.delete("a", listed("a"));
    }
}
