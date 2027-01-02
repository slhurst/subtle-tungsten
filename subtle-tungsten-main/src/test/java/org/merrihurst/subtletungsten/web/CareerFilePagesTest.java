package org.merrihurst.subtletungsten.web;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.Career;
import org.merrihurst.career.OwnFixture;
import org.merrihurst.career.Worlds;
import org.merrihurst.career.store.CareerStore;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.persistence.CareerFile;
import org.merrihurst.subtletungsten.persistence.CareerFileKey;
import org.merrihurst.subtletungsten.persistence.CareerMapper;
import org.merrihurst.subtletungsten.repository.MatchRepository;
import org.merrihurst.subtletungsten.service.CareerService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A career downloaded in one browser and uploaded in another.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CareerFilePagesTest {

    @LocalServerPort
    int port;

    @Autowired
    CareerService careers;

    @Autowired
    MatchRepository matches;

    @Autowired
    CareerFileKey key;

    @Autowired
    CareerStore store;

    /**
     * A browser of its own, with its own cookie.
     */
    private final class Browser {
        private final CookieManager cookies = new CookieManager();
        private final HttpClient http = HttpClient.newBuilder().cookieHandler(cookies)
                .followRedirects(HttpClient.Redirect.NORMAL).build();

        private HttpRequest.Builder request(String path) {
            return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
        }

        String get(String path) throws IOException, InterruptedException {
            return http.send(request(path).build(), HttpResponse.BodyHandlers.ofString()).body();
        }

        HttpResponse<String> post(String path, String form) throws IOException, InterruptedException {
            return http.send(request(path).header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(form)).build(), HttpResponse.BodyHandlers.ofString());
        }

        /**
         * Confirms the side on the fixture's team sheet as it opens, with the button for the action.
         */
        HttpResponse<String> confirm(String fixtureId, String action) throws IOException, InterruptedException {
            return post("/career/squad/pick", TeamSheets.form(get("/career/squad/pick?fixtureId=" + fixtureId),
                    fixtureId, action));
        }

        HttpResponse<byte[]> download() throws IOException, InterruptedException {
            return http.send(request("/career/download").build(), HttpResponse.BodyHandlers.ofByteArray());
        }

        HttpResponse<String> upload(byte[] file) throws IOException, InterruptedException {
            String boundary = "boundary" + UUID.randomUUID();
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"c.stcareer\""
                    + "\r\nContent-Type: application/octet-stream\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            body.write(file);
            body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
            return http.send(request("/career/upload")
                    .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                    .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())).build(),
                    HttpResponse.BodyHandlers.ofString());
        }

        /**
         * Makes this browser the client's, before the app has seen it.
         */
        void as(UUID clientId) {
            HttpCookie cookie = new HttpCookie(ClientSession.CLIENT_ID_COOKIE, clientId.toString());
            cookie.setPath("/");
            // As a server's Set-Cookie is, rather than in RFC 2965's form, which the app doesn't read
            cookie.setVersion(0);
            cookies.getCookieStore().add(URI.create("http://localhost:" + port), cookie);
        }

        UUID id() {
            return UUID.fromString(cookies.getCookieStore().getCookies().getFirst().getValue());
        }
    }

    private static String fixtureId(String hub) {
        return TeamSheets.fixtureId(hub);
    }

    private Career career(Browser browser) {
        return careers.career(browser.id()).orElseThrow();
    }

    private OwnFixture inPlay(Browser browser) {
        return career(browser).own().stream().filter(o -> !o.isSimulated() && o.result() == null).findFirst()
                .orElseThrow();
    }

    @Test
    void aCareerAndItsMatchAreCarriedOnInAnotherBrowser() throws Exception {
        Browser first = new Browser();
        first.get("/");
        assertTrue(first.get("/career/new").contains("action=\"/career/upload\""), "there's somewhere to upload");
        assertEquals(404, first.download().statusCode(), "there's nothing to download yet");
        first.post("/career/new", "name=Sam&club=18&seed=7");
        String next = first.post("/career/continue", "").body();
        first.confirm(fixtureId(next), "play");
        OwnFixture playing = inPlay(first);
        // Toss and start the match, and play some of it
        String toss = first.post("/toss", "matchId=" + playing.matchId() + "&call=tails").body();
        String batting = toss.replaceAll(".*\"battingTeamId\":(\\d+).*", "$1");
        String bowling = toss.replaceAll(".*\"bowlingTeamId\":(\\d+).*", "$1");
        first.post("/startInnings", "matchId=" + playing.matchId() + "&battingTeamId=" + batting
                + "&bowlingTeamId=" + bowling);
        first.post("/playOut", "matchId=" + playing.matchId());
        Match played = matches.getMatch(first.id(), playing.matchId());

        assertTrue(first.get("/career/menu").contains("href=\"/career/download?career=" + career(first).id() + "\""));
        HttpResponse<byte[]> download = first.download();
        assertEquals(200, download.statusCode());
        assertTrue(download.headers().firstValue("Content-Disposition").orElseThrow().contains(".stcareer"));
        byte[] file = download.body();
        assertFalse(new String(file, StandardCharsets.ISO_8859_1).contains(first.id().toString()));

        // Another browser, which has a career and a match under the same id already
        Browser second = new Browser();
        second.get("/");
        second.post("/career/new", "name=Alex&club=18&seed=8");
        second.confirm(fixtureId(second.post("/career/continue", "").body()), "play");
        Career had = career(second);
        Match kept = matches.getMatch(second.id(), inPlay(second).matchId());
        assertEquals(playing.matchId(), kept.id());

        byte[] changed = file.clone();
        changed[changed.length - 1] ^= 1;
        assertEquals(400, second.upload(changed).statusCode());
        assertEquals(400, second.upload("not a career".getBytes(StandardCharsets.UTF_8)).statusCode());
        assertEquals(had.id(), career(second).id(), "a refused upload changes nothing");

        HttpResponse<String> uploaded = second.upload(file);
        assertEquals(200, uploaded.statusCode(), uploaded.body());
        assertTrue(uploaded.body().contains("Your career has been uploaded."), uploaded.body());

        Career taken = career(second);
        Career original = career(first);
        assertEquals(original.userName(), taken.userName());
        assertEquals(original.competition().fixtures(), taken.competition().fixtures());
        assertEquals(original.world(), taken.world());
        assertEquals(original.money(), taken.money());
        assertNotEquals(original.id(), taken.id());
        OwnFixture restored = inPlay(second);
        assertEquals(playing.fixtureId(), restored.fixtureId());
        assertNotEquals(playing.matchId(), restored.matchId(), "the match doesn't take another's place");
        Match match = matches.getMatch(second.id(), restored.matchId());
        assertEquals(played.playerTeam(), match.playerTeam());
        assertEquals(played.getLatestInnings().getOvers().size(), match.getLatestInnings().getOvers().size());
        assertEquals(kept, matches.getMatch(second.id(), kept.id()));
        assertEquals(List.of(taken.id(), had.id()), careers.careers(second.id()).stream()
                .map(CareerStore.StoredCareer::id).toList(), "the upload joins the career that was there");
        assertEquals(first.get("/career").contains("Back to the match"),
                second.get("/career").contains("Back to the match"));
        assertEquals(original, career(first), "the browser it came from is left alone");
    }

    /**
     * @return a snapshot of a founded career as an older version of the app would have labelled it
     */
    private static CareerStore.StoredSnapshot olderSnapshot() {
        CareerStore.StoredSnapshot saved = CareerMapper.encode(Worlds.founded());
        return new CareerStore.StoredSnapshot(saved.season(), saved.week(), saved.seasonStart(),
                CareerMapper.FORMAT_VERSION - 1, saved.data());
    }

    @Test
    void aFileFromAnOlderVersionIsRefusedWithAReason() throws Exception {
        byte[] file = CareerFile.write(new CareerFile.Contents(olderSnapshot(), List.of(), List.of()), key.get());
        Browser browser = new Browser();
        browser.get("/");

        HttpResponse<String> refused = browser.upload(file);

        assertEquals(400, refused.statusCode(), refused.body());
        assertTrue(refused.body().contains("saved by an older version of the game"), refused.body());
        assertTrue(careers.career(browser.id()).isEmpty());
    }

    @Test
    void aFileWithAResultFromAnOlderVersionIsRefused() throws Exception {
        CareerStore.StoredResult older = new CareerStore.StoredResult(1, 2027, 1, CareerMapper.FORMAT_VERSION - 1,
                "{}");
        byte[] file = CareerFile.write(new CareerFile.Contents(CareerMapper.encode(Worlds.founded()), List.of(),
                List.of(older)), key.get());
        Browser browser = new Browser();
        browser.get("/");

        HttpResponse<String> refused = browser.upload(file);

        assertEquals(400, refused.statusCode(), refused.body());
        assertTrue(refused.body().contains("saved by an older version of the game"), refused.body());
        assertTrue(careers.career(browser.id()).isEmpty());
    }

    @Test
    void aStoredCareerFromAnOlderVersionIsRefusedAndANewOneOffered() throws Exception {
        UUID client = UUID.randomUUID();
        CareerStore.StoredSnapshot older = olderSnapshot();
        UUID id = UUID.randomUUID();
        store.save(client.toString(), new CareerStore.StoredCareer(id, id.toString(), "Sam", 18, 1, older.season(),
                older.week(), older.formatVersion(), List.of()), older, List.of());
        Browser browser = new Browser();
        browser.as(client);

        String page = browser.get("/career");

        assertTrue(page.contains("Start a career"), page);
        assertTrue(page.contains("Your career was saved by an older version of the game"), page);
        browser.post("/career/new", "name=Sam&club=18&seed=42");
        assertTrue(careers.career(client).isPresent());
        assertFalse(browser.get("/career/new").contains("saved by an older version"));
    }

    @Test
    void anUploadOverTheLimitIsRefusedAsTooBig() throws Exception {
        Browser browser = new Browser();
        browser.get("/");
        HttpResponse<String> refused = browser.upload(new byte[CareerFile.MAX_BYTES + 2 * 1024 * 1024]);
        assertEquals(413, refused.statusCode(), refused.body());
        assertTrue(refused.body().contains("too big to be a career"), refused.body());
    }

    @Test
    void theHistoryOfPlayedFixturesGoesWithTheCareer() throws Exception {
        Browser first = new Browser();
        first.get("/");
        first.post("/career/new", "name=Sam&club=18&seed=42");
        String id = fixtureId(first.post("/career/continue", "").body());
        String after = first.confirm(id, "simulate").body();
        // The club may have another fixture the same week, which holds the week up until it's simulated too
        if (after.contains("id=\"pickFirst\"")) {
            first.confirm(fixtureId(after), "simulate");
        }

        Browser second = new Browser();
        second.get("/");
        assertEquals(200, second.upload(first.download().body()).statusCode());
        assertTrue(first.get("/career/scorecard?fixtureId=" + id).contains("id=\"scorecardSummary\""), "before");
        String card = second.get("/career/scorecard?fixtureId=" + id);
        assertTrue(card.contains("id=\"scorecardSummary\""), card);
    }
}
