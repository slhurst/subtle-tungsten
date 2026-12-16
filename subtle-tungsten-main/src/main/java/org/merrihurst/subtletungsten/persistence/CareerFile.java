package org.merrihurst.subtletungsten.persistence;

import org.merrihurst.subtletungsten.persistence.CareerStore.StoredResult;
import org.merrihurst.subtletungsten.persistence.CareerStore.StoredSnapshot;
import org.merrihurst.subtletungsten.persistence.MatchStore.StoredInnings;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * A career as a file to download: a header, a signature, and compressed JSON holding what the stores hold, as their
 * mappers wrote it, so that a new part of a career is carried without being listed here.
 * <p>
 * An upload is whatever a stranger cares to send, and the mappers trust what they read: a hand-made career could ask
 * for any amount of work from a server that others are using. So a file carries a signature (HMAC-SHA-256) made with
 * the server's own key, which is checked before anything is uncompressed or parsed, and only a file this server (or
 * another with its key) wrote is read. It holds no client id, which is the only credential a browser has.
 */
public final class CareerFile {

    /**
     * The largest file read. A career's history grows by a few hundred kilobytes, compressed, a season.
     */
    public static final int MAX_BYTES = 64 * 1024 * 1024;

    /**
     * The most a file is read as, uncompressed. It only matters for a file signed with a key that has leaked.
     */
    static final long MAX_JSON_BYTES = 512L * 1024 * 1024;

    /**
     * A career only needs the matches of the user's own fixtures of its week.
     */
    static final int MAX_MATCHES = 20;

    private static final byte[] HEADER = "STCAREER1\n".getBytes(StandardCharsets.US_ASCII);
    private static final String ALGORITHM = "HmacSHA256";
    private static final int SIGNATURE_BYTES = 32;

    // Unknown properties are refused: nothing but this class writes these files
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    /**
     * A match's rows, without whose they were or the form that started it.
     */
    public record FiledMatch(long matchId, int formatVersion, String json, List<StoredInnings> inningses) {
        public FiledMatch {
            Objects.requireNonNull(json, "json");
            inningses = List.copyOf(inningses);
        }
    }

    public record Contents(StoredSnapshot career, List<FiledMatch> matches, List<StoredResult> results) {
        public Contents {
            Objects.requireNonNull(career, "career");
            matches = List.copyOf(matches);
            results = List.copyOf(results);
        }
    }

    /**
     * Thrown when a file can't be taken. The message is written for the user.
     */
    public static final class Unreadable extends RuntimeException {
        public Unreadable(String message) {
            super(message);
        }

        public Unreadable(String message, Throwable cause) {
            super(message, cause);
        }
    }

    private CareerFile() {
    }

    public static byte[] write(Contents contents, byte[] key) {
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(packed)) {
            JSON.writeValue(gzip, contents);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        byte[] body = packed.toByteArray();
        byte[] file = Arrays.copyOf(HEADER, HEADER.length + SIGNATURE_BYTES + body.length);
        System.arraycopy(sign(key, body, 0, body.length), 0, file, HEADER.length, SIGNATURE_BYTES);
        System.arraycopy(body, 0, file, HEADER.length + SIGNATURE_BYTES, body.length);
        return file;
    }

    /**
     * @throws Unreadable if it isn't a career file, was changed or signed with another key, or is too big
     */
    public static Contents read(byte[] file, byte[] key) {
        int start = HEADER.length + SIGNATURE_BYTES;
        if (file.length > MAX_BYTES) {
            throw new Unreadable("That file is too big to be a career");
        }
        if (file.length <= start || !Arrays.equals(file, 0, HEADER.length, HEADER, 0, HEADER.length)) {
            throw new Unreadable("That isn't a career file");
        }
        byte[] signature = Arrays.copyOfRange(file, HEADER.length, start);
        if (!MessageDigest.isEqual(signature, sign(key, file, start, file.length - start))) {
            throw new Unreadable("That career file is damaged, has been changed, or came from another server");
        }
        try (InputStream json = new Bounded(new GZIPInputStream(
                new ByteArrayInputStream(file, start, file.length - start)), MAX_JSON_BYTES)) {
            Contents contents = JSON.readValue(json, Contents.class);
            if (contents.matches().size() > MAX_MATCHES) {
                throw new Unreadable("That career file has more matches than a career needs");
            }
            return contents;
        } catch (Unreadable e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            throw new Unreadable("That career file can't be read", e);
        }
    }

    private static byte[] sign(byte[] key, byte[] data, int from, int length) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(key, ALGORITHM));
            mac.update(data, from, length);
            return mac.doFinal();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Can't sign career files", e);
        }
    }

    /**
     * Fails once more than {@code limit} bytes have been read, rather than ending as if that were all there was.
     */
    static final class Bounded extends InputStream {
        private final InputStream in;
        private long left;

        Bounded(InputStream in, long limit) {
            this.in = in;
            this.left = limit;
        }

        @Override
        public int read() throws IOException {
            int b = in.read();
            if (b >= 0) {
                count(1);
            }
            return b;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            int n = in.read(buffer, offset, length);
            if (n > 0) {
                count(n);
            }
            return n;
        }

        private void count(int n) throws IOException {
            left -= n;
            if (left < 0) {
                throw new IOException("More than the limit");
            }
        }

        @Override
        public void close() throws IOException {
            in.close();
        }
    }
}
