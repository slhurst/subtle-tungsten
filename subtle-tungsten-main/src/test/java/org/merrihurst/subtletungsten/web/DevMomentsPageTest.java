package org.merrihurst.subtletungsten.web;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The development page for key moments, fetched as a browser would under the {@code dev} profile, with what it needs
 * to play one: its script, the stage, and three.js where the import map says it is.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("dev")
class DevMomentsPageTest {

    @LocalServerPort
    int port;

    private final HttpClient http = HttpClient.newHttpClient();

    private HttpResponse<String> get(String path) throws IOException, InterruptedException {
        return http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void thePageIsServedWithTheImportMapAndItsScript() throws Exception {
        HttpResponse<String> page = get("/dev/moments");
        assertEquals(200, page.statusCode());
        assertTrue(page.body().contains("\"three\": \"/webjars/three/build/three.module.js\""));
        assertTrue(page.body().contains("<script type=\"module\" src=\"/dev/moments.js\"></script>"));
        // The import map only counts if it comes before the module that needs it
        assertTrue(page.body().indexOf("importmap") < page.body().indexOf("type=\"module\""));
    }

    @Test
    void whatThePageImportsIsServed() throws Exception {
        HttpResponse<String> script = get("/dev/moments.js");
        assertEquals(200, script.statusCode());
        assertTrue(script.headers().firstValue("Content-Type").orElse("").startsWith("text/javascript"));
        assertEquals(200, get("/moments3d.js").statusCode());
        // The stage imports its parts by relative paths, which are served from beside it
        assertEquals(200, get("/moments3d/figures.js").statusCode());
        // The kinds the page doesn't write out itself are the director's, as JSON
        HttpResponse<String> directed = get("/dev/moments/script/runOut?bowler=SPIN");
        assertEquals(200, directed.statusCode());
        assertTrue(directed.body().contains("\"kind\":\"THROW\""));
        assertEquals(404, get("/dev/moments/script/googly").statusCode());
        // three.js is asked for without its version, and its module imports the rest of itself from beside it
        assertEquals(200, get("/webjars/three/build/three.module.js").statusCode());
        assertEquals(200, get("/webjars/three/build/three.core.js").statusCode());
    }
}
