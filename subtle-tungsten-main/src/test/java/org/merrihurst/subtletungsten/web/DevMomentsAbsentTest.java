package org.merrihurst.subtletungsten.web;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The development page for key moments is for whoever is working on the stage, so the app as it's normally run
 * doesn't serve it.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DevMomentsAbsentTest {

    @LocalServerPort
    int port;

    @Test
    void neitherThePageNorItsScriptIsServedWithoutTheDevProfile() throws Exception {
        HttpClient http = HttpClient.newHttpClient();
        for (String path : new String[]{"/dev/moments", "/dev/moments.js", "/moments3dDemo.html"}) {
            HttpResponse<String> response = http.send(
                    HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(404, response.statusCode(), path);
        }
    }
}
