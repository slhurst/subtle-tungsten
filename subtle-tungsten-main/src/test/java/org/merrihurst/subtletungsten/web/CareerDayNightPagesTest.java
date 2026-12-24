package org.merrihurst.subtletungsten.web;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.merrihurst.career.Career;
import org.merrihurst.career.Worlds;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.subtletungsten.league.cricket.DayNightRounds;
import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What the career's pages tell the user of a day-night match of their own ({@code docs/day-night.md}).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CareerDayNightPagesTest {

    @LocalServerPort
    int port;

    @Autowired
    CareerRepository careers;

    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();
    private final UUID client = UUID.randomUUID();
    private Fixture fixture;

    /** Founds a career at a club at home in the day-night round, with that match the only one left to play. */
    @BeforeEach
    void startTheWeekBeforeTheRound() {
        int host = Worlds.founded().competition().fixtures().stream()
                .filter(f -> DayNightRounds.isDayNight(Worlds.founded(), f)).mapToInt(Sides::home).findFirst()
                .orElseThrow();
        Career career = Worlds.ENGINE.found("Sam", OptionalInt.of(host), 42);
        fixture = career.competition().fixtures().stream()
                .filter(f -> DayNightRounds.isDayNight(career, f) && Sides.home(f) == host).findFirst().orElseThrow();
        careers.start(client, career.withCompetition(career.competition().withFixtures(List.of(fixture)))
                .at(career.season(), DayNightRounds.WEEK - 1));
    }

    private String send(HttpRequest.Builder request) throws IOException, InterruptedException {
        HttpResponse<String> response = http.send(request
                .header("Cookie", ClientSession.CLIENT_ID_COOKIE + "=" + client).build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode(), response.body());
        return response.body();
    }

    private String get(String path) throws IOException, InterruptedException {
        return send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)));
    }

    @Test
    void theHubItsPressAndTheTeamSheetSayItsADayNightMatch() throws Exception {
        String press = get("/career");
        assertTrue(press.contains("id=\"pressPreview\"") && press.contains("the day-night round, so expect the pink ball"
                + " to talk once the lights come on."), press);
        assertFalse(press.contains("id=\"dayNight\""), "the note waits until the match is next");

        String hub = send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/career/continue"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.noBody()));
        assertTrue(hub.contains("id=\"dayNight\"") && hub.contains("a day-night match with a pink ball, which swings and"
                + " seams the most under the floodlights."), hub);

        String sheet = get("/career/squad/pick?fixtureId=" + fixture.id());
        assertTrue(sheet.contains("a day-night match with a pink ball: play starts in the afternoon"), sheet);
        // The month's dew is for limited-overs matches, so the forecast says this one has none
        assertTrue(sheet.contains("August is dry and clear, with more dew in the evenings."), sheet);
        assertTrue(sheet.contains("Bad light won&#39;t stop play, and dew never settles in a match of more than a day.")
                || sheet.contains("Bad light won't stop play, and dew never settles in a match of more than a day."), sheet);
    }

    @Test
    void theClubsSeasonMarksTheMatch() throws Exception {
        assertTrue(get("/career/fixtures?club=mine").contains("Day-night, pink ball"));
    }
}
