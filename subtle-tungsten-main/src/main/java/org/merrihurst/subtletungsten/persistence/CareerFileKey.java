package org.merrihurst.subtletungsten.persistence;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Objects;

/**
 * The key that signs career files (see {@link CareerFile}), kept in a file beside the careers database, so that a file
 * downloaded before a restart can still be uploaded after it. It's made the first time it's needed. A server given
 * another's key file takes the careers downloaded from that one.
 */
@Component
public class CareerFileKey {

    static final String FILE_NAME = "career-files.key";
    private static final int BYTES = 32;

    private static final SecureRandom RANDOM = new SecureRandom();

    private final Path file;
    private byte[] key;

    public CareerFileKey(@Value("${subtletungsten.careers-db}") String careersDb) {
        this.file = Path.of(careersDb).toAbsolutePath().resolveSibling(FILE_NAME);
    }

    /**
     * @throws UncheckedIOException if the key can't be read or made
     * @throws IllegalStateException if the file isn't a key, which is left as it is rather than replaced
     */
    public synchronized byte[] get() {
        if (key == null) {
            try {
                if (!Files.exists(file)) {
                    create();
                }
                byte[] read = Files.readAllBytes(file);
                if (read.length != BYTES) {
                    throw new IllegalStateException(file + " isn't a key for career files");
                }
                key = read;
            } catch (IOException e) {
                throw new UncheckedIOException("Can't read the key for career files, " + file, e);
            }
        }
        return key.clone();
    }

    private void create() throws IOException {
        byte[] fresh = new byte[BYTES];
        RANDOM.nextBytes(fresh);
        // The file is absolute and has a name, so it has a directory
        Path directory = Objects.requireNonNull(file.getParent());
        Files.createDirectories(directory);
        // Written elsewhere and moved into place, so that a crash part way never leaves half a key. A temporary file is
        // only readable by its owner
        Path written = Files.createTempFile(directory, FILE_NAME, ".new");
        try {
            Files.write(written, fresh);
            // A plain move, as an atomic one would write over a key another had just made
            Files.move(written, file);
        } catch (FileAlreadyExistsException _) {
            // Another made it first, and theirs is the key
        } finally {
            Files.deleteIfExists(written);
        }
    }
}
