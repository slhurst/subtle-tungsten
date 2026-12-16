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

import static org.junit.jupiter.api.Assertions.*;

/**
 * The manager's pages and the League's history, looked at through a started career.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CareerManagerPagesTest {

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

    private HttpResponse<String> post(String path, String form) throws IOException, InterruptedException {
        return send(request(path).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)));
    }

    @Test
    void theManagersAndHistoryPagesShowACareer() throws Exception {
        get("/");
        for (String page : new String[]{"/career/board", "/career/jobs", "/career/review", "/career/honours",
                "/career/clubs", "/career/clubs/18", "/career/sacked",
                "/career/achievements"}) {
            assertTrue(get(page).contains("Start a career"), page);
        }
        post("/career/new", "name=Sam&club=unknown&seed=11&difficulty=EASY");
        assertTrue(get("/career/board").contains("value=\"EASY\" selected"));
        String changed = post("/career/difficulty", "difficulty=HARD").body();
        assertTrue(changed.contains("Difficulty set to Hard.") && changed.contains("value=\"HARD\" selected"),
                changed);
        assertEquals(400, post("/career/difficulty", "difficulty=IMPOSSIBLE").statusCode());

        String board = get("/career/board");
        assertTrue(board.contains("The board"), board);
        assertTrue(board.contains("What moves their confidence"), board);
        assertTrue(board.contains("Unknown"), board);
        assertEquals(!board.contains("no club"), board.contains("id=\"resign\""), "only a manager with a club can resign");
        assertEquals(board.contains("id=\"resign\""), board.contains("data-confirm=\"Resign from"), "resigning asks first");

        String answer = post("/career/board/wages", "").body();
        assertTrue(answer.contains("id=\"message\""), answer);

        String jobs = get("/career/jobs");
        assertTrue(jobs.contains("Who manages whom"), jobs);
        assertTrue(jobs.contains("Your career"), jobs);
        assertEquals(400, post("/career/jobs", "action=dance").statusCode());
        assertEquals(409, post("/career/jobs", "action=accept&clubId=1").statusCode());

        String achievements = get("/career/achievements");
        assertTrue(achievements.contains("id=\"matchAchievements\""), achievements);
        assertTrue(achievements.contains("Defend under 120 in a T20."), achievements);

        String honours = get("/career/honours");
        assertTrue(honours.contains("Most championships"), honours);
        String year = honours.replaceAll("(?s).*review\\?season=(\\d+).*", "$1");
        String review = get("/career/review?season=" + year);
        assertTrue(review.contains("Movement"), review);
        assertEquals(404, send(request("/career/review?season=1")).statusCode());

        assertTrue(get("/career/clubs").contains("County Championship"));
        String club = get("/career/clubs/18");
        assertTrue(club.contains("Past greats"), club);
        assertTrue(club.contains("id=\"rivals\"") && club.contains("Fierce rivals"), club);
        assertEquals(404, send(request("/career/clubs/9999")).statusCode());

        // Resigning leaves a job to look for, and the sacked page only explains a sacking
        assertTrue(post("/career/jobs", "action=resign").body().contains("You are out of work"));
        assertTrue(get("/career/sacked?clubId=18").contains("Jobs"));
        String jobless = get("/career/board");
        assertTrue(jobless.contains("no club") && !jobless.contains("id=\"resign\""), jobless);
    }
}
