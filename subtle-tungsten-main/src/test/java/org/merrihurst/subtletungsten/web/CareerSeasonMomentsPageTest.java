package org.merrihurst.subtletungsten.web;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.Career;
import org.merrihurst.career.SeasonEnds.Did;
import org.merrihurst.career.SeasonEnds;
import org.merrihurst.career.Worlds;
import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The hub in the pre-season after the user's club has won something ({@code docs/3d-moments.md}, "Season moments"):
 * what it says, what it loads to play it, and the picture it's given when it asks.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CareerSeasonMomentsPageTest {

    @LocalServerPort
    int port;

    @Autowired
    CareerRepository careers;

    private final HttpClient http = HttpClient.newHttpClient();

    /** A browser whose career is the given one. */
    private UUID browserWith(Career career) {
        UUID client = UUID.randomUUID();
        careers.start(client, career.withId(UUID.fromString("00000000-0000-0000-0000-000000000042")));
        return client;
    }

    private HttpResponse<String> get(UUID client, String path) throws IOException, InterruptedException {
        return http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Cookie", ClientSession.CLIENT_ID_COOKIE + "=" + client).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private Career rolled(Did... did) {
        return SeasonEnds.having(Worlds.afterFirstSeason(), did);
    }

    @Test
    void theHubCelebratesATitleAndACupAndOffersTheirPictures() throws Exception {
        Career career = rolled(Did.CHAMPIONS, Did.PROMOTED, Did.CUP);
        int season = career.season() - 1;
        UUID client = browserWith(career);

        String hub = get(client, "/career").body();

        assertTrue(hub.contains("id=\"seasonMoments\""), hub);
        assertTrue(hub.contains("<strong>Champions of "), hub);
        assertTrue(hub.contains(", " + season + "</strong> <span class=\"text-body-secondary\">Promoted to the County Championship"),
                hub);
        assertTrue(hub.contains("<strong>Challenge Cup winners, " + season + "</strong>"), hub);
        assertTrue(hub.contains("data-kind=\"LEAGUE\" data-key=\"seasonMoment:00000000-0000-0000-0000-000000000042:"
                + season + ":LEAGUE\""), hub);
        assertTrue(hub.contains("data-kind=\"CUP\""), hub);
        // The words are there without scripts; the buttons are the script's to show, and the stage isn't fetched
        // until something is played
        assertTrue(hub.contains("season-moment-watch hidden"), hub);
        assertTrue(hub.contains("<script src=\"/seasonMoments.js\" defer></script>"), hub);
        assertTrue(hub.contains("<script src=\"/moments.js\" defer></script>"), hub);
        assertTrue(hub.contains("id=\"momentOverlay\""), hub);
        assertFalse(hub.contains("moments3d.js"), hub);
        assertTrue(hub.indexOf("id=\"nextTitle\"") < hub.indexOf("id=\"seasonMoments\""),
                "what's next stays first, so its button is where it always is");
        assertEquals(200, get(client, "/seasonMoments.js").statusCode());

        HttpResponse<String> title = get(client, "/career/moment?kind=LEAGUE");
        assertEquals(200, title.statusCode());
        assertTrue(title.headers().firstValue("Content-Type").orElse("").startsWith("application/json"));
        assertTrue(title.body().contains("\"kind\":\"TROPHY\",\"actor\":\"squad1\",\"detail\":\"LEAGUE\""), title.body());
        assertTrue(title.body().contains("\"actor\":\"squad11\""), title.body());
        assertTrue(get(client, "/career/moment?kind=cup").body().contains("\"detail\":\"CUP\""));
        // Promotion came with the title, so it has no picture of its own
        assertEquals(404, get(client, "/career/moment?kind=PROMOTION").statusCode());
        assertEquals(404, get(client, "/career/moment?kind=RELEGATION").statusCode());
    }

    @Test
    void promotionAloneIsCelebratedWithoutATrophy() throws Exception {
        UUID client = browserWith(rolled(Did.PROMOTED));

        String hub = get(client, "/career").body();

        assertTrue(hub.contains("<strong>Promoted to the County Championship, "), hub);
        assertFalse(hub.contains("data-kind=\"LEAGUE\""), hub);
        HttpResponse<String> picture = get(client, "/career/moment?kind=PROMOTION");
        assertEquals(200, picture.statusCode());
        assertFalse(picture.body().contains("TROPHY"), picture.body());
    }

    @Test
    void theHubOfAClubWithNothingToCelebrateIsAsItWas() throws Exception {
        UUID client = browserWith(rolled(Did.RELEGATED));

        String hub = get(client, "/career").body();

        assertTrue(hub.contains("Continue"), hub);
        assertFalse(hub.contains("seasonMoment"), hub);
        assertFalse(hub.contains("moments.js"), hub);
        assertFalse(hub.contains("momentOverlay"), hub);
        assertEquals(404, get(client, "/career/moment?kind=LEAGUE").statusCode());
    }

    @Test
    void theCelebrationIsOverOnceTheSeasonStarts() throws Exception {
        Career career = rolled(Did.CHAMPIONS, Did.CUP);
        UUID client = browserWith(career.at(career.season(), 1));

        assertFalse(get(client, "/career").body().contains("seasonMoment"));
        assertEquals(404, get(client, "/career/moment?kind=CUP").statusCode());
    }

    @Test
    void aBrowserWithoutACareerHasNoPicture() throws Exception {
        assertEquals(404, get(UUID.randomUUID(), "/career/moment?kind=LEAGUE").statusCode());
    }
}
