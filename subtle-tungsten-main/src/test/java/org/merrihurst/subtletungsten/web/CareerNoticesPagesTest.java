package org.merrihurst.subtletungsten.web;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.io.IOException;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * What a career's squad, market, academy and jobs forms say on the page they return to.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CareerNoticesPagesTest {

    @LocalServerPort
    int port;

    private final HttpClient http = HttpClient.newBuilder().cookieHandler(new CookieManager())
            .followRedirects(HttpClient.Redirect.NORMAL).build();

    private HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private String get(String path) throws IOException, InterruptedException {
        HttpResponse<String> response = send(request(path));
        assertEquals(200, response.statusCode(), response::body);
        return response.body();
    }

    private String post(String path, String form) throws IOException, InterruptedException {
        HttpResponse<String> response = send(request(path)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)));
        assertEquals(200, response.statusCode(), response::body);
        return response.body();
    }

    private static String first(String html, String regex) {
        Matcher m = Pattern.compile(regex, Pattern.DOTALL).matcher(html);
        assertTrue(m.find(), regex + " in " + html);
        return m.group(1);
    }

    /** What the page says was done. */
    private static String said(String html) {
        return first(html, "id=\"done\">([^<]*)<").replace("&#39;", "'");
    }

    @Test
    void everyFormSaysWhatItDid() throws Exception {
        get("/");
        assertEquals("Your career has begun.", said(post("/career/new", "name=Sam&club=18&seed=42")));

        // Searches, which are kept even though the bare market goes back to the last one
        assertEquals("Search saved.", said(post("/career/market/filters", "filterName=cheap&search=1&role=PACE")));
        get("/career/market?search=1&role=PACE");
        assertEquals("Saved search removed.", said(post("/career/market/filters/delete", "filterName=cheap")));

        // A free agent, offered what he asks for
        Matcher agents = Pattern.compile("href=\"/career/market/player\\?id=(\\d+)\"")
                .matcher(get("/career/market?search=1&free=true&interest=KEEN"));
        assertTrue(agents.find(), "somebody's keen");
        String id = agents.group(1);
        String player = get("/career/market/player?id=" + id);
        String name = first(player, "<h1[^>]*>([^<]+)<").strip().replace("&#39;", "'");
        String form = player.substring(player.indexOf("id=\"offerForm\""));
        String signed = post("/career/market/offer", "id=" + id
                + "&wage=" + first(form, "name=\"wage\"[^>]*value=\"(\\d+)\"") + "&seasons=2&fullTime=true");
        assertEquals("Signed " + name + " for 2 seasons.", said(signed));

        assertEquals("Released " + name + ".", said(post("/career/squad/release", "id=" + id)));

        // The academy
        String academy = get("/career/academy");
        String youngster = first(academy, "action=\"/career/academy/release\".*?<input[^>]*name=\"id\" value=\"(\\d+)\"");
        assertTrue(said(post("/career/academy/release", "id=" + youngster)).endsWith(" has left your academy."));
        youngster = first(get("/career/academy"),
                "action=\"/career/academy/promote\".*?<input[^>]*name=\"id\" value=\"(\\d+)\"");
        assertTrue(said(post("/career/academy/promote", "id=" + youngster))
                .endsWith(" has joined your squad from the academy."));

        // The side
        String fixture = first(get("/career/squad/pick"), "name=\"fixtureId\" value=\"(\\d+)\"");
        assertEquals("The team sheet starts from your last side in each format, now and for your next matches.",
                said(post("/career/squad/pick", "fixtureId=" + fixture + "&action=start&from=LAST_SIDE")));
        assertEquals("The team sheet starts from the selectors' side, now and for your next matches.",
                said(post("/career/squad/pick", "fixtureId=" + fixture + "&action=start&from=SELECTORS")));

        // Jobs
        assertTrue(said(post("/career/jobs", "action=resign")).startsWith("You resigned from "));
    }

    @Test
    void theAddressCantMakeAPageSayAnythingElse() throws Exception {
        get("/");
        post("/career/new", "name=Sam&club=18&seed=42");
        for (String query : new String[]{"done=NOPE", "done=SIGNED", "done=SIGNED&donePlayer=1&doneSeasons=999",
                "done=RELEASED&donePlayer=999999999", "done=RELEASED&donePlayer=%3Cb%3E",
                "done=ACCEPTED&doneClub=999999"}) {
            assertFalse(get("/career/squad?" + query).contains("id=\"done\""), query);
        }
    }
}
