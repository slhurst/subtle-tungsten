package org.merrihurst.subtletungsten.persistence;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.persistence.CareerStore.CareerStoreException;
import org.merrihurst.subtletungsten.persistence.CareerStore.StoredResult;
import org.merrihurst.subtletungsten.persistence.CareerStore.StoredSnapshot;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Turns a career into a snapshot and back. A snapshot is the career's JSON, compressed, as a whole world is a few
 * megabytes of it and compresses to a fraction.
 * <p>
 * The format has a version, which {@link #FORMAT_VERSION} is. A change that old snapshots can't be read as adds a step
 * to {@link #decode} that brings the previous version's JSON up to date, and bumps the version; test fixtures of old
 * saves keep it honest. A snapshot of a later version than this app's is refused rather than guessed at.
 */
public final class CareerMapper {

    public static final int FORMAT_VERSION = 1;

    private static final JsonMapper JSON = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            // A record component missing from an older save reads as null, which for a primitive would be refused; reading it
            // as 0 or false lets the record's constructor fill it in (see the loan ids)
            .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .addModule(CompactRecords.module())
            .build();

    private CareerMapper() {
    }

    public static StoredSnapshot encode(Career career) {
        return new StoredSnapshot(career.season(), career.week(), career.week() == 0, FORMAT_VERSION,
                compress(JSON.writeValueAsString(career)));
    }

    /**
     * @throws CareerStoreException if the snapshot can't be read, e.g. because a newer version of the app made it
     */
    public static Career decode(StoredSnapshot snapshot) {
        if (snapshot.formatVersion() > FORMAT_VERSION || snapshot.formatVersion() < 1) {
            throw new CareerStoreException("The saved career is in format " + snapshot.formatVersion()
                    + ", which this version of the app can't read");
        }
        try {
            return JSON.readValue(decompress(snapshot.data()), Career.class);
        } catch (RuntimeException e) {
            throw new CareerStoreException("The saved career can't be read", e);
        }
    }

    public static StoredResult encode(int season, int week, FixtureResult result) {
        return new StoredResult(result.fixtureId(), season, week, FORMAT_VERSION, JSON.writeValueAsString(result));
    }

    public static FixtureResult decode(StoredResult stored) {
        if (stored.formatVersion() > FORMAT_VERSION) {
            throw new CareerStoreException("A saved result is in format " + stored.formatVersion()
                    + ", which this version of the app can't read");
        }
        return JSON.readValue(stored.json(), FixtureResult.class);
    }

    private static String compress(String json) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(bytes)) {
            gzip.write(json.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return Base64.getEncoder().encodeToString(bytes.toByteArray());
    }

    private static String decompress(String data) {
        try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(data)))) {
            return new String(gzip.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException | IllegalArgumentException e) {
            throw new CareerStoreException("The saved career is damaged", e);
        }
    }
}
