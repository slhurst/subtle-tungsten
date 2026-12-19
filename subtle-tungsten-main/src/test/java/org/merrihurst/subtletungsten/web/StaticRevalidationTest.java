package org.merrihurst.subtletungsten.web;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.util.DigestUtils;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * After a deploy, a page mustn't pair a new static file with an old one the browser kept, which matters most for the
 * 3D stage's modules, so the browser is told to check each with the server, by a hash of what it holds.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class StaticRevalidationTest {

    private static final List<String> FILES = List.of("/moments3d.js", "/moments3d/sums.js", "/moments.js",
            "/app.js", "/style.css", "/webjars/three/build/three.module.js");

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort
    int port;

    @Test
    void everyStaticFileIsRevalidatedByAHashOfItsContent() throws Exception {
        for (String path : FILES) {
            HttpResponse<byte[]> response = get(path, null);
            assertEquals(200, response.statusCode(), path);
            assertTrue(response.headers().firstValue("Cache-Control").orElse("").contains("no-cache"), path);
            assertTrue(response.headers().firstValue("Last-Modified").isEmpty(), path);
            assertEquals("\"0" + DigestUtils.md5DigestAsHex(response.body()) + "\"",
                    response.headers().firstValue("ETag").orElseThrow(), path);
        }
    }

    @Test
    void anUnchangedCopyIsKeptAndAnotherIsReplaced() throws Exception {
        for (String path : FILES) {
            String etag = get(path, null).headers().firstValue("ETag").orElseThrow();
            assertEquals(304, get(path, etag).statusCode(), path);
            assertEquals(200, get(path, "\"" + "0".repeat(32) + "\"").statusCode(), path);
        }
    }

    @Test
    void theStagesPartsAreToldApart() throws Exception {
        assertNotEquals(get("/moments3d.js", null).headers().firstValue("ETag"),
                get("/moments3d/sums.js", null).headers().firstValue("ETag"));
    }

    private HttpResponse<byte[]> get(String path, String ifNoneMatch) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
        if (ifNoneMatch != null) {
            request.header("If-None-Match", ifNoneMatch);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
    }
}
