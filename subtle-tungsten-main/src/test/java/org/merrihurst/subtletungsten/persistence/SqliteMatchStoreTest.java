package org.merrihurst.subtletungsten.persistence;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.merrihurst.subtletungsten.persistence.MatchStore.MatchStoreException;
import org.merrihurst.subtletungsten.persistence.MatchStore.StoredMatch;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SqliteMatchStoreTest {

    @TempDir
    Path directory;

    private SqliteMatchStore store(Path file) {
        return new SqliteMatchStore(file.toString());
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
    void saysWhenItCanNoLongerBeReadOrWritten() throws IOException {
        Path file = directory.resolve("matches.db");
        SqliteMatchStore store = store(file);
        Files.delete(file);
        Files.createDirectory(file);

        assertThrows(MatchStoreException.class, store::loadAll);
        assertThrows(MatchStoreException.class, () -> store.write(new StoredMatch("alice", 1, null, 1, "{}")));
    }
}
