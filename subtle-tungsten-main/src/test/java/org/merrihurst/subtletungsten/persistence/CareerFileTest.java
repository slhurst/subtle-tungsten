package org.merrihurst.subtletungsten.persistence;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.merrihurst.subtletungsten.persistence.CareerStore.StoredResult;
import org.merrihurst.subtletungsten.persistence.CareerStore.StoredSnapshot;
import org.merrihurst.subtletungsten.persistence.MatchStore.StoredInnings;
import org.merrihurst.subtletungsten.persistence.MatchStore.StoredOver;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CareerFileTest {

    private static final byte[] KEY = "a key of thirty-two bytes, or so".getBytes(StandardCharsets.UTF_8);

    private static final CareerFile.Contents CONTENTS = new CareerFile.Contents(
            new StoredSnapshot(2030, 4, false, CareerMapper.FORMAT_VERSION, "data"),
            List.of(new CareerFile.FiledMatch(3, MatchMapper.FORMAT_VERSION, "{}",
                    List.of(new StoredInnings(0, "{}", List.of(new StoredOver(0, "{}")))))),
            List.of(new StoredResult(7, 2029, 2, 1, "{}")));

    private static String refusal(byte[] file, byte[] key) {
        return assertThrows(CareerFile.Unreadable.class, () -> CareerFile.read(file, key)).getMessage();
    }

    @Test
    void whatIsWrittenIsReadBack() {
        assertEquals(CONTENTS, CareerFile.read(CareerFile.write(CONTENTS, KEY), KEY));
    }

    @Test
    void aFileThatWasChangedIsRefused() {
        byte[] file = CareerFile.write(CONTENTS, KEY);
        for (int at : new int[]{12, file.length / 2, file.length - 1}) {
            byte[] changed = file.clone();
            changed[at] ^= 1;
            assertTrue(refusal(changed, KEY).contains("changed"), "byte " + at);
        }
        assertTrue(refusal(Arrays.copyOf(file, file.length - 3), KEY).contains("damaged"));
    }

    @Test
    void aFileFromAnotherServerIsRefused() {
        byte[] other = KEY.clone();
        other[0]++;
        assertTrue(refusal(CareerFile.write(CONTENTS, other), KEY).contains("another server"));
    }

    @Test
    void anythingElseIsNotACareer() {
        assertTrue(refusal(new byte[0], KEY).contains("isn't a career"));
        assertTrue(refusal("{\"career\": 1} and so on, for long enough".repeat(3).getBytes(StandardCharsets.UTF_8),
                KEY).contains("isn't a career"));
        assertTrue(refusal(new byte[CareerFile.MAX_BYTES + 1], KEY).contains("too big"));
    }

    @Test
    void moreMatchesThanACareerNeedsAreRefused() {
        CareerFile.Contents many = new CareerFile.Contents(CONTENTS.career(),
                Collections.nCopies(CareerFile.MAX_MATCHES + 1, CONTENTS.matches().getFirst()), List.of());
        assertTrue(refusal(CareerFile.write(many, KEY), KEY).contains("more matches"));
    }

    @Test
    void readingStopsAtTheLimit() throws IOException {
        try (InputStream in = new CareerFile.Bounded(new ByteArrayInputStream(new byte[10]), 10)) {
            assertEquals(10, in.readAllBytes().length);
        }
        try (InputStream in = new CareerFile.Bounded(new ByteArrayInputStream(new byte[11]), 10)) {
            assertThrows(IOException.class, in::readAllBytes);
        }
    }

    @Test
    void theKeyIsKeptBesideTheCareers(@TempDir Path directory) throws IOException {
        String db = directory.resolve("sub/careers.db").toString();
        byte[] made = new CareerFileKey(db).get();
        assertEquals(32, made.length);
        assertArrayEquals(made, new CareerFileKey(db).get(), "a restart reads the same key");
        Files.write(directory.resolve("sub/" + CareerFileKey.FILE_NAME), new byte[3]);
        assertThrows(IllegalStateException.class, () -> new CareerFileKey(db).get());
    }
}
