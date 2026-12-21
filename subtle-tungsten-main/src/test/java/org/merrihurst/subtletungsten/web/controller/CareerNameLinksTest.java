package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.merrihurst.subtletungsten.web.TeamSheets;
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
 * The links from the names on the news, the stats and the scorecards, and the ways back from where they lead.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CareerNameLinksTest {

    @LocalServerPort
    int port;

    private final HttpClient http = HttpClient.newBuilder().cookieHandler(new CookieManager())
            .followRedirects(HttpClient.Redirect.NORMAL).build();

    private String send(HttpRequest.Builder request) throws IOException, InterruptedException {
        HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode(), response::body);
        // Mustache escapes the equals signs of an address it's given, which a browser reads back
        return response.body().replace("&#x3D;", "=").replace("&amp;", "&");
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private String get(String path) throws IOException, InterruptedException {
        return send(request(path));
    }

    private String post(String path, String form) throws IOException, InterruptedException {
        return send(request(path).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)));
    }

    private static String first(String page, String pattern) {
        Matcher matcher = Pattern.compile(pattern, Pattern.DOTALL).matcher(page);
        assertTrue(matcher.find(), pattern + " in " + page);
        return matcher.group(1);
    }

    @BeforeAll
    void playAWeek() throws Exception {
        get("/");
        post("/career/new", "name=Sam&club=18&seed=42");
        String hub = post("/career/continue", "");
        Pattern fixtureId = TeamSheets.FIXTURE;
        Matcher own = fixtureId.matcher(hub);
        for (int fixtures = 0; fixtures < 4 && own.find(); fixtures++) {
            String id = own.group(1);
            hub = post("/career/squad/pick", TeamSheets.form(get("/career/squad/pick?fixtureId=" + id), id,
                    "simulate"));
            own = fixtureId.matcher(hub);
        }
    }

    @Test
    void theNewsLinksTheClubsItNames() throws Exception {
        String news = first(get("/career"), "id=\"newsTitle\"(.*?)</section>");
        String club = first(news, "href=\"(/career/clubs/\\d+\\?from=hub)\"");
        assertTrue(get(club).contains("<a href=\"/career\" id=\"back\">&larr; The hub</a>"), club);
        assertTrue(get("/career/jobs").contains("?from=jobs\">"), "the jobs page's news too");
    }

    @Test
    void theStatsLeadersLinkPlayersAndClubs() throws Exception {
        String leaders = first(get("/career/stats"), "id=\"leaders\"(.*)</main>");
        String player = first(leaders, "href=\"(/career/(?:squad|market)/player\\?id=\\d+&from=stats-[A-Z_]+)\"");
        assertTrue(get(player).contains("&larr; Stats</a>"), player);
        String club = first(leaders, "href=\"(/career/clubs/\\d+\\?from=stats-[A-Z_]+)\"");
        assertTrue(get(club).contains("&larr; Stats</a>"), club);
    }

    @Test
    void aScorecardLinksItsClubs() throws Exception {
        String scorecard = first(get("/career/fixtures?week=1"), "href=\"(/career/scorecard\\?fixtureId=\\d+)\"");
        String page = get(scorecard);
        assertTrue(page.matches("(?s).*<li[^>]*><span><a href=\"/career/[^\"]+\">.*"), "a player is linked");
        String club = first(page, "id=\"scorecardTitle\"[^>]*><a href=\"([^\"]+)\"");
        assertTrue(get(club).contains("<a href=\"" + scorecard + "\" id=\"back\">"), club);
    }

    @Test
    void anUnknownWayBackIsIgnored() throws Exception {
        assertTrue(get("/career/clubs/18?from=https://example.com").contains("<a href=\"/career/clubs\" id=\"back\">"));
    }
}
