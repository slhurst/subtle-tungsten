package org.merrihurst.subtletungsten.web;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.store.CareerStore.StoredCareer;
import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.merrihurst.subtletungsten.service.CareerService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.io.IOException;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Several careers in one browser: listed, opened, kept apart from each other's pages and deleted.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SeveralCareersPagesTest {

    private static final Pattern FORM = Pattern.compile("<form\\b[^>]*>");
    private static final Pattern ACTION = Pattern.compile("action=\"(/career[^\"]*)\"");
    private static final Set<String> ABOUT_NO_CAREER =
            Set.of("/career/new", "/career/upload", "/career/open", "/career/delete");

    @LocalServerPort
    int port;

    @Autowired
    CareerService careers;

    private final CookieManager cookies = new CookieManager();
    private final HttpClient http = HttpClient.newBuilder().cookieHandler(cookies)
            .followRedirects(HttpClient.Redirect.NORMAL).build();

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Accept", "text/html");
    }

    private HttpResponse<String> get(String path) throws IOException, InterruptedException {
        return http.send(request(path).build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String path, String form) throws IOException, InterruptedException {
        return http.send(request(path).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private UUID client() {
        return UUID.fromString(cookies.getCookieStore().getCookies().stream()
                .filter(c -> ClientSession.CLIENT_ID_COOKIE.equals(c.getName())).findFirst().orElseThrow().getValue());
    }

    private UUID current() {
        return careers.career(client()).orElseThrow().id();
    }

    @Test
    void careersAreKeptSideBySideAndAPageOfOneNeverActsOnAnother() throws Exception {
        get("/");
        assertFalse(get("/career/new").body().contains("id=\"otherCareers\""));
        post("/career/new", "name=Sam&club=18&seed=7");
        UUID first = current();
        String hub = post("/career/continue", "career=" + first).body();
        String fixture = TeamSheets.fixtureId(hub);
        String sheet = TeamSheets.form(get("/career/squad/pick?fixtureId=" + fixture).body(), fixture, "play");
        HttpResponse<String> match = post("/career/squad/pick", sheet + "&career=" + first);
        String matchId = match.uri().toString().replaceAll(".*matchId=(\\d+).*", "$1");

        assertTrue(get("/career/new").body().contains("id=\"otherCareers\""), "a new one joins it");
        assertEquals(200, post("/career/new", "name=Alex&club=unknown&seed=8").statusCode());
        UUID second = current();
        assertNotEquals(first, second);

        String list = get("/career/menu").body();
        assertTrue(list.contains("Kent") && list.contains("Sam · Men"), list);
        assertTrue(list.contains("Alex") && list.contains("Season 2027, week 1") && list.contains("Last played"), list);
        assertFalse(list.contains(client().toString()), "the client's id is its credential");

        // A tab still showing the first career
        for (String stale : List.of("career=" + first, "career=nonsense", "")) {
            HttpResponse<String> refused = post("/career/continue", stale);
            assertEquals(409, refused.statusCode(), stale);
            assertTrue(refused.body().contains("another of your careers")
                    && refused.body().contains("href=\"/career/menu\""), refused.body());
        }
        assertEquals(409, post("/career/board/wages", "amount=1&career=" + first).statusCode());
        assertEquals(409, get("/career/download?career=" + first).statusCode());
        assertEquals(0, careers.career(client()).orElseThrow().week(), "nothing was done to the second");

        // The first's match is only shown once the first is open
        for (String page : List.of("/match?matchId=", "/afterInnings?matchId=")) {
            HttpResponse<String> elsewhere = get(page + matchId);
            assertTrue(elsewhere.uri().toString().endsWith("/career/menu?match=" + matchId), elsewhere.uri().toString());
            assertTrue(elsewhere.body().contains("id=\"matchElsewhere\""));
        }
        HttpResponse<String> opened = post("/career/open", "id=" + first + "&match=" + matchId);
        assertTrue(opened.uri().toString().endsWith("/match?matchId=" + matchId));
        assertTrue(opened.body().contains("id=\"careerHub\""), "it's the open career's match again");
        assertEquals(first, current());
        assertTrue(get("/career").body().contains("Back to the match"));
        assertEquals(400, get("/match?matchId=nonsense").statusCode());

        assertEquals(404, post("/career/open", "id=" + UUID.randomUUID()).statusCode());
        assertEquals(400, post("/career/delete", "id=" + first).statusCode(), "it must be confirmed");
        assertEquals(404, post("/career/delete", "confirm=yes&id=" + UUID.randomUUID()).statusCode());
        HttpResponse<String> deleted = post("/career/delete", "confirm=yes&id=" + first);
        assertTrue(deleted.body().contains("The career has been deleted."), deleted.body());
        assertEquals(List.of(second), careers.careers(client()).stream().map(StoredCareer::id).toList());
        assertFalse(get("/").body().contains("matchId=" + matchId), "its match went with it");
        HttpResponse<String> none = post("/career/delete", "confirm=yes&id=" + second);
        assertTrue(none.body().contains("Start a career"), "there are none left to list");
    }

    @Test
    void noMoreAreStartedThanMayBeKept() throws Exception {
        get("/");
        for (int i = 0; i < CareerRepository.MAX_CAREERS; i++) {
            assertEquals(200, post("/career/new", "name=Sam&club=18&seed=7").statusCode());
        }
        HttpResponse<String> refused = post("/career/new", "name=Sam&club=18&seed=7");
        assertEquals(409, refused.statusCode());
        assertTrue(refused.body().contains("the most you can keep"), refused.body());
        assertTrue(get("/career/new").body().contains("id=\"careersFull\""));
        assertTrue(get("/career/menu").body().contains("id=\"careersFull\""));
    }

    /**
     * Every form that changes a career must say which it's of, or it's refused once the client has two.
     */
    @Test
    void everyFormOfACareersPageSaysWhichCareerItsOf() throws IOException {
        int forms = 0;
        try (Stream<Path> templates = Files.walk(Path.of("src/main/resources/templates"))) {
            for (Path template : templates.filter(p -> p.toString().endsWith(".mustache")).toList()) {
                String page = Files.readString(template);
                Matcher form = FORM.matcher(page);
                while (form.find()) {
                    Matcher action = ACTION.matcher(form.group());
                    if (form.group().contains("method=\"post\"") && action.find()
                            && !ABOUT_NO_CAREER.contains(action.group(1))) {
                        forms++;
                        assertTrue(page.startsWith("{{> partials/careerField}}", form.end()),
                                template + " needs {{> partials/careerField}} straight after " + form.group());
                    }
                }
            }
        }
        assertTrue(forms > 30, "the forms were found: " + forms);
    }

    @Test
    void thePagesFormsSendTheCareerTheyreOf() throws Exception {
        get("/");
        post("/career/new", "name=Sam&club=18&seed=7");
        for (String page : List.of("/career", "/career/squad", "/career/board", "/career/tickets", "/career/stadium",
                "/career/staff", "/career/sponsors", "/career/market?search=1", "/career/jobs", "/career/fixtures")) {
            String body = get(page).body();
            Matcher form = FORM.matcher(body);
            while (form.find()) {
                Matcher action = ACTION.matcher(form.group());
                if (form.group().contains("method=\"post\"") && action.find()) {
                    assertTrue(body.startsWith("<input type=\"hidden\" name=\"career\" value=\"" + current() + "\">",
                            form.end()), page + ": " + form.group());
                }
            }
        }
    }
}
