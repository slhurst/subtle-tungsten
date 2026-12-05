package org.merrihurst.subtletungsten.persistence;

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
 * the static data's. Each call opens its own connection, so a failure doesn't leave a broken one behind for the next.
 * Calls take turns, as SQLite only lets one write at a time.
 */
@Component
public class SqliteMatchStore implements MatchStore {

    private final Path file;

    /**
     * Creates the file, and the directory it's in, if they aren't there yet.
     *
     * @throws MatchStoreException if that can't be done, or the file isn't a database. That stops the app starting:
     *                             carrying on without the matches already saved would give new ones their ids, and
     *                             overwrite them
     */
    public SqliteMatchStore(@Value("${subtletungsten.matches-db}") String file) {
        this.file = Path.of(file).toAbsolutePath();
        try {
            Files.createDirectories(this.file.getParent());
        } catch (IOException e) {
            throw new MatchStoreException("Can't create the directory for the matches database " + this.file, e);
        }
        try (Connection connection = connect(); Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS saved_match (
                        client_id TEXT NOT NULL,
                        match_id INTEGER NOT NULL,
                        form_token TEXT,
                        format_version INTEGER NOT NULL,
                        json TEXT NOT NULL,
                        PRIMARY KEY (client_id, match_id)
                    )""");
        } catch (SQLException e) {
            throw new MatchStoreException("Can't open the matches database " + this.file, e);
        }
    }

    @Override
    public synchronized List<StoredMatch> loadAll() {
        try (Connection connection = connect(); Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery(
                     "SELECT client_id, match_id, form_token, format_version, json FROM saved_match")) {
            List<StoredMatch> matches = new ArrayList<>();
            while (rows.next()) {
                matches.add(new StoredMatch(rows.getString(1), rows.getLong(2), rows.getString(3), rows.getInt(4),
                        rows.getString(5)));
            }
            return matches;
        } catch (SQLException e) {
            throw new MatchStoreException("Can't read the matches database " + file, e);
        }
    }

    @Override
    public synchronized void write(StoredMatch match) {
        try (Connection connection = connect(); PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO saved_match (client_id, match_id, form_token, format_version, json) VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (client_id, match_id) DO UPDATE SET form_token = excluded.form_token,
                    format_version = excluded.format_version, json = excluded.json""")) {
            statement.setString(1, match.clientId());
            statement.setLong(2, match.matchId());
            statement.setString(3, match.formToken());
            statement.setInt(4, match.formatVersion());
            statement.setString(5, match.json());
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new MatchStoreException("Can't write to the matches database " + file, e);
        }
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection("jdbc:sqlite:" + file);
    }
}
